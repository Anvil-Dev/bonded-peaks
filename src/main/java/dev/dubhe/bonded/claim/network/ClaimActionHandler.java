package dev.dubhe.bonded.claim.network;

import com.mojang.logging.LogUtils;
import dev.dubhe.bonded.claim.ClaimManager;
import dev.dubhe.bonded.claim.ClaimOperationResult;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.slf4j.Logger;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/** Validates, rate-limits, and executes incoming {@link ClaimActionPayload} requests. */
public final class ClaimActionHandler {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final long MIN_INTERVAL_TICKS = 2L;
    private static final Map<ServerPlayer, Long> LAST_REQUEST_TICK =
        Collections.synchronizedMap(new WeakHashMap<>());

    private ClaimActionHandler() {
    }

    public static void handle(ClaimActionPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) {
            return;
        }
        if (player.connection != null && !player.connection.hasChannel(ClaimActionReplyPayload.TYPE)) {
            return;
        }

        MinecraftServer server = player.level().getServer();
        long tick = server.getTickCount();
        Long previous = LAST_REQUEST_TICK.get(player);
        if (previous != null && tick >= previous && tick - previous < MIN_INTERVAL_TICKS) {
            context.reply(new ClaimActionReplyPayload(
                payload.requestId(),
                false,
                0,
                Component.translatable("screen.bonded_peaks.busy")
            ));
            return;
        }
        LAST_REQUEST_TICK.put(player, tick);

        if (payload.chunks().size() > ClaimActionPayload.MAX_CHUNKS) {
            context.reply(new ClaimActionReplyPayload(
                payload.requestId(),
                false,
                0,
                Component.translatable("screen.bonded_peaks.invalid_action")
            ));
            return;
        }

        boolean requiresChunks = payload.action() != ClaimActionPayload.Action.UNCLAIM_ALL
            && payload.action() != ClaimActionPayload.Action.UNFORCE_LOAD_ALL;
        if (requiresChunks && payload.chunks().isEmpty()) {
            context.reply(new ClaimActionReplyPayload(
                payload.requestId(),
                false,
                0,
                Component.translatable("commands.bonded_peaks.claim.empty_selection")
            ));
            return;
        }

        ClaimManager claims = ClaimManager.get(server);
        ClaimOperationResult result;
        try {
            long now = System.currentTimeMillis();
            result = switch (payload.action()) {
                case CLAIM -> claims.claimChunks(
                    player.getUUID(),
                    payload.dimension(),
                    payload.chunks(),
                    player.chunkPosition(),
                    player.level().dimension(),
                    now
                );
                case UNCLAIM -> claims.unclaimChunks(player.getUUID(), payload.dimension(), payload.chunks());
                case FORCE_LOAD -> claims.forceLoadChunks(player.getUUID(), payload.dimension(), payload.chunks(), now);
                case UNFORCE_LOAD -> claims.unforceLoadChunks(player.getUUID(), payload.dimension(), payload.chunks());
                case UNCLAIM_ALL -> claims.unclaimAll(player.getUUID());
                case UNFORCE_LOAD_ALL -> claims.unforceLoadAll(player.getUUID());
            };
        } catch (RuntimeException exception) {
            LOGGER.error("Claim action {} failed for player {}", payload.action(), player.getUUID(), exception);
            context.reply(new ClaimActionReplyPayload(
                payload.requestId(),
                false,
                0,
                Component.translatable("command.failed")
            ));
            return;
        }

        context.reply(new ClaimActionReplyPayload(
            payload.requestId(),
            result.isSuccess(),
            result.affectedCount(),
            formatResultMessage(payload.action(), result)
        ));
    }

    public static Component formatResultMessage(ClaimActionPayload.Action action, ClaimOperationResult result) {
        if (!result.isSuccess()) {
            return Component.translatable(result.failureKey(), result.failureArgs());
        }
        String baseKey = switch (action) {
            case CLAIM -> "commands.bonded_peaks.claim.success";
            case UNCLAIM -> "commands.bonded_peaks.unclaim.success";
            case FORCE_LOAD -> "commands.bonded_peaks.forceload.success";
            case UNFORCE_LOAD -> "commands.bonded_peaks.unforceload.success";
            case UNCLAIM_ALL -> "commands.bonded_peaks.unclaim.all.success";
            case UNFORCE_LOAD_ALL -> "commands.bonded_peaks.unforceload.all.success";
        };
        if (result.skippedCount() > 0
            && action != ClaimActionPayload.Action.UNCLAIM_ALL
            && action != ClaimActionPayload.Action.UNFORCE_LOAD_ALL) {
            return Component.translatable(baseKey + "_partial", result.affectedCount(), result.skippedCount());
        }
        return Component.translatable(baseKey, result.affectedCount());
    }
}
