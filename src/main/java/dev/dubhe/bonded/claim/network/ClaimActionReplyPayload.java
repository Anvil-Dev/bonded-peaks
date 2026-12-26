package dev.dubhe.bonded.claim.network;

import dev.dubhe.bonded.BondedPeaks;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.Objects;
import java.util.UUID;

/** Server-to-client reply for a {@link ClaimActionPayload}. */
public record ClaimActionReplyPayload(
    UUID requestId,
    boolean success,
    int affectedCount,
    Component message
) implements CustomPacketPayload {
    public static final Type<ClaimActionReplyPayload> TYPE =
        new Type<>(ResourceLocation.fromNamespaceAndPath(BondedPeaks.MOD_ID, "claim_action_reply"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClaimActionReplyPayload> CODEC = StreamCodec.of(
        ClaimActionReplyPayload::encode,
        ClaimActionReplyPayload::decode
    );

    public ClaimActionReplyPayload {
        Objects.requireNonNull(requestId, "requestId");
        Objects.requireNonNull(message, "message");
    }

    @Override
    public Type<ClaimActionReplyPayload> type() {
        return TYPE;
    }

    private static void encode(RegistryFriendlyByteBuf buffer, ClaimActionReplyPayload payload) {
        buffer.writeUUID(payload.requestId);
        buffer.writeBoolean(payload.success);
        buffer.writeVarInt(payload.affectedCount);
        ComponentSerialization.STREAM_CODEC.encode(buffer, payload.message);
    }

    private static ClaimActionReplyPayload decode(RegistryFriendlyByteBuf buffer) {
        UUID requestId = buffer.readUUID();
        boolean success = buffer.readBoolean();
        int affectedCount = buffer.readVarInt();
        Component message = ComponentSerialization.STREAM_CODEC.decode(buffer);
        return new ClaimActionReplyPayload(requestId, success, affectedCount, message);
    }
}
