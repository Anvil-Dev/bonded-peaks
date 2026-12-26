package dev.dubhe.bonded.integration;

import dev.dubhe.bonded.BondedPeaks;
import dev.dubhe.bonded.claim.client.ClientClaimState;
import dev.dubhe.bonded.claim.network.ClaimActionPayload;
import dev.dubhe.bonded.claim.network.ClaimQuotaPayload;
import dev.dubhe.bonded.client.ClientTeamRoster;
import dev.dubhe.bonded.client.TeamClient;
import dev.dubhe.bonded.network.TeamRoster;
import dev.dubhe.bonded.team.TeamManager;
import dev.dubhe.map.api.map.WorldMapClaimModeApi;
import dev.dubhe.map.api.map.WorldMapContextMenuEvent;
import dev.dubhe.map.api.team.TeamMembershipChangedEvent;
import dev.dubhe.map.api.territory.AtlasTerritory;
import dev.dubhe.map.team.TeamMembershipWatcher;
import dev.dubhe.map.team.TeamProviders;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;

/** Client-only Aleeve Atlas integration wiring team updates, claim overlays, Claim Mode, and context menu actions. */
final class AleeveAtlasClientIntegration {
    private static final AtomicBoolean INITIALIZED = new AtomicBoolean(false);
    private static @Nullable BondedClaimOverlays overlays;

    private AleeveAtlasClientIntegration() {
    }

    static void init() {
        if (!INITIALIZED.compareAndSet(false, true)) {
            return;
        }
        overlays = new BondedClaimOverlays(AtlasTerritory.client());
        NeoForge.EVENT_BUS.addListener(AleeveAtlasClientIntegration::onTeamRosterChanged);
        NeoForge.EVENT_BUS.addListener(AleeveAtlasClientIntegration::onClaimsChanged);
        NeoForge.EVENT_BUS.addListener(AleeveAtlasClientIntegration::onLoggingOut);
        NeoForge.EVENT_BUS.addListener(AleeveAtlasClientIntegration::onContextMenu);
        WorldMapClaimModeApi.register(new BondedClaimMapProvider());
        TeamClient.registerClaimMapOpener(WorldMapClaimModeApi::openClaimMode);
        syncOverlays();
    }

    private static void onTeamRosterChanged(ClientTeamRoster.Changed event) {
        if (!TeamProviders.active().id().equals(BondedPeaks.MOD_ID)) {
            return;
        }
        var connection = Minecraft.getInstance().getConnection();
        if (connection != null) {
            reportChanges(event.before(), event.after(), player -> connection.getPlayerInfo(player) != null);
        }
    }

    private static void onClaimsChanged(ClientClaimState.Changed event) {
        runOnClientThread(AleeveAtlasClientIntegration::syncOverlays);
    }

    private static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        runOnClientThread(AleeveAtlasClientIntegration::clearOverlays);
    }

    private static void onContextMenu(WorldMapContextMenuEvent event) {
        if (!ClientClaimState.supported()) {
            return;
        }
        ClaimQuotaPayload quota = ClientClaimState.quota();
        ClientClaimState.ClientClaimEntry entry = ClientClaimState.claimAt(event.dimension(), event.chunkPos());
        populateContextMenu(
            event,
            quota,
            entry,
            WorldMapClaimModeApi::openClaimMode,
            (action, dimension, chunk) -> ClientClaimState.sendAction(action, dimension, List.of(chunk))
        );
    }

    static void populateContextMenu(
        WorldMapContextMenuEvent event,
        ClaimQuotaPayload quota,
        ClientClaimState.@Nullable ClientClaimEntry entry,
        Runnable openClaimMode,
        ChunkActionSender sender
    ) {
        boolean inTeam = !quota.ownTeamKey().isEmpty();
        boolean isOwn = entry != null
            && inTeam
            && TeamManager.normalizeKey(entry.teamKey()).equals(TeamManager.normalizeKey(quota.ownTeamKey()));
        ResourceKey<Level> dimension = event.dimension();
        ChunkPos chunk = event.chunkPos();

        if (entry == null && inTeam && quota.claimingEnabled() && quota.canClaim()) {
            event.addAction(
                Component.translatable("screen.bonded_peaks.context.claim_chunk"),
                () -> sender.send(ClaimActionPayload.Action.CLAIM, dimension, chunk)
            );
        } else if (isOwn && quota.canClaim()) {
            event.addAction(
                Component.translatable("screen.bonded_peaks.context.unclaim_chunk"),
                () -> sender.send(ClaimActionPayload.Action.UNCLAIM, dimension, chunk)
            );
            if (entry.forceLoaded()) {
                event.addAction(
                    Component.translatable("screen.bonded_peaks.context.unforceload_chunk"),
                    () -> sender.send(ClaimActionPayload.Action.UNFORCE_LOAD, dimension, chunk)
                );
            } else if (quota.forceLoadingEnabled()) {
                event.addAction(
                    Component.translatable("screen.bonded_peaks.context.forceload_chunk"),
                    () -> sender.send(ClaimActionPayload.Action.FORCE_LOAD, dimension, chunk)
                );
            }
        } else if (entry != null && !isOwn && quota.adminBypass()) {
            event.addAction(
                Component.translatable("screen.bonded_peaks.context.admin_unclaim_chunk"),
                () -> sender.send(ClaimActionPayload.Action.UNCLAIM, dimension, chunk)
            );
        }

        if (quota.claimingEnabled()) {
            event.addAction(Component.translatable("screen.bonded_peaks.context.open_claim_mode"), openClaimMode);
        }
    }

    private static void syncOverlays() {
        BondedClaimOverlays target = overlays;
        if (target != null) {
            target.sync(ClientClaimState.allClaims(), ClientClaimState::teamMeta);
        }
    }

    private static void clearOverlays() {
        BondedClaimOverlays target = overlays;
        if (target != null) {
            target.clear();
        }
    }

    private static void runOnClientThread(Runnable task) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.isSameThread()) {
            task.run();
        } else {
            minecraft.execute(task);
        }
    }

    static void reportChanges(TeamRoster before, TeamRoster after, Predicate<UUID> online) {
        before.membership().forEach((player, team) -> {
            if (online.test(player) && !team.equals(after.teamOf(player))) {
                TeamMembershipWatcher.notifyChange(player, team, TeamMembershipChangedEvent.Change.LEFT);
            }
        });
        after.membership().forEach((player, team) -> {
            if (online.test(player) && !team.equals(before.teamOf(player))) {
                TeamMembershipWatcher.notifyChange(player, team, TeamMembershipChangedEvent.Change.JOINED);
            }
        });
    }

    @FunctionalInterface
    interface ChunkActionSender {
        void send(ClaimActionPayload.Action action, ResourceKey<Level> dimension, ChunkPos chunk);
    }
}
