package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.computer.graph.GraphNode;
import com.minecart.create_electronic_revolution.gui.widget.CreateLogisticsGuiHelper;
import com.minecart.create_electronic_revolution.gui.widget.CreateStyleButton;
import com.minecart.create_electronic_revolution.init.block.ModBlocks;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.DisplayMonitorBlockEntity;
import com.minecart.create_electronic_revolution.network.ModMessages;
import com.minecart.create_electronic_revolution.network.packet.UpdateDisplayMonitorPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 工业显示器配置界面（现已移入计算机「显示屏配置」节点中打开）：
 * 支持设置目标显示器频道、屏幕标题、磷光主题色以及最多 12 行监控条目。
 */
public class DisplayMonitorScreen extends Screen {

    private static final int PANEL_W = 330;
    private static final int PANEL_H = 252;

    @Nullable
    private final DisplayMonitorBlockEntity monitor;
    @Nullable
    private final Screen parentScreen;
    @Nullable
    private final GraphNode configNode;
    @Nullable
    private final Runnable onNodeSaved;

    private final List<DisplayMonitorBlockEntity.MonitorRow> draftRows = new ArrayList<>();
    private String draftTargetChannel = "main";
    private String draftTitle = "系统监控";
    private int draftTheme = 0;
    private int selectedRow = 0;

    private int leftPos;
    private int topPos;

    private EditBox targetChannelBox;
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
        this.parentScreen = null;
        this.configNode = null;
        this.onNodeSaved = null;
        this.draftTargetChannel = monitor.getMonitorChannel();
        this.draftTitle = monitor.getTitle();
        this.draftTheme = monitor.getThemeIndex();
        for (DisplayMonitorBlockEntity.MonitorRow r : monitor.getRows()) {
            this.draftRows.add(r.copy());
        }
        ensureDefaultRow();
    }

    private DisplayMonitorScreen(Screen parentScreen, GraphNode node, Runnable onSaved) {
        super(Component.literal("显示屏配置节点"));
        this.monitor = null;
        this.parentScreen = parentScreen;
        this.configNode = node;
        this.onNodeSaved = onSaved;
        this.draftTargetChannel = (node.textParam == null || node.textParam.isBlank()) ? "main" : node.textParam;
        if (node.displayConfigNbt != null) {
            CompoundTag tag = node.displayConfigNbt;
            if (tag.contains("Title")) this.draftTitle = tag.getString("Title");
            this.draftTheme = Math.floorMod(tag.getInt("Theme"), DisplayMonitorBlockEntity.THEME_COLORS.length);
            if (tag.contains("Rows", Tag.TAG_LIST)) {
                ListTag list = tag.getList("Rows", Tag.TAG_COMPOUND);
                for (int i = 0; i < Math.min(DisplayMonitorBlockEntity.MAX_ROWS, list.size()); i++) {
                    this.draftRows.add(DisplayMonitorBlockEntity.MonitorRow.fromNbt(list.getCompound(i)));
                }
            }
        }
        ensureDefaultRow();
    }

    public static DisplayMonitorScreen forComputerNode(Screen parent, GraphNode node, Runnable onSaved) {
        return new DisplayMonitorScreen(parent, node, onSaved);
    }

    public static void open(DisplayMonitorBlockEntity monitor) {
        Minecraft.getInstance().setScreen(new DisplayMonitorScreen(monitor));
    }

    private void ensureDefaultRow() {
        if (this.draftRows.isEmpty()) {
            this.draftRows.add(new DisplayMonitorBlockEntity.MonitorRow("转速", "rpm", 0, "RPM", 256.0));
            this.draftRows.add(new DisplayMonitorBlockEntity.MonitorRow("应力", "bar_1", 1, "%", 100.0));
            this.draftRows.add(new DisplayMonitorBlockEntity.MonitorRow("状态", "running", 2, "", 1.0));
        }
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - PANEL_W) / 2;
        this.topPos = (this.height - PANEL_H) / 2;
        refreshPanelWidgets();
    }

    private void saveCurrentRowFields() {
        if (targetChannelBox != null) {
            draftTargetChannel = targetChannelBox.getValue().trim();
            if (draftTargetChannel.isEmpty()) draftTargetChannel = "main";
        }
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

        this.targetChannelBox = new EditBox(this.font, sx + 56, sy + 27, 74, 15, Component.literal("屏频道"));
        this.targetChannelBox.setMaxLength(24);
        this.targetChannelBox.setValue(draftTargetChannel);
        this.addRenderableWidget(this.targetChannelBox);

        this.titleBox = new EditBox(this.font, sx + 164, sy + 27, 78, 15, Component.literal("标题"));
        this.titleBox.setMaxLength(32);
        this.titleBox.setValue(draftTitle);
        this.addRenderableWidget(this.titleBox);

        this.themeBtn = new CreateStyleButton(sx + 246, sy + 26, 74, 17,
                Component.literal(DisplayMonitorBlockEntity.THEME_NAMES[draftTheme]), b -> {
            saveCurrentRowFields();
            draftTheme = (draftTheme + 1) % DisplayMonitorBlockEntity.THEME_COLORS.length;
            refreshPanelWidgets();
        }, CreateStyleButton.Style.WOOD);
        this.addRenderableWidget(this.themeBtn);

        // 左侧监控行列表
        int stepY = draftRows.size() > 6 ? 11 : 22;
        int btnH = draftRows.size() > 6 ? 10 : 19;
        for (int i = 0; i < draftRows.size(); i++) {
            final int idx = i;
            DisplayMonitorBlockEntity.MonitorRow r = draftRows.get(i);
            String summary = (i + 1) + ". " + (r.label.isEmpty() ? "未命名" : r.label)
                    + " [" + DisplayMonitorBlockEntity.MODE_NAMES[r.mode] + "]";
            CreateStyleButton btn = new CreateStyleButton(sx + 10, sy + 50 + i * stepY, 122, btnH,
                    Component.literal(summary), b -> {
                saveCurrentRowFields();
                selectedRow = idx;
                refreshPanelWidgets();
            }, CreateStyleButton.Style.WOOD);
            btn.setSelected(i == selectedRow);
            this.rowSelectBtns.add(btn);
            this.addRenderableWidget(btn);
        }

        this.addRowBtn = new CreateStyleButton(sx + 10, sy + 194, 59, 18, Component.literal("+ 添加"), b -> {
            saveCurrentRowFields();
            if (draftRows.size() < DisplayMonitorBlockEntity.MAX_ROWS) {
                draftRows.add(new DisplayMonitorBlockEntity.MonitorRow("项目" + (draftRows.size() + 1), "ch_" + (draftRows.size() + 1), 0, "", 100.0));
                selectedRow = draftRows.size() - 1;
                refreshPanelWidgets();
            }
        }, CreateStyleButton.Style.WOOD);
        this.addRowBtn.active = draftRows.size() < DisplayMonitorBlockEntity.MAX_ROWS;
        this.addRenderableWidget(this.addRowBtn);

        this.removeRowBtn = new CreateStyleButton(sx + 73, sy + 194, 59, 18, Component.literal("- 删除"), b -> {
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
        int rx = sx + 144;

        this.modeBtn = new CreateStyleButton(rx + 44, sy + 54, 126, 18,
                Component.literal("模式: " + DisplayMonitorBlockEntity.MODE_NAMES[cur.mode]), b -> {
            saveCurrentRowFields();
            cur.mode = (cur.mode + 1) % 4;
            refreshPanelWidgets();
        }, CreateStyleButton.Style.WOOD);
        this.addRenderableWidget(this.modeBtn);

        this.labelBox = new EditBox(this.font, rx + 44, sy + 80, 126, 16, Component.literal("名称"));
        this.labelBox.setMaxLength(24);
        this.labelBox.setValue(cur.label);
        this.addRenderableWidget(this.labelBox);

        this.channelBox = new EditBox(this.font, rx + 44, sy + 106, 126, 16, Component.literal("频道"));
        this.channelBox.setMaxLength(40);
        this.channelBox.setValue(cur.channel);
        this.addRenderableWidget(this.channelBox);

        this.unitBox = new EditBox(this.font, rx + 44, sy + 132, 126, 16, Component.literal("单位"));
        this.unitBox.setMaxLength(12);
        this.unitBox.setValue(cur.unit);
        this.addRenderableWidget(this.unitBox);

        this.maxValBox = new EditBox(this.font, rx + 44, sy + 158, 126, 16, Component.literal("满值"));
        this.maxValBox.setMaxLength(16);
        this.maxValBox.setValue(DisplayMonitorBlockEntity.formatNum(cur.maxValue));
        this.addRenderableWidget(this.maxValBox);

        this.addRenderableWidget(new CreateStyleButton(sx + PANEL_W - 150, sy + PANEL_H - 23, 66, 18,
                Component.literal("取消"), b -> this.onClose(), CreateStyleButton.Style.WOOD));
        this.addRenderableWidget(new CreateStyleButton(sx + PANEL_W - 78, sy + PANEL_H - 23, 68, 18,
                Component.literal("保存"), b -> {
            saveCurrentRowFields();
            if (configNode != null) {
                configNode.textParam = draftTargetChannel;
                CompoundTag cfg = new CompoundTag();
                cfg.putString("Title", draftTitle.isEmpty() ? "系统监控" : draftTitle);
                cfg.putInt("Theme", draftTheme);
                ListTag rowsTag = new ListTag();
                for (DisplayMonitorBlockEntity.MonitorRow r : draftRows) {
                    rowsTag.add(r.toNbt());
                }
                cfg.put("Rows", rowsTag);
                configNode.displayConfigNbt = cfg;
                if (onNodeSaved != null) onNodeSaved.run();
            } else if (monitor != null) {
                ModMessages.sendToServer(new UpdateDisplayMonitorPacket(monitor.getBlockPos(), draftTitle, draftTheme, draftRows));
            }
            this.onClose();
        }, CreateStyleButton.Style.BRASS));
    }

    @Override
    public void onClose() {
        if (parentScreen != null) {
            Minecraft.getInstance().setScreen(parentScreen);
        } else {
            super.onClose();
        }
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

        String headerTitle = configNode != null
                ? "显示屏配置节点 · 集中下发大屏布局"
                : ("工业显示器配置" + (monitor != null && (monitor.getSpanW() > 1 || monitor.getSpanH() > 1)
                ? (" (" + monitor.getSpanW() + "×" + monitor.getSpanH() + ")") : ""));
        CreateLogisticsGuiHelper.drawLogisticsWindow(gui, this.font, sx, sy, PANEL_W, PANEL_H,
                headerTitle, new ItemStack(ModBlocks.DISPLAY_MONITOR.get()), configNode != null);

        gui.drawString(this.font, "目标屏:", sx + 12, sy + 31, 0xFFF2E6D0, true);
        gui.drawString(this.font, "标题:", sx + 135, sy + 31, 0xFFF2E6D0, true);

        int rx = sx + 144;
        CreateLogisticsGuiHelper.drawRecessedTray(gui, rx - 4, sy + 48, (sx + PANEL_W - 8) - (rx - 4), 166);
        gui.drawString(this.font, "类型:", rx + 4, sy + 59, 0xFFF2E6D0, false);
        gui.drawString(this.font, "名称:", rx + 4, sy + 84, 0xFFF2E6D0, false);
        gui.drawString(this.font, "频道:", rx + 4, sy + 110, 0xFFF2E6D0, false);
        gui.drawString(this.font, "单位:", rx + 4, sy + 136, 0xFFF2E6D0, false);
        gui.drawString(this.font, "满值:", rx + 4, sy + 162, 0xFFF2E6D0, false);
        gui.drawString(this.font, "命名牌右键屏幕可改屏频道", rx + 4, sy + 188, 0xFFB8A98F, false);

        super.render(gui, mouseX, mouseY, partialTick);
    }
}
