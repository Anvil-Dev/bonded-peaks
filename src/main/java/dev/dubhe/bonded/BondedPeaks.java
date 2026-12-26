package dev.dubhe.bonded;

import dev.anvilcraft.lib.v2.integration.IntegrationManager;
import dev.dubhe.bonded.claim.ChunkForceLoadManager;
import dev.dubhe.bonded.claim.ClaimManager;
import dev.dubhe.bonded.claim.ClaimProtectionHandler;
import dev.dubhe.bonded.claim.network.ClaimSyncService;
import dev.dubhe.bonded.command.BondedPeaksCommands;
import dev.dubhe.bonded.config.BondedPeaksConfigs;
import dev.dubhe.bonded.network.TeamRosterSync;
import dev.dubhe.bonded.team.TeamManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.Objects;

@Mod(BondedPeaks.MOD_ID)
@SuppressWarnings("resource")
public class BondedPeaks {
    public static final String MOD_ID = "bonded_peaks";

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    public BondedPeaks(IEventBus modEventBus, ModContainer modContainer) {
        Objects.requireNonNull(modEventBus, "modEventBus");
        Objects.requireNonNull(modContainer, "modContainer");
        BondedPeaksConfigs.register();
        modEventBus.addListener(ChunkForceLoadManager::registerTicketController);
        IntegrationManager integrations = new IntegrationManager(MOD_ID);
        integrations.compileContent();
        modEventBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> {
            integrations.loadAllIntegrations();
            if (FMLEnvironment.dist.isClient()) {
                integrations.loadAllClientIntegrations();
            }
        }));
        NeoForge.EVENT_BUS.addListener(BondedPeaks::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(BondedPeaks::onServerStarted);
        NeoForge.EVENT_BUS.addListener(BondedPeaks::onServerTick);
        NeoForge.EVENT_BUS.addListener(BondedPeaks::onPlayerLogin);
        NeoForge.EVENT_BUS.addListener(BondedPeaks::onPlayerLogout);
        NeoForge.EVENT_BUS.addListener(BondedPeaks::onServerStopped);
        ClaimProtectionHandler.register(NeoForge.EVENT_BUS);
    }

    private static void onRegisterCommands(RegisterCommandsEvent event) {
        BondedPeaksCommands.register(event.getDispatcher());
    }

    private static void onServerStarted(ServerStartedEvent event) {
        MinecraftServer server = event.getServer();
        ClaimManager.get(server);
        ClaimSyncService.attach(server);
        ChunkForceLoadManager.onServerStarted(server);
    }

    private static void onServerTick(ServerTickEvent.Post event) {
        ChunkForceLoadManager.onServerTick(event.getServer());
    }

    private static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            MinecraftServer server = player.level().getServer();
            TeamManager.get(server).onPlayerLogin(player);
            TeamRosterSync.sendTo(player);
            ClaimSyncService.sendFullTo(player);
            ChunkForceLoadManager.onPlayerLogin(player);
        }
    }

    private static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            MinecraftServer server = player.level().getServer();
            TeamManager.get(server).onPlayerLogout(player);
            ClaimManager.get(server).clearAdminBypass(player.getUUID());
            ChunkForceLoadManager.onPlayerLogout(player);
        }
    }

    private static void onServerStopped(ServerStoppedEvent event) {
        MinecraftServer server = event.getServer();
        ClaimSyncService.detach(server);
        ChunkForceLoadManager.unload(server);
        ClaimManager.unload(server);
        TeamManager.unload(server);
    }
}
