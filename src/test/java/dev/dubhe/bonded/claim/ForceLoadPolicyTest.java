package dev.dubhe.bonded.claim;

import dev.dubhe.bonded.config.BondedPeaksConfig;
import dev.dubhe.bonded.config.BondedPeaksConfigs;
import dev.dubhe.bonded.config.ForceLoadMode;
import dev.dubhe.bonded.team.TeamManager;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import com.mojang.authlib.GameProfile;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ForceLoadPolicyTest {
    @TempDir
    Path directory;
    private MinecraftServer server;
    private PlayerList players;
    private TeamManager teams;
    private ClaimManager claims;
    private BondedPeaksConfig config;
    private AtomicLong clock;
    private Set<ChunkDimPos> forced;
    private ChunkForceLoadManager manager;
    private final GameProfile owner = new GameProfile(UUID.randomUUID(), "Owner");
    private final GameProfile member = new GameProfile(UUID.randomUUID(), "Member");
    private ServerPlayer ownerPlayer;
    private ServerPlayer memberPlayer;
    private final ChunkPos chunk = new ChunkPos(4, -2);
    private final ChunkDimPos dimPos = new ChunkDimPos(Level.OVERWORLD, this.chunk);

    @BeforeEach
    void setUp() throws TeamManager.TeamException {
        this.config = new BondedPeaksConfig();
        BondedPeaksConfigs.setForTest(this.config);
        this.server = mock(MinecraftServer.class);
        this.players = mock(PlayerList.class);
        when(this.server.getWorldPath(LevelResource.ROOT)).thenReturn(this.directory);
        when(this.server.getPlayerList()).thenReturn(this.players);
        when(this.players.getPlayers()).thenReturn(List.of());
        this.ownerPlayer = mock(ServerPlayer.class);
        this.memberPlayer = mock(ServerPlayer.class);
        when(this.ownerPlayer.getUUID()).thenReturn(this.owner.getId());
        when(this.memberPlayer.getUUID()).thenReturn(this.member.getId());

        this.teams = TeamManager.get(this.server);
        this.claims = ClaimManager.get(this.server);
        this.clock = new AtomicLong(100_000L);
        this.forced = new LinkedHashSet<>();
        this.manager = new ChunkForceLoadManager(
            this.server,
            this.teams,
            this.claims,
            (dim, pos, add) -> {
                ChunkDimPos target = new ChunkDimPos(dim, pos);
                if (add) {
                    this.forced.add(target);
                } else {
                    this.forced.remove(target);
                }
                return true;
            },
            this.clock::get
        );
        this.claims.addChangeListener(this.manager);

        long now = this.clock.get();
        this.teams.createTeam(this.owner, "Alpha", now);
        this.teams.invite(this.owner, this.member, now);
        this.teams.acceptInvite(this.member, this.owner.getId(), now + 1);
        this.claims.claimChunks(this.owner.getId(), Level.OVERWORLD, List.of(this.chunk), null, null, now);
        this.claims.forceLoadChunks(this.owner.getId(), Level.OVERWORLD, List.of(this.chunk), now);
    }

    @AfterEach
    void tearDown() {
        this.claims.removeChangeListener(this.manager);
        ClaimManager.unload(this.server);
        TeamManager.unload(this.server);
        BondedPeaksConfigs.setForTest(new BondedPeaksConfig());
    }

    @Test
    void alwaysModeLoadsOfflineAndNeverModeDisablesTickets() {
        this.config.claim.forceLoadMode = ForceLoadMode.ALWAYS;
        this.manager.syncAllTeams();
        assertEquals(Set.of(this.dimPos), this.forced);

        this.config.claim.forceLoadMode = ForceLoadMode.NEVER;
        this.manager.syncAllTeams();
        assertTrue(this.forced.isEmpty());

        this.config.claim.forceLoadMode = ForceLoadMode.ALWAYS;
        this.config.claim.enableForceLoading = false;
        this.manager.syncAllTeams();
        assertTrue(this.forced.isEmpty());
    }

    @Test
    void defaultModeWithZeroTimeoutUnloadsWhenLastMemberLeaves() {
        this.config.claim.forceLoadMode = ForceLoadMode.DEFAULT;
        this.config.claim.offlineForceLoadTimeoutMinutes = 0;

        when(this.players.getPlayer(this.owner.getId())).thenReturn(this.ownerPlayer);
        when(this.players.getPlayer(this.member.getId())).thenReturn(this.memberPlayer);
        this.manager.handleMemberLogin("alpha");
        assertEquals(Set.of(this.dimPos), this.forced);

        // One member leaves while another remains online.
        this.manager.handleMemberLogout("alpha", this.member.getId());
        assertEquals(Set.of(this.dimPos), this.forced);

        // Last member leaves (still present in PlayerList during PlayerLoggedOutEvent).
        when(this.players.getPlayer(this.member.getId())).thenReturn(null);
        this.manager.handleMemberLogout("alpha", this.owner.getId());
        assertTrue(this.forced.isEmpty());
    }

    @Test
    void defaultModeHonorsOfflineGraceTimeoutAndLoginCancellation() {
        this.config.claim.forceLoadMode = ForceLoadMode.DEFAULT;
        this.config.claim.offlineForceLoadTimeoutMinutes = 5;

        when(this.players.getPlayer(this.owner.getId())).thenReturn(this.ownerPlayer);
        this.manager.handleMemberLogin("alpha");
        assertEquals(Set.of(this.dimPos), this.forced);

        // Logout starts grace deadline while player is still in PlayerList.
        this.manager.handleMemberLogout("alpha", this.owner.getId());
        when(this.players.getPlayer(this.owner.getId())).thenReturn(null);
        assertNotNull(this.manager.getOfflineDeadline("alpha"));
        assertEquals(Set.of(this.dimPos), this.forced);

        // Re-login cancels deadline.
        this.clock.addAndGet(60_000L);
        when(this.players.getPlayer(this.owner.getId())).thenReturn(this.ownerPlayer);
        this.manager.handleMemberLogin("alpha");
        assertNull(this.manager.getOfflineDeadline("alpha"));
        assertEquals(Set.of(this.dimPos), this.forced);

        // Logout again and advance past 5-minute deadline; tick checks every 20 ticks.
        this.manager.handleMemberLogout("alpha", this.owner.getId());
        when(this.players.getPlayer(this.owner.getId())).thenReturn(null);
        this.manager.tick(20L);
        assertEquals(Set.of(this.dimPos), this.forced);

        this.clock.addAndGet(5 * 60_000L);
        this.manager.tick(30L); // Throttled (only 10 ticks elapsed).
        assertEquals(Set.of(this.dimPos), this.forced);

        this.manager.tick(40L); // 20 ticks elapsed -> expires and unloads.
        assertTrue(this.forced.isEmpty());
        assertNull(this.manager.getOfflineDeadline("alpha"));
    }

    @Test
    void disbandingTeamClearsActiveForceLoadTickets() throws TeamManager.TeamException {
        this.config.claim.forceLoadMode = ForceLoadMode.ALWAYS;
        this.manager.syncAllTeams();
        assertFalse(this.forced.isEmpty());

        this.teams.beginDisband(this.owner, this.clock.get());
        this.teams.confirmDisband(this.owner);
        assertTrue(this.forced.isEmpty());
    }
}
