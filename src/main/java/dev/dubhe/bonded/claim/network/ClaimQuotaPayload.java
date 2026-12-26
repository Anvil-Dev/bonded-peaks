package dev.dubhe.bonded.claim.network;

import dev.dubhe.bonded.BondedPeaks;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.Objects;

/** Per-player claim capability and quota snapshot synced from server to client. */
public record ClaimQuotaPayload(
    boolean claimingEnabled,
    boolean forceLoadingEnabled,
    String ownTeamKey,
    String ownTeamName,
    boolean canClaim,
    boolean adminBypass,
    int claimedCount,
    int maxClaims,
    int forceLoadedCount,
    int maxForceLoads
) implements CustomPacketPayload {
    public static final ClaimQuotaPayload EMPTY = new ClaimQuotaPayload(false, false, "", "", false, false, 0, 0, 0, 0);
    private static final int MAX_STRING_LENGTH = 128;

    public static final Type<ClaimQuotaPayload> TYPE =
        new Type<>(ResourceLocation.fromNamespaceAndPath(BondedPeaks.MOD_ID, "claim_quota"));

    public static final StreamCodec<FriendlyByteBuf, ClaimQuotaPayload> CODEC = StreamCodec.of(
        ClaimQuotaPayload::encode,
        ClaimQuotaPayload::decode
    );

    public ClaimQuotaPayload {
        Objects.requireNonNull(ownTeamKey, "ownTeamKey");
        Objects.requireNonNull(ownTeamName, "ownTeamName");
    }

    @Override
    public Type<ClaimQuotaPayload> type() {
        return TYPE;
    }

    private static void encode(FriendlyByteBuf buffer, ClaimQuotaPayload payload) {
        buffer.writeBoolean(payload.claimingEnabled);
        buffer.writeBoolean(payload.forceLoadingEnabled);
        buffer.writeUtf(payload.ownTeamKey, MAX_STRING_LENGTH);
        buffer.writeUtf(payload.ownTeamName, MAX_STRING_LENGTH);
        buffer.writeBoolean(payload.canClaim);
        buffer.writeBoolean(payload.adminBypass);
        buffer.writeVarInt(payload.claimedCount);
        buffer.writeVarInt(payload.maxClaims);
        buffer.writeVarInt(payload.forceLoadedCount);
        buffer.writeVarInt(payload.maxForceLoads);
    }

    private static ClaimQuotaPayload decode(FriendlyByteBuf buffer) {
        return new ClaimQuotaPayload(
            buffer.readBoolean(),
            buffer.readBoolean(),
            buffer.readUtf(MAX_STRING_LENGTH),
            buffer.readUtf(MAX_STRING_LENGTH),
            buffer.readBoolean(),
            buffer.readBoolean(),
            buffer.readVarInt(),
            buffer.readVarInt(),
            buffer.readVarInt(),
            buffer.readVarInt()
        );
    }
}
