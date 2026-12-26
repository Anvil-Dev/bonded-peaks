package dev.dubhe.bonded.integration;

import dev.dubhe.bonded.claim.client.ClientClaimState;
import dev.dubhe.bonded.claim.network.ClaimActionPayload;
import dev.dubhe.bonded.claim.network.ClaimQuotaPayload;
import dev.dubhe.map.api.map.WorldMapChunkClaimProvider.ClaimGesture;
import dev.dubhe.map.api.map.WorldMapContextMenuEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BondedClaimMapProviderTest {
    private static String translationKey(Component component) {
        return assertInstanceOf(TranslatableContents.class, component.getContents()).getKey();
    }

    @Test
    void providerMetadataAndGestureMappingsMatchContract() {
        BondedClaimMapProvider provider = new BondedClaimMapProvider();
        assertEquals("bonded_peaks", provider.id());
        assertEquals("screen.bonded_peaks.claim_mode", translationKey(provider.buttonLabel()));
        assertEquals("screen.bonded_peaks.claim_help", translationKey(provider.helpText()));

        assertEquals(ClaimActionPayload.Action.CLAIM, BondedClaimMapProvider.toPayloadAction(ClaimGesture.CLAIM));
        assertEquals(ClaimActionPayload.Action.UNCLAIM, BondedClaimMapProvider.toPayloadAction(ClaimGesture.UNCLAIM));
        assertEquals(ClaimActionPayload.Action.FORCE_LOAD, BondedClaimMapProvider.toPayloadAction(ClaimGesture.FORCE_LOAD));
        assertEquals(ClaimActionPayload.Action.UNFORCE_LOAD, BondedClaimMapProvider.toPayloadAction(ClaimGesture.UNFORCE_LOAD));
    }

    @Test
    void previewColorsCoverAllGesturesAndOwnershipStates() {
        ClientClaimState.ClientClaimEntry ownClaim = new ClientClaimState.ClientClaimEntry("Alpha", false);
        ClientClaimState.ClientClaimEntry ownForce = new ClientClaimState.ClientClaimEntry("alpha", true);
        ClientClaimState.ClientClaimEntry otherClaim = new ClientClaimState.ClientClaimEntry("beta", false);

        // CLAIM
        assertEquals(BondedClaimMapProvider.PREVIEW_CLAIM_UNCLAIMED,
            BondedClaimMapProvider.previewColorArgb(null, "alpha", false, ClaimGesture.CLAIM));
        assertEquals(BondedClaimMapProvider.PREVIEW_CLAIM_OWN,
            BondedClaimMapProvider.previewColorArgb(ownClaim, "alpha", false, ClaimGesture.CLAIM));
        assertEquals(BondedClaimMapProvider.PREVIEW_CLAIM_OTHER,
            BondedClaimMapProvider.previewColorArgb(otherClaim, "alpha", false, ClaimGesture.CLAIM));

        // UNCLAIM
        assertEquals(BondedClaimMapProvider.PREVIEW_DISABLED,
            BondedClaimMapProvider.previewColorArgb(null, "alpha", false, ClaimGesture.UNCLAIM));
        assertEquals(BondedClaimMapProvider.PREVIEW_UNCLAIM_ALLOWED,
            BondedClaimMapProvider.previewColorArgb(ownClaim, "alpha", false, ClaimGesture.UNCLAIM));
        assertEquals(BondedClaimMapProvider.PREVIEW_DISABLED,
            BondedClaimMapProvider.previewColorArgb(otherClaim, "alpha", false, ClaimGesture.UNCLAIM));
        assertEquals(BondedClaimMapProvider.PREVIEW_UNCLAIM_ALLOWED,
            BondedClaimMapProvider.previewColorArgb(otherClaim, "alpha", true, ClaimGesture.UNCLAIM));

        // FORCE_LOAD
        assertEquals(BondedClaimMapProvider.PREVIEW_FORCE_LOAD_ALLOWED,
            BondedClaimMapProvider.previewColorArgb(ownClaim, "alpha", false, ClaimGesture.FORCE_LOAD));
        assertEquals(BondedClaimMapProvider.PREVIEW_FORCE_LOAD_ALREADY,
            BondedClaimMapProvider.previewColorArgb(ownForce, "alpha", false, ClaimGesture.FORCE_LOAD));
        assertEquals(BondedClaimMapProvider.PREVIEW_FORCE_LOAD_OTHER,
            BondedClaimMapProvider.previewColorArgb(otherClaim, "alpha", false, ClaimGesture.FORCE_LOAD));
        assertEquals(BondedClaimMapProvider.PREVIEW_DISABLED,
            BondedClaimMapProvider.previewColorArgb(null, "alpha", false, ClaimGesture.FORCE_LOAD));

        // UNFORCE_LOAD
        assertEquals(BondedClaimMapProvider.PREVIEW_UNFORCE_LOAD_ALLOWED,
            BondedClaimMapProvider.previewColorArgb(ownForce, "alpha", false, ClaimGesture.UNFORCE_LOAD));
        assertEquals(BondedClaimMapProvider.PREVIEW_DISABLED,
            BondedClaimMapProvider.previewColorArgb(ownClaim, "alpha", false, ClaimGesture.UNFORCE_LOAD));
        assertEquals(BondedClaimMapProvider.PREVIEW_DISABLED,
            BondedClaimMapProvider.previewColorArgb(otherClaim, "alpha", true, ClaimGesture.UNFORCE_LOAD));
        assertEquals(BondedClaimMapProvider.PREVIEW_DISABLED,
            BondedClaimMapProvider.previewColorArgb(null, "", false, ClaimGesture.UNFORCE_LOAD));
    }

    @Test
    void statusLinesHandleInTeamNoTeamMemberRestrictedAndAdminBypass() {
        ClaimQuotaPayload inTeam = new ClaimQuotaPayload(true, true, "alpha", "Alpha", true, false, 3, 25, 1, 5);
        List<Component> inTeamLines = BondedClaimMapProvider.statusLines(inTeam);
        assertEquals(3, inTeamLines.size());
        assertEquals("screen.bonded_peaks.team_name", translationKey(inTeamLines.get(0)));
        assertEquals("Alpha", ((TranslatableContents) inTeamLines.get(0).getContents()).getArgs()[0]);
        assertEquals("commands.bonded_peaks.info.claims", translationKey(inTeamLines.get(1)));
        assertEquals(3, ((TranslatableContents) inTeamLines.get(1).getContents()).getArgs()[0]);
        assertEquals(25, ((TranslatableContents) inTeamLines.get(1).getContents()).getArgs()[1]);
        assertEquals("commands.bonded_peaks.info.forceloads", translationKey(inTeamLines.get(2)));
        assertEquals(1, ((TranslatableContents) inTeamLines.get(2).getContents()).getArgs()[0]);
        assertEquals(5, ((TranslatableContents) inTeamLines.get(2).getContents()).getArgs()[1]);

        ClaimQuotaPayload noTeam = new ClaimQuotaPayload(true, true, "", "", false, false, 0, 0, 0, 0);
        List<Component> noTeamLines = BondedClaimMapProvider.statusLines(noTeam);
        assertEquals(List.of("commands.bonded_peaks.claim.no_team"),
            noTeamLines.stream().map(BondedClaimMapProviderTest::translationKey).toList());

        ClaimQuotaPayload adminRestricted = new ClaimQuotaPayload(true, false, "alpha", "", false, true, 4, 10, 0, 0);
        List<Component> adminLines = BondedClaimMapProvider.statusLines(adminRestricted);
        assertEquals(List.of(
            "screen.bonded_peaks.team_name",
            "commands.bonded_peaks.info.claims",
            "commands.bonded_peaks.claim.member_claim_disabled",
            "commands.bonded_peaks.claim.admin.bypass.on"
        ), adminLines.stream().map(BondedClaimMapProviderTest::translationKey).toList());
        assertEquals("alpha", ((TranslatableContents) adminLines.get(0).getContents()).getArgs()[0]);
    }

    @Test
    void contextMenuPopulatesExpectedActionsAndDispatchesCallbacks() {
        ClaimQuotaPayload quota = new ClaimQuotaPayload(true, true, "alpha", "Alpha", true, false, 1, 25, 0, 5);
        List<ClaimActionPayload.Action> sent = new ArrayList<>();
        AtomicBoolean opened = new AtomicBoolean();
        ChunkPos chunk = new ChunkPos(2, -3);

        WorldMapContextMenuEvent unclaimedEvent = new WorldMapContextMenuEvent(
            Level.OVERWORLD, new BlockPos(32, 64, -48), chunk, List.of());
        AleeveAtlasClientIntegration.populateContextMenu(
            unclaimedEvent, quota, null, () -> opened.set(true), (action, dim, pos) -> sent.add(action));
        assertEquals(List.of("screen.bonded_peaks.context.claim_chunk", "screen.bonded_peaks.context.open_claim_mode"),
            unclaimedEvent.actions().stream().map(a -> translationKey(a.label())).toList());
        unclaimedEvent.actions().getFirst().callback().run();
        unclaimedEvent.actions().getLast().callback().run();
        assertEquals(List.of(ClaimActionPayload.Action.CLAIM), sent);
        assertTrue(opened.get());

        sent.clear();
        WorldMapContextMenuEvent ownClaimEvent = new WorldMapContextMenuEvent(
            Level.OVERWORLD, new BlockPos(32, 64, -48), chunk, List.of());
        AleeveAtlasClientIntegration.populateContextMenu(
            ownClaimEvent, quota, new ClientClaimState.ClientClaimEntry("alpha", false), () -> {}, (a, d, p) -> sent.add(a));
        assertEquals(List.of(
            "screen.bonded_peaks.context.unclaim_chunk",
            "screen.bonded_peaks.context.forceload_chunk",
            "screen.bonded_peaks.context.open_claim_mode"
        ), ownClaimEvent.actions().stream().map(a -> translationKey(a.label())).toList());

        WorldMapContextMenuEvent ownForceEvent = new WorldMapContextMenuEvent(
            Level.OVERWORLD, new BlockPos(32, 64, -48), chunk, List.of());
        AleeveAtlasClientIntegration.populateContextMenu(
            ownForceEvent, quota, new ClientClaimState.ClientClaimEntry("alpha", true), () -> {}, (a, d, p) -> sent.add(a));
        assertEquals(List.of(
            "screen.bonded_peaks.context.unclaim_chunk",
            "screen.bonded_peaks.context.unforceload_chunk",
            "screen.bonded_peaks.context.open_claim_mode"
        ), ownForceEvent.actions().stream().map(a -> translationKey(a.label())).toList());

        sent.clear();
        WorldMapContextMenuEvent otherBypassEvent = new WorldMapContextMenuEvent(
            Level.OVERWORLD, new BlockPos(32, 64, -48), chunk, List.of());
        ClaimQuotaPayload bypassQuota = new ClaimQuotaPayload(true, true, "", "", false, true, 0, 0, 0, 0);
        AleeveAtlasClientIntegration.populateContextMenu(
            otherBypassEvent, bypassQuota, new ClientClaimState.ClientClaimEntry("beta", false), () -> {}, (a, d, p) -> sent.add(a));
        assertEquals(List.of(
            "screen.bonded_peaks.context.admin_unclaim_chunk",
            "screen.bonded_peaks.context.open_claim_mode"
        ), otherBypassEvent.actions().stream().map(a -> translationKey(a.label())).toList());
        otherBypassEvent.actions().getFirst().callback().run();
        assertEquals(List.of(ClaimActionPayload.Action.UNCLAIM), sent);
    }
}
