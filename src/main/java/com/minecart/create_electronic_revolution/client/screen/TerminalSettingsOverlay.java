package com.minecart.create_electronic_revolution.client.screen;

import com.minecart.create_electronic_revolution.Config;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * 控制终端编辑器设置弹窗（鼠标操作方式、常数拖入融合、重叠连线分色）。
 */
final class TerminalSettingsOverlay {

    private static final int PANEL_W = 250;
    private static final int PANEL_H = 124;

    private boolean open = false;
    private int leftPos;
    private int topPos;
    private int imageWidth;
    private int imageHeight;
    private Runnable onStateChanged = () -> {};

    private CreateStyleButton mouseBtn;
    private CreateStyleButton fuseBtn;
    private CreateStyleButton wireColorBtn;
    private CreateStyleButton closeBtn;

    void init(int leftPos, int topPos, int imageWidth, int imageHeight, Runnable onStateChanged) {
        this.leftPos = leftPos;
        this.topPos = topPos;
        this.imageWidth = imageWidth;
        this.imageHeight = imageHeight;
        this.onStateChanged = onStateChanged != null ? onStateChanged : () -> {};

        int sx = leftPos + (imageWidth - PANEL_W) / 2;
        int sy = topPos + (imageHeight - PANEL_H) / 2;

        this.mouseBtn = new CreateStyleButton(sx + 122, sy + 28, 114, 18, Component.empty(), b -> {
            if (Config.SPEC.isLoaded()) {
                Config.EDITOR_LEFT_DRAG_PANS.set(!Config.EDITOR_LEFT_DRAG_PANS.get());
                Config.SPEC.save();
            }
            refreshWidgets();
            this.onStateChanged.run();
        }, CreateStyleButton.Style.WOOD);

        this.fuseBtn = new CreateStyleButton(sx + 122, sy + 52, 114, 18, Component.empty(), b -> {
            if (Config.SPEC.isLoaded()) {
                Config.EDITOR_AUTO_FUSE_CONSTANT.set(!Config.EDITOR_AUTO_FUSE_CONSTANT.get());
                Config.SPEC.save();
            }
            refreshWidgets();
            this.onStateChanged.run();
        }, CreateStyleButton.Style.WOOD);

        this.wireColorBtn = new CreateStyleButton(sx + 122, sy + 76, 114, 18, Component.empty(), b -> {
            if (Config.SPEC.isLoaded()) {
                Config.EDITOR_OVERLAP_WIRE_COLOR.set(!Config.EDITOR_OVERLAP_WIRE_COLOR.get());
                Config.SPEC.save();
            }
            refreshWidgets();
            this.onStateChanged.run();
        }, CreateStyleButton.Style.WOOD);

        this.closeBtn = new CreateStyleButton(sx + 92, sy + 100, 66, 18, Component.literal("完成"), b -> {
            this.open = false;
            this.onStateChanged.run();
        }, CreateStyleButton.Style.BRASS);

        refreshWidgets();
    }

    boolean isOpen() {
        return open;
    }

    void open() {
        this.open = true;
        refreshWidgets();
    }

    void close() {
        this.open = false;
    }

    void toggle() {
        this.open = !this.open;
        if (this.open) {
            refreshWidgets();
        }
    }

    void refreshWidgets() {
        if (mouseBtn == null) return;
        boolean leftPan = !Config.SPEC.isLoaded() || Config.EDITOR_LEFT_DRAG_PANS.get();
        boolean autoFuse = !Config.SPEC.isLoaded() || Config.EDITOR_AUTO_FUSE_CONSTANT.get();
        boolean overlapColor = !Config.SPEC.isLoaded() || Config.EDITOR_OVERLAP_WIRE_COLOR.get();
        mouseBtn.setMessage(Component.literal(leftPan ? "左键移动 / 右键选择" : "左键选择 / 右键移动"));
        fuseBtn.setMessage(Component.literal(autoFuse ? "已开启" : "已关闭"));
        fuseBtn.setSelected(autoFuse);
        wireColorBtn.setMessage(Component.literal(overlapColor ? "已开启" : "已关闭"));
        wireColorBtn.setSelected(overlapColor);
    }

    boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!open) return false;
        if (mouseBtn.mouseClicked(mouseX, mouseY, button)
                || fuseBtn.mouseClicked(mouseX, mouseY, button)
                || wireColorBtn.mouseClicked(mouseX, mouseY, button)
                || closeBtn.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        int sx = leftPos + (imageWidth - PANEL_W) / 2;
        int sy = topPos + (imageHeight - PANEL_H) / 2;
        if (mouseX < sx || mouseX > sx + PANEL_W || mouseY < sy || mouseY > sy + PANEL_H) {
            open = false;
            onStateChanged.run();
        }
        return true;
    }

    boolean keyPressed(int keyCode) {
        if (!open) return false;
        if (keyCode == 256) {
            open = false;
            onStateChanged.run();
            return true;
        }
        return false;
    }

    void render(GuiGraphics gui, Font font, int mouseX, int mouseY, float partialTick) {
        if (!open) return;
        gui.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0x88000000);
        int sx = leftPos + (imageWidth - PANEL_W) / 2;
        int sy = topPos + (imageHeight - PANEL_H) / 2;

        gui.fill(sx - 2, sy - 2, sx + PANEL_W + 2, sy + PANEL_H + 2, ControlTerminalScreen.COL_WOOD_OUTER);
        gui.fill(sx - 1, sy - 1, sx + PANEL_W + 1, sy + PANEL_H + 1, ControlTerminalScreen.COL_WOOD_LIGHT);
        gui.fill(sx, sy, sx + PANEL_W, sy + PANEL_H, ControlTerminalScreen.COL_WOOD_PANEL);
        gui.fill(sx, sy, sx + PANEL_W, sy + 20, ControlTerminalScreen.COL_PARCHMENT_MID);
        gui.fill(sx, sy + 19, sx + PANEL_W, sy + 20, ControlTerminalScreen.COL_WOOD_OUTER);
        gui.drawString(font, "控制终端编辑器设置", sx + 10, sy + 6, 0xFF3A2618, false);

        gui.drawString(font, "鼠标操作方式:", sx + 12, sy + 33, 0xFFF2E6D0, false);
        gui.drawString(font, "常数拖入融合:", sx + 12, sy + 57, 0xFFF2E6D0, false);
        gui.drawString(font, "重叠连线分色:", sx + 12, sy + 81, 0xFFF2E6D0, false);

        mouseBtn.render(gui, mouseX, mouseY, partialTick);
        fuseBtn.render(gui, mouseX, mouseY, partialTick);
        wireColorBtn.render(gui, mouseX, mouseY, partialTick);
        closeBtn.render(gui, mouseX, mouseY, partialTick);
    }
}
