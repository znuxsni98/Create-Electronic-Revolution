package com.minecart.create_electronic_revolution.gui.container.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;

/**
 * 画布右键快捷菜单浮层。
 */
final class TerminalContextMenuOverlay {

    static final int MENU_W = 92;
    private static final int ITEM_H = 16;

    record MenuItem(String label, Runnable action) {}

    private boolean open = false;
    private int menuX;
    private int menuY;
    private final List<MenuItem> items = new ArrayList<>();

    boolean isOpen() {
        return open;
    }

    void open(int sx, int sy, int maxRight, int maxBottom, List<MenuItem> entries) {
        this.items.clear();
        if (entries == null || entries.isEmpty()) {
            this.open = false;
            return;
        }
        this.items.addAll(entries);
        int menuH = this.items.size() * ITEM_H + 4;
        this.menuX = Math.min(sx, maxRight - MENU_W - 4);
        this.menuY = Math.min(sy, maxBottom - menuH - 4);
        this.open = true;
    }

    void close() {
        this.open = false;
        this.items.clear();
    }

    /**
     * 若右键菜单打开，则消费点击（点击菜单项执行回调，点击外部关闭菜单）。
     * 返回 true 表示事件已被消费，调用方应直接 return true。
     */
    boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!open) return false;
        int menuH = items.size() * ITEM_H + 4;
        if (button == 0 && mouseX >= menuX && mouseX <= menuX + MENU_W
                && mouseY >= menuY && mouseY <= menuY + menuH) {
            int idx = (int) ((mouseY - menuY - 2) / ITEM_H);
            if (idx >= 0 && idx < items.size()) {
                Runnable act = items.get(idx).action();
                close();
                act.run();
                return true;
            }
        }
        close();
        return button == 0;
    }

    boolean keyPressed(int keyCode) {
        if (open && keyCode == 256) {
            close();
            return true;
        }
        return false;
    }

    void render(GuiGraphics gui, Font font, int mouseX, int mouseY) {
        if (!open) return;
        int menuH = items.size() * ITEM_H + 4;
        gui.fill(menuX - 1, menuY - 1, menuX + MENU_W + 1, menuY + menuH + 1, ControlTerminalScreen.COL_WOOD_OUTER);
        gui.fill(menuX, menuY, menuX + MENU_W, menuY + menuH, ControlTerminalScreen.COL_WOOD_WELL);
        for (int i = 0; i < items.size(); i++) {
            int iy = menuY + 2 + i * ITEM_H;
            boolean hov = mouseX >= menuX && mouseX <= menuX + MENU_W
                    && mouseY >= iy && mouseY < iy + ITEM_H;
            if (hov) {
                gui.fill(menuX + 1, iy, menuX + MENU_W - 1, iy + ITEM_H - 1, ControlTerminalScreen.COL_BRASS_ACCENT);
            }
            gui.drawString(font, items.get(i).label(),
                    menuX + 6, iy + 4, hov ? 0xFF2B1C14 : 0xFFF2E6D0, false);
        }
    }
}
