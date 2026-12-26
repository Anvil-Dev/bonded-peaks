package dev.dubhe.bonded.claim;

import dev.dubhe.bonded.config.BondedPeaksConfig;
import dev.dubhe.bonded.config.BondedPeaksConfigs;
import dev.dubhe.bonded.config.ForceLoadMode;
import dev.dubhe.bonded.team.Team;
import dev.dubhe.bonded.team.TeamManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import com.mojang.authlib.GameProfile;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.LevelResource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ClaimManagerTest {
    @TempDir
    Path directory;
    private MinecraftServer server;
    private ServerLevel overworld;
    private ServerChunkCache chunkCache;
    private TeamManager teams;
    private ClaimManager claims;
    private BondedPeaksConfig config;
    private final GameProfile alphaOwner = new GameProfile(UUID.randomUUID(), "AlphaOwner");
    private final GameProfile alphaMember = new GameProfile(UUID.randomUUID(), "AlphaMember");
    private final GameProfile betaOwner = new GameProfile(UUID.randomUUID(), "BetaOwner");
    private final GameProfile outsider = new GameProfile(UUID.randomUUID(), "Outsider");

    @BeforeEach
    void setUp() {
        this.config = new BondedPeaksConfig();
        BondedPeaksConfigs.setForTest(this.config);
        this.server = mock(MinecraftServer.class);
        PlayerList players = mock(PlayerList.class);
        this.overworld = mock(ServerLevel.class);
        this.chunkCache = mock(ServerChunkCache.class);
        when(this.server.getWorldPath(LevelResource.ROOT)).thenReturn(this.directory);
        when(this.server.getPlayerList()).thenReturn(players);
        when(players.getPlayers()).thenReturn(List.of());
        when(this.server.getLevel(Level.OVERWORLD)).thenReturn(this.overworld);
        when(this.overworld.getChunkSource()).thenReturn(this.chunkCache);
        when(this.overworld.getSharedSpawnPos()).thenReturn(BlockPos.ZERO);
        this.teams = TeamManager.get(this.server);
        this.claims = ClaimManager.get(this.server);
    }

    @AfterEach
    void tearDown() {
        ClaimManager.unload(this.server);
        TeamManager.unload(this.server);
        BondedPeaksConfigs.setForTest(new BondedPeaksConfig());
    }

    @Test
    void claimQuotaBatchingAndForceLoadLifecycle() throws TeamManager.TeamException {
        this.config.claim.maxClaimedChunks = 2;
        this.config.claim.extraClaimsPerMember = 1;
        this.config.claim.maxForceLoadedChunks = 1;
        this.config.claim.extraForceLoadsPerMember = 1;

        long now = 1_000L;
        Team alpha = this.teams.createTeam(this.alphaOwner, "Alpha", now);
        assertEquals(2, this.claims.getMaxClaims(alpha));
        assertEquals(1, this.claims.getMaxForceLoads(alpha));

        this.teams.invite(this.alphaOwner, this.alphaMember, now);
        this.teams.acceptInvite(this.alphaMember, this.alphaOwner.getId(), now + 1);
        assertEquals(3, this.claims.getMaxClaims(alpha));
        assertEquals(2, this.claims.getMaxForceLoads(alpha));

        ClaimOperationResult batch = this.claims.claimChunks(
            this.alphaOwner.getId(),
            Level.OVERWORLD,
            List.of(new ChunkPos(0, 0), new ChunkPos(1, 0), new ChunkPos(2, 0), new ChunkPos(3, 0)),
            new ChunkPos(0, 0),
            Level.OVERWORLD,
            now
        );
        assertTrue(batch.isSuccess());
        assertEquals(3, batch.affectedCount());
        assertEquals(1, batch.skippedCount());
        assertEquals(3, this.claims.getClaimedCount("alpha"));

        ClaimOperationResult full = this.claims.claimChunks(
            this.alphaOwner.getId(), Level.OVERWORLD, List.of(new ChunkPos(4, 0)), new ChunkPos(0, 0), Level.OVERWORLD, now
        );
        assertFalse(full.isSuccess());
        assertEquals("commands.bonded_peaks.claim.limit_reached", full.failureKey());

        ClaimOperationResult flUnclaimed = this.claims.forceLoadChunks(
            this.alphaOwner.getId(), Level.OVERWORLD, List.of(new ChunkPos(9, 9)), now
        );
        assertFalse(flUnclaimed.isSuccess());
        assertEquals("commands.bonded_peaks.claim.forceload_requires_claim", flUnclaimed.failureKey());

        ClaimOperationResult flOk = this.claims.forceLoadChunks(
            this.alphaOwner.getId(), Level.OVERWORLD, List.of(new ChunkPos(0, 0), new ChunkPos(1, 0), new ChunkPos(2, 0)), now
        );
        assertTrue(flOk.isSuccess());
        assertEquals(2, flOk.affectedCount());
        assertEquals(1, flOk.skippedCount());
        assertEquals(2, this.claims.getForceLoadedCount("alpha"));

        ClaimOperationResult duplicateFl = this.claims.forceLoadChunks(
            this.alphaOwner.getId(), Level.OVERWORLD, List.of(new ChunkPos(0, 0)), now
        );
        assertFalse(duplicateFl.isSuccess());
        assertEquals("commands.bonded_peaks.claim.already_forceloaded", duplicateFl.failureKey());

        ClaimOperationResult unforce = this.claims.unforceLoadChunks(
            this.alphaOwner.getId(), Level.OVERWORLD, List.of(new ChunkPos(0, 0))
        );
        assertTrue(unforce.isSuccess());
        assertEquals(1, this.claims.getForceLoadedCount("alpha"));

        ClaimOperationResult unforceAgain = this.claims.unforceLoadChunks(
            this.alphaOwner.getId(), Level.OVERWORLD, List.of(new ChunkPos(0, 0))
        );
        assertFalse(unforceAgain.isSuccess());
        assertEquals("commands.bonded_peaks.claim.not_forceloaded", unforceAgain.failureKey());
    }

    @Test
    void validationRulesHonorConfigAndAdminBypass() throws TeamManager.TeamException {
        this.config.claim.claimDimensionBlacklist = List.of("minecraft:the_end");
        this.config.claim.spawnProtectionRadiusChunks = 2;
        this.config.claim.maxClaimRadiusFromPlayer = 4;
        this.config.claim.requireChunkLoadedToClaim = true;
        this.config.claim.allowMembersToClaim = false;

        long now = 2_000L;
        this.teams.createTeam(this.alphaOwner, "Alpha", now);
        this.teams.invite(this.alphaOwner, this.alphaMember, now);
        this.teams.acceptInvite(this.alphaMember, this.alphaOwner.getId(), now + 1);

        assertEquals("commands.bonded_peaks.claim.no_team",
            this.claims.claimChunks(this.outsider.getId(), Level.OVERWORLD, List.of(new ChunkPos(10, 10)), null, null, now).failureKey());
        assertEquals("commands.bonded_peaks.claim.member_claim_disabled",
            this.claims.claimChunks(this.alphaMember.getId(), Level.OVERWORLD, List.of(new ChunkPos(10, 10)), null, null, now).failureKey());
        assertEquals("commands.bonded_peaks.claim.dimension_blacklisted",
            this.claims.claimChunks(this.alphaOwner.getId(), Level.END, List.of(new ChunkPos(10, 10)), null, null, now).failureKey());
        assertEquals("commands.bonded_peaks.claim.spawn_protected",
            this.claims.claimChunks(this.alphaOwner.getId(), Level.OVERWORLD, List.of(new ChunkPos(1, 1)), new ChunkPos(1, 1), Level.OVERWORLD, now).failureKey());
        assertEquals("commands.bonded_peaks.claim.too_far",
            this.claims.claimChunks(this.alphaOwner.getId(), Level.OVERWORLD, List.of(new ChunkPos(10, 10)), new ChunkPos(5, 5), Level.OVERWORLD, now).failureKey());
        assertEquals("commands.bonded_peaks.claim.chunk_not_loaded",
            this.claims.claimChunks(this.alphaOwner.getId(), Level.OVERWORLD, List.of(new ChunkPos(10, 10)), new ChunkPos(10, 10), Level.OVERWORLD, now).failureKey());

        when(this.chunkCache.hasChunk(10, 10)).thenReturn(true);
        assertTrue(this.claims.claimChunks(
            this.alphaOwner.getId(), Level.OVERWORLD, List.of(new ChunkPos(10, 10)), new ChunkPos(10, 10), Level.OVERWORLD, now
        ).isSuccess());

        assertTrue(this.claims.toggleAdminBypass(this.alphaOwner.getId()));
        assertTrue(this.claims.claimChunks(
            this.alphaOwner.getId(), Level.OVERWORLD, List.of(new ChunkPos(0, 0)), new ChunkPos(50, 50), Level.OVERWORLD, now
        ).isSuccess());
        assertTrue(this.claims.claimChunks(
            this.alphaOwner.getId(), Level.END, List.of(new ChunkPos(0, 0)), null, null, now
        ).isSuccess());
        this.claims.clearAdminBypass(this.alphaOwner.getId());
        assertFalse(this.claims.isAdminBypass(this.alphaOwner.getId()));

        this.config.claim.enableClaiming = false;
        assertEquals("commands.bonded_peaks.claim.disabled",
            this.claims.claimChunks(this.alphaOwner.getId(), Level.OVERWORLD, List.of(new ChunkPos(11, 11)), null, null, now).failureKey());

        this.config.claim.forceLoadMode = ForceLoadMode.NEVER;
        assertEquals("commands.bonded_peaks.claim.forceload_disabled",
            this.claims.forceLoadChunks(this.alphaOwner.getId(), Level.OVERWORLD, List.of(new ChunkPos(10, 10)), now).failureKey());
    }

    @Test
    void ownershipConflictsAndDisbandCleanupNotifyListeners() throws TeamManager.TeamException {
        long now = 3_000L;
        this.teams.createTeam(this.alphaOwner, "Alpha", now);
        this.teams.createTeam(this.betaOwner, "Beta", now);

        List<List<ClaimChange>> recordedChanges = new ArrayList<>();
        List<String> forceLoadNotifies = new ArrayList<>();
        this.claims.addChangeListener(new ClaimManager.ClaimChangeListener() {
            @Override
            public void onClaimsChanged(List<ClaimChange> changes, boolean fullReset, Set<String> affectedTeams) {
                recordedChanges.add(changes);
            }

            @Override
            public void onTeamForceLoadStateChanged(String teamKey) {
                forceLoadNotifies.add(teamKey);
            }
        });

        ChunkPos shared = new ChunkPos(5, 5);
        assertTrue(this.claims.claimChunks(this.alphaOwner.getId(), Level.OVERWORLD, List.of(shared), null, null, now).isSuccess());
        assertTrue(this.claims.forceLoadChunks(this.alphaOwner.getId(), Level.OVERWORLD, List.of(shared), now).isSuccess());

        assertEquals("commands.bonded_peaks.claim.already_claimed_self",
            this.claims.claimChunks(this.alphaOwner.getId(), Level.OVERWORLD, List.of(shared), null, null, now).failureKey());
        assertEquals("commands.bonded_peaks.claim.already_claimed_other",
            this.claims.claimChunks(this.betaOwner.getId(), Level.OVERWORLD, List.of(shared), null, null, now).failureKey());
        assertEquals("commands.bonded_peaks.claim.not_owner",
            this.claims.unclaimChunks(this.betaOwner.getId(), Level.OVERWORLD, List.of(shared)).failureKey());
        assertEquals("commands.bonded_peaks.claim.not_claimed",
            this.claims.unclaimChunks(this.betaOwner.getId(), Level.OVERWORLD, List.of(new ChunkPos(6, 6))).failureKey());

        this.teams.beginDisband(this.alphaOwner, now);
        this.teams.confirmDisband(this.alphaOwner);
        assertNull(this.claims.getClaim(new ChunkDimPos(Level.OVERWORLD, shared)));
        assertTrue(recordedChanges.stream().flatMap(List::stream).anyMatch(change -> change.teamKey().isEmpty() && change.pos().pos().equals(shared)));
        assertTrue(forceLoadNotifies.contains("alpha"));
    }

    @Test
    void persistenceReloadColorAndSettingsWorkAndDiscardOrphans() throws Exception {
        long now = 4_000L;
        Team alpha = this.teams.createTeam(this.alphaOwner, "Alpha", now);
        this.teams.setTeamColor(this.alphaOwner, 0xFFAA5533);
        assertEquals(0xAA5533, alpha.getColor());

        this.claims.trustPlayer(this.alphaOwner.getId(), this.outsider.getId());
        this.claims.updateSetting(this.alphaOwner.getId(), "block_edit", "team");
        this.claims.updateSetting(this.alphaOwner.getId(), "entity_attack", "public");
        this.claims.updateSetting(this.alphaOwner.getId(), "fake_players_by_id", "false");
        this.claims.updateSetting(this.alphaOwner.getId(), "pvp", "false");
        this.claims.setExtraClaims("alpha", 7);
        this.claims.setExtraForceLoads("alpha", 3);
        this.claims.claimChunks(this.alphaOwner.getId(), Level.OVERWORLD, List.of(new ChunkPos(2, 3)), null, null, now);
        this.claims.forceLoadChunks(this.alphaOwner.getId(), Level.OVERWORLD, List.of(new ChunkPos(2, 3)), now);

        assertThrows(TeamManager.TeamException.class, () -> this.claims.updateSetting(this.alphaOwner.getId(), "unknown", "true"));
        assertThrows(TeamManager.TeamException.class, () -> this.claims.updateSetting(this.alphaOwner.getId(), "pvp", "maybe"));

        ClaimManager.unload(this.server);
        TeamManager.unload(this.server);

        Path claimsFile = this.directory.resolve("serverconfig").resolve("bonded_peaks").resolve("claims.json");
        String json = Files.readString(claimsFile);
        String withOrphan = json.replace(
            "\"claims\": [",
            """
            "claims": [
              {
                "dimension": "minecraft:overworld",
                "x": 99,
                "z": 99,
                "teamKey": "ghost",
                "claimedBy": "%s",
                "claimedAt": 1,
                "forceLoaded": false,
                "forceLoadedAt": 0
              },""".formatted(UUID.randomUUID())
        );
        Files.writeString(claimsFile, withOrphan);

        this.teams = TeamManager.get(this.server);
        this.claims = ClaimManager.get(this.server);
        Team reloaded = this.teams.getTeamByKey("alpha").orElseThrow();
        assertEquals(0xAA5533, reloaded.getColor());
        assertNotNull(this.claims.getClaim(ChunkDimPos.of(Level.OVERWORLD, 2, 3)));
        assertTrue(this.claims.getClaim(ChunkDimPos.of(Level.OVERWORLD, 2, 3)).forceLoaded());
        assertNull(this.claims.getClaim(ChunkDimPos.of(Level.OVERWORLD, 99, 99)));
        TeamClaimSettings settings = this.claims.getSettings("alpha");
        assertEquals(AccessMode.TEAM, settings.getBlockEditMode());
        assertEquals(AccessMode.PUBLIC, settings.getEntityAttackMode());
        assertFalse(settings.isAllowFakePlayersById());
        assertFalse(settings.isAllowPvp());
        assertTrue(settings.isTrusted(this.outsider.getId()));
        assertEquals(7, settings.getExtraClaimChunks());
        assertEquals(3, settings.getExtraForceLoadChunks());
    }

    @Test
    void adminBypassCanUnclaimOtherTeamsChunksEvenWithoutTeam() throws TeamManager.TeamException {
        long now = 5_000L;
        this.teams.createTeam(this.alphaOwner, "Alpha", now);
        this.teams.createTeam(this.betaOwner, "Beta", now);

        ChunkPos alphaChunk = new ChunkPos(1, 1);
        ChunkPos betaChunk = new ChunkPos(2, 2);
        this.claims.claimChunks(this.alphaOwner.getId(), Level.OVERWORLD, List.of(alphaChunk), null, null, now);
        this.claims.forceLoadChunks(this.alphaOwner.getId(), Level.OVERWORLD, List.of(alphaChunk), now);
        this.claims.claimChunks(this.betaOwner.getId(), Level.OVERWORLD, List.of(betaChunk), null, null, now);

        List<Set<String>> affectedTeamsLog = new ArrayList<>();
        List<String> forceLoadNotifies = new ArrayList<>();
        this.claims.addChangeListener(new ClaimManager.ClaimChangeListener() {
            @Override
            public void onClaimsChanged(List<ClaimChange> changes, boolean fullReset, Set<String> affectedTeams) {
                affectedTeamsLog.add(affectedTeams);
            }

            @Override
            public void onTeamForceLoadStateChanged(String teamKey) {
                forceLoadNotifies.add(teamKey);
            }
        });

        // Without bypass, outsider (no team) cannot unclaim.
        assertEquals("commands.bonded_peaks.claim.no_team",
            this.claims.unclaimChunks(this.outsider.getId(), Level.OVERWORLD, List.of(alphaChunk)).failureKey());

        // With bypass toggled on, allowAdminBypass=false still blocks unclaim.
        assertTrue(this.claims.toggleAdminBypass(this.outsider.getId()));
        this.config.claim.allowAdminBypass = false;
        assertEquals("commands.bonded_peaks.claim.no_team",
            this.claims.unclaimChunks(this.outsider.getId(), Level.OVERWORLD, List.of(alphaChunk)).failureKey());

        // With allowAdminBypass=true, outsider with bypass unclaims both teams' chunks in one call.
        this.config.claim.allowAdminBypass = true;
        ClaimOperationResult result = this.claims.unclaimChunks(
            this.outsider.getId(), Level.OVERWORLD, List.of(alphaChunk, betaChunk, new ChunkPos(9, 9))
        );
        assertTrue(result.isSuccess());
        assertEquals(2, result.affectedCount());
        assertEquals(1, result.skippedCount());
        assertNull(this.claims.getClaim(new ChunkDimPos(Level.OVERWORLD, alphaChunk)));
        assertNull(this.claims.getClaim(new ChunkDimPos(Level.OVERWORLD, betaChunk)));
        assertEquals(List.of(Set.of("alpha", "beta")), affectedTeamsLog);
        assertEquals(List.of("alpha"), forceLoadNotifies);
    }
}
