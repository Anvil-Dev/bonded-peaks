package dev.dubhe.bonded.integration.jei;

import dev.dubhe.bonded.BondedPeaks;
import dev.dubhe.bonded.client.InventoryTeamButton;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/** 向 JEI 声明玩家物品栏中队伍快捷按钮的排除区域，避免与书签栏及物品列表重叠。 */
@JeiPlugin
public final class BondedPeaksJeiPlugin implements IModPlugin {
    private static final ResourceLocation PLUGIN_UID = BondedPeaks.id("jei_plugin");

    public BondedPeaksJeiPlugin() {
    }

    @Override
    public ResourceLocation getPluginUid() {
        return PLUGIN_UID;
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGuiContainerHandler(InventoryScreen.class, new InventoryButtonExclusionHandler<>());
        registration.addGuiContainerHandler(CreativeModeInventoryScreen.class, new InventoryButtonExclusionHandler<>());
    }

    private static final class InventoryButtonExclusionHandler<T extends AbstractContainerScreen<?>>
        implements IGuiContainerHandler<T> {
        @Override
        public List<Rect2i> getGuiExtraAreas(T containerScreen) {
            for (GuiEventListener listener : containerScreen.children()) {
                if (listener instanceof InventoryTeamButton button && button.visible) {
                    return List.of(new Rect2i(button.getX(), button.getY(), button.getWidth(), button.getHeight()));
                }
            }
            return List.of();
        }
    }
}
