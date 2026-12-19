package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.gui.widget.CreateStyleButton;

import com.minecart.create_electronic_revolution.computer.graph.GraphNode;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.function.IntConsumer;

/**
 * 封装尺寸调整确认弹窗（当缩小范围会导致内部节点位置移动时弹出）。
 */
final class TerminalScopeConfirmOverlay {

    private static final int PANEL_W = 236;
    private static final int PANEL_H = 92;

    private int pendingTier = -1;
    private int affectedCount = 0;
    private int leftPos;
    private int topPos;
    private int imageWidth;
    private int imageHeight;

    private CreateStyleButton yesBtn;
    private CreateStyleButton noBtn;

    void init(int leftPos, int topPos, int imageWidth, int imageHeight, IntConsumer onConfirm) {
        this.leftPos = leftPos;
        this.topPos = topPos;
        this.imageWidth = imageWidth;
        this.imageHeight = imageHeight;

        int cx = leftPos + (imageWidth - PANEL_W) / 2;
        int cy = topPos + (imageHeight - PANEL_H) / 2;

        this.yesBtn = new CreateStyleButton(cx + 34, cy + 64, 76, 18, Component.literal("确认调整"), b -> {
            int tier = this.pendingTier;
            close();
            if (tier >= 0 && onConfirm != null) {
                onConfirm.accept(tier);
            }
        }, CreateStyleButton.Style.BRASS);

        this.noBtn = new CreateStyleButton(cx + 126, cy + 64, 76, 18, Component.literal("取消"), b -> close(),
                CreateStyleButton.Style.WOOD);
    }

    boolean isOpen() {
        return pendingTier >= 0;
    }

    void open(int tier, int affectedCount) {
        this.pendingTier = tier;
        this.affectedCount = affectedCount;
    }

    void close() {
        this.pendingTier = -1;
        this.affectedCount = 0;
    }

    boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!isOpen()) return false;
        if (yesBtn.mouseClicked(mouseX, mouseY, button)
                || noBtn.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        return true;
    }

    boolean keyPressed(int keyCode) {
        if (!isOpen()) return false;
        if (keyCode == 256) {
            close();
        }
        return true;
    }

    void render(GuiGraphics gui, Font font, int mouseX, int mouseY, float partialTick) {
        if (!isOpen()) return;
        gui.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0x99000000);
        int cx = leftPos + (imageWidth - PANEL_W) / 2;
        int cy = topPos + (imageHeight - PANEL_H) / 2;

        gui.fill(cx - 2, cy - 2, cx + PANEL_W + 2, cy + PANEL_H + 2, ControlTerminalScreen.COL_WOOD_OUTER);
        gui.fill(cx - 1, cy - 1, cx + PANEL_W + 1, cy + PANEL_H + 1, ControlTerminalScreen.COL_BRASS_ACCENT);
        gui.fill(cx, cy, cx + PANEL_W, cy + PANEL_H, ControlTerminalScreen.COL_WOOD_PANEL);
        gui.fill(cx, cy, cx + PANEL_W, cy + 20, ControlTerminalScreen.COL_PARCHMENT_MID);
        gui.fill(cx, cy + 19, cx + PANEL_W, cy + 20, ControlTerminalScreen.COL_WOOD_OUTER);
        gui.drawString(font, "调整封装范围确认", cx + 10, cy + 6, 0xFF3A2618, false);

        String line1 = "切换为 [" + GraphNode.scopeTierLabel(pendingTier) + "] 范围将移动 " + affectedCount + " 个节点位置";
        gui.drawString(font, line1, cx + 12, cy + 30, 0xFFF2E6D0, false);
        gui.drawString(font, "超出边界的节点会被自动拉回框内，是否继续？", cx + 12, cy + 44, 0xFFD9CCB2, false);

        yesBtn.render(gui, mouseX, mouseY, partialTick);
        noBtn.render(gui, mouseX, mouseY, partialTick);
    }
}
