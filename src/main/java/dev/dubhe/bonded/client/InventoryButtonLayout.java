package dev.dubhe.bonded.client;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;

import java.util.ArrayList;
import java.util.List;

/** 计算物品栏左上角快捷按钮的无碰撞槽位，与同规则模组共享横向排布约定。 */
public final class InventoryButtonLayout {
    public static final int ORIGIN_X = 4;
    public static final int ORIGIN_Y = 4;
    public static final int SIZE = 20;
    public static final int GAP = 4;
    public static final int STEP = SIZE + GAP;

    private InventoryButtonLayout() {
    }

    /** 屏幕控件矩形区域与可见状态。 */
    public record Bounds(int x, int y, int width, int height, boolean visible) {
        public Bounds(int x, int y, int width, int height) {
            this(x, y, width, height, true);
        }

        boolean intersects(int otherX, int otherY, int otherWidth, int otherHeight) {
            return this.x < otherX + otherWidth
                && this.x + this.width > otherX
                && this.y < otherY + otherHeight
                && this.y + this.height > otherY;
        }
    }

    /** 求解后的按钮左上角坐标。 */
    public record Position(int x, int y) {
    }

    static List<Bounds> collectWidgetBounds(List<? extends GuiEventListener> listeners) {
        List<Bounds> result = new ArrayList<>();
        for (GuiEventListener listener : listeners) {
            if (listener instanceof AbstractWidget widget) {
                result.add(new Bounds(widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight(), widget.isVisible()));
            }
        }
        return result;
    }

    /** 从 (4, 4) 起步按步长 24 向右查找首个空闲槽位，超出右边界后折行。 */
    public static Position findSlot(int screenWidth, int screenHeight, List<Bounds> widgets) {
        List<Bounds> obstacles = new ArrayList<>(widgets.size());
        for (Bounds bounds : widgets) {
            if (!isIgnoredObstacle(bounds, screenWidth, screenHeight)) {
                obstacles.add(bounds);
            }
        }

        int x = ORIGIN_X;
        int y = ORIGIN_Y;
        int maxY = Math.max(ORIGIN_Y, screenHeight - ORIGIN_Y - SIZE);
        while (y <= maxY) {
            if (!collides(x, y, obstacles)) {
                return new Position(x, y);
            }
            x += STEP;
            if (x + SIZE > screenWidth - ORIGIN_X) {
                x = ORIGIN_X;
                y += STEP;
            }
        }
        return new Position(ORIGIN_X, ORIGIN_Y);
    }

    private static boolean isIgnoredObstacle(Bounds bounds, int screenWidth, int screenHeight) {
        return !bounds.visible()
            || bounds.width() <= 0
            || bounds.height() <= 0
            || (bounds.width() >= screenWidth / 2 && bounds.height() >= screenHeight / 2);
    }

    private static boolean collides(int x, int y, List<Bounds> obstacles) {
        for (Bounds obstacle : obstacles) {
            if (obstacle.intersects(x, y, SIZE, SIZE)) {
                return true;
            }
        }
        return false;
    }
}
