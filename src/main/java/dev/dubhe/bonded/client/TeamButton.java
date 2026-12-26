package dev.dubhe.bonded.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

final class TeamButton extends Button {
    private final @Nullable TeamIcon icon;
    private boolean selected;
    private Tone tone = Tone.DEFAULT;
    private boolean centered;

    TeamButton(int x, int y, int width, Component label, @Nullable TeamIcon icon, Runnable action) {
        this(x, y, width, 24, label, icon, action);
    }

    TeamButton(int x, int y, int width, int height, Component label, @Nullable TeamIcon icon, Runnable action) {
        super(x, y, width, height, label, button -> action.run(), DEFAULT_NARRATION);
        this.icon = icon;
        this.setTooltip(Tooltip.create(label));
    }

    TeamButton selected(boolean value) {
        this.selected = value;
        return this;
    }

    TeamButton danger() {
        this.tone = Tone.DANGER;
        return this;
    }

    TeamButton tone(Tone value) {
        this.tone = value;
        return this;
    }

    TeamButton centered() {
        this.centered = true;
        return this;
    }

    TeamButton tooltip(Component value) {
        this.setTooltip(Tooltip.create(value));
        return this;
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        boolean highlighted = this.isHoveredOrFocused();
        int border = highlighted ? 0xFFB2D7D5 : 0xFF354A55;
        int fill = switch (this.tone) {
            case ACCENT -> highlighted ? 0xFF356B64 : 0xFF28524D;
            case WARN -> highlighted ? 0xFF705C33 : 0xFF564728;
            case DANGER -> highlighted ? 0xFF71434A : 0xFF512F39;
            case DEFAULT -> this.selected ? 0xFF305954 : highlighted ? 0xFF3B565F : 0xFF22333F;
        };
        if (!this.active) {
            fill = switch (this.tone) {
                case ACCENT -> 0xFF1F3836;
                case WARN -> 0xFF383121;
                default -> 0xFF202931;
            };
        }
        graphics.fill(this.getX(), this.getY(), this.getRight(), this.getBottom(), border);
        graphics.fill(this.getX() + 1, this.getY() + 1, this.getRight() - 1, this.getBottom() - 1, fill);
        if (this.selected || this.tone == Tone.ACCENT) {
            graphics.fill(this.getX() + 1, this.getBottom() - 2, this.getRight() - 1, this.getBottom() - 1, 0xFF89C9B5);
        } else if (this.tone == Tone.WARN) {
            graphics.fill(this.getX() + 1, this.getBottom() - 2, this.getRight() - 1, this.getBottom() - 1, 0xFFE8BE6B);
        }
        int textX = this.getX() + 8;
        if (this.icon != null) {
            int iconSize = Math.min(16, this.height - 4);
            this.icon.draw(graphics, this.getX() + (this.width <= 24 ? (this.width - iconSize) / 2 : 5),
                this.getY() + (this.height - iconSize) / 2, iconSize);
            textX += iconSize + 3;
        }
        if (this.width > 28) {
            var font = Minecraft.getInstance().font;
            int textColor = this.active ? 0xFFF1F4F5 : 0xFF97A9B3;
            int textY = this.getY() + (this.height - font.lineHeight) / 2 + 1;
            graphics.enableScissor(textX, this.getY(), this.getRight() - 5, this.getBottom());
            if (this.centered && this.icon == null) {
                int labelWidth = font.width(this.getMessage());
                int centeredX = Math.max(this.getX() + 5, this.getX() + (this.width - labelWidth) / 2);
                graphics.text(font, this.getMessage(), centeredX, textY, textColor, false);
            } else {
                graphics.text(font, this.getMessage(), textX, textY, textColor, false);
            }
            graphics.disableScissor();
        }
    }

    enum Tone {
        DEFAULT, ACCENT, WARN, DANGER
    }
}
