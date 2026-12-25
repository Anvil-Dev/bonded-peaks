package dev.dubhe.bonded.claim;

import dev.dubhe.bonded.config.BondedPeaksConfig;
import dev.dubhe.bonded.config.BondedPeaksConfigs;
import dev.dubhe.bonded.team.TeamManager;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ClaimPermissionTest {
    @TempDir
    Path directory;
    private MinecraftServer server;
    private TeamManager teams;
    private ClaimManager claims;
    private BondedPeaksConfig config;
    private final NameAndId owner = new NameAndId(UUID.randomUUID(), "Owner");
    private final NameAndId member = new NameAndId(UUID.randomUUID(), "Member");
    private final NameAndId trusted = new NameAndId(UUID.randomUUID(), "Trusted");
    private final NameAndId stranger = new NameAndId(UUID.randomUUID(), "Stranger");
    private final NameAndId betaOwner = new NameAndId(UUID.randomUUID(), "BetaOwner");
    private final UUID fakePlayer = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        this.config = new BondedPeaksConfig();
        BondedPeaksConfigs.setForTest(this.config);
        this.server = mock(MinecraftServer.class);
        PlayerList players = mock(PlayerList.class);
        when(this.server.getWorldPath(LevelResource.ROOT)).thenReturn(this.directory);
        when(this.server.getPlayerList()).thenReturn(players);
        when(players.getPlayers()).thenReturn(List.of());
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
    void enforcesAccessModesTrustedPlayersFakePlayersAndBypass() throws TeamManager.TeamException {
        long now = 1_000L;
        this.teams.createTeam(this.owner, "Alpha", now);
        this.teams.invite(this.owner, this.member, now);
        this.teams.acceptInvite(this.member, this.owner.id(), now + 1);
        this.claims.trustPlayer(this.owner.id(), this.trusted.id());
        ChunkPos pos = new ChunkPos(0, 0);
        this.claims.claimChunks(this.owner.id(), Level.OVERWORLD, List.of(pos), null, null, now);
        ClaimedChunk claim = this.claims.getClaim(new ChunkDimPos(Level.OVERWORLD, pos));

        assertTrue(ClaimProtectionEvaluator.canAct(this.claims, this.teams, null, this.stranger.id(), false, false,
            ClaimProtectionEvaluator.ProtectionAction.BLOCK_EDIT));
        assertTrue(ClaimProtectionEvaluator.canAct(this.claims, this.teams, claim, this.owner.id(), false, false,
            ClaimProtectionEvaluator.ProtectionAction.BLOCK_EDIT));
        assertTrue(ClaimProtectionEvaluator.canAct(this.claims, this.teams, claim, this.member.id(), false, false,
            ClaimProtectionEvaluator.ProtectionAction.BLOCK_EDIT));
        assertTrue(ClaimProtectionEvaluator.canAct(this.claims, this.teams, claim, this.trusted.id(), false, false,
            ClaimProtectionEvaluator.ProtectionAction.BLOCK_EDIT));
        assertFalse(ClaimProtectionEvaluator.canAct(this.claims, this.teams, claim, this.stranger.id(), false, false,
            ClaimProtectionEvaluator.ProtectionAction.BLOCK_EDIT));
        assertFalse(ClaimProtectionEvaluator.canAct(this.claims, this.teams, claim, this.fakePlayer, true, false,
            ClaimProtectionEvaluator.ProtectionAction.BLOCK_EDIT));
        assertTrue(ClaimProtectionEvaluator.canAct(this.claims, this.teams, claim, this.stranger.id(), false, true,
            ClaimProtectionEvaluator.ProtectionAction.BLOCK_EDIT));

        this.claims.updateSetting(this.owner.id(), "block_edit", "team");
        assertFalse(ClaimProtectionEvaluator.canAct(this.claims, this.teams, claim, this.trusted.id(), false, false,
            ClaimProtectionEvaluator.ProtectionAction.BLOCK_EDIT));
        assertTrue(ClaimProtectionEvaluator.canAct(this.claims, this.teams, claim, this.member.id(), false, false,
            ClaimProtectionEvaluator.ProtectionAction.BLOCK_EDIT));

        this.claims.updateSetting(this.owner.id(), "block_interact", "public");
        assertTrue(ClaimProtectionEvaluator.canAct(this.claims, this.teams, claim, this.stranger.id(), false, false,
            ClaimProtectionEvaluator.ProtectionAction.BLOCK_INTERACT));
        assertFalse(ClaimProtectionEvaluator.canAct(this.claims, this.teams, claim, this.fakePlayer, true, false,
            ClaimProtectionEvaluator.ProtectionAction.BLOCK_INTERACT));

        this.claims.updateSetting(this.owner.id(), "fake_players", "true");
        assertTrue(ClaimProtectionEvaluator.canAct(this.claims, this.teams, claim, this.fakePlayer, true, false,
            ClaimProtectionEvaluator.ProtectionAction.BLOCK_EDIT));

        this.config.claim.protectBlockEdit = false;
        assertTrue(ClaimProtectionEvaluator.canAct(this.claims, this.teams, claim, this.stranger.id(), false, false,
            ClaimProtectionEvaluator.ProtectionAction.BLOCK_EDIT));
        this.config.claim.protectBlockEdit = true;
        this.config.claim.enableProtection = false;
        assertTrue(ClaimProtectionEvaluator.canAct(this.claims, this.teams, claim, this.stranger.id(), false, false,
            ClaimProtectionEvaluator.ProtectionAction.ENTITY_INTERACT));
    }

    @Test
    void enforcesPvpExplosionMobGriefingAndCrossBorderPiston() throws TeamManager.TeamException {
        long now = 2_000L;
        this.teams.createTeam(this.owner, "Alpha", now);
        this.teams.createTeam(this.betaOwner, "Beta", now);
        ChunkPos alphaChunk = new ChunkPos(0, 0);
        ChunkPos alphaNeighbor = new ChunkPos(1, 0);
        ChunkPos betaChunk = new ChunkPos(2, 0);
        ChunkPos wildChunk = new ChunkPos(3, 0);

        this.claims.claimChunks(this.owner.id(), Level.OVERWORLD, List.of(alphaChunk, alphaNeighbor), null, null, now);
        this.claims.claimChunks(this.betaOwner.id(), Level.OVERWORLD, List.of(betaChunk), null, null, now);
        ClaimedChunk claim = this.claims.getClaim(new ChunkDimPos(Level.OVERWORLD, alphaChunk));

        assertTrue(ClaimProtectionEvaluator.canPvp(this.claims, claim, false));
        this.claims.updateSetting(this.owner.id(), "pvp", "false");
        assertFalse(ClaimProtectionEvaluator.canPvp(this.claims, claim, false));
        assertTrue(ClaimProtectionEvaluator.canPvp(this.claims, claim, true));

        assertFalse(ClaimProtectionEvaluator.canExplode(this.claims, claim));
        this.claims.updateSetting(this.owner.id(), "explosions", "true");
        assertTrue(ClaimProtectionEvaluator.canExplode(this.claims, claim));

        assertFalse(ClaimProtectionEvaluator.canMobGrief(this.claims, claim));
        this.claims.updateSetting(this.owner.id(), "mob_griefing", "true");
        assertTrue(ClaimProtectionEvaluator.canMobGrief(this.claims, claim));

        assertTrue(ClaimProtectionEvaluator.canPistonMove(this.claims, Level.OVERWORLD, alphaChunk, List.of(alphaNeighbor)));
        assertTrue(ClaimProtectionEvaluator.canPistonMove(this.claims, Level.OVERWORLD, alphaChunk, List.of(wildChunk)));
        assertFalse(ClaimProtectionEvaluator.canPistonMove(this.claims, Level.OVERWORLD, wildChunk, List.of(alphaChunk)));
        assertFalse(ClaimProtectionEvaluator.canPistonMove(this.claims, Level.OVERWORLD, alphaChunk, List.of(betaChunk)));
    }

    @Test
    void separatesEntityAttackFromEntityInteractAndEnforcesFakePlayersById() throws TeamManager.TeamException {
        long now = 3_000L;
        this.teams.createTeam(this.owner, "Alpha", now);
        this.teams.invite(this.owner, this.member, now);
        this.teams.acceptInvite(this.member, this.owner.id(), now + 1);
        this.claims.trustPlayer(this.owner.id(), this.trusted.id());
        ChunkPos pos = new ChunkPos(4, 4);
        this.claims.claimChunks(this.owner.id(), Level.OVERWORLD, List.of(pos), null, null, now);
        ClaimedChunk claim = this.claims.getClaim(new ChunkDimPos(Level.OVERWORLD, pos));

        // Public entity interaction does not grant entity attack to strangers.
        this.claims.updateSetting(this.owner.id(), "entity_interact", "public");
        this.claims.updateSetting(this.owner.id(), "entity_attack", "trusted");
        assertTrue(ClaimProtectionEvaluator.canAct(this.claims, this.teams, claim, this.stranger.id(), false, false,
            ClaimProtectionEvaluator.ProtectionAction.ENTITY_INTERACT));
        assertFalse(ClaimProtectionEvaluator.canAct(this.claims, this.teams, claim, this.stranger.id(), false, false,
            ClaimProtectionEvaluator.ProtectionAction.ENTITY_ATTACK));
        assertTrue(ClaimProtectionEvaluator.canAct(this.claims, this.teams, claim, this.trusted.id(), false, false,
            ClaimProtectionEvaluator.ProtectionAction.ENTITY_ATTACK));

        // Fake players by ID is enabled by default: team members and trusted players (when mode != TEAM) are allowed.
        assertTrue(ClaimProtectionEvaluator.canAct(this.claims, this.teams, claim, this.member.id(), true, false,
            ClaimProtectionEvaluator.ProtectionAction.BLOCK_EDIT));
        assertTrue(ClaimProtectionEvaluator.canAct(this.claims, this.teams, claim, this.trusted.id(), true, false,
            ClaimProtectionEvaluator.ProtectionAction.BLOCK_EDIT));
        assertFalse(ClaimProtectionEvaluator.canAct(this.claims, this.teams, claim, this.stranger.id(), true, false,
            ClaimProtectionEvaluator.ProtectionAction.ENTITY_INTERACT));

        // When mode is TEAM, trusted fake players are blocked even with fake_players_by_id enabled.
        this.claims.updateSetting(this.owner.id(), "block_edit", "team");
        assertFalse(ClaimProtectionEvaluator.canAct(this.claims, this.teams, claim, this.trusted.id(), true, false,
            ClaimProtectionEvaluator.ProtectionAction.BLOCK_EDIT));
        assertTrue(ClaimProtectionEvaluator.canAct(this.claims, this.teams, claim, this.member.id(), true, false,
            ClaimProtectionEvaluator.ProtectionAction.BLOCK_EDIT));

        // Disabling fake_players_by_id blocks even member-owned fake players unless fake_players is enabled.
        this.claims.updateSetting(this.owner.id(), "fake_players_by_id", "false");
        assertFalse(ClaimProtectionEvaluator.canAct(this.claims, this.teams, claim, this.member.id(), true, false,
            ClaimProtectionEvaluator.ProtectionAction.BLOCK_EDIT));
        this.claims.updateSetting(this.owner.id(), "fake_players", "true");
        assertTrue(ClaimProtectionEvaluator.canAct(this.claims, this.teams, claim, this.member.id(), true, false,
            ClaimProtectionEvaluator.ProtectionAction.BLOCK_EDIT));
    }
}
