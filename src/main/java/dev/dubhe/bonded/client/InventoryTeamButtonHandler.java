package dev.dubhe.bonded.client;

import dev.dubhe.bonded.BondedPeaks;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** 在玩家生存与创造物品栏中注入队伍快捷按钮，并拦截按钮点击防止被容器界面当作界面外丢弃物品。 */
@EventBusSubscriber(modid = BondedPeaks.MOD_ID, value = Dist.CLIENT)
public final class InventoryTeamButtonHandler {
    private InventoryTeamButtonHandler() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        Screen screen = event.getScreen();
        if (!(screen instanceof AbstractContainerScreen<?> containerScreen) || !isSupportedScreen(screen)) {
            return;
        }
        if (findButton(event.getListenersList()) != null) {
            return;
        }
        List<InventoryButtonLayout.Bounds> obstacles = InventoryButtonLayout.collectWidgetBounds(event.getListenersList());
        InventoryButtonLayout.Position position = InventoryButtonLayout.findSlot(screen.width, screen.height, obstacles);
        event.addListener(new InventoryTeamButton(position.x(), position.y(), button -> {
            containerScreen.onClose();
            TeamClient.open();
        }));
    }

    @SubscribeEvent
    public static void onMouseButtonPressed(ScreenEvent.MouseButtonPressed.Pre event) {
        Screen screen = event.getScreen();
        if (!isSupportedScreen(screen)) {
            return;
        }
        InventoryTeamButton button = findButton(screen.children());
        if (button != null && button.mouseClicked(event.getMouseX(), event.getMouseY(), event.getButton())) {
            event.setCanceled(true);
        }
    }

    private static boolean isSupportedScreen(Screen screen) {
        return screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen;
    }

    private static @Nullable InventoryTeamButton findButton(List<? extends GuiEventListener> listeners) {
        for (GuiEventListener listener : listeners) {
            if (listener instanceof InventoryTeamButton button) {
                return button;
            }
        }
        return null;
    }
}
