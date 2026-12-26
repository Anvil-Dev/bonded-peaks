package dev.dubhe.bonded.command;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.level.ChunkPos;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/** Renders a colored ASCII chunk ownership grid with hover tooltips and a north-up legend. */
public final class ClaimAsciiMap {
    public static final int DEFAULT_RADIUS = 4;
    public static final String SYMBOL_CENTER = "+";
    public static final String SYMBOL_CLAIMED = "■";
    public static final String SYMBOL_FORCELOADED = "★";
    public static final String SYMBOL_UNCLAIMED = "·";
    private static final int UNCLAIMED_COLOR = 0x7A8892;
    private static final int CENTER_UNCLAIMED_COLOR = 0x7FE7D5;

    private ClaimAsciiMap() {
    }

    public static String symbolFor(boolean center, boolean claimed, boolean forceLoaded) {
        if (center) {
            return SYMBOL_CENTER;
        }
        if (!claimed) {
            return SYMBOL_UNCLAIMED;
        }
        return forceLoaded ? SYMBOL_FORCELOADED : SYMBOL_CLAIMED;
    }

    public static List<Component> render(
        ChunkPos center,
        int radius,
        Function<ChunkPos, @Nullable CellInfo> lookup
    ) {
        Objects.requireNonNull(center, "center");
        Objects.requireNonNull(lookup, "lookup");
        if (radius < 0) {
            throw new IllegalArgumentException("radius must be non-negative: " + radius);
        }

        List<Component> lines = new ArrayList<>(radius * 2 + 3);
        lines.add(Component.translatable("commands.bonded_peaks.claim.map.header", center.x, center.z));

        for (int dz = -radius; dz <= radius; dz++) {
            MutableComponent row = Component.empty();
            for (int dx = -radius; dx <= radius; dx++) {
                if (dx > -radius) {
                    row.append(Component.literal(" "));
                }
                int chunkX = center.x + dx;
                int chunkZ = center.z + dz;
                boolean isCenter = dx == 0 && dz == 0;
                CellInfo info = lookup.apply(new ChunkPos(chunkX, chunkZ));
                boolean claimed = info != null;
                boolean forceLoaded = info != null && info.forceLoaded();
                String symbol = symbolFor(isCenter, claimed, forceLoaded);
                int color = claimed
                    ? (info.colorRgb() & 0xFFFFFF)
                    : (isCenter ? CENTER_UNCLAIMED_COLOR : UNCLAIMED_COLOR);

                Component tooltip = buildTooltip(chunkX, chunkZ, info);
                Style style = Style.EMPTY
                    .withColor(color)
                    .withBold(isCenter || forceLoaded)
                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, tooltip));
                row.append(Component.literal(symbol).withStyle(style));
            }
            lines.add(row);
        }

        lines.add(Component.translatable("commands.bonded_peaks.claim.map.legend").withStyle(ChatFormatting.GRAY));
        return List.copyOf(lines);
    }

    private static Component buildTooltip(int chunkX, int chunkZ, @Nullable CellInfo info) {
        if (info == null) {
            return Component.translatable("commands.bonded_peaks.claim.map.tooltip.unclaimed", chunkX, chunkZ);
        }
        if (info.forceLoaded()) {
            return Component.translatable(
                "commands.bonded_peaks.claim.map.tooltip.forceloaded",
                chunkX,
                chunkZ,
                info.teamName()
            );
        }
        return Component.translatable(
            "commands.bonded_peaks.claim.map.tooltip.claimed",
            chunkX,
            chunkZ,
            info.teamName()
        );
    }

    /** Display summary for a single claimed chunk cell. */
    public record CellInfo(String teamName, int colorRgb, boolean forceLoaded) {
        public CellInfo {
            Objects.requireNonNull(teamName, "teamName");
            colorRgb = colorRgb & 0xFFFFFF;
        }
    }
}
