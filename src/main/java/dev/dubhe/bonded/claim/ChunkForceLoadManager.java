package dev.dubhe.bonded.claim;

import dev.dubhe.bonded.BondedPeaks;
import dev.dubhe.bonded.config.BondedPeaksConfig;
import dev.dubhe.bonded.config.BondedPeaksConfigs;
import dev.dubhe.bonded.config.ForceLoadMode;
import dev.dubhe.bonded.team.Team;
import dev.dubhe.bonded.team.TeamManager;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import net.neoforged.neoforge.common.world.chunk.TicketHelper;
import net.neoforged.neoforge.common.world.chunk.TicketSet;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.LongSupplier;

/** Manages NeoForge chunk tickets for team force-loaded chunks and offline grace timeouts. */
public final class ChunkForceLoadManager implements ClaimManager.ClaimChangeListener {
    public static final TicketController TICKET_CONTROLLER = new TicketController(
        ResourceLocation.fromNamespaceAndPath(BondedPeaks.MOD_ID, "claimed_chunks"),
        ChunkForceLoadManager::validateTickets
    );

    private static final long TICK_CHECK_INTERVAL = 20L;
    private static final UUID TICKET_OWNER = UUID.nameUUIDFromBytes("bonded_peaks:claimed_chunks".getBytes(StandardCharsets.UTF_8));
    private static final Map<MinecraftServer, ChunkForceLoadManager> INSTANCES = Collections.synchronizedMap(new WeakHashMap<>());

    private final MinecraftServer server;
    private final TeamManager teams;
    private final ClaimManager claims;
    private final ChunkTicketBackend backend;
    private final LongSupplier clockMillis;
    private final Map<String, Set<ChunkDimPos>> activeTicketsByTeam = new LinkedHashMap<>();
    private final Map<String, Long> offlineUnloadAtMillis = new LinkedHashMap<>();
    private long lastTickChecked = Long.MIN_VALUE;

    private ChunkForceLoadManager(MinecraftServer server) {
        this(server, TeamManager.get(server), ClaimManager.get(server), new NeoForgeTicketBackend(server), System::currentTimeMillis);
    }

    ChunkForceLoadManager(
        MinecraftServer server,
        TeamManager teams,
        ClaimManager claims,
        ChunkTicketBackend backend,
        LongSupplier clockMillis
    ) {
        this.server = server;
        this.teams = teams;
        this.claims = claims;
        this.backend = backend;
        this.clockMillis = clockMillis;
    }

    public static void registerTicketController(RegisterTicketControllersEvent event) {
        event.register(TICKET_CONTROLLER);
    }

    public static void onServerStarted(MinecraftServer server) {
        ChunkForceLoadManager manager = getOrCreate(server);
        manager.claims.addChangeListener(manager);
        manager.syncAllTeams();
    }

    public static void onPlayerLogin(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        ChunkForceLoadManager manager = getOrCreate(server);
        manager.teams.getTeamFor(player.getUUID()).ifPresent(team -> manager.handleMemberLogin(TeamManager.normalizeKey(team.getName())));
    }

    public static void onPlayerLogout(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        ChunkForceLoadManager manager = getOrCreate(server);
        manager.teams.getTeamFor(player.getUUID()).ifPresent(team ->
            manager.handleMemberLogout(TeamManager.normalizeKey(team.getName()), player.getUUID())
        );
    }

    public static void onServerTick(MinecraftServer server) {
        ChunkForceLoadManager manager = getExisting(server);
        if (manager != null) {
            manager.tick(server.getTickCount());
        }
    }

    public static void syncTeam(MinecraftServer server, String teamKey) {
        ChunkForceLoadManager manager = getOrCreate(server);
        manager.syncTeamInternal(TeamManager.normalizeKey(teamKey));
    }

    public static void deactivateAllForTeam(MinecraftServer server, String teamKey) {
        ChunkForceLoadManager manager = getExisting(server);
        if (manager != null) {
            manager.deactivateTeamInternal(TeamManager.normalizeKey(teamKey));
        }
    }

    public static void unload(MinecraftServer server) {
        ChunkForceLoadManager manager;
        synchronized (INSTANCES) {
            manager = INSTANCES.remove(server);
        }
        if (manager != null) {
            manager.claims.removeChangeListener(manager);
            manager.activeTicketsByTeam.clear();
            manager.offlineUnloadAtMillis.clear();
        }
    }

    @Override
    public void onTeamForceLoadStateChanged(String teamKey) {
        this.syncTeamInternal(TeamManager.normalizeKey(teamKey));
    }

    void syncAllTeams() {
        Set<String> allKeys = new LinkedHashSet<>(this.activeTicketsByTeam.keySet());
        for (Team team : this.teams.listTeams()) {
            allKeys.add(TeamManager.normalizeKey(team.getName()));
        }
        for (String teamKey : allKeys) {
            this.syncTeamInternal(teamKey);
        }
    }

    void handleMemberLogin(String teamKey) {
        String normalized = TeamManager.normalizeKey(teamKey);
        this.offlineUnloadAtMillis.remove(normalized);
        this.syncTeamInternal(normalized);
    }

    void handleMemberLogout(String teamKey, UUID loggingOutPlayerId) {
        String normalized = TeamManager.normalizeKey(teamKey);
        Team team = this.teams.getTeamByKey(normalized).orElse(null);
        if (team == null) {
            this.deactivateTeamInternal(normalized);
            return;
        }
        BondedPeaksConfig.Claim cfg = BondedPeaksConfigs.get().claim;
        if (!cfg.enableForceLoading || cfg.forceLoadMode == ForceLoadMode.NEVER) {
            this.deactivateTeamInternal(normalized);
            return;
        }
        if (cfg.forceLoadMode == ForceLoadMode.ALWAYS) {
            this.offlineUnloadAtMillis.remove(normalized);
            this.syncTeamInternal(normalized);
            return;
        }
        if (this.hasOnlineMemberExcluding(team, loggingOutPlayerId)) {
            this.offlineUnloadAtMillis.remove(normalized);
            this.syncTeamInternal(normalized);
            return;
        }
        if (cfg.offlineForceLoadTimeoutMinutes <= 0) {
            this.deactivateTeamInternal(normalized);
            return;
        }
        long deadline = this.clockMillis.getAsLong() + cfg.offlineForceLoadTimeoutMinutes * 60_000L;
        this.offlineUnloadAtMillis.put(normalized, deadline);
        this.syncTeamInternal(normalized, loggingOutPlayerId);
    }

    void tick(long serverTickCount) {
        if (this.lastTickChecked != Long.MIN_VALUE && serverTickCount >= this.lastTickChecked
            && serverTickCount - this.lastTickChecked < TICK_CHECK_INTERVAL) {
            return;
        }
        this.lastTickChecked = serverTickCount;
        if (this.offlineUnloadAtMillis.isEmpty()) {
            return;
        }
        long now = this.clockMillis.getAsLong();
        List<String> expiredTeams = new ArrayList<>();
        for (Map.Entry<String, Long> entry : this.offlineUnloadAtMillis.entrySet()) {
            if (now >= entry.getValue()) {
                expiredTeams.add(entry.getKey());
            }
        }
        for (String teamKey : expiredTeams) {
            this.offlineUnloadAtMillis.remove(teamKey);
            this.syncTeamInternal(teamKey);
        }
    }

    void syncTeamInternal(String teamKey) {
        this.syncTeamInternal(teamKey, null);
    }

    private void syncTeamInternal(String teamKey, @org.jspecify.annotations.Nullable UUID excludedPlayerId) {
        String normalized = TeamManager.normalizeKey(teamKey);
        Team team = this.teams.getTeamByKey(normalized).orElse(null);
        if (team == null) {
            this.deactivateTeamInternal(normalized);
            return;
        }

        Set<ChunkDimPos> desired = this.shouldKeepLoaded(normalized, team, excludedPlayerId)
            ? collectForceLoadedPositions(this.claims.getForceLoadedForTeam(normalized))
            : Set.of();
        this.applyDesiredTickets(normalized, desired);
    }

    void deactivateTeamInternal(String teamKey) {
        String normalized = TeamManager.normalizeKey(teamKey);
        this.offlineUnloadAtMillis.remove(normalized);
        this.applyDesiredTickets(normalized, Set.of());
    }

    Set<ChunkDimPos> getActiveTickets(String teamKey) {
        Set<ChunkDimPos> active = this.activeTicketsByTeam.get(TeamManager.normalizeKey(teamKey));
        return active == null ? Set.of() : Set.copyOf(active);
    }

    @org.jspecify.annotations.Nullable
    Long getOfflineDeadline(String teamKey) {
        return this.offlineUnloadAtMillis.get(TeamManager.normalizeKey(teamKey));
    }

    private boolean shouldKeepLoaded(String teamKey, Team team, @org.jspecify.annotations.Nullable UUID excludedPlayerId) {
        BondedPeaksConfig.Claim cfg = BondedPeaksConfigs.get().claim;
        if (!cfg.enableForceLoading || cfg.forceLoadMode == ForceLoadMode.NEVER) {
            this.offlineUnloadAtMillis.remove(teamKey);
            return false;
        }
        if (cfg.forceLoadMode == ForceLoadMode.ALWAYS) {
            this.offlineUnloadAtMillis.remove(teamKey);
            return true;
        }
        if (this.hasOnlineMemberExcluding(team, excludedPlayerId)) {
            this.offlineUnloadAtMillis.remove(teamKey);
            return true;
        }
        if (cfg.offlineForceLoadTimeoutMinutes <= 0) {
            this.offlineUnloadAtMillis.remove(teamKey);
            return false;
        }
        Long deadline = this.offlineUnloadAtMillis.get(teamKey);
        if (deadline == null) {
            return false;
        }
        if (this.clockMillis.getAsLong() < deadline) {
            return true;
        }
        this.offlineUnloadAtMillis.remove(teamKey);
        return false;
    }

    private boolean hasOnlineMemberExcluding(Team team, @org.jspecify.annotations.Nullable UUID excludedPlayerId) {
        for (ServerPlayer member : this.teams.getOnlineMembers(team)) {
            if (excludedPlayerId == null || !member.getUUID().equals(excludedPlayerId)) {
                return true;
            }
        }
        return false;
    }

    private void applyDesiredTickets(String teamKey, Set<ChunkDimPos> desired) {
        Set<ChunkDimPos> current = this.activeTicketsByTeam.getOrDefault(teamKey, Set.of());
        if (current.equals(desired)) {
            return;
        }

        for (ChunkDimPos pos : current) {
            if (!desired.contains(pos)) {
                this.backend.setChunkForced(pos.dimension(), pos.pos(), false);
            }
        }
        for (ChunkDimPos pos : desired) {
            if (!current.contains(pos)) {
                this.backend.setChunkForced(pos.dimension(), pos.pos(), true);
            }
        }

        if (desired.isEmpty()) {
            this.activeTicketsByTeam.remove(teamKey);
        } else {
            this.activeTicketsByTeam.put(teamKey, new LinkedHashSet<>(desired));
        }
    }

    private static Set<ChunkDimPos> collectForceLoadedPositions(List<ClaimedChunk> claims) {
        if (claims.isEmpty()) {
            return Set.of();
        }
        Set<ChunkDimPos> positions = new LinkedHashSet<>(claims.size());
        for (ClaimedChunk claim : claims) {
            positions.add(claim.pos());
        }
        return positions;
    }

    private static void validateTickets(ServerLevel level, TicketHelper helper) {
        for (BlockPos blockOwner : new ArrayList<>(helper.getBlockTickets().keySet())) {
            helper.removeAllTickets(blockOwner);
        }

        MinecraftServer server = level.getServer();
        ClaimManager claims = ClaimManager.get(server);
        TeamManager teams = TeamManager.get(server);
        BondedPeaksConfig.Claim cfg = BondedPeaksConfigs.get().claim;
        boolean allowAtStartup = cfg.enableForceLoading && cfg.forceLoadMode == ForceLoadMode.ALWAYS;

        for (Map.Entry<UUID, TicketSet> entry : new ArrayList<>(helper.getEntityTickets().entrySet())) {
            UUID owner = entry.getKey();
            if (!TICKET_OWNER.equals(owner) || !allowAtStartup) {
                helper.removeAllTickets(owner);
                continue;
            }
            TicketSet tickets = entry.getValue();
            removeInvalidTicketChunks(level, helper, claims, teams, owner, tickets.normal(), false);
            removeInvalidTicketChunks(level, helper, claims, teams, owner, tickets.naturalSpawning(), true);
        }
    }

    private static void removeInvalidTicketChunks(
        ServerLevel level,
        TicketHelper helper,
        ClaimManager claims,
        TeamManager teams,
        UUID owner,
        LongSet chunks,
        boolean naturalSpawning
    ) {
        for (long packed : new LongOpenHashSet(chunks)) {
            ChunkPos pos = new ChunkPos(packed);
            ClaimedChunk claim = claims.getClaim(new ChunkDimPos(level.dimension(), pos));
            boolean valid = claim != null && claim.forceLoaded() && teams.getTeamByKey(claim.teamKey()).isPresent();
            if (!valid) {
                helper.removeTicket(owner, packed, naturalSpawning);
            }
        }
    }

    private static ChunkForceLoadManager getOrCreate(MinecraftServer server) {
        synchronized (INSTANCES) {
            return INSTANCES.computeIfAbsent(server, ChunkForceLoadManager::new);
        }
    }

    private static @org.jspecify.annotations.Nullable ChunkForceLoadManager getExisting(MinecraftServer server) {
        synchronized (INSTANCES) {
            return INSTANCES.get(server);
        }
    }

    interface ChunkTicketBackend {
        boolean setChunkForced(ResourceKey<Level> dimension, ChunkPos chunk, boolean forced);
    }

    private record NeoForgeTicketBackend(MinecraftServer server) implements ChunkTicketBackend {
        @Override
        public boolean setChunkForced(ResourceKey<Level> dimension, ChunkPos chunk, boolean forced) {
            ServerLevel level = this.server.getLevel(dimension);
            if (level == null) {
                return false;
            }
            return TICKET_CONTROLLER.forceChunk(level, TICKET_OWNER, chunk.x, chunk.z, forced, true);
        }
    }
}
