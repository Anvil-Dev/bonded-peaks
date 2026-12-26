package dev.dubhe.bonded.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.dubhe.bonded.BondedPeaks;
import dev.dubhe.bonded.claim.client.ClientClaimState;
import dev.dubhe.bonded.claim.network.ClaimActionReplyPayload;
import dev.dubhe.bonded.claim.network.ClaimDeltaPayload;
import dev.dubhe.bonded.claim.network.ClaimQuotaPayload;
import dev.dubhe.bonded.network.TeamAction;
import dev.dubhe.bonded.network.TeamPackets;
import dev.dubhe.bonded.network.TeamReply;
import dev.dubhe.bonded.network.TeamSnapshot;
import dev.dubhe.bonded.network.TeamRoster;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** 注册客户端界面入口，并将服务端反馈交给当前队伍界面。 */
@EventBusSubscriber(modid = BondedPeaks.MOD_ID, value = Dist.CLIENT)
public final class TeamClient {
    private static final KeyMapping.Category CATEGORY = new KeyMapping.Category(
        Identifier.fromNamespaceAndPath(BondedPeaks.MOD_ID, "team"));
    private static final KeyMapping OPEN = new KeyMapping("key.bonded_peaks.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, CATEGORY);
    private static final List<Component> MESSAGES = new ArrayList<>();
    private static String chatTeam = "";
    private static @Nullable Runnable claimMapOpener;

    private TeamClient() {
    }

    public static void registerClaimMapOpener(Runnable opener) {
        claimMapOpener = Objects.requireNonNull(opener, "opener");
    }

    static boolean hasClaimMapOpener() {
        return claimMapOpener != null;
    }

    static void openClaimMap() {
        Runnable opener = claimMapOpener;
        if (opener != null) {
            opener.run();
        }
    }

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.registerCategory(CATEGORY);
        event.register(OPEN);
    }

    @SubscribeEvent
    public static void registerPayloads(RegisterClientPayloadHandlersEvent event) {
        event.register(TeamRoster.TYPE, (roster, context) -> ClientTeamRoster.update(roster));
        event.register(TeamSnapshot.TYPE, (snapshot, context) -> {
            if (!chatTeam.equals(snapshot.name())) {
                MESSAGES.clear();
                chatTeam = snapshot.name();
            }
            if (Minecraft.getInstance().gui.screen() instanceof TeamScreen screen) {
                screen.receive(snapshot);
            } else if (Minecraft.getInstance().gui.screen() instanceof TeamFormScreen form) {
                form.parent.receive(snapshot);
            }
        });
        event.register(TeamReply.TYPE, (reply, context) -> {
            if (Minecraft.getInstance().gui.screen() instanceof TeamScreen screen) {
                screen.reply(reply);
            } else if (Minecraft.getInstance().gui.screen() instanceof TeamFormScreen form) {
                form.reply(reply);
            }
        });
        event.register(ClaimDeltaPayload.TYPE, (payload, context) -> ClientClaimState.applyDelta(payload));
        event.register(ClaimQuotaPayload.TYPE, (payload, context) -> ClientClaimState.applyQuota(payload));
        event.register(ClaimActionReplyPayload.TYPE, (payload, context) -> ClientClaimState.applyReply(payload));
    }

    @SubscribeEvent
    public static void registerCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(LiteralArgumentBuilder.<net.minecraft.commands.CommandSourceStack>literal("bpui")
            .executes(context -> {
                Minecraft.getInstance().schedule(TeamClient::open);
                return 1;
            }));
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        while (OPEN.consumeClick()) {
            if (Minecraft.getInstance().gui.screen() == null) {
                open();
            }
        }
    }

    static void open() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            minecraft.gui.setScreen(new TeamScreen());
        }
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientTeamRoster.update(TeamRoster.EMPTY);
        ClientClaimState.clear();
        MESSAGES.clear();
        chatTeam = "";
    }

    @SubscribeEvent
    public static void message(ClientChatReceivedEvent.System event) {
        if (!(event.getMessage().getContents() instanceof TranslatableContents contents)) {
            return;
        }
        String key = contents.getKey();
        if (!key.startsWith("commands.bonded_peaks.")) {
            return;
        }
        if (key.equals("commands.bonded_peaks.chat.format")) {
            Object[] arguments = contents.getArgs();
            if (arguments.length > 0 && arguments[0] instanceof String name) {
                if (!chatTeam.equals(name)) {
                    MESSAGES.clear();
                    chatTeam = name;
                }
                MESSAGES.add(event.getMessage().copy());
                if (MESSAGES.size() > 100) {
                    MESSAGES.removeFirst();
                }
                if (Minecraft.getInstance().gui.screen() instanceof TeamScreen screen) {
                    screen.chatReceived(event.getMessage());
                } else if (Minecraft.getInstance().gui.screen() instanceof TeamFormScreen form) {
                    form.parent.chatReceived(event.getMessage());
                }
            }
        }
    }

    static List<Component> messages() {
        return List.copyOf(MESSAGES);
    }

    static boolean supported() {
        var connection = Minecraft.getInstance().getConnection();
        return connection != null && connection.hasChannel(TeamPackets.Request.TYPE) && connection.hasChannel(TeamAction.TYPE);
    }

    static void refresh() {
        if (supported()) {
            ClientPacketDistributor.sendToServer(new TeamPackets.Request());
        }
    }
}
