package com.minecart.create_electronic_revolution.gui.container.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 画布右键快捷菜单浮层（支持二级折叠子菜单）。
 */
final class TerminalContextMenuOverlay {

    static final int MENU_W = 112;
    private static final int ITEM_H = 16;

    static final class MenuItem {
        private final String label;
        private final Runnable action;
        private final List<MenuItem> children;

        MenuItem(String label, Runnable action) {
            this.label = label;
            this.action = action;
            this.children = null;
        }

        private MenuItem(String label, List<MenuItem> children) {
            this.label = label;
            this.action = null;
            this.children = children != null ? List.copyOf(children) : Collections.emptyList();
        }

        static MenuItem submenu(String label, List<MenuItem> children) {
            return new MenuItem(label, children);
        }

        String label() {
            return label;
        }

        Runnable action() {
            return action;
        }

        boolean hasChildren() {
            return children != null && !children.isEmpty();
        }

        List<MenuItem> children() {
            return children == null ? Collections.emptyList() : children;
        }
    }

    private boolean open = false;
    private int menuX;
    private int menuY;
    private int maxRight;
    private int maxBottom;
    private final List<MenuItem> items = new ArrayList<>();
    private int openSubmenuIndex = -1;

    boolean isOpen() {
        return open;
    }

    void open(int sx, int sy, int maxRight, int maxBottom, List<MenuItem> entries) {
        this.items.clear();
        this.openSubmenuIndex = -1;
        this.maxRight = maxRight;
        this.maxBottom = maxBottom;
        if (entries == null || entries.isEmpty()) {
            this.open = false;
            return;
        }
        this.items.addAll(entries);
        int menuH = this.items.size() * ITEM_H + 4;
        this.menuX = Math.max(4, Math.min(sx, maxRight - MENU_W - 4));
        this.menuY = Math.max(4, Math.min(sy, maxBottom - menuH - 4));
        this.open = true;
    }

    void close() {
        this.open = false;
        this.openSubmenuIndex = -1;
        this.items.clear();
    }

    private int[] computeSubmenuRect(int parentIndex) {
        if (parentIndex < 0 || parentIndex >= items.size()) return null;
        MenuItem parent = items.get(parentIndex);
        if (!parent.hasChildren()) return null;
        int subW = MENU_W;
        int subH = parent.children().size() * ITEM_H + 4;
        int subX = menuX + MENU_W + 2;
        if (subX + subW > maxRight - 4) {
            subX = Math.max(4, menuX - subW - 2);
        }
        int subY = menuY + parentIndex * ITEM_H;
        subY = Math.max(4, Math.min(subY, maxBottom - subH - 4));
        return new int[]{subX, subY, subW, subH};
    }

    /**
     * 若右键菜单打开，则消费点击（点击菜单项执行回调，点击外部关闭菜单）。
     * 返回 true 表示事件已被消费，调用方应直接 return true。
     */
    boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!open) return false;
        // 优先检测已展开的二级子菜单
        if (openSubmenuIndex >= 0 && openSubmenuIndex < items.size()) {
            int[] rect = computeSubmenuRect(openSubmenuIndex);
            if (rect != null && button == 0
                    && mouseX >= rect[0] && mouseX <= rect[0] + rect[2]
                    && mouseY >= rect[1] && mouseY <= rect[1] + rect[3]) {
                List<MenuItem> children = items.get(openSubmenuIndex).children();
                int idx = (int) ((mouseY - rect[1] - 2) / ITEM_H);
                if (idx >= 0 && idx < children.size()) {
                    Runnable act = children.get(idx).action();
                    close();
                    if (act != null) act.run();
                    return true;
                }
            }
        }

        int menuH = items.size() * ITEM_H + 4;
        if (button == 0 && mouseX >= menuX && mouseX <= menuX + MENU_W
                && mouseY >= menuY && mouseY <= menuY + menuH) {
            int idx = (int) ((mouseY - menuY - 2) / ITEM_H);
            if (idx >= 0 && idx < items.size()) {
                MenuItem item = items.get(idx);
                if (item.hasChildren()) {
                    openSubmenuIndex = (openSubmenuIndex == idx) ? -1 : idx;
                    return true;
                }
                Runnable act = item.action();
                close();
                if (act != null) act.run();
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

        // 悬停到主菜单项时自动切换二级子菜单展开状态
        if (mouseX >= menuX && mouseX <= menuX + MENU_W && mouseY >= menuY && mouseY <= menuY + menuH) {
            int hoverIdx = (int) ((mouseY - menuY - 2) / ITEM_H);
            if (hoverIdx >= 0 && hoverIdx < items.size()) {
                if (items.get(hoverIdx).hasChildren()) {
                    openSubmenuIndex = hoverIdx;
                } else {
                    openSubmenuIndex = -1;
                }
            }
        }

        gui.fill(menuX - 1, menuY - 1, menuX + MENU_W + 1, menuY + menuH + 1, ControlTerminalScreen.COL_WOOD_OUTER);
        gui.fill(menuX, menuY, menuX + MENU_W, menuY + menuH, ControlTerminalScreen.COL_WOOD_WELL);
        for (int i = 0; i < items.size(); i++) {
            MenuItem item = items.get(i);
            int iy = menuY + 2 + i * ITEM_H;
            boolean hov = (mouseX >= menuX && mouseX <= menuX + MENU_W && mouseY >= iy && mouseY < iy + ITEM_H)
                    || (i == openSubmenuIndex && item.hasChildren());
            if (hov) {
                gui.fill(menuX + 1, iy, menuX + MENU_W - 1, iy + ITEM_H - 1, ControlTerminalScreen.COL_BRASS_ACCENT);
            }
            int textColor = hov ? 0xFF2B1C14 : 0xFFF2E6D0;
            gui.drawString(font, item.label(), menuX + 6, iy + 4, textColor, false);
            if (item.hasChildren()) {
                gui.drawString(font, "▶", menuX + MENU_W - 11, iy + 4, textColor, false);
            }
        }

        // 渲染展开的二级子菜单
        if (openSubmenuIndex >= 0 && openSubmenuIndex < items.size()) {
            int[] rect = computeSubmenuRect(openSubmenuIndex);
            if (rect != null) {
                int sx = rect[0], sy = rect[1], sw = rect[2], sh = rect[3];
                List<MenuItem> children = items.get(openSubmenuIndex).children();
                gui.fill(sx - 1, sy - 1, sx + sw + 1, sy + sh + 1, ControlTerminalScreen.COL_WOOD_OUTER);
                gui.fill(sx, sy, sx + sw, sy + sh, ControlTerminalScreen.COL_WOOD_WELL);
                for (int i = 0; i < children.size(); i++) {
                    int iy = sy + 2 + i * ITEM_H;
                    boolean hov = mouseX >= sx && mouseX <= sx + sw && mouseY >= iy && mouseY < iy + ITEM_H;
                    if (hov) {
                        gui.fill(sx + 1, iy, sx + sw - 1, iy + ITEM_H - 1, ControlTerminalScreen.COL_BRASS_ACCENT);
                    }
                    gui.drawString(font, children.get(i).label(), sx + 6, iy + 4, hov ? 0xFF2B1C14 : 0xFFF2E6D0, false);
                }
            }
        }
    }
}
