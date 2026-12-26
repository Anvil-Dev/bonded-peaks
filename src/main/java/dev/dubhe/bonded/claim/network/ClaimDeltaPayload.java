package dev.dubhe.bonded.claim.network;

import dev.dubhe.bonded.BondedPeaks;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Delta or full snapshot of claimed chunks and owning team metadata. */
public record ClaimDeltaPayload(
    boolean fullReset,
    List<TeamMeta> teams,
    List<ChunkEntry> chunks
) implements CustomPacketPayload {
    public static final int MAX_CHUNKS_PER_PACKET = 4096;
    public static final int MAX_TEAMS = 4096;
    private static final int MAX_STRING_LENGTH = 128;

    public static final Type<ClaimDeltaPayload> TYPE =
        new Type<>(ResourceLocation.fromNamespaceAndPath(BondedPeaks.MOD_ID, "claim_delta"));

    public static final StreamCodec<FriendlyByteBuf, ClaimDeltaPayload> CODEC = StreamCodec.of(
        ClaimDeltaPayload::encode,
        ClaimDeltaPayload::decode
    );

    public ClaimDeltaPayload {
        teams = List.copyOf(teams);
        chunks = List.copyOf(chunks);
    }

    @Override
    public Type<ClaimDeltaPayload> type() {
        return TYPE;
    }

    /**
     * Splits a snapshot or delta into packets bounded by {@link #MAX_TEAMS} and {@link #MAX_CHUNKS_PER_PACKET}.
     * When {@code fullReset} is {@code true}, only the first packet carries {@code fullReset = true} and {@code teams}
     * (unless {@code teams} itself exceeds {@link #MAX_TEAMS}), so subsequent chunk batches append instead of wiping.
     */
    public static List<ClaimDeltaPayload> split(boolean fullReset, List<TeamMeta> teams, List<ChunkEntry> chunks) {
        Objects.requireNonNull(teams, "teams");
        Objects.requireNonNull(chunks, "chunks");
        if (teams.isEmpty() && chunks.isEmpty()) {
            return List.of(new ClaimDeltaPayload(fullReset, List.of(), List.of()));
        }

        List<ClaimDeltaPayload> packets = new ArrayList<>();
        if (teams.size() > MAX_TEAMS) {
            for (int offset = 0; offset < teams.size(); offset += MAX_TEAMS) {
                int end = Math.min(teams.size(), offset + MAX_TEAMS);
                packets.add(new ClaimDeltaPayload(offset == 0 && fullReset, teams.subList(offset, end), List.of()));
            }
            for (int offset = 0; offset < chunks.size(); offset += MAX_CHUNKS_PER_PACKET) {
                int end = Math.min(chunks.size(), offset + MAX_CHUNKS_PER_PACKET);
                packets.add(new ClaimDeltaPayload(false, List.of(), chunks.subList(offset, end)));
            }
            return List.copyOf(packets);
        }

        if (chunks.isEmpty()) {
            return List.of(new ClaimDeltaPayload(fullReset, teams, List.of()));
        }

        for (int offset = 0; offset < chunks.size(); offset += MAX_CHUNKS_PER_PACKET) {
            int end = Math.min(chunks.size(), offset + MAX_CHUNKS_PER_PACKET);
            boolean first = offset == 0;
            packets.add(new ClaimDeltaPayload(
                first && fullReset,
                first ? teams : List.of(),
                chunks.subList(offset, end)
            ));
        }
        return List.copyOf(packets);
    }

    private static void encode(FriendlyByteBuf buffer, ClaimDeltaPayload payload) {
        buffer.writeBoolean(payload.fullReset);
        buffer.writeVarInt(payload.teams.size());
        for (TeamMeta team : payload.teams) {
            buffer.writeUtf(team.teamKey, MAX_STRING_LENGTH);
            buffer.writeUtf(team.teamName, MAX_STRING_LENGTH);
            buffer.writeInt(team.colorRgb);
            buffer.writeUtf(team.ownerName, MAX_STRING_LENGTH);
        }
        buffer.writeVarInt(payload.chunks.size());
        for (ChunkEntry chunk : payload.chunks) {
            ResourceLocation.STREAM_CODEC.encode(buffer, chunk.dimensionId);
            buffer.writeInt(chunk.chunkX);
            buffer.writeInt(chunk.chunkZ);
            buffer.writeUtf(chunk.teamKey, MAX_STRING_LENGTH);
            buffer.writeBoolean(chunk.forceLoaded);
        }
    }

    private static ClaimDeltaPayload decode(FriendlyByteBuf buffer) {
        boolean fullReset = buffer.readBoolean();
        int teamCount = buffer.readVarInt();
        if (teamCount < 0 || teamCount > MAX_TEAMS) {
            throw new DecoderException("Claim delta team count out of bounds: " + teamCount);
        }
        List<TeamMeta> teams = new ArrayList<>(teamCount);
        for (int i = 0; i < teamCount; i++) {
            String teamKey = buffer.readUtf(MAX_STRING_LENGTH);
            String teamName = buffer.readUtf(MAX_STRING_LENGTH);
            int colorRgb = buffer.readInt();
            String ownerName = buffer.readUtf(MAX_STRING_LENGTH);
            teams.add(new TeamMeta(teamKey, teamName, colorRgb, ownerName));
        }

        int chunkCount = buffer.readVarInt();
        if (chunkCount < 0 || chunkCount > MAX_CHUNKS_PER_PACKET) {
            throw new DecoderException("Claim delta chunk count out of bounds: " + chunkCount);
        }
        List<ChunkEntry> chunks = new ArrayList<>(chunkCount);
        for (int i = 0; i < chunkCount; i++) {
            ResourceLocation dimensionId = ResourceLocation.STREAM_CODEC.decode(buffer);
            int chunkX = buffer.readInt();
            int chunkZ = buffer.readInt();
            String teamKey = buffer.readUtf(MAX_STRING_LENGTH);
            boolean forceLoaded = buffer.readBoolean();
            chunks.add(new ChunkEntry(dimensionId, chunkX, chunkZ, teamKey, forceLoaded));
        }
        return new ClaimDeltaPayload(fullReset, teams, chunks);
    }

    /** Display metadata for a team referenced by claimed chunks. */
    public record TeamMeta(String teamKey, String teamName, int colorRgb, String ownerName) {
        public TeamMeta {
            Objects.requireNonNull(teamKey, "teamKey");
            Objects.requireNonNull(teamName, "teamName");
            Objects.requireNonNull(ownerName, "ownerName");
            colorRgb = colorRgb & 0xFFFFFF;
        }
    }

    /** Claim state for one chunk; an empty {@code teamKey} marks the chunk as unclaimed. */
    public record ChunkEntry(ResourceLocation dimensionId, int chunkX, int chunkZ, String teamKey, boolean forceLoaded) {
        public ChunkEntry {
            Objects.requireNonNull(dimensionId, "dimensionId");
            Objects.requireNonNull(teamKey, "teamKey");
        }
    }
}
