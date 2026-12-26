package dev.dubhe.bonded.integration;

import dev.dubhe.bonded.BondedPeaks;
import dev.dubhe.bonded.claim.client.ClientClaimState;
import dev.dubhe.bonded.claim.network.ClaimActionPayload;
import dev.dubhe.bonded.claim.network.ClaimQuotaPayload;
import dev.dubhe.bonded.team.TeamManager;
import dev.dubhe.map.api.map.WorldMapChunkClaimProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Provides Bonded Peaks chunk-claiming state and actions to the Aleeve Atlas world map Claim Mode. */
final class BondedClaimMapProvider implements WorldMapChunkClaimProvider {
    static final int PREVIEW_CLAIM_UNCLAIMED = 0x662ECC71;
    static final int PREVIEW_CLAIM_OWN = 0x552980B9;
    static final int PREVIEW_CLAIM_OTHER = 0x66E74C3C;
    static final int PREVIEW_UNCLAIM_ALLOWED = 0x66F39C12;
    static final int PREVIEW_FORCE_LOAD_ALLOWED = 0x66FFD166;
    static final int PREVIEW_FORCE_LOAD_ALREADY = 0x55B89B4D;
    static final int PREVIEW_FORCE_LOAD_OTHER = 0x66E74C3C;
    static final int PREVIEW_UNFORCE_LOAD_ALLOWED = 0x66E67E22;
    static final int PREVIEW_DISABLED = 0x447F8C8D;

    @Override
    public String id() {
        return BondedPeaks.MOD_ID;
    }

    @Override
    public boolean available() {
        return ClientClaimState.supported() && ClientClaimState.quota().claimingEnabled();
    }

    @Override
    public Component buttonLabel() {
        return Component.translatable("screen.bonded_peaks.claim_mode");
    }

    @Override
    public List<Component> statusLines(ResourceKey<Level> dimension) {
        return statusLines(ClientClaimState.quota());
    }

    static List<Component> statusLines(ClaimQuotaPayload quota) {
        List<Component> lines = new ArrayList<>();
        if (quota.ownTeamKey().isEmpty()) {
            lines.add(Component.translatable("commands.bonded_peaks.claim.no_team").withStyle(ChatFormatting.YELLOW));
        } else {
            String teamName = quota.ownTeamName().isEmpty() ? quota.ownTeamKey() : quota.ownTeamName();
            lines.add(Component.translatable("screen.bonded_peaks.team_name", teamName).withStyle(ChatFormatting.AQUA));
            lines.add(Component.translatable("commands.bonded_peaks.info.claims", quota.claimedCount(), quota.maxClaims())
                .withStyle(ChatFormatting.WHITE));
            if (quota.forceLoadingEnabled()) {
                lines.add(Component.translatable(
                    "commands.bonded_peaks.info.forceloads",
                    quota.forceLoadedCount(),
                    quota.maxForceLoads()
                ).withStyle(ChatFormatting.GOLD));
            }
            if (!quota.canClaim()) {
                lines.add(Component.translatable("commands.bonded_peaks.claim.member_claim_disabled")
                    .withStyle(ChatFormatting.YELLOW));
            }
        }
        if (quota.adminBypass()) {
            lines.add(Component.translatable("commands.bonded_peaks.claim.admin.bypass.on").withStyle(ChatFormatting.RED));
        }
        return List.copyOf(lines);
    }

    @Override
    public Component helpText() {
        return Component.translatable("screen.bonded_peaks.claim_help");
    }

    @Override
    public int previewColorArgb(ResourceKey<Level> dimension, ChunkPos chunk, ClaimGesture gesture) {
        ClaimQuotaPayload quota = ClientClaimState.quota();
        ClientClaimState.ClientClaimEntry entry = ClientClaimState.claimAt(dimension, chunk);
        return previewColorArgb(entry, quota.ownTeamKey(), quota.adminBypass(), gesture);
    }

    static int previewColorArgb(
        ClientClaimState.@Nullable ClientClaimEntry entry,
        String ownTeamKey,
        boolean adminBypass,
        ClaimGesture gesture
    ) {
        String normalizedOwn = ownTeamKey.isEmpty() ? "" : TeamManager.normalizeKey(ownTeamKey);
        boolean isOwn = entry != null
            && !normalizedOwn.isEmpty()
            && TeamManager.normalizeKey(entry.teamKey()).equals(normalizedOwn);
        boolean isOther = entry != null && !isOwn;

        return switch (gesture) {
            case CLAIM -> {
                if (entry == null) {
                    yield PREVIEW_CLAIM_UNCLAIMED;
                }
                yield isOwn ? PREVIEW_CLAIM_OWN : PREVIEW_CLAIM_OTHER;
            }
            case UNCLAIM -> {
                if (isOwn || (isOther && adminBypass)) {
                    yield PREVIEW_UNCLAIM_ALLOWED;
                }
                yield PREVIEW_DISABLED;
            }
            case FORCE_LOAD -> {
                if (isOwn) {
                    yield entry.forceLoaded() ? PREVIEW_FORCE_LOAD_ALREADY : PREVIEW_FORCE_LOAD_ALLOWED;
                }
                yield isOther ? PREVIEW_FORCE_LOAD_OTHER : PREVIEW_DISABLED;
            }
            case UNFORCE_LOAD -> {
                if (isOwn && entry.forceLoaded()) {
                    yield PREVIEW_UNFORCE_LOAD_ALLOWED;
                }
                yield PREVIEW_DISABLED;
            }
        };
    }

    @Override
    public void submit(ResourceKey<Level> dimension, Set<ChunkPos> chunks, ClaimGesture gesture) {
        ClientClaimState.sendAction(toPayloadAction(gesture), dimension, chunks);
    }

    static ClaimActionPayload.Action toPayloadAction(ClaimGesture gesture) {
        return switch (gesture) {
            case CLAIM -> ClaimActionPayload.Action.CLAIM;
            case UNCLAIM -> ClaimActionPayload.Action.UNCLAIM;
            case FORCE_LOAD -> ClaimActionPayload.Action.FORCE_LOAD;
            case UNFORCE_LOAD -> ClaimActionPayload.Action.UNFORCE_LOAD;
        };
    }

    @Override
    public @Nullable Component lastFeedback() {
        return ClientClaimState.lastFeedback();
    }
}
