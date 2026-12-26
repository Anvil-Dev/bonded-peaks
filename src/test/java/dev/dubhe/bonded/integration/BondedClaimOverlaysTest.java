package dev.dubhe.bonded.integration;

import dev.dubhe.bonded.claim.ChunkDimPos;
import dev.dubhe.bonded.claim.client.ClientClaimState;
import dev.dubhe.bonded.claim.network.ClaimDeltaPayload;
import dev.dubhe.bonded.team.Team;
import dev.dubhe.map.api.territory.BorderStyle;
import dev.dubhe.map.api.territory.TerritoryGroup;
import dev.dubhe.map.territory.TerritoryRegistry;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BondedClaimOverlaysTest {
    @Test
    void registersBaseClaimAndHatchedForceLoadOverlaysWithExpectedProperties() {
        TerritoryRegistry registry = new TerritoryRegistry();
        BondedClaimOverlays overlays = new BondedClaimOverlays(registry);

        Map<ChunkDimPos, ClientClaimState.ClientClaimEntry> claims = new LinkedHashMap<>();
        claims.put(ChunkDimPos.of(Level.OVERWORLD, 1, 2), new ClientClaimState.ClientClaimEntry("alpha", false));
        claims.put(ChunkDimPos.of(Level.OVERWORLD, 1, 3), new ClientClaimState.ClientClaimEntry("alpha", true));
        claims.put(ChunkDimPos.of(Level.NETHER, 0, 0), new ClientClaimState.ClientClaimEntry("alpha", false));

        Map<String, ClaimDeltaPayload.TeamMeta> meta = Map.of(
            "alpha", new ClaimDeltaPayload.TeamMeta("alpha", "Alpha", 0x11AA22, "Alice")
        );

        overlays.sync(claims, meta::get);

        String baseId = BondedClaimOverlays.claimTerritoryId("alpha", Level.OVERWORLD);
        String forceLoadId = BondedClaimOverlays.forceLoadTerritoryId("alpha", Level.OVERWORLD);
        String netherBaseId = BondedClaimOverlays.claimTerritoryId("alpha", Level.NETHER);
        String netherForceLoadId = BondedClaimOverlays.forceLoadTerritoryId("alpha", Level.NETHER);

        assertEquals(3, registry.registeredTerritories().size());
        assertNotNull(registry.cached(baseId));
        assertNotNull(registry.cached(forceLoadId));
        assertNotNull(registry.cached(netherBaseId));
        assertNull(registry.cached(netherForceLoadId));

        TerritoryGroup base = registry.cached(baseId).territory();
        assertEquals(Level.OVERWORLD, base.dimension());
        assertEquals(Set.of(new ChunkPos(1, 2), new ChunkPos(1, 3)), base.chunks());
        assertEquals("Alpha", base.displayName().getString());
        assertEquals(0x11AA22, base.themeColorRgb());
        assertEquals(0.35F, base.fillOpacity());
        assertEquals(BorderStyle.ofTheme(0x11AA22), base.borderStyle());
        assertEquals(0, base.zOrder());
        assertTrue(base.showMapLabel());
        assertTrue(base.notifyBoundaryCrossing());
        assertTrue(base.showInLocationBar());
        assertTrue(base.showDisplayNameInTooltip());
        assertFalse(base.hatched());
        assertEquals(2, base.tooltip().size());
        TranslatableContents ownerContents = assertInstanceOf(TranslatableContents.class, base.tooltip().getFirst().getContents());
        assertEquals("commands.bonded_peaks.info.owner", ownerContents.getKey());
        assertEquals("Alice", ownerContents.getArgs()[0]);
        TranslatableContents countContents = assertInstanceOf(TranslatableContents.class, base.tooltip().getLast().getContents());
        assertEquals("tooltip.bonded_peaks.claim.chunk_count", countContents.getKey());
        assertEquals(2, countContents.getArgs()[0]);

        TerritoryGroup netherBase = registry.cached(netherBaseId).territory();
        TranslatableContents netherCountContents = assertInstanceOf(TranslatableContents.class, netherBase.tooltip().getLast().getContents());
        assertEquals("tooltip.bonded_peaks.claim.chunk_count", netherCountContents.getKey());
        assertEquals(1, netherCountContents.getArgs()[0]);

        TerritoryGroup forceLoad = registry.cached(forceLoadId).territory();
        assertEquals(Level.OVERWORLD, forceLoad.dimension());
        assertEquals(Set.of(new ChunkPos(1, 3)), forceLoad.chunks());
        assertEquals(Component.empty(), forceLoad.displayName());
        assertEquals(0xFFD166, forceLoad.themeColorRgb());
        assertEquals(0.15F, forceLoad.fillOpacity());
        assertEquals(new BorderStyle(0xFFFFD166, 1.5F, true), forceLoad.borderStyle());
        assertEquals(10, forceLoad.zOrder());
        assertFalse(forceLoad.showMapLabel());
        assertFalse(forceLoad.notifyBoundaryCrossing());
        assertFalse(forceLoad.showInLocationBar());
        assertFalse(forceLoad.showDisplayNameInTooltip());
        assertTrue(forceLoad.hatched());
        assertEquals(1, forceLoad.tooltip().size());
        TranslatableContents flTooltip = assertInstanceOf(TranslatableContents.class, forceLoad.tooltip().getFirst().getContents());
        assertEquals("tooltip.bonded_peaks.claim.forceloaded", flTooltip.getKey());
        assertEquals(TextColor.fromLegacyFormat(ChatFormatting.GOLD), forceLoad.tooltip().getFirst().getStyle().getColor());
    }

    @Test
    void removesStaleOverlaysOnUnforceLoadAndUnclaimAndClear() {
        TerritoryRegistry registry = new TerritoryRegistry();
        BondedClaimOverlays overlays = new BondedClaimOverlays(registry);

        ChunkDimPos posA = ChunkDimPos.of(Level.OVERWORLD, 4, 5);
        ChunkDimPos posB = ChunkDimPos.of(Level.OVERWORLD, 6, 7);
        String alphaBase = BondedClaimOverlays.claimTerritoryId("alpha", Level.OVERWORLD);
        String alphaForce = BondedClaimOverlays.forceLoadTerritoryId("alpha", Level.OVERWORLD);
        String betaBase = BondedClaimOverlays.claimTerritoryId("beta", Level.OVERWORLD);

        overlays.sync(Map.of(
            posA, new ClientClaimState.ClientClaimEntry("alpha", true),
            posB, new ClientClaimState.ClientClaimEntry("beta", false)
        ), key -> null);
        assertEquals(3, registry.registeredTerritories().size());

        // Removing force-load keeps base territory and drops only the force-load overlay.
        overlays.sync(Map.of(
            posA, new ClientClaimState.ClientClaimEntry("alpha", false),
            posB, new ClientClaimState.ClientClaimEntry("beta", false)
        ), key -> null);
        assertNotNull(registry.cached(alphaBase));
        assertNull(registry.cached(alphaForce));
        assertNotNull(registry.cached(betaBase));

        // Unclaiming alpha removes alpha's base overlay while leaving beta intact.
        overlays.sync(Map.of(
            posB, new ClientClaimState.ClientClaimEntry("beta", false)
        ), key -> null);
        assertNull(registry.cached(alphaBase));
        assertNotNull(registry.cached(betaBase));

        // Clearing on logout removes all remaining registered overlays.
        overlays.clear();
        assertTrue(registry.registeredTerritories().isEmpty());
    }

    @Test
    void fallsBackToTeamKeyAndDefaultColorWhenMetadataMissing() {
        TerritoryRegistry registry = new TerritoryRegistry();
        BondedClaimOverlays overlays = new BondedClaimOverlays(registry);

        overlays.sync(Map.of(
            ChunkDimPos.of(Level.OVERWORLD, 0, 0), new ClientClaimState.ClientClaimEntry("Nomads", false)
        ), key -> null);

        String id = BondedClaimOverlays.claimTerritoryId("nomads", Level.OVERWORLD);
        assertNotNull(registry.cached(id));
        TerritoryGroup group = registry.cached(id).territory();
        assertEquals("nomads", group.displayName().getString());
        assertEquals(Team.defaultColorFor("nomads"), group.themeColorRgb());
        assertEquals(BorderStyle.ofTheme(Team.defaultColorFor("nomads")), group.borderStyle());
        TranslatableContents owner = assertInstanceOf(TranslatableContents.class, group.tooltip().getFirst().getContents());
        assertEquals("commands.bonded_peaks.claim.info.owner", owner.getKey());
        assertEquals("nomads", owner.getArgs()[0]);
    }
}
