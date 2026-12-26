package dev.dubhe.bonded.claim.network;

import dev.dubhe.bonded.BondedPeaks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Registers optional claim synchronization and action payloads under channel version {@code claim-1}. */
@EventBusSubscriber(modid = BondedPeaks.MOD_ID)
public final class ClaimPackets {
    private ClaimPackets() {
    }

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("claim-1").optional();
        registrar.playToServer(ClaimActionPayload.TYPE, ClaimActionPayload.CODEC, ClaimActionHandler::handle);
        registrar.playToClient(ClaimDeltaPayload.TYPE, ClaimDeltaPayload.CODEC,
            (payload, context) -> dev.dubhe.bonded.client.TeamClient.receive(payload, context));
        registrar.playToClient(ClaimQuotaPayload.TYPE, ClaimQuotaPayload.CODEC,
            (payload, context) -> dev.dubhe.bonded.client.TeamClient.receive(payload, context));
        registrar.playToClient(ClaimActionReplyPayload.TYPE, ClaimActionReplyPayload.CODEC,
            (payload, context) -> dev.dubhe.bonded.client.TeamClient.receive(payload, context));
    }
}
