package dev.dubhe.bonded.claim.network;

import dev.dubhe.bonded.claim.ClaimChange;
import dev.dubhe.bonded.claim.ClaimManager;
import dev.dubhe.bonded.claim.ClaimedChunk;
import dev.dubhe.bonded.config.BondedPeaksConfig;
import dev.dubhe.bonded.config.BondedPeaksConfigs;
import dev.dubhe.bonded.config.ForceLoadMode;
import dev.dubhe.bonded.team.Team;
import dev.dubhe.bonded.team.TeamManager;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/** Synchronizes claim snapshots, incremental deltas, team metadata, and per-player quotas. */
public final class ClaimSyncService implements ClaimManager.ClaimChangeListener, TeamManager.TeamLifecycleListener {
    private static final Map<MinecraftServer, ClaimSyncService> INSTANCES =
        Collections.synchronizedMap(new WeakHashMap<>());

    private final MinecraftServer server;

    private ClaimSyncService(MinecraftServer server) {
        this.server = server;
    }

    public static void attach(MinecraftServer server) {
        ClaimSyncService service;
        synchronized (INSTANCES) {
            if (INSTANCES.containsKey(server)) {
                return;
            }
            service = new ClaimSyncService(server);
            INSTANCES.put(server, service);
        }
        ClaimManager.get(server).addChangeListener(service);
        TeamManager.get(server).addListener(service);
    }

    public static void detach(MinecraftServer server) {
        ClaimSyncService service;
        synchronized (INSTANCES) {
            service = INSTANCES.remove(server);
        }
        if (service != null) {
            ClaimManager.get(server).removeChangeListener(service);
            TeamManager.get(server).removeListener(service);
        }
    }

    public static void sendFullTo(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        if (hasChannel(player, ClaimDeltaPayload.TYPE)) {
            TeamManager teams = TeamManager.get(server);
            ClaimManager claims = ClaimManager.get(server);
            List<ClaimDeltaPayload.TeamMeta> teamMetaList = buildAllTeamMeta(teams);
            List<ClaimDeltaPayload.ChunkEntry> chunkEntries = new ArrayList<>();
            for (ClaimedChunk claim : claims.getAllClaims()) {
                chunkEntries.add(new ClaimDeltaPayload.ChunkEntry(
                    claim.pos().dimension().identifier(),
                    claim.pos().x(),
                    claim.pos().z(),
                    claim.teamKey(),
                    claim.forceLoaded()
                ));
            }
            for (ClaimDeltaPayload packet : ClaimDeltaPayload.split(true, teamMetaList, chunkEntries)) {
                PacketDistributor.sendToPlayer(player, packet);
            }
        }
        sendQuotaTo(player);
    }

    public static void sendQuotaTo(ServerPlayer player) {
        if (!hasChannel(player, ClaimQuotaPayload.TYPE)) {
            return;
        }
        ClaimQuotaPayload quota = buildQuota(player.level().getServer(), player.getUUID());
        PacketDistributor.sendToPlayer(player, quota);
    }

    public static void sendQuotaToTeam(MinecraftServer server, String teamKey) {
        TeamManager teams = TeamManager.get(server);
        teams.getTeamByKey(teamKey).ifPresent(team -> {
            for (ServerPlayer member : teams.getOnlineMembers(team)) {
                sendQuotaTo(member);
            }
        });
    }

    public static void broadcastQuotaAll(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            sendQuotaTo(player);
        }
    }

    public static void broadcastDelta(
        MinecraftServer server,
        List<ClaimChange> changes,
        boolean fullReset,
        Set<String> affectedTeams
    ) {
        TeamManager teams = TeamManager.get(server);
        List<ClaimDeltaPayload.TeamMeta> teamMetaList;
        if (fullReset) {
            teamMetaList = buildAllTeamMeta(teams);
        } else {
            teamMetaList = new ArrayList<>();
            for (String teamKey : affectedTeams) {
                teams.getTeamByKey(teamKey).ifPresent(team -> teamMetaList.add(toTeamMeta(teams, team)));
            }
        }

        List<ClaimDeltaPayload.ChunkEntry> entries = new ArrayList<>(changes.size());
        for (ClaimChange change : changes) {
            entries.add(new ClaimDeltaPayload.ChunkEntry(
                change.pos().dimension().identifier(),
                change.pos().x(),
                change.pos().z(),
                change.teamKey(),
                change.forceLoaded()
            ));
        }

        if (!fullReset && teamMetaList.isEmpty() && entries.isEmpty()) {
            return;
        }

        List<ClaimDeltaPayload> packets = ClaimDeltaPayload.split(fullReset, teamMetaList, entries);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (hasChannel(player, ClaimDeltaPayload.TYPE)) {
                for (ClaimDeltaPayload packet : packets) {
                    PacketDistributor.sendToPlayer(player, packet);
                }
            }
        }
    }

    public static void broadcastTeamMeta(MinecraftServer server, Team team) {
        ClaimDeltaPayload payload = new ClaimDeltaPayload(
            false,
            List.of(toTeamMeta(TeamManager.get(server), team)),
            List.of()
        );
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (hasChannel(player, ClaimDeltaPayload.TYPE)) {
                PacketDistributor.sendToPlayer(player, payload);
            }
        }
    }

    @Override
    public void onClaimsChanged(List<ClaimChange> changes, boolean fullReset, Set<String> affectedTeams) {
        broadcastDelta(this.server, changes, fullReset, affectedTeams);
        if (fullReset) {
            broadcastQuotaAll(this.server);
        } else {
            for (String teamKey : affectedTeams) {
                sendQuotaToTeam(this.server, teamKey);
            }
        }
    }

    @Override
    public void onTeamDisbanded(Team team) {
        for (UUID memberId : team.getMembers()) {
            ServerPlayer player = this.server.getPlayerList().getPlayer(memberId);
            if (player != null) {
                sendQuotaTo(player);
            }
        }
    }

    @Override
    public void onTeamMembersChanged(Team team) {
        broadcastTeamMeta(this.server, team);
        broadcastQuotaAll(this.server);
    }

    @Override
    public void onTeamColorChanged(Team team) {
        broadcastTeamMeta(this.server, team);
    }

    private static ClaimQuotaPayload buildQuota(MinecraftServer server, UUID playerId) {
        BondedPeaksConfig.Claim cfg = BondedPeaksConfigs.get().claim;
        TeamManager teams = TeamManager.get(server);
        ClaimManager claims = ClaimManager.get(server);
        boolean claimingEnabled = cfg.enableClaiming;
        boolean forceLoadingEnabled = cfg.enableForceLoading && cfg.forceLoadMode != ForceLoadMode.NEVER;
        boolean adminBypass = claims.isAdminBypass(playerId);

        Team team = teams.getTeamFor(playerId).orElse(null);
        if (team == null) {
            return new ClaimQuotaPayload(claimingEnabled, forceLoadingEnabled, "", "", false, adminBypass, 0, 0, 0, 0);
        }

        String teamKey = TeamManager.normalizeKey(team.getName());
        return new ClaimQuotaPayload(
            claimingEnabled,
            forceLoadingEnabled,
            teamKey,
            team.getName(),
            claims.canPlayerClaim(playerId, team),
            adminBypass,
            claims.getClaimedCount(teamKey),
            claims.getMaxClaims(team),
            claims.getForceLoadedCount(teamKey),
            claims.getMaxForceLoads(team)
        );
    }

    private static List<ClaimDeltaPayload.TeamMeta> buildAllTeamMeta(TeamManager teams) {
        List<Team> list = teams.listTeams();
        List<ClaimDeltaPayload.TeamMeta> result = new ArrayList<>(list.size());
        for (Team team : list) {
            result.add(toTeamMeta(teams, team));
        }
        return result;
    }

    private static ClaimDeltaPayload.TeamMeta toTeamMeta(TeamManager teams, Team team) {
        return new ClaimDeltaPayload.TeamMeta(
            TeamManager.normalizeKey(team.getName()),
            team.getName(),
            team.getColor(),
            teams.resolvePlayerName(team.getOwner())
        );
    }

    private static boolean hasChannel(ServerPlayer player, net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type<?> type) {
        return player.connection != null && player.connection.hasChannel(type);
    }
}
