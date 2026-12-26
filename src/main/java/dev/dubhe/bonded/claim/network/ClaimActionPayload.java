package dev.dubhe.bonded.claim.network;

import dev.dubhe.bonded.BondedPeaks;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Client-to-server request to claim, unclaim, or toggle force-loading for chunks. */
public record ClaimActionPayload(
    UUID requestId,
    Action action,
    ResourceKey<Level> dimension,
    List<ChunkPos> chunks
) implements CustomPacketPayload {
    public static final int MAX_CHUNKS = 256;
    private static final Action[] ACTIONS = Action.values();
    private static final StreamCodec<io.netty.buffer.ByteBuf, ResourceKey<Level>> DIMENSION_CODEC =
        ResourceKey.streamCodec(Registries.DIMENSION);

    public static final Type<ClaimActionPayload> TYPE =
        new Type<>(ResourceLocation.fromNamespaceAndPath(BondedPeaks.MOD_ID, "claim_action"));

    public static final StreamCodec<FriendlyByteBuf, ClaimActionPayload> CODEC = StreamCodec.of(
        ClaimActionPayload::encode,
        ClaimActionPayload::decode
    );

    public ClaimActionPayload {
        Objects.requireNonNull(requestId, "requestId");
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(dimension, "dimension");
        chunks = List.copyOf(chunks);
    }

    @Override
    public Type<ClaimActionPayload> type() {
        return TYPE;
    }

    private static void encode(FriendlyByteBuf buffer, ClaimActionPayload payload) {
        buffer.writeUUID(payload.requestId);
        buffer.writeVarInt(payload.action.ordinal());
        DIMENSION_CODEC.encode(buffer, payload.dimension);
        buffer.writeVarInt(payload.chunks.size());
        for (ChunkPos chunk : payload.chunks) {
            buffer.writeInt(chunk.x);
            buffer.writeInt(chunk.z);
        }
    }

    private static ClaimActionPayload decode(FriendlyByteBuf buffer) {
        UUID requestId = buffer.readUUID();
        int actionOrdinal = buffer.readVarInt();
        if (actionOrdinal < 0 || actionOrdinal >= ACTIONS.length) {
            throw new DecoderException("Claim action ordinal out of bounds: " + actionOrdinal);
        }
        Action action = ACTIONS[actionOrdinal];
        ResourceKey<Level> dimension = DIMENSION_CODEC.decode(buffer);
        int count = buffer.readVarInt();
        if (count < 0 || count > MAX_CHUNKS) {
            throw new DecoderException("Claim action chunk count out of bounds: " + count);
        }
        List<ChunkPos> chunks = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            chunks.add(new ChunkPos(buffer.readInt(), buffer.readInt()));
        }
        return new ClaimActionPayload(requestId, action, dimension, chunks);
    }

    /** Supported claim mutation operations. */
    public enum Action {
        CLAIM,
        UNCLAIM,
        FORCE_LOAD,
        UNFORCE_LOAD,
        UNCLAIM_ALL,
        UNFORCE_LOAD_ALL
    }
}
