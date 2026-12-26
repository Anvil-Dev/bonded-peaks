package dev.dubhe.bonded.command;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClaimAsciiMapTest {
    @Test
    void rendersNineByNineGridWithNorthUpSymbolsTooltipsAndLegend() {
        ChunkPos center = new ChunkPos(10, 20);
        ChunkPos northClaim = new ChunkPos(10, 19);
        ChunkPos eastForceLoaded = new ChunkPos(11, 20);
        Map<ChunkPos, ClaimAsciiMap.CellInfo> claims = Map.of(
            northClaim, new ClaimAsciiMap.CellInfo("Alpha", 0x2ECC71, false),
            eastForceLoaded, new ClaimAsciiMap.CellInfo("Beta", 0x3498DB, true)
        );

        List<Component> lines = ClaimAsciiMap.render(center, ClaimAsciiMap.DEFAULT_RADIUS, claims::get);
        // Header + 9 grid rows + legend = 11 lines.
        assertEquals(11, lines.size());

        TranslatableContents header = assertInstanceOf(TranslatableContents.class, lines.getFirst().getContents());
        assertEquals("commands.bonded_peaks.claim.map.header", header.getKey());
        assertEquals(10, header.getArgs()[0]);
        assertEquals(20, header.getArgs()[1]);

        TranslatableContents legend = assertInstanceOf(TranslatableContents.class, lines.getLast().getContents());
        assertEquals("commands.bonded_peaks.claim.map.legend", legend.getKey());

        // Each grid row has 9 cells separated by 8 single-space components = 17 siblings.
        for (int rowIndex = 1; rowIndex <= 9; rowIndex++) {
            assertEquals(17, lines.get(rowIndex).getSiblings().size());
        }

        // Row index 4 (dz = -1, north of center) col 4 (dx = 0) -> claimed square.
        Component northCell = lines.get(4).getSiblings().get(8);
        assertEquals(ClaimAsciiMap.SYMBOL_CLAIMED, northCell.getString());
        assertEquals(0x2ECC71, northCell.getStyle().getColor().getValue());
        HoverEvent northHover = assertNotNullOrGet(northCell.getStyle().getHoverEvent());
        TranslatableContents northTooltip = assertInstanceOf(TranslatableContents.class,
            northHover.getValue(HoverEvent.Action.SHOW_TEXT).getContents());
        assertEquals("commands.bonded_peaks.claim.map.tooltip.claimed", northTooltip.getKey());
        assertEquals("Alpha", northTooltip.getArgs()[2]);

        // Row index 5 (dz = 0) col 4 (dx = 0) -> center marker "+".
        Component centerCell = lines.get(5).getSiblings().get(8);
        assertEquals(ClaimAsciiMap.SYMBOL_CENTER, centerCell.getString());
        assertNotNull(centerCell.getStyle().getHoverEvent());

        // Row index 5 (dz = 0) col 5 (dx = +1, east of center) -> force-loaded star.
        Component eastCell = lines.get(5).getSiblings().get(10);
        assertEquals(ClaimAsciiMap.SYMBOL_FORCELOADED, eastCell.getString());
        assertEquals(0x3498DB, eastCell.getStyle().getColor().getValue());
        HoverEvent eastHover = assertNotNullOrGet(eastCell.getStyle().getHoverEvent());
        TranslatableContents eastTooltip = assertInstanceOf(TranslatableContents.class,
            eastHover.getValue(HoverEvent.Action.SHOW_TEXT).getContents());
        assertEquals("commands.bonded_peaks.claim.map.tooltip.forceloaded", eastTooltip.getKey());
        assertEquals("Beta", eastTooltip.getArgs()[2]);

        // Far corner (dx = -4, dz = -4) -> unclaimed dot.
        Component cornerCell = lines.get(1).getSiblings().get(0);
        assertEquals(ClaimAsciiMap.SYMBOL_UNCLAIMED, cornerCell.getString());
        HoverEvent cornerHover = assertNotNullOrGet(cornerCell.getStyle().getHoverEvent());
        TranslatableContents cornerTooltip = assertInstanceOf(TranslatableContents.class,
            cornerHover.getValue(HoverEvent.Action.SHOW_TEXT).getContents());
        assertEquals("commands.bonded_peaks.claim.map.tooltip.unclaimed", cornerTooltip.getKey());
    }

    private static HoverEvent assertNotNullOrGet(HoverEvent event) {
        assertNotNull(event);
        return event;
    }

    @Test
    void symbolForCoversAllStates() {
        assertEquals("+", ClaimAsciiMap.symbolFor(true, false, false));
        assertEquals("+", ClaimAsciiMap.symbolFor(true, true, true));
        assertEquals("·", ClaimAsciiMap.symbolFor(false, false, false));
        assertEquals("■", ClaimAsciiMap.symbolFor(false, true, false));
        assertEquals("★", ClaimAsciiMap.symbolFor(false, true, true));
    }

    @Test
    void hexColorParserAcceptsValidFormsAndRejectsInvalidOnes() {
        assertEquals(0x2ECC71, ClaimCommands.parseHexColor("#2ECC71"));
        assertEquals(0x2ECC71, ClaimCommands.parseHexColor("2ecc71"));
        assertEquals(0x00FF0A, ClaimCommands.parseHexColor(" #00ff0a "));
        assertEquals("#00FF0A", ClaimCommands.formatHexColor(0xFF00FF0A));
        assertNull(ClaimCommands.parseHexColor("#FFF"));
        assertNull(ClaimCommands.parseHexColor("#GGGGGG"));
        assertNull(ClaimCommands.parseHexColor("1234567"));
        assertTrue(ClaimCommands.parseHexColor("") == null);
    }
}
