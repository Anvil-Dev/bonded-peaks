package dev.dubhe.bonded.claim;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.mojang.logging.LogUtils;
import dev.dubhe.bonded.BondedPeaks;
import dev.dubhe.bonded.config.BondedPeaksConfig;
import dev.dubhe.bonded.config.BondedPeaksConfigs;
import dev.dubhe.bonded.config.ForceLoadMode;
import dev.dubhe.bonded.team.Team;
import dev.dubhe.bonded.team.TeamManager;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.LevelResource;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/** Server-side storage, quota enforcement, and lifecycle coordination for team chunk claims. */
public final class ClaimManager implements TeamManager.TeamLifecycleListener {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Map<MinecraftServer, ClaimManager> INSTANCES = Collections.synchronizedMap(new WeakHashMap<>());

    private final MinecraftServer server;
    private final TeamManager teamManager;
    private final Path claimsFile;
    private final Map<ChunkDimPos, ClaimedChunk> claimsByPos = new LinkedHashMap<>();
    private final Map<String, Set<ChunkDimPos>> claimsByTeam = new LinkedHashMap<>();
    private final Map<String, TeamClaimSettings> settingsByTeam = new LinkedHashMap<>();
    private final Set<UUID> adminBypassPlayers = new LinkedHashSet<>();
    private final List<ClaimChangeListener> listeners = new CopyOnWriteArrayList<>();

    private ClaimManager(MinecraftServer server) {
        this.server = server;
        this.teamManager = TeamManager.get(server);
        this.claimsFile = server.getWorldPath(LevelResource.ROOT)
            .resolve("serverconfig")
            .resolve(BondedPeaks.MOD_ID)
            .resolve("claims.json");
        this.load();
        this.teamManager.addListener(this);
    }

    public static ClaimManager get(MinecraftServer server) {
        synchronized (INSTANCES) {
            return INSTANCES.computeIfAbsent(server, ClaimManager::new);
        }
    }

    public static void unload(MinecraftServer server) {
        synchronized (INSTANCES) {
            ClaimManager manager = INSTANCES.remove(server);
            if (manager != null) {
                manager.teamManager.removeListener(manager);
                manager.save();
            }
        }
    }

    public void addChangeListener(ClaimChangeListener listener) {
        Objects.requireNonNull(listener, "listener");
        if (!this.listeners.contains(listener)) {
            this.listeners.add(listener);
        }
    }

    public void removeChangeListener(ClaimChangeListener listener) {
        this.listeners.remove(listener);
    }

    @Override
    public void onTeamDisbanded(Team team) {
        String teamKey = TeamManager.normalizeKey(team.getName());
        List<ClaimChange> changes = this.removeAllClaimsForTeamKey(teamKey);
        boolean hadSettings = this.settingsByTeam.remove(teamKey) != null;
        if (!changes.isEmpty() || hadSettings) {
            this.save();
        }
        if (!changes.isEmpty()) {
            this.notifyClaimsChanged(changes, false, Set.of(teamKey));
        }
        this.notifyForceLoadStateChanged(teamKey);
    }

    @Override
    public void onTeamMembersChanged(Team team) {
        this.notifyForceLoadStateChanged(TeamManager.normalizeKey(team.getName()));
    }

    public int getMaxClaims(Team team) {
        BondedPeaksConfig.Claim cfg = BondedPeaksConfigs.get().claim;
        TeamClaimSettings settings = this.settingsByTeam.get(TeamManager.normalizeKey(team.getName()));
        int bonus = settings == null ? 0 : settings.getExtraClaimChunks();
        return Math.max(0, cfg.maxClaimedChunks + Math.max(0, team.getMemberCount() - 1) * cfg.extraClaimsPerMember + bonus);
    }

    public int getMaxForceLoads(Team team) {
        BondedPeaksConfig.Claim cfg = BondedPeaksConfigs.get().claim;
        TeamClaimSettings settings = this.settingsByTeam.get(TeamManager.normalizeKey(team.getName()));
        int bonus = settings == null ? 0 : settings.getExtraForceLoadChunks();
        return Math.max(0, cfg.maxForceLoadedChunks + Math.max(0, team.getMemberCount() - 1) * cfg.extraForceLoadsPerMember + bonus);
    }

    public boolean canPlayerClaim(UUID playerId, Team team) {
        if (!team.hasMember(playerId)) {
            return false;
        }
        return team.isOwner(playerId) || BondedPeaksConfigs.get().claim.allowMembersToClaim || this.isAdminBypass(playerId);
    }

    public ClaimOperationResult claimChunks(
        UUID actorId,
        ResourceKey<Level> dimension,
        Collection<ChunkPos> chunks,
        @Nullable ChunkPos actorChunk,
        @Nullable ResourceKey<Level> actorDimension,
        long now
    ) {
        BondedPeaksConfig.Claim cfg = BondedPeaksConfigs.get().claim;
        if (!cfg.enableClaiming) {
            return ClaimOperationResult.failure("commands.bonded_peaks.claim.disabled");
        }
        Team team = this.teamManager.getTeamFor(actorId).orElse(null);
        if (team == null) {
            return ClaimOperationResult.failure("commands.bonded_peaks.claim.no_team");
        }
        if (!this.canPlayerClaim(actorId, team)) {
            return ClaimOperationResult.failure("commands.bonded_peaks.claim.member_claim_disabled");
        }
        boolean bypass = this.isAdminBypass(actorId);
        if (!bypass && this.isDimensionBlacklisted(dimension, cfg)) {
            return ClaimOperationResult.failure("commands.bonded_peaks.claim.dimension_blacklisted", dimension.identifier().toString());
        }

        String teamKey = TeamManager.normalizeKey(team.getName());
        int maxClaims = this.getMaxClaims(team);
        int currentClaims = this.getClaimedCount(teamKey);
        Set<ChunkPos> uniqueChunks = new LinkedHashSet<>(chunks);
        List<ClaimChange> changes = new ArrayList<>();
        int skipped = 0;
        String firstFailureKey = null;
        Object[] firstFailureArgs = new Object[0];

        for (ChunkPos chunk : uniqueChunks) {
            ChunkDimPos dimPos = new ChunkDimPos(dimension, chunk);
            ClaimedChunk existing = this.claimsByPos.get(dimPos);
            if (existing != null) {
                skipped++;
                if (firstFailureKey == null) {
                    if (existing.teamKey().equals(teamKey)) {
                        firstFailureKey = "commands.bonded_peaks.claim.already_claimed_self";
                    } else {
                        firstFailureKey = "commands.bonded_peaks.claim.already_claimed_other";
                        firstFailureArgs = new Object[]{this.resolveTeamDisplayName(existing.teamKey())};
                    }
                }
                continue;
            }
            if (!bypass && this.isSpawnProtected(dimension, chunk, cfg)) {
                skipped++;
                if (firstFailureKey == null) {
                    firstFailureKey = "commands.bonded_peaks.claim.spawn_protected";
                }
                continue;
            }
            if (!bypass && cfg.maxClaimRadiusFromPlayer > 0 && actorChunk != null && dimension.equals(actorDimension)
                && chunk.getChessboardDistance(actorChunk) > cfg.maxClaimRadiusFromPlayer) {
                skipped++;
                if (firstFailureKey == null) {
                    firstFailureKey = "commands.bonded_peaks.claim.too_far";
                    firstFailureArgs = new Object[]{cfg.maxClaimRadiusFromPlayer};
                }
                continue;
            }
            if (!bypass && cfg.requireChunkLoadedToClaim && !this.isChunkLoaded(dimension, chunk)) {
                skipped++;
                if (firstFailureKey == null) {
                    firstFailureKey = "commands.bonded_peaks.claim.chunk_not_loaded";
                }
                continue;
            }
            if (currentClaims >= maxClaims) {
                skipped++;
                if (firstFailureKey == null) {
                    firstFailureKey = "commands.bonded_peaks.claim.limit_reached";
                    firstFailureArgs = new Object[]{currentClaims, maxClaims};
                }
                continue;
            }

            ClaimedChunk claim = new ClaimedChunk(dimPos, teamKey, actorId, now, false, 0L);
            this.putClaim(claim);
            changes.add(new ClaimChange(dimPos, teamKey, false));
            currentClaims++;
        }

        if (changes.isEmpty()) {
            return firstFailureKey != null
                ? ClaimOperationResult.failure(firstFailureKey, firstFailureArgs)
                : ClaimOperationResult.success(0, 0, List.of());
        }
        this.save();
        this.notifyClaimsChanged(changes, false, Set.of(teamKey));
        return ClaimOperationResult.success(changes.size(), skipped, changes);
    }

    public ClaimOperationResult unclaimChunks(UUID actorId, ResourceKey<Level> dimension, Collection<ChunkPos> chunks) {
        boolean bypass = this.isAdminBypass(actorId);
        Team team = this.teamManager.getTeamFor(actorId).orElse(null);
        if (!bypass) {
            if (team == null) {
                return ClaimOperationResult.failure("commands.bonded_peaks.claim.no_team");
            }
            if (!this.canPlayerClaim(actorId, team)) {
                return ClaimOperationResult.failure("commands.bonded_peaks.claim.member_claim_disabled");
            }
        }

        String teamKey = team == null ? null : TeamManager.normalizeKey(team.getName());
        Set<ChunkPos> uniqueChunks = new LinkedHashSet<>(chunks);
        List<ClaimChange> changes = new ArrayList<>();
        Set<String> affectedTeams = new LinkedHashSet<>();
        Set<String> forceLoadAffectedTeams = new LinkedHashSet<>();
        int skipped = 0;
        String firstFailureKey = null;
        Object[] firstFailureArgs = new Object[0];

        for (ChunkPos chunk : uniqueChunks) {
            ChunkDimPos dimPos = new ChunkDimPos(dimension, chunk);
            ClaimedChunk existing = this.claimsByPos.get(dimPos);
            if (existing == null) {
                skipped++;
                if (firstFailureKey == null) {
                    firstFailureKey = "commands.bonded_peaks.claim.not_claimed";
                }
                continue;
            }
            if (!bypass && !existing.teamKey().equals(teamKey)) {
                skipped++;
                if (firstFailureKey == null) {
                    firstFailureKey = "commands.bonded_peaks.claim.not_owner";
                    firstFailureArgs = new Object[]{this.resolveTeamDisplayName(existing.teamKey())};
                }
                continue;
            }
            this.removeClaim(dimPos, existing.teamKey());
            changes.add(new ClaimChange(dimPos, "", false));
            affectedTeams.add(existing.teamKey());
            if (existing.forceLoaded()) {
                forceLoadAffectedTeams.add(existing.teamKey());
            }
        }

        if (changes.isEmpty()) {
            return firstFailureKey != null
                ? ClaimOperationResult.failure(firstFailureKey, firstFailureArgs)
                : ClaimOperationResult.success(0, 0, List.of());
        }
        this.save();
        this.notifyClaimsChanged(changes, false, affectedTeams);
        for (String affectedTeam : forceLoadAffectedTeams) {
            this.notifyForceLoadStateChanged(affectedTeam);
        }
        return ClaimOperationResult.success(changes.size(), skipped, changes);
    }

    public ClaimOperationResult forceLoadChunks(UUID actorId, ResourceKey<Level> dimension, Collection<ChunkPos> chunks, long now) {
        BondedPeaksConfig.Claim cfg = BondedPeaksConfigs.get().claim;
        if (!cfg.enableForceLoading || cfg.forceLoadMode == ForceLoadMode.NEVER) {
            return ClaimOperationResult.failure("commands.bonded_peaks.claim.forceload_disabled");
        }
        Team team = this.teamManager.getTeamFor(actorId).orElse(null);
        if (team == null) {
            return ClaimOperationResult.failure("commands.bonded_peaks.claim.no_team");
        }
        if (!this.canPlayerClaim(actorId, team)) {
            return ClaimOperationResult.failure("commands.bonded_peaks.claim.member_claim_disabled");
        }

        String teamKey = TeamManager.normalizeKey(team.getName());
        int maxForceLoads = this.getMaxForceLoads(team);
        int currentForceLoads = this.getForceLoadedCount(teamKey);
        Set<ChunkPos> uniqueChunks = new LinkedHashSet<>(chunks);
        List<ClaimChange> changes = new ArrayList<>();
        int skipped = 0;
        String firstFailureKey = null;
        Object[] firstFailureArgs = new Object[0];

        for (ChunkPos chunk : uniqueChunks) {
            ChunkDimPos dimPos = new ChunkDimPos(dimension, chunk);
            ClaimedChunk existing = this.claimsByPos.get(dimPos);
            if (existing == null) {
                skipped++;
                if (firstFailureKey == null) {
                    firstFailureKey = "commands.bonded_peaks.claim.forceload_requires_claim";
                }
                continue;
            }
            if (!existing.teamKey().equals(teamKey)) {
                skipped++;
                if (firstFailureKey == null) {
                    firstFailureKey = "commands.bonded_peaks.claim.not_owner";
                    firstFailureArgs = new Object[]{this.resolveTeamDisplayName(existing.teamKey())};
                }
                continue;
            }
            if (existing.forceLoaded()) {
                skipped++;
                if (firstFailureKey == null) {
                    firstFailureKey = "commands.bonded_peaks.claim.already_forceloaded";
                }
                continue;
            }
            if (currentForceLoads >= maxForceLoads) {
                skipped++;
                if (firstFailureKey == null) {
                    firstFailureKey = "commands.bonded_peaks.claim.forceload_limit_reached";
                    firstFailureArgs = new Object[]{currentForceLoads, maxForceLoads};
                }
                continue;
            }

            ClaimedChunk updated = existing.withForceLoaded(true, now);
            this.claimsByPos.put(dimPos, updated);
            changes.add(new ClaimChange(dimPos, teamKey, true));
            currentForceLoads++;
        }

        if (changes.isEmpty()) {
            return firstFailureKey != null
                ? ClaimOperationResult.failure(firstFailureKey, firstFailureArgs)
                : ClaimOperationResult.success(0, 0, List.of());
        }
        this.save();
        this.notifyClaimsChanged(changes, false, Set.of(teamKey));
        this.notifyForceLoadStateChanged(teamKey);
        return ClaimOperationResult.success(changes.size(), skipped, changes);
    }

    public ClaimOperationResult unforceLoadChunks(UUID actorId, ResourceKey<Level> dimension, Collection<ChunkPos> chunks) {
        Team team = this.teamManager.getTeamFor(actorId).orElse(null);
        if (team == null) {
            return ClaimOperationResult.failure("commands.bonded_peaks.claim.no_team");
        }
        if (!this.canPlayerClaim(actorId, team)) {
            return ClaimOperationResult.failure("commands.bonded_peaks.claim.member_claim_disabled");
        }

        String teamKey = TeamManager.normalizeKey(team.getName());
        Set<ChunkPos> uniqueChunks = new LinkedHashSet<>(chunks);
        List<ClaimChange> changes = new ArrayList<>();
        int skipped = 0;
        String firstFailureKey = null;
        Object[] firstFailureArgs = new Object[0];

        for (ChunkPos chunk : uniqueChunks) {
            ChunkDimPos dimPos = new ChunkDimPos(dimension, chunk);
            ClaimedChunk existing = this.claimsByPos.get(dimPos);
            if (existing == null) {
                skipped++;
                if (firstFailureKey == null) {
                    firstFailureKey = "commands.bonded_peaks.claim.not_claimed";
                }
                continue;
            }
            if (!existing.teamKey().equals(teamKey)) {
                skipped++;
                if (firstFailureKey == null) {
                    firstFailureKey = "commands.bonded_peaks.claim.not_owner";
                    firstFailureArgs = new Object[]{this.resolveTeamDisplayName(existing.teamKey())};
                }
                continue;
            }
            if (!existing.forceLoaded()) {
                skipped++;
                if (firstFailureKey == null) {
                    firstFailureKey = "commands.bonded_peaks.claim.not_forceloaded";
                }
                continue;
            }

            ClaimedChunk updated = existing.withForceLoaded(false, 0L);
            this.claimsByPos.put(dimPos, updated);
            changes.add(new ClaimChange(dimPos, teamKey, false));
        }

        if (changes.isEmpty()) {
            return firstFailureKey != null
                ? ClaimOperationResult.failure(firstFailureKey, firstFailureArgs)
                : ClaimOperationResult.success(0, 0, List.of());
        }
        this.save();
        this.notifyClaimsChanged(changes, false, Set.of(teamKey));
        this.notifyForceLoadStateChanged(teamKey);
        return ClaimOperationResult.success(changes.size(), skipped, changes);
    }

    public ClaimOperationResult unclaimAll(UUID actorId) {
        Team team = this.teamManager.getTeamFor(actorId).orElse(null);
        if (team == null) {
            return ClaimOperationResult.failure("commands.bonded_peaks.claim.no_team");
        }
        if (!this.canPlayerClaim(actorId, team)) {
            return ClaimOperationResult.failure("commands.bonded_peaks.claim.member_claim_disabled");
        }
        String teamKey = TeamManager.normalizeKey(team.getName());
        boolean hadForceLoad = this.getForceLoadedCount(teamKey) > 0;
        List<ClaimChange> changes = this.removeAllClaimsForTeamKey(teamKey);
        if (changes.isEmpty()) {
            return ClaimOperationResult.failure("commands.bonded_peaks.claim.not_claimed");
        }
        this.save();
        this.notifyClaimsChanged(changes, false, Set.of(teamKey));
        if (hadForceLoad) {
            this.notifyForceLoadStateChanged(teamKey);
        }
        return ClaimOperationResult.success(changes.size(), 0, changes);
    }

    public ClaimOperationResult unforceLoadAll(UUID actorId) {
        Team team = this.teamManager.getTeamFor(actorId).orElse(null);
        if (team == null) {
            return ClaimOperationResult.failure("commands.bonded_peaks.claim.no_team");
        }
        if (!this.canPlayerClaim(actorId, team)) {
            return ClaimOperationResult.failure("commands.bonded_peaks.claim.member_claim_disabled");
        }
        String teamKey = TeamManager.normalizeKey(team.getName());
        Set<ChunkDimPos> positions = this.claimsByTeam.get(teamKey);
        if (positions == null || positions.isEmpty()) {
            return ClaimOperationResult.failure("commands.bonded_peaks.claim.not_forceloaded");
        }
        List<ClaimChange> changes = new ArrayList<>();
        for (ChunkDimPos pos : positions) {
            ClaimedChunk existing = this.claimsByPos.get(pos);
            if (existing != null && existing.forceLoaded()) {
                this.claimsByPos.put(pos, existing.withForceLoaded(false, 0L));
                changes.add(new ClaimChange(pos, teamKey, false));
            }
        }
        if (changes.isEmpty()) {
            return ClaimOperationResult.failure("commands.bonded_peaks.claim.not_forceloaded");
        }
        this.save();
        this.notifyClaimsChanged(changes, false, Set.of(teamKey));
        this.notifyForceLoadStateChanged(teamKey);
        return ClaimOperationResult.success(changes.size(), 0, changes);
    }

    public boolean toggleAdminBypass(UUID playerId) {
        Objects.requireNonNull(playerId, "playerId");
        if (this.adminBypassPlayers.remove(playerId)) {
            return false;
        }
        this.adminBypassPlayers.add(playerId);
        return true;
    }

    public boolean isAdminBypass(UUID playerId) {
        return BondedPeaksConfigs.get().claim.allowAdminBypass && this.adminBypassPlayers.contains(playerId);
    }

    public void clearAdminBypass(UUID playerId) {
        this.adminBypassPlayers.remove(playerId);
    }

    public ClaimOperationResult adminUnclaimChunks(ResourceKey<Level> dimension, Collection<ChunkPos> chunks) {
        Set<ChunkPos> uniqueChunks = new LinkedHashSet<>(chunks);
        List<ClaimChange> changes = new ArrayList<>();
        Set<String> affectedTeams = new LinkedHashSet<>();
        Set<String> forceLoadAffectedTeams = new LinkedHashSet<>();
        int skipped = 0;

        for (ChunkPos chunk : uniqueChunks) {
            ChunkDimPos dimPos = new ChunkDimPos(dimension, chunk);
            ClaimedChunk existing = this.claimsByPos.get(dimPos);
            if (existing == null) {
                skipped++;
                continue;
            }
            this.removeClaim(dimPos, existing.teamKey());
            changes.add(new ClaimChange(dimPos, "", false));
            affectedTeams.add(existing.teamKey());
            if (existing.forceLoaded()) {
                forceLoadAffectedTeams.add(existing.teamKey());
            }
        }

        if (changes.isEmpty()) {
            return ClaimOperationResult.failure("commands.bonded_peaks.claim.not_claimed");
        }
        this.save();
        this.notifyClaimsChanged(changes, false, affectedTeams);
        for (String teamKey : forceLoadAffectedTeams) {
            this.notifyForceLoadStateChanged(teamKey);
        }
        return ClaimOperationResult.success(changes.size(), skipped, changes);
    }

    public ClaimOperationResult adminUnclaimTeam(String teamKey) {
        String normalized = TeamManager.normalizeKey(teamKey);
        boolean hadForceLoad = this.getForceLoadedCount(normalized) > 0;
        List<ClaimChange> changes = this.removeAllClaimsForTeamKey(normalized);
        if (changes.isEmpty()) {
            return ClaimOperationResult.failure("commands.bonded_peaks.claim.not_claimed");
        }
        this.save();
        this.notifyClaimsChanged(changes, false, Set.of(normalized));
        if (hadForceLoad) {
            this.notifyForceLoadStateChanged(normalized);
        }
        return ClaimOperationResult.success(changes.size(), 0, changes);
    }

    public void setExtraClaims(String teamKey, int amount) {
        String normalized = TeamManager.normalizeKey(teamKey);
        this.getOrCreateSettings(normalized).setExtraClaimChunks(amount);
        this.save();
    }

    public void setExtraForceLoads(String teamKey, int amount) {
        String normalized = TeamManager.normalizeKey(teamKey);
        this.getOrCreateSettings(normalized).setExtraForceLoadChunks(amount);
        this.save();
    }

    public Team trustPlayer(UUID ownerId, UUID targetId) throws TeamManager.TeamException {
        Team team = this.requireOwnerTeam(ownerId);
        String teamKey = TeamManager.normalizeKey(team.getName());
        this.getOrCreateSettings(teamKey).addTrustedPlayer(targetId);
        this.save();
        return team;
    }

    public Team untrustPlayer(UUID ownerId, UUID targetId) throws TeamManager.TeamException {
        Team team = this.requireOwnerTeam(ownerId);
        String teamKey = TeamManager.normalizeKey(team.getName());
        this.getOrCreateSettings(teamKey).removeTrustedPlayer(targetId);
        this.save();
        return team;
    }

    public Team updateSetting(UUID ownerId, String settingKey, String value) throws TeamManager.TeamException {
        Team team = this.requireOwnerTeam(ownerId);
        TeamClaimSettings settings = this.getOrCreateSettings(TeamManager.normalizeKey(team.getName()));
        String normalizedKey = settingKey.trim().toLowerCase(Locale.ROOT);
        switch (normalizedKey) {
            case "block_edit" -> settings.setBlockEditMode(parseAccessMode(normalizedKey, value));
            case "block_interact" -> settings.setBlockInteractMode(parseAccessMode(normalizedKey, value));
            case "entity_interact" -> settings.setEntityInteractMode(parseAccessMode(normalizedKey, value));
            case "entity_attack" -> settings.setEntityAttackMode(parseAccessMode(normalizedKey, value));
            case "explosions" -> settings.setAllowExplosions(parseBoolean(normalizedKey, value));
            case "mob_griefing" -> settings.setAllowMobGriefing(parseBoolean(normalizedKey, value));
            case "fake_players" -> settings.setAllowFakePlayers(parseBoolean(normalizedKey, value));
            case "fake_players_by_id" -> settings.setAllowFakePlayersById(parseBoolean(normalizedKey, value));
            case "pvp" -> settings.setAllowPvp(parseBoolean(normalizedKey, value));
            default -> throw new TeamManager.TeamException("commands.bonded_peaks.claim.setting.invalid_key", settingKey);
        }
        this.save();
        return team;
    }

    public @Nullable ClaimedChunk getClaim(ChunkDimPos pos) {
        return this.claimsByPos.get(pos);
    }

    public List<ClaimedChunk> getClaimsForTeam(String teamKey) {
        Set<ChunkDimPos> positions = this.claimsByTeam.get(TeamManager.normalizeKey(teamKey));
        if (positions == null || positions.isEmpty()) {
            return List.of();
        }
        List<ClaimedChunk> result = new ArrayList<>(positions.size());
        for (ChunkDimPos pos : positions) {
            ClaimedChunk claim = this.claimsByPos.get(pos);
            if (claim != null) {
                result.add(claim);
            }
        }
        return List.copyOf(result);
    }

    public List<ClaimedChunk> getForceLoadedForTeam(String teamKey) {
        Set<ChunkDimPos> positions = this.claimsByTeam.get(TeamManager.normalizeKey(teamKey));
        if (positions == null || positions.isEmpty()) {
            return List.of();
        }
        List<ClaimedChunk> result = new ArrayList<>();
        for (ChunkDimPos pos : positions) {
            ClaimedChunk claim = this.claimsByPos.get(pos);
            if (claim != null && claim.forceLoaded()) {
                result.add(claim);
            }
        }
        return List.copyOf(result);
    }

    public Collection<ClaimedChunk> getAllClaims() {
        return List.copyOf(this.claimsByPos.values());
    }

    public TeamClaimSettings getSettings(String teamKey) {
        TeamClaimSettings settings = this.settingsByTeam.get(TeamManager.normalizeKey(teamKey));
        return settings == null ? new TeamClaimSettings() : settings.copy();
    }

    public int getClaimedCount(String teamKey) {
        Set<ChunkDimPos> positions = this.claimsByTeam.get(TeamManager.normalizeKey(teamKey));
        return positions == null ? 0 : positions.size();
    }

    public int getForceLoadedCount(String teamKey) {
        Set<ChunkDimPos> positions = this.claimsByTeam.get(TeamManager.normalizeKey(teamKey));
        if (positions == null || positions.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (ChunkDimPos pos : positions) {
            ClaimedChunk claim = this.claimsByPos.get(pos);
            if (claim != null && claim.forceLoaded()) {
                count++;
            }
        }
        return count;
    }

    public String resolveTeamDisplayName(String teamKey) {
        return this.teamManager.getTeamByKey(teamKey).map(Team::getName).orElse(teamKey);
    }

    private Team requireOwnerTeam(UUID ownerId) throws TeamManager.TeamException {
        Team team = this.teamManager.getTeamFor(ownerId)
            .orElseThrow(() -> new TeamManager.TeamException("commands.bonded_peaks.claim.no_team"));
        if (!team.isOwner(ownerId)) {
            throw new TeamManager.TeamException("commands.bonded_peaks.owner_only");
        }
        return team;
    }

    private TeamClaimSettings getOrCreateSettings(String teamKey) {
        return this.settingsByTeam.computeIfAbsent(TeamManager.normalizeKey(teamKey), ignored -> new TeamClaimSettings());
    }

    private void putClaim(ClaimedChunk claim) {
        this.claimsByPos.put(claim.pos(), claim);
        this.claimsByTeam.computeIfAbsent(claim.teamKey(), ignored -> new LinkedHashSet<>()).add(claim.pos());
    }

    private void removeClaim(ChunkDimPos pos, String teamKey) {
        this.claimsByPos.remove(pos);
        Set<ChunkDimPos> positions = this.claimsByTeam.get(teamKey);
        if (positions != null) {
            positions.remove(pos);
            if (positions.isEmpty()) {
                this.claimsByTeam.remove(teamKey);
            }
        }
    }

    private List<ClaimChange> removeAllClaimsForTeamKey(String teamKey) {
        Set<ChunkDimPos> positions = this.claimsByTeam.remove(teamKey);
        if (positions == null || positions.isEmpty()) {
            return List.of();
        }
        List<ClaimChange> changes = new ArrayList<>(positions.size());
        for (ChunkDimPos pos : positions) {
            this.claimsByPos.remove(pos);
            changes.add(new ClaimChange(pos, "", false));
        }
        return changes;
    }

    private boolean isDimensionBlacklisted(ResourceKey<Level> dimension, BondedPeaksConfig.Claim cfg) {
        if (cfg.claimDimensionBlacklist == null || cfg.claimDimensionBlacklist.isEmpty()) {
            return false;
        }
        String dimId = dimension.identifier().toString().toLowerCase(Locale.ROOT);
        for (String entry : cfg.claimDimensionBlacklist) {
            if (entry != null && entry.trim().toLowerCase(Locale.ROOT).equals(dimId)) {
                return true;
            }
        }
        return false;
    }

    private boolean isSpawnProtected(ResourceKey<Level> dimension, ChunkPos chunk, BondedPeaksConfig.Claim cfg) {
        if (cfg.spawnProtectionRadiusChunks <= 0) {
            return false;
        }
        ServerLevel level = this.server.getLevel(dimension);
        LevelData.RespawnData respawnData = level != null ? level.getRespawnData() : this.server.getRespawnData();
        if (respawnData == null || !dimension.equals(respawnData.dimension())) {
            return false;
        }
        ChunkPos spawnChunk = ChunkPos.containing(respawnData.pos());
        return chunk.getChessboardDistance(spawnChunk) <= cfg.spawnProtectionRadiusChunks;
    }

    private boolean isChunkLoaded(ResourceKey<Level> dimension, ChunkPos chunk) {
        ServerLevel level = this.server.getLevel(dimension);
        return level != null && level.getChunkSource().hasChunk(chunk.x(), chunk.z());
    }

    private void notifyClaimsChanged(List<ClaimChange> changes, boolean fullReset, Set<String> affectedTeams) {
        Set<String> immutableTeams = Set.copyOf(affectedTeams);
        for (ClaimChangeListener listener : this.listeners) {
            listener.onClaimsChanged(changes, fullReset, immutableTeams);
        }
    }

    private void notifyForceLoadStateChanged(String teamKey) {
        for (ClaimChangeListener listener : this.listeners) {
            listener.onTeamForceLoadStateChanged(teamKey);
        }
    }

    private static AccessMode parseAccessMode(String key, String value) throws TeamManager.TeamException {
        return AccessMode.parse(value)
            .orElseThrow(() -> new TeamManager.TeamException("commands.bonded_peaks.claim.setting.invalid_value", key, value));
    }

    private static boolean parseBoolean(String key, String value) throws TeamManager.TeamException {
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if ("true".equals(normalized)) {
            return true;
        }
        if ("false".equals(normalized)) {
            return false;
        }
        throw new TeamManager.TeamException("commands.bonded_peaks.claim.setting.invalid_value", key, value);
    }

    private void load() {
        this.claimsByPos.clear();
        this.claimsByTeam.clear();
        this.settingsByTeam.clear();
        if (!Files.exists(this.claimsFile)) {
            return;
        }

        boolean discardedOrphans = false;
        try (Reader reader = Files.newBufferedReader(this.claimsFile, StandardCharsets.UTF_8)) {
            StoredClaimsData data = GSON.fromJson(reader, StoredClaimsData.class);
            if (data == null) {
                return;
            }
            if (data.settings != null) {
                for (Map.Entry<String, StoredTeamSettings> entry : data.settings.entrySet()) {
                    String teamKey = TeamManager.normalizeKey(entry.getKey());
                    if (this.teamManager.getTeamByKey(teamKey).isEmpty()) {
                        discardedOrphans = true;
                        continue;
                    }
                    StoredTeamSettings stored = entry.getValue();
                    if (stored != null) {
                        this.settingsByTeam.put(teamKey, fromStoredSettings(stored));
                    }
                }
            }
            if (data.claims != null) {
                for (StoredClaim stored : data.claims) {
                    if (stored == null || stored.dimension == null || stored.teamKey == null || stored.claimedBy == null) {
                        discardedOrphans = true;
                        continue;
                    }
                    String teamKey = TeamManager.normalizeKey(stored.teamKey);
                    if (this.teamManager.getTeamByKey(teamKey).isEmpty()) {
                        discardedOrphans = true;
                        continue;
                    }
                    Identifier dimId = Identifier.tryParse(stored.dimension);
                    if (dimId == null) {
                        discardedOrphans = true;
                        continue;
                    }
                    ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, dimId);
                    UUID claimedBy = UUID.fromString(stored.claimedBy);
                    ChunkDimPos dimPos = ChunkDimPos.of(dimension, stored.x, stored.z);
                    this.putClaim(new ClaimedChunk(dimPos, teamKey, claimedBy, stored.claimedAt, stored.forceLoaded, stored.forceLoadedAt));
                }
            }
        } catch (IOException | JsonParseException | IllegalArgumentException exception) {
            LOGGER.error("Failed to load bonded peaks claim data from {}", this.claimsFile, exception);
        }

        if (discardedOrphans) {
            this.save();
        }
    }

    private void save() {
        try {
            Files.createDirectories(this.claimsFile.getParent());
            StoredClaimsData data = new StoredClaimsData();
            for (ClaimedChunk claim : this.claimsByPos.values()) {
                StoredClaim stored = new StoredClaim();
                stored.dimension = claim.pos().dimensionId();
                stored.x = claim.pos().x();
                stored.z = claim.pos().z();
                stored.teamKey = claim.teamKey();
                stored.claimedBy = claim.claimedBy().toString();
                stored.claimedAt = claim.claimedAt();
                stored.forceLoaded = claim.forceLoaded();
                stored.forceLoadedAt = claim.forceLoadedAt();
                data.claims.add(stored);
            }
            for (Map.Entry<String, TeamClaimSettings> entry : this.settingsByTeam.entrySet()) {
                data.settings.put(entry.getKey(), toStoredSettings(entry.getValue()));
            }

            Path tempFile = this.claimsFile.resolveSibling(this.claimsFile.getFileName().toString() + ".tmp");
            try (Writer writer = Files.newBufferedWriter(tempFile, StandardCharsets.UTF_8)) {
                GSON.toJson(data, writer);
            }
            try {
                Files.move(tempFile, this.claimsFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(tempFile, this.claimsFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException exception) {
            LOGGER.error("Failed to save bonded peaks claim data to {}", this.claimsFile, exception);
        }
    }

    private static StoredTeamSettings toStoredSettings(TeamClaimSettings settings) {
        StoredTeamSettings stored = new StoredTeamSettings();
        stored.blockEditMode = settings.getBlockEditMode().name();
        stored.blockInteractMode = settings.getBlockInteractMode().name();
        stored.entityInteractMode = settings.getEntityInteractMode().name();
        stored.entityAttackMode = settings.getEntityAttackMode().name();
        stored.allowExplosions = settings.isAllowExplosions();
        stored.allowMobGriefing = settings.isAllowMobGriefing();
        stored.allowFakePlayers = settings.isAllowFakePlayers();
        stored.allowFakePlayersById = settings.isAllowFakePlayersById();
        stored.allowPvp = settings.isAllowPvp();
        for (UUID trusted : settings.getTrustedPlayers()) {
            stored.trustedPlayers.add(trusted.toString());
        }
        stored.extraClaimChunks = settings.getExtraClaimChunks();
        stored.extraForceLoadChunks = settings.getExtraForceLoadChunks();
        return stored;
    }

    private static TeamClaimSettings fromStoredSettings(StoredTeamSettings stored) {
        TeamClaimSettings settings = new TeamClaimSettings();
        AccessMode.parse(stored.blockEditMode).ifPresent(settings::setBlockEditMode);
        AccessMode.parse(stored.blockInteractMode).ifPresent(settings::setBlockInteractMode);
        AccessMode.parse(stored.entityInteractMode).ifPresent(settings::setEntityInteractMode);
        AccessMode.parse(stored.entityAttackMode).ifPresent(settings::setEntityAttackMode);
        if (stored.allowExplosions != null) {
            settings.setAllowExplosions(stored.allowExplosions);
        }
        if (stored.allowMobGriefing != null) {
            settings.setAllowMobGriefing(stored.allowMobGriefing);
        }
        if (stored.allowFakePlayers != null) {
            settings.setAllowFakePlayers(stored.allowFakePlayers);
        }
        if (stored.allowFakePlayersById != null) {
            settings.setAllowFakePlayersById(stored.allowFakePlayersById);
        }
        if (stored.allowPvp != null) {
            settings.setAllowPvp(stored.allowPvp);
        }
        if (stored.trustedPlayers != null) {
            for (String rawUuid : stored.trustedPlayers) {
                try {
                    settings.addTrustedPlayer(UUID.fromString(rawUuid));
                } catch (IllegalArgumentException ignored) {
                    LOGGER.warn("Ignoring malformed trusted player UUID {} in {}", rawUuid, "claims.json");
                }
            }
        }
        settings.setExtraClaimChunks(stored.extraClaimChunks);
        settings.setExtraForceLoadChunks(stored.extraForceLoadChunks);
        return settings;
    }

    /** Callbacks invoked when claims or force-load state change. */
    public interface ClaimChangeListener {
        default void onClaimsChanged(List<ClaimChange> changes, boolean fullReset, Set<String> affectedTeams) {
        }

        default void onTeamForceLoadStateChanged(String teamKey) {
        }
    }

    private static final class StoredClaimsData {
        private List<StoredClaim> claims = new ArrayList<>();
        private Map<String, StoredTeamSettings> settings = new LinkedHashMap<>();
    }

    private static final class StoredClaim {
        private @Nullable String dimension;
        private int x;
        private int z;
        private @Nullable String teamKey;
        private @Nullable String claimedBy;
        private long claimedAt;
        private boolean forceLoaded;
        private long forceLoadedAt;
    }

    private static final class StoredTeamSettings {
        private @Nullable String blockEditMode;
        private @Nullable String blockInteractMode;
        private @Nullable String entityInteractMode;
        private @Nullable String entityAttackMode;
        private @Nullable Boolean allowExplosions;
        private @Nullable Boolean allowMobGriefing;
        private @Nullable Boolean allowFakePlayers;
        private @Nullable Boolean allowFakePlayersById;
        private @Nullable Boolean allowPvp;
        private @Nullable List<String> trustedPlayers = new ArrayList<>();
        private int extraClaimChunks;
        private int extraForceLoadChunks;
    }
}
