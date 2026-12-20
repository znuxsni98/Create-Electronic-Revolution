package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.gui.widget.CreateStyleButton;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.DisplayMonitorBlockEntity;
import com.minecart.create_electronic_revolution.network.ModMessages;
import com.minecart.create_electronic_revolution.network.packet.UpdateDisplayMonitorPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 工业显示器配置界面：设置屏幕标题、磷光主题色，以及最多 6 行监控条目（标签、频道、模式、单位、最大值）。
 */
public class DisplayMonitorScreen extends Screen {

    private static final int PANEL_W = 316;
    private static final int PANEL_H = 236;

    private final DisplayMonitorBlockEntity monitor;
    private final List<DisplayMonitorBlockEntity.MonitorRow> draftRows = new ArrayList<>();
    private String draftTitle;
    private int draftTheme;
    private int selectedRow = 0;

    private int leftPos;
    private int topPos;

    private EditBox titleBox;
    private EditBox labelBox;
    private EditBox channelBox;
    private EditBox unitBox;
    private EditBox maxValBox;

    private CreateStyleButton themeBtn;
    private CreateStyleButton modeBtn;
    private CreateStyleButton addRowBtn;
    private CreateStyleButton removeRowBtn;
    private final List<CreateStyleButton> rowSelectBtns = new ArrayList<>();

    public DisplayMonitorScreen(DisplayMonitorBlockEntity monitor) {
        super(Component.translatable("block.create_electronic_revolution.display_monitor"));
        this.monitor = monitor;
        this.draftTitle = monitor.getTitle();
        this.draftTheme = monitor.getThemeIndex();
        for (DisplayMonitorBlockEntity.MonitorRow r : monitor.getRows()) {
            this.draftRows.add(r.copy());
        }
        if (this.draftRows.isEmpty()) {
            this.draftRows.add(new DisplayMonitorBlockEntity.MonitorRow("转速", "rpm", 0, "RPM", 256.0));
        }
    }

    public static void open(DisplayMonitorBlockEntity monitor) {
        Minecraft.getInstance().setScreen(new DisplayMonitorScreen(monitor));
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - PANEL_W) / 2;
        this.topPos = (this.height - PANEL_H) / 2;
        refreshPanelWidgets();
    }

    private void saveCurrentRowFields() {
        if (titleBox != null) {
            draftTitle = titleBox.getValue().trim();
        }
        if (selectedRow >= 0 && selectedRow < draftRows.size() && labelBox != null) {
            DisplayMonitorBlockEntity.MonitorRow r = draftRows.get(selectedRow);
            r.label = labelBox.getValue().trim();
            r.channel = channelBox.getValue().trim();
            r.unit = unitBox.getValue().trim();
            try {
                double mv = Double.parseDouble(maxValBox.getValue().trim());
                if (Double.isFinite(mv) && mv > 0.0) {
                    r.maxValue = mv;
                }
            } catch (NumberFormatException ignored) {
            }
        }
    }

    private void refreshPanelWidgets() {
        this.clearWidgets();
        this.rowSelectBtns.clear();
        if (selectedRow >= draftRows.size()) {
            selectedRow = Math.max(0, draftRows.size() - 1);
        }

        int sx = leftPos;
        int sy = topPos;

        this.titleBox = new EditBox(this.font, sx + 48, sy + 26, 134, 16, Component.literal("标题"));
        this.titleBox.setMaxLength(32);
        this.titleBox.setValue(draftTitle);
        this.addRenderableWidget(this.titleBox);

        this.themeBtn = new CreateStyleButton(sx + 190, sy + 25, 116, 18,
                Component.literal("主题: " + DisplayMonitorBlockEntity.THEME_NAMES[draftTheme]), b -> {
            saveCurrentRowFields();
            draftTheme = (draftTheme + 1) % DisplayMonitorBlockEntity.THEME_COLORS.length;
            refreshPanelWidgets();
        }, CreateStyleButton.Style.WOOD);
        this.addRenderableWidget(this.themeBtn);

        // 左侧监控行列表
        for (int i = 0; i < draftRows.size(); i++) {
            final int idx = i;
            DisplayMonitorBlockEntity.MonitorRow r = draftRows.get(i);
            String summary = (i + 1) + ". " + (r.label.isEmpty() ? "未命名" : r.label)
                    + " [" + DisplayMonitorBlockEntity.MODE_NAMES[r.mode] + "]";
            int stepY = draftRows.size() > 6 ? 11 : 22;
            int btnH = draftRows.size() > 6 ? 10 : 19;
            CreateStyleButton btn = new CreateStyleButton(sx + 10, sy + 52 + i * stepY, 116, btnH,
                    Component.literal(summary), b -> {
                saveCurrentRowFields();
                selectedRow = idx;
                refreshPanelWidgets();
            }, CreateStyleButton.Style.WOOD);
            btn.setSelected(i == selectedRow);
            this.rowSelectBtns.add(btn);
            this.addRenderableWidget(btn);
        }

        this.addRowBtn = new CreateStyleButton(sx + 10, sy + 188, 56, 18, Component.literal("+ 添加"), b -> {
            saveCurrentRowFields();
            if (draftRows.size() < DisplayMonitorBlockEntity.MAX_ROWS) {
                draftRows.add(new DisplayMonitorBlockEntity.MonitorRow("项目" + (draftRows.size() + 1), "ch_" + (draftRows.size() + 1), 0, "", 100.0));
                selectedRow = draftRows.size() - 1;
                refreshPanelWidgets();
            }
        }, CreateStyleButton.Style.WOOD);
        this.addRowBtn.active = draftRows.size() < DisplayMonitorBlockEntity.MAX_ROWS;
        this.addRenderableWidget(this.addRowBtn);

        this.removeRowBtn = new CreateStyleButton(sx + 70, sy + 188, 56, 18, Component.literal("- 删除"), b -> {
            saveCurrentRowFields();
            if (draftRows.size() > 1 && selectedRow < draftRows.size()) {
                draftRows.remove(selectedRow);
                selectedRow = Math.max(0, selectedRow - 1);
                refreshPanelWidgets();
            }
        }, CreateStyleButton.Style.WOOD);
        this.removeRowBtn.active = draftRows.size() > 1;
        this.addRenderableWidget(this.removeRowBtn);

        // 右侧选中行属性编辑器
        DisplayMonitorBlockEntity.MonitorRow cur = draftRows.get(selectedRow);
        int rx = sx + 138;

        this.modeBtn = new CreateStyleButton(rx + 46, sy + 52, 122, 18,
                Component.literal("模式: " + DisplayMonitorBlockEntity.MODE_NAMES[cur.mode]), b -> {
            saveCurrentRowFields();
            cur.mode = (cur.mode + 1) % 4;
            refreshPanelWidgets();
        }, CreateStyleButton.Style.WOOD);
        this.addRenderableWidget(this.modeBtn);

        this.labelBox = new EditBox(this.font, rx + 46, sy + 78, 122, 16, Component.literal("名称"));
        this.labelBox.setMaxLength(24);
        this.labelBox.setValue(cur.label);
        this.addRenderableWidget(this.labelBox);

        this.channelBox = new EditBox(this.font, rx + 46, sy + 104, 122, 16, Component.literal("频道"));
        this.channelBox.setMaxLength(40);
        this.channelBox.setValue(cur.channel);
        this.addRenderableWidget(this.channelBox);

        this.unitBox = new EditBox(this.font, rx + 46, sy + 130, 122, 16, Component.literal("单位"));
        this.unitBox.setMaxLength(12);
        this.unitBox.setValue(cur.unit);
        this.addRenderableWidget(this.unitBox);

        this.maxValBox = new EditBox(this.font, rx + 46, sy + 156, 122, 16, Component.literal("最大值"));
        this.maxValBox.setMaxLength(16);
        this.maxValBox.setValue(DisplayMonitorBlockEntity.formatNum(cur.maxValue));
        this.addRenderableWidget(this.maxValBox);

        this.addRenderableWidget(new CreateStyleButton(sx + PANEL_W - 146, sy + PANEL_H - 26, 64, 18,
                Component.literal("取消"), b -> this.onClose(), CreateStyleButton.Style.WOOD));
        this.addRenderableWidget(new CreateStyleButton(sx + PANEL_W - 76, sy + PANEL_H - 26, 66, 18,
                Component.literal("保存"), b -> {
            saveCurrentRowFields();
            ModMessages.sendToServer(new UpdateDisplayMonitorPacket(monitor.getBlockPos(), draftTitle, draftTheme, draftRows));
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
        String sz = (monitor.getSpanW() > 1 || monitor.getSpanH() > 1) ? (" (" + monitor.getSpanW() + "×" + monitor.getSpanH() + " 合并屏)") : "";
        gui.drawString(this.font, "工业显示器配置" + sz, sx + 10, sy + 6, 0xFF3A2618, false);

        gui.drawString(this.font, "标题:", sx + 12, sy + 30, 0xFFF2E6D0, false);

        int rx = sx + 138;
        gui.fill(rx - 4, sy + 48, sx + PANEL_W - 8, sy + 202, ControlTerminalScreen.COL_WOOD_WELL);
        gui.drawString(this.font, "类型:", rx + 4, sy + 57, 0xFFF2E6D0, false);
        gui.drawString(this.font, "名称:", rx + 4, sy + 82, 0xFFF2E6D0, false);
        gui.drawString(this.font, "频道:", rx + 4, sy + 108, 0xFFF2E6D0, false);
        gui.drawString(this.font, "单位:", rx + 4, sy + 134, 0xFFF2E6D0, false);
        gui.drawString(this.font, "满值:", rx + 4, sy + 160, 0xFFF2E6D0, false);
        gui.drawString(this.font, "提示: 可用「显示/音频」类节点写入数值/文本", rx + 4, sy + 184, 0xFFB8A98F, false);

        super.render(gui, mouseX, mouseY, partialTick);
    }
}
