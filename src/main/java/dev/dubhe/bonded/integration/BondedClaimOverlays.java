package dev.dubhe.bonded.integration;

import dev.dubhe.bonded.claim.ChunkDimPos;
import dev.dubhe.bonded.claim.client.ClientClaimState;
import dev.dubhe.bonded.claim.network.ClaimDeltaPayload;
import dev.dubhe.bonded.team.Team;
import dev.dubhe.bonded.team.TeamManager;
import dev.dubhe.map.api.territory.BorderStyle;
import dev.dubhe.map.api.territory.TerritoryGroup;
import dev.dubhe.map.api.territory.TerritoryOverlayApi;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/** Synchronizes client-side Bonded Peaks chunk claims into Aleeve Atlas territory overlays. */
final class BondedClaimOverlays {
    static final String CLAIM_ID_PREFIX = "bonded_peaks:claim:";
    static final String FORCE_LOAD_ID_PREFIX = "bonded_peaks:forceload:";
    static final float CLAIM_FILL_OPACITY = 0.35F;
    static final float FORCE_LOAD_FILL_OPACITY = 0.15F;
    static final int FORCE_LOAD_COLOR_RGB = 0xFFD166;
    static final BorderStyle FORCE_LOAD_BORDER = new BorderStyle(0xFF000000 | FORCE_LOAD_COLOR_RGB, 1.5F, true);
    static final int CLAIM_Z_ORDER = 0;
    static final int FORCE_LOAD_Z_ORDER = 10;

    private final TerritoryOverlayApi overlayApi;
    private final Set<String> registeredIds = new LinkedHashSet<>();

    BondedClaimOverlays(TerritoryOverlayApi overlayApi) {
        this.overlayApi = Objects.requireNonNull(overlayApi, "overlayApi");
    }

    static String claimTerritoryId(String teamKey, ResourceKey<Level> dimension) {
        return CLAIM_ID_PREFIX + teamKey + "/" + dimension.identifier();
    }

    static String forceLoadTerritoryId(String teamKey, ResourceKey<Level> dimension) {
        return FORCE_LOAD_ID_PREFIX + teamKey + "/" + dimension.identifier();
    }

    synchronized void sync(
        Map<ChunkDimPos, ClientClaimState.ClientClaimEntry> claims,
        Function<String, ClaimDeltaPayload.@Nullable TeamMeta> metaLookup
    ) {
        Objects.requireNonNull(claims, "claims");
        Objects.requireNonNull(metaLookup, "metaLookup");

        Map<GroupKey, Set<ChunkPos>> claimedGroups = new LinkedHashMap<>();
        Map<GroupKey, Set<ChunkPos>> forceLoadedGroups = new LinkedHashMap<>();

        for (Map.Entry<ChunkDimPos, ClientClaimState.ClientClaimEntry> entry : claims.entrySet()) {
            ChunkDimPos dimPos = entry.getKey();
            ClientClaimState.ClientClaimEntry claim = entry.getValue();
            if (dimPos == null || claim == null || claim.teamKey().isEmpty()) {
                continue;
            }
            String teamKey = TeamManager.normalizeKey(claim.teamKey());
            GroupKey groupKey = new GroupKey(teamKey, dimPos.dimension());
            claimedGroups.computeIfAbsent(groupKey, ignored -> new LinkedHashSet<>()).add(dimPos.pos());
            if (claim.forceLoaded()) {
                forceLoadedGroups.computeIfAbsent(groupKey, ignored -> new LinkedHashSet<>()).add(dimPos.pos());
            }
        }

        Set<String> nextIds = new LinkedHashSet<>();

        for (Map.Entry<GroupKey, Set<ChunkPos>> entry : claimedGroups.entrySet()) {
            GroupKey groupKey = entry.getKey();
            Set<ChunkPos> chunks = Set.copyOf(entry.getValue());
            String id = claimTerritoryId(groupKey.teamKey(), groupKey.dimension());
            ClaimDeltaPayload.TeamMeta meta = metaLookup.apply(groupKey.teamKey());
            String teamName = meta != null && !meta.teamName().isEmpty() ? meta.teamName() : groupKey.teamKey();
            int colorRgb = (meta != null ? meta.colorRgb() : Team.defaultColorFor(teamName)) & 0xFFFFFF;
            String ownerName = meta != null ? meta.ownerName() : "";

            Component ownerLine = ownerName.isEmpty()
                ? Component.translatable("commands.bonded_peaks.claim.info.owner", teamName).withStyle(ChatFormatting.GRAY)
                : Component.translatable("commands.bonded_peaks.info.owner", ownerName).withStyle(ChatFormatting.GRAY);
            Component countLine = Component.translatable("tooltip.bonded_peaks.claim.chunk_count", chunks.size())
                .withStyle(ChatFormatting.GRAY);

            this.overlayApi.upsertTerritory(new ClaimTerritory(
                id,
                groupKey.dimension(),
                chunks,
                Component.literal(teamName),
                colorRgb,
                CLAIM_FILL_OPACITY,
                BorderStyle.ofTheme(colorRgb),
                List.of(ownerLine, countLine),
                CLAIM_Z_ORDER,
                true,
                true,
                true,
                true,
                false
            ));
            nextIds.add(id);
        }

        Component forceLoadTooltip = Component.translatable("tooltip.bonded_peaks.claim.forceloaded")
            .withStyle(ChatFormatting.GOLD);

        for (Map.Entry<GroupKey, Set<ChunkPos>> entry : forceLoadedGroups.entrySet()) {
            GroupKey groupKey = entry.getKey();
            Set<ChunkPos> chunks = Set.copyOf(entry.getValue());
            String id = forceLoadTerritoryId(groupKey.teamKey(), groupKey.dimension());

            this.overlayApi.upsertTerritory(new ClaimTerritory(
                id,
                groupKey.dimension(),
                chunks,
                Component.empty(),
                FORCE_LOAD_COLOR_RGB,
                FORCE_LOAD_FILL_OPACITY,
                FORCE_LOAD_BORDER,
                List.of(forceLoadTooltip),
                FORCE_LOAD_Z_ORDER,
                false,
                false,
                false,
                false,
                true
            ));
            nextIds.add(id);
        }

        for (String oldId : this.registeredIds) {
            if (!nextIds.contains(oldId)) {
                this.overlayApi.removeTerritory(oldId);
            }
        }
        this.registeredIds.clear();
        this.registeredIds.addAll(nextIds);
    }

    synchronized void clear() {
        for (String id : this.registeredIds) {
            this.overlayApi.removeTerritory(id);
        }
        this.registeredIds.clear();
    }

    private record GroupKey(String teamKey, ResourceKey<Level> dimension) {
    }

    private record ClaimTerritory(
        String territoryId,
        ResourceKey<Level> dimension,
        Set<ChunkPos> chunks,
        Component displayName,
        int themeColorRgb,
        float fillOpacity,
        BorderStyle borderStyle,
        List<Component> tooltip,
        int zOrder,
        boolean showMapLabel,
        boolean notifyBoundaryCrossing,
        boolean showInLocationBar,
        boolean showDisplayNameInTooltip,
        boolean hatched
    ) implements TerritoryGroup {
    }
}
