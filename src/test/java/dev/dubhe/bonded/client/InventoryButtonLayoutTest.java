package dev.dubhe.bonded.client;

import dev.dubhe.bonded.client.InventoryButtonLayout.Bounds;
import dev.dubhe.bonded.client.InventoryButtonLayout.Position;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class InventoryButtonLayoutTest {
    @Test
    void placesAtOriginWhenNoObstaclesExist() {
        assertEquals(new Position(4, 4), InventoryButtonLayout.findSlot(427, 240, List.of()));
    }

    @Test
    void shiftsRightPastOccupiedSlotsAndWideWidgets() {
        assertEquals(
            new Position(28, 4),
            InventoryButtonLayout.findSlot(427, 240, List.of(new Bounds(4, 4, 20, 20)))
        );
        assertEquals(
            new Position(52, 4),
            InventoryButtonLayout.findSlot(
                427,
                240,
                List.of(new Bounds(4, 4, 20, 20), new Bounds(28, 4, 20, 20))
            )
        );
        assertEquals(
            new Position(52, 4),
            InventoryButtonLayout.findSlot(427, 240, List.of(new Bounds(0, 0, 40, 20)))
        );
    }

    @Test
    void wrapsToNextRowWhenRightEdgeWouldOverflow() {
        assertEquals(
            new Position(4, 28),
            InventoryButtonLayout.findSlot(48, 240, List.of(new Bounds(4, 4, 20, 20)))
        );
        assertEquals(
            new Position(28, 28),
            InventoryButtonLayout.findSlot(
                52,
                240,
                List.of(
                    new Bounds(4, 4, 20, 20),
                    new Bounds(28, 4, 20, 20),
                    new Bounds(4, 28, 20, 20)
                )
            )
        );
    }

    @Test
    void ignoresFullscreenInvisibleAndNonPositiveWidgets() {
        List<Bounds> ignored = List.of(
            new Bounds(0, 0, 427, 240, true),
            new Bounds(0, 0, 213, 120, true),
            new Bounds(4, 4, 20, 20, false),
            new Bounds(4, 4, 0, 20, true),
            new Bounds(4, 4, 20, 0, true),
            new Bounds(4, 4, -10, 20, true)
        );
        assertEquals(new Position(4, 4), InventoryButtonLayout.findSlot(427, 240, ignored));

        // 仅单轴较宽或较高但不构成半屏以上覆盖的控件仍应参与避让。
        assertEquals(
            new Position(28, 4),
            InventoryButtonLayout.findSlot(427, 240, List.of(new Bounds(0, 0, 20, 200, true)))
        );
    }

    @Test
    void fallsBackToOriginWhenScreenHasNoFreeSlot() {
        assertEquals(
            new Position(4, 4),
            InventoryButtonLayout.findSlot(28, 28, List.of(new Bounds(4, 4, 12, 12)))
        );
    }
}
