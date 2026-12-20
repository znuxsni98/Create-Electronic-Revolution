package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.gui.widget.CreateStyleButton;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.ControlConsoleBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.DisplayMonitorBlockEntity;
import com.minecart.create_electronic_revolution.network.ModMessages;
import com.minecart.create_electronic_revolution.network.packet.UpdateControlConsolePacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 模块化自定义控制台编辑器（类 AFN 面板）：
 * 左侧为 4×3 可视化面板槽位网格，右侧为当前槽位的组件类型、名称、频道、颜色与数值范围配置。
 */
public class ControlConsoleScreen extends Screen {

    private static final int PANEL_W = 348;
    private static final int PANEL_H = 246;

    private final ControlConsoleBlockEntity console;
    private String draftTitle;
    private final ControlConsoleBlockEntity.ConsoleWidget[] draftWidgets;
    private int selectedSlot;

    private int leftPos;
    private int topPos;

    private EditBox titleBox;
    private EditBox labelBox;
    private EditBox channelBox;
    private EditBox minValBox;
    private EditBox maxValBox;
    private EditBox stepBox;

    public ControlConsoleScreen(ControlConsoleBlockEntity console, int initialSlot) {
        super(Component.translatable("block.create_electronic_revolution.control_console"));
        this.console = console;
        this.draftTitle = console.getConsoleTitle();
        this.draftWidgets = console.copyWidgets();
        this.selectedSlot = Math.max(0, Math.min(ControlConsoleBlockEntity.SLOT_COUNT - 1, initialSlot));
    }

    public static void open(ControlConsoleBlockEntity console, int initialSlot) {
        Minecraft.getInstance().setScreen(new ControlConsoleScreen(console, initialSlot));
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - PANEL_W) / 2;
        this.topPos = (this.height - PANEL_H) / 2;
        refreshPanelWidgets();
    }

    private void saveCurrentSlotFields() {
        if (titleBox != null) {
            draftTitle = titleBox.getValue().trim();
        }
        ControlConsoleBlockEntity.ConsoleWidget w = draftWidgets[selectedSlot];
        if (labelBox != null) w.label = labelBox.getValue().trim();
        if (channelBox != null) w.channel = channelBox.getValue().trim();
        if (minValBox != null) {
            try {
                double v = Double.parseDouble(minValBox.getValue().trim());
                if (Double.isFinite(v)) w.minValue = v;
            } catch (NumberFormatException ignored) {}
        }
        if (maxValBox != null) {
            try {
                double v = Double.parseDouble(maxValBox.getValue().trim());
                if (Double.isFinite(v)) w.maxValue = v;
            } catch (NumberFormatException ignored) {}
        }
        if (stepBox != null) {
            try {
                double v = Double.parseDouble(stepBox.getValue().trim());
                if (Double.isFinite(v) && v > 0.0) w.step = v;
            } catch (NumberFormatException ignored) {}
        }
    }

    private void refreshPanelWidgets() {
        this.clearWidgets();
        int sx = leftPos;
        int sy = topPos;

        this.titleBox = new EditBox(this.font, sx + 56, sy + 25, 160, 16, Component.literal("控制台名称"));
        this.titleBox.setMaxLength(32);
        this.titleBox.setValue(draftTitle);
        this.addRenderableWidget(this.titleBox);

        // 左侧 4×3 可视化面板槽位网格
        int gridX = sx + 10;
        int gridY = sy + 52;
        int cellW = 40;
        int cellH = 44;
        for (int row = 0; row < ControlConsoleBlockEntity.ROWS; row++) {
            for (int col = 0; col < ControlConsoleBlockEntity.COLS; col++) {
                final int slotIdx = row * ControlConsoleBlockEntity.COLS + col;
                ControlConsoleBlockEntity.ConsoleWidget w = draftWidgets[slotIdx];
                String btnText = w.type == ControlConsoleBlockEntity.TYPE_NONE
                        ? ("+" + (slotIdx + 1))
                        : (w.label.isBlank() ? ControlConsoleBlockEntity.TYPE_NAMES[w.type] : w.label);
                if (btnText.length() > 4) btnText = btnText.substring(0, 4);
                CreateStyleButton slotBtn = new CreateStyleButton(
                        gridX + col * (cellW + 3), gridY + row * (cellH + 3),
                        cellW, cellH, Component.literal(btnText), b -> {
                    saveCurrentSlotFields();
                    selectedSlot = slotIdx;
                    refreshPanelWidgets();
                }, CreateStyleButton.Style.WOOD);
                slotBtn.setSelected(slotIdx == selectedSlot);
                this.addRenderableWidget(slotBtn);
            }
        }

        // 右侧属性配置区
        ControlConsoleBlockEntity.ConsoleWidget cur = draftWidgets[selectedSlot];
        int rx = sx + 188;

        this.addRenderableWidget(new CreateStyleButton(rx + 42, sy + 52, 108, 18,
                Component.literal(ControlConsoleBlockEntity.TYPE_NAMES[cur.type]), b -> {
            saveCurrentSlotFields();
            cur.type = (cur.type + 1) % ControlConsoleBlockEntity.TYPE_NAMES.length;
            if (cur.type == ControlConsoleBlockEntity.TYPE_DIAL && cur.maxValue <= 1.0) {
                cur.minValue = 0.0;
                cur.maxValue = 256.0;
                cur.step = 16.0;
            } else if ((cur.type == ControlConsoleBlockEntity.TYPE_BUTTON || cur.type == ControlConsoleBlockEntity.TYPE_LEVER)
                    && cur.maxValue == 0.0) {
                cur.minValue = 0.0;
                cur.maxValue = 1.0;
            }
            refreshPanelWidgets();
        }, CreateStyleButton.Style.WOOD));

        this.addRenderableWidget(new CreateStyleButton(rx + 42, sy + 74, 108, 18,
                Component.literal("颜色: " + ControlConsoleBlockEntity.COLOR_NAMES[cur.colorIndex]), b -> {
            saveCurrentSlotFields();
            cur.colorIndex = (cur.colorIndex + 1) % ControlConsoleBlockEntity.WIDGET_COLORS.length;
            refreshPanelWidgets();
        }, CreateStyleButton.Style.WOOD));

        this.labelBox = new EditBox(this.font, rx + 42, sy + 98, 108, 16, Component.literal("标签"));
        this.labelBox.setMaxLength(16);
        this.labelBox.setValue(cur.label);
        this.addRenderableWidget(this.labelBox);

        this.channelBox = new EditBox(this.font, rx + 42, sy + 120, 108, 16, Component.literal("频道"));
        this.channelBox.setMaxLength(40);
        this.channelBox.setValue(cur.channel);
        this.addRenderableWidget(this.channelBox);

        this.minValBox = new EditBox(this.font, rx + 42, sy + 142, 48, 16, Component.literal("最小值"));
        this.minValBox.setMaxLength(12);
        this.minValBox.setValue(DisplayMonitorBlockEntity.formatNum(cur.minValue));
        this.addRenderableWidget(this.minValBox);

        this.maxValBox = new EditBox(this.font, rx + 102, sy + 142, 48, 16, Component.literal("最大值"));
        this.maxValBox.setMaxLength(12);
        this.maxValBox.setValue(DisplayMonitorBlockEntity.formatNum(cur.maxValue));
        this.addRenderableWidget(this.maxValBox);

        this.stepBox = new EditBox(this.font, rx + 42, sy + 164, 108, 16, Component.literal("步长"));
        this.stepBox.setMaxLength(12);
        this.stepBox.setValue(DisplayMonitorBlockEntity.formatNum(cur.step));
        this.addRenderableWidget(this.stepBox);

        this.addRenderableWidget(new CreateStyleButton(rx + 42, sy + 186, 108, 18,
                Component.literal("清空当前槽位"), b -> {
            draftWidgets[selectedSlot] = new ControlConsoleBlockEntity.ConsoleWidget();
            refreshPanelWidgets();
        }, CreateStyleButton.Style.WOOD));

        this.addRenderableWidget(new CreateStyleButton(sx + PANEL_W - 146, sy + PANEL_H - 26, 64, 18,
                Component.literal("取消"), b -> this.onClose(), CreateStyleButton.Style.WOOD));
        this.addRenderableWidget(new CreateStyleButton(sx + PANEL_W - 76, sy + PANEL_H - 26, 66, 18,
                Component.literal("保存"), b -> {
            saveCurrentSlotFields();
            ModMessages.sendToServer(new UpdateControlConsolePacket(console.getBlockPos(), draftTitle, draftWidgets));
            this.onClose();
        }, CreateStyleButton.Style.BRASS));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(gui);
        int sx = leftPos;
        int sy = topPos;

        gui.fill(sx - 2, sy - 2, sx + PANEL_W + 2, sy + PANEL_H + 2, ControlTerminalScreen.COL_WOOD_OUTER);
        gui.fill(sx - 1, sy - 1, sx + PANEL_W + 1, sy + PANEL_H + 1, ControlTerminalScreen.COL_WOOD_LIGHT);
        gui.fill(sx, sy, sx + PANEL_W, sy + PANEL_H, ControlTerminalScreen.COL_WOOD_PANEL);
        gui.fill(sx, sy, sx + PANEL_W, sy + 20, ControlTerminalScreen.COL_PARCHMENT_MID);
        gui.fill(sx, sy + 19, sx + PANEL_W, sy + 20, ControlTerminalScreen.COL_WOOD_OUTER);
        gui.drawString(this.font, "模块化控制台面板编辑器 (4×3 槽位)", sx + 10, sy + 6, 0xFF3A2618, false);

        gui.drawString(this.font, "面板名称:", sx + 10, sy + 29, 0xFFF2E6D0, false);

        // 左侧网格底框
        gui.fill(sx + 8, sy + 49, sx + 181, sy + 196, ControlTerminalScreen.COL_WOOD_WELL);
        gui.drawString(this.font, "世界中直接点击操作 | 潜行右键编辑", sx + 10, sy + 202, 0xFFB8A98F, false);

        // 右侧属性框
        int rx = sx + 188;
        gui.fill(rx - 4, sy + 49, sx + PANEL_W - 8, sy + 210, ControlTerminalScreen.COL_WOOD_WELL);
        gui.drawString(this.font, "槽位 #" + (selectedSlot + 1) + " 控件", rx + 4, sy + 36, 0xFFF2D272, false);
        gui.drawString(this.font, "组件:", rx + 4, sy + 57, 0xFFF2E6D0, false);
        gui.drawString(this.font, "色调:", rx + 4, sy + 79, 0xFFF2E6D0, false);
        gui.drawString(this.font, "标签:", rx + 4, sy + 102, 0xFFF2E6D0, false);
        gui.drawString(this.font, "频道:", rx + 4, sy + 124, 0xFFF2E6D0, false);
        gui.drawString(this.font, "范围:", rx + 4, sy + 146, 0xFFF2E6D0, false);
        gui.drawString(this.font, "~", rx + 93, sy + 146, 0xFFF2E6D0, false);
        gui.drawString(this.font, "步长:", rx + 4, sy + 168, 0xFFF2E6D0, false);

        super.render(gui, mouseX, mouseY, partialTick);

        // 在左侧每个已配置槽位右上角绘制颜色指示点
        int gridX = sx + 10;
        int gridY = sy + 52;
        for (int row = 0; row < ControlConsoleBlockEntity.ROWS; row++) {
            for (int col = 0; col < ControlConsoleBlockEntity.COLS; col++) {
                int idx = row * ControlConsoleBlockEntity.COLS + col;
                ControlConsoleBlockEntity.ConsoleWidget w = draftWidgets[idx];
                if (w.type != ControlConsoleBlockEntity.TYPE_NONE) {
                    int bx = gridX + col * 43;
                    int by = gridY + row * 47;
                    gui.fill(bx + 32, by + 3, bx + 37, by + 8, w.getColorRgb());
                }
            }
        }
    }
}
