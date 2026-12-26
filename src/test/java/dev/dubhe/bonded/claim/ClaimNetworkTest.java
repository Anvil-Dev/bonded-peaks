package dev.dubhe.bonded.claim;

import dev.dubhe.bonded.claim.network.ClaimActionPayload;
import dev.dubhe.bonded.claim.network.ClaimActionReplyPayload;
import dev.dubhe.bonded.claim.network.ClaimDeltaPayload;
import dev.dubhe.bonded.claim.network.ClaimQuotaPayload;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClaimNetworkTest {
    @Test
    void claimDeltaRoundTripsTeamsAndChunks() {
        ClaimDeltaPayload original = new ClaimDeltaPayload(
            true,
            List.of(new ClaimDeltaPayload.TeamMeta("alpha", "Alpha", 0xFF112233, "Alice")),
            List.of(
                new ClaimDeltaPayload.ChunkEntry(ResourceLocation.parse("minecraft:overworld"), 3, -5, "alpha", true),
                new ClaimDeltaPayload.ChunkEntry(ResourceLocation.parse("minecraft:the_nether"), 0, 1, "", false)
            )
        );
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            ClaimDeltaPayload.CODEC.encode(buffer, original);
            ClaimDeltaPayload decoded = ClaimDeltaPayload.CODEC.decode(buffer);
            assertEquals(original, decoded);
            assertEquals(0x112233, decoded.teams().getFirst().colorRgb());
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

    @Test
    void claimDeltaSplitCarriesFullResetAndTeamsOnlyOnFirstPacket() {
        List<ClaimDeltaPayload.TeamMeta> teams = List.of(
            new ClaimDeltaPayload.TeamMeta("alpha", "Alpha", 0x2ECC71, "Alice")
        );
        int totalChunks = ClaimDeltaPayload.MAX_CHUNKS_PER_PACKET + 50;
        List<ClaimDeltaPayload.ChunkEntry> chunks = new ArrayList<>(totalChunks);
        ResourceLocation overworld = ResourceLocation.parse("minecraft:overworld");
        for (int i = 0; i < totalChunks; i++) {
            chunks.add(new ClaimDeltaPayload.ChunkEntry(overworld, i, 0, "alpha", i % 2 == 0));
        }

        List<ClaimDeltaPayload> packets = ClaimDeltaPayload.split(true, teams, chunks);
        assertEquals(2, packets.size());
        assertTrue(packets.get(0).fullReset());
        assertEquals(teams, packets.get(0).teams());
        assertEquals(ClaimDeltaPayload.MAX_CHUNKS_PER_PACKET, packets.get(0).chunks().size());
        assertFalse(packets.get(1).fullReset());
        assertTrue(packets.get(1).teams().isEmpty());
        assertEquals(50, packets.get(1).chunks().size());

        List<ClaimDeltaPayload> emptyReset = ClaimDeltaPayload.split(true, teams, List.of());
        assertEquals(1, emptyReset.size());
        assertTrue(emptyReset.getFirst().fullReset());
        assertEquals(teams, emptyReset.getFirst().teams());
        assertTrue(emptyReset.getFirst().chunks().isEmpty());
    }

    @Test
    void claimDeltaDecodeRejectsOversizedAndNegativeCounts() {
        FriendlyByteBuf tooManyTeams = new FriendlyByteBuf(Unpooled.buffer());
        try {
            tooManyTeams.writeBoolean(true);
            tooManyTeams.writeVarInt(ClaimDeltaPayload.MAX_TEAMS + 1);
            assertThrows(DecoderException.class, () -> ClaimDeltaPayload.CODEC.decode(tooManyTeams));
        } finally {
            tooManyTeams.release();
        }

        FriendlyByteBuf negativeTeams = new FriendlyByteBuf(Unpooled.buffer());
        try {
            negativeTeams.writeBoolean(false);
            negativeTeams.writeVarInt(-1);
            assertThrows(DecoderException.class, () -> ClaimDeltaPayload.CODEC.decode(negativeTeams));
        } finally {
            negativeTeams.release();
        }

        FriendlyByteBuf tooManyChunks = new FriendlyByteBuf(Unpooled.buffer());
        try {
            tooManyChunks.writeBoolean(false);
            tooManyChunks.writeVarInt(0);
            tooManyChunks.writeVarInt(ClaimDeltaPayload.MAX_CHUNKS_PER_PACKET + 1);
            assertThrows(DecoderException.class, () -> ClaimDeltaPayload.CODEC.decode(tooManyChunks));
        } finally {
            tooManyChunks.release();
        }

        FriendlyByteBuf negativeChunks = new FriendlyByteBuf(Unpooled.buffer());
        try {
            negativeChunks.writeBoolean(false);
            negativeChunks.writeVarInt(0);
            negativeChunks.writeVarInt(-3);
            assertThrows(DecoderException.class, () -> ClaimDeltaPayload.CODEC.decode(negativeChunks));
        } finally {
            negativeChunks.release();
        }
    }

    @Test
    void claimQuotaRoundTrips() {
        ClaimQuotaPayload original = new ClaimQuotaPayload(
            true,
            true,
            "peaks",
            "Peaks",
            true,
            false,
            7,
            25,
            2,
            5
        );
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            ClaimQuotaPayload.CODEC.encode(buffer, original);
            ClaimQuotaPayload decoded = ClaimQuotaPayload.CODEC.decode(buffer);
            assertEquals(original, decoded);
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

    @Test
    void claimActionRoundTripsAndEnforcesMaxChunks() {
        UUID reqId = UUID.randomUUID();
        ClaimActionPayload original = new ClaimActionPayload(
            reqId,
            ClaimActionPayload.Action.FORCE_LOAD,
            Level.OVERWORLD,
            List.of(new ChunkPos(1, -2), new ChunkPos(10, 20))
        );
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            ClaimActionPayload.CODEC.encode(buffer, original);
            ClaimActionPayload decoded = ClaimActionPayload.CODEC.decode(buffer);
            assertEquals(original, decoded);
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }

        FriendlyByteBuf tooMany = new FriendlyByteBuf(Unpooled.buffer());
        try {
            tooMany.writeUUID(reqId);
            tooMany.writeVarInt(ClaimActionPayload.Action.CLAIM.ordinal());
            tooMany.writeResourceLocation(Level.OVERWORLD.location());
            tooMany.writeVarInt(ClaimActionPayload.MAX_CHUNKS + 1);
            assertThrows(DecoderException.class, () -> ClaimActionPayload.CODEC.decode(tooMany));
        } finally {
            tooMany.release();
        }

        FriendlyByteBuf negative = new FriendlyByteBuf(Unpooled.buffer());
        try {
            negative.writeUUID(reqId);
            negative.writeVarInt(ClaimActionPayload.Action.CLAIM.ordinal());
            negative.writeResourceLocation(Level.OVERWORLD.location());
            negative.writeVarInt(-1);
            assertThrows(DecoderException.class, () -> ClaimActionPayload.CODEC.decode(negative));
        } finally {
            negative.release();
        }

        FriendlyByteBuf badAction = new FriendlyByteBuf(Unpooled.buffer());
        try {
            badAction.writeUUID(reqId);
            badAction.writeVarInt(99);
            assertThrows(DecoderException.class, () -> ClaimActionPayload.CODEC.decode(badAction));
        } finally {
            badAction.release();
        }
    }

    @Test
    void claimActionReplyRoundTrips() {
        UUID reqId = UUID.randomUUID();
        ClaimActionReplyPayload original = new ClaimActionReplyPayload(
            reqId,
            true,
            4,
            Component.translatable("commands.bonded_peaks.claim.success", 4)
        );
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(
            Unpooled.buffer(),
            RegistryAccess.EMPTY,
            ConnectionType.NEOFORGE
        );
        try {
            ClaimActionReplyPayload.CODEC.encode(buffer, original);
            ClaimActionReplyPayload decoded = ClaimActionReplyPayload.CODEC.decode(buffer);
            assertEquals(original, decoded);
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }
}
