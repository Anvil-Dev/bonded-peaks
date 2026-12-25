package dev.dubhe.bonded;

import dev.anvilcraft.lib.v2.integration.IntegrationManager;
import dev.dubhe.bonded.command.BondedPeaksCommands;
import dev.dubhe.bonded.network.TeamRosterSync;
import dev.dubhe.bonded.team.TeamManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import java.util.Objects;

@Mod(BondedPeaks.MOD_ID)
@SuppressWarnings("resource")
public class BondedPeaks {
    public static final String MOD_ID = "bonded_peaks";

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    public BondedPeaks(IEventBus modEventBus, ModContainer modContainer) {
        Objects.requireNonNull(modEventBus, "modEventBus");
        Objects.requireNonNull(modContainer, "modContainer");
        IntegrationManager integrations = new IntegrationManager(MOD_ID);
        integrations.compileContent();
        modEventBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> {
            integrations.loadAllIntegrations();
            if (FMLEnvironment.getDist().isClient()) {
                integrations.loadAllClientIntegrations();
            }
        }));
        NeoForge.EVENT_BUS.addListener(BondedPeaks::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(BondedPeaks::onPlayerLogin);
        NeoForge.EVENT_BUS.addListener(BondedPeaks::onPlayerLogout);
        NeoForge.EVENT_BUS.addListener(BondedPeaks::onServerStopped);
    }

    private static void onRegisterCommands(RegisterCommandsEvent event) {
        BondedPeaksCommands.register(event.getDispatcher());
    }

    private static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        ServerPlayer player = event.getEntity();
        TeamManager.get(player.level().getServer()).onPlayerLogin(player);
        TeamRosterSync.sendTo(player);
    }

    private static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ServerPlayer player = event.getEntity();
        TeamManager.get(player.level().getServer()).onPlayerLogout(player);
    }

    private static void onServerStopped(ServerStoppedEvent event) {
        TeamManager.unload(event.getServer());
    }
}
