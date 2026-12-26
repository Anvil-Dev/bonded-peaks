package dev.dubhe.bonded.client;

import dev.dubhe.bonded.BondedPeaks;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** 玩家物品栏左上角的山河同契快捷入口按钮，使用解析 SDF 圆角背景与双通道 SDF 图标绘制。 */
public final class InventoryTeamButton extends Button {
    private static final ResourceLocation WHITE_TEXTURE = BondedPeaks.id("textures/gui/white.png");
    private static final ResourceLocation ICON_SDF_TEXTURE = BondedPeaks.id("textures/gui/inventory_team_icon_sdf.png");
    private static final int ICON_TEXTURE_SIZE = 128;
    private static final int ICON_PADDING = 2;

    InventoryTeamButton(int x, int y, OnPress onPress) {
        super(
            x,
            y,
            InventoryButtonLayout.SIZE,
            InventoryButtonLayout.SIZE,
            Component.translatable("screen.bonded_peaks.inventory_button"),
            onPress,
            DEFAULT_NARRATION
        );
        this.setTooltip(Tooltip.create(this.getMessage()));
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        boolean hovered = this.isHovered() || this.isFocused();
        int bgColor;
        int iconColor;
        if (!this.active) {
            bgColor = 0xA016181E;
            iconColor = 0x809098A4;
        } else if (hovered) {
            bgColor = 0xE42D3440;
            iconColor = 0xFFFFFFFF;
        } else {
            bgColor = 0xCC181C24;
            iconColor = 0xFFE4E8F0;
        }

        BondedRenderPipelines.blit(
            graphics,
            BondedRenderPipelines.INVENTORY_BUTTON_BG,
            WHITE_TEXTURE,
            this.getX(),
            this.getY(),
            0.0F,
            0.0F,
            this.getWidth(),
            this.getHeight(),
            2,
            2,
            2,
            2,
            bgColor
        );

        int iconSize = Math.max(1, this.getWidth() - ICON_PADDING * 2);
        BondedRenderPipelines.blit(
            graphics,
            BondedRenderPipelines.INVENTORY_ICON_SDF,
            ICON_SDF_TEXTURE,
            this.getX() + ICON_PADDING,
            this.getY() + ICON_PADDING,
            0.0F,
            0.0F,
            iconSize,
            iconSize,
            ICON_TEXTURE_SIZE,
            ICON_TEXTURE_SIZE,
            ICON_TEXTURE_SIZE,
            ICON_TEXTURE_SIZE,
            iconColor
        );
    }
}
