package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.gui.widget.CreateLogisticsGuiHelper;
import com.minecart.create_electronic_revolution.gui.widget.CreateStyleButton;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.ControlConsoleBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.DisplayMonitorBlockEntity;
import com.minecart.create_electronic_revolution.network.ModMessages;
import com.minecart.create_electronic_revolution.network.packet.UpdateControlConsolePacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * 模块化控制台俯视编辑器：
 * - 打开时自动将玩家视角俯视对准控制台面板（关闭时恢复原视角）。
 * - 中央为每格 32×32（合并后 W*32 × D*32）交互式俯视蓝图网格，支持拖拽移动与 4 角拉长/缩小（遵循设备尺寸上下限）。
 * - 支持为按钮/开关/拉杆等设置主色，为滑杆与机械表盘设置低/中/高三段刻度颜色。
 */
public class ControlConsoleScreen extends Screen {

    private final ControlConsoleBlockEntity console;
    private final Direction facing;
    private String draftTitle;
    private boolean draftAutoGroup = true;
    private final List<ControlConsoleBlockEntity.ConsoleWidget> draftWidgets;
    private final int[] initialTypeCounts = new int[ControlConsoleBlockEntity.TYPE_KEYPAD + 1];
    private final List<CreateStyleButton> addTypeBtns = new ArrayList<>();
    private final List<Integer> addTypeBtnTypes = new ArrayList<>();
    private String costWarningMsg = "";
    private long costWarningUntilMs = 0L;
    private int selectedIndex = -1;

    private float savedPlayerYaw;
    private float savedPlayerPitch;
    private boolean cameraTilted = false;

    // 32×32 俯视网格绘制区域
    private int gridX, gridY, gridPixelW, gridPixelH;
    private double cellPx;

    // 拖拽移动 / 缩放状态（dragMode: 0=无, 1=移动, 2=右下角缩放, 3=右边缩放, 4=底边缩放）
    private int dragMode = 0;
    private double dragStartMouseX, dragStartMouseY;
    private int dragStartGX, dragStartGY, dragStartGW, dragStartGH;

    private EditBox titleBox;
    private EditBox labelBox;
    private EditBox channelBox;
    private EditBox minValBox;
    private EditBox maxValBox;
    private EditBox stepBox;

    public ControlConsoleScreen(ControlConsoleBlockEntity console, Direction facing) {
        super(Component.translatable("block.create_electronic_revolution.control_console"));
        this.console = console.resolveController();
        this.facing = facing;
        this.draftTitle = this.console.getConsoleTitle();
        this.draftAutoGroup = this.console.isAutoGroupEnabled();
        this.draftWidgets = this.console.copyWidgets();
        for (ControlConsoleBlockEntity.ConsoleWidget w : this.draftWidgets) {
            if (w.type > ControlConsoleBlockEntity.TYPE_NONE && w.type <= ControlConsoleBlockEntity.TYPE_KEYPAD) {
                initialTypeCounts[w.type]++;
            }
        }
        if (!this.draftWidgets.isEmpty()) {
            this.selectedIndex = 0;
        }
    }

    public static void open(ControlConsoleBlockEntity console, Direction facing) {
        Minecraft.getInstance().setScreen(new ControlConsoleScreen(console, facing));
    }

    @Override
    protected void init() {
        super.init();
        Player player = Minecraft.getInstance().player;
        if (player != null && !cameraTilted) {
            savedPlayerYaw = player.getYRot();
            savedPlayerPitch = player.getXRot();
            float targetYaw = switch (facing) {
                case NORTH -> 0.0F;
                case SOUTH -> 180.0F;
                case EAST -> 90.0F;
                case WEST -> -90.0F;
                default -> savedPlayerYaw;
            };
            player.setYRot(targetYaw);
            player.setXRot(console.isVertical() ? 0.0F : 72.0F);
            cameraTilted = true;
        }

        int totalW = console.getTotalGridW();
        int totalH = console.getTotalGridH();
        int availW = Math.max(140, this.width - 210);
        int availH = Math.max(140, this.height - 86);
        this.cellPx = Math.min((double) availW / totalW, (double) availH / totalH);
        this.gridPixelW = (int) Math.round(totalW * cellPx);
        this.gridPixelH = (int) Math.round(totalH * cellPx);
        this.gridX = Math.max(12, (this.width - 176 - gridPixelW) / 2);
        this.gridY = 46 + Math.max(0, (availH - gridPixelH) / 2);

        refreshPanelWidgets();
    }

    @Override
    public void onClose() {
        Player player = Minecraft.getInstance().player;
        if (player != null && cameraTilted) {
            player.setYRot(savedPlayerYaw);
            player.setXRot(savedPlayerPitch);
            cameraTilted = false;
        }
        super.onClose();
    }

    private void saveInspectorFields() {
        if (titleBox != null) {
            draftTitle = titleBox.getValue().trim();
        }
        if (selectedIndex >= 0 && selectedIndex < draftWidgets.size() && labelBox != null) {
            ControlConsoleBlockEntity.ConsoleWidget w = draftWidgets.get(selectedIndex);
            w.label = labelBox.getValue().trim();
            w.channel = channelBox.getValue().trim();
            try {
                double mn = Double.parseDouble(minValBox.getValue().trim());
                if (Double.isFinite(mn)) w.minValue = mn;
            } catch (NumberFormatException ignored) {}
            try {
                double mx = Double.parseDouble(maxValBox.getValue().trim());
                if (Double.isFinite(mx)) w.maxValue = mx;
            } catch (NumberFormatException ignored) {}
            try {
                double st = Double.parseDouble(stepBox.getValue().trim());
                if (Double.isFinite(st) && st > 0.0) w.step = st;
            } catch (NumberFormatException ignored) {}
        }
    }

    private int getRemainingAvailableForType(int type) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.isCreative()) return Integer.MAX_VALUE;
        net.minecraft.world.item.Item cost = ControlConsoleBlockEntity.getWidgetCostItem(type);
        if (cost == null) return Integer.MAX_VALUE;
        int curDraft = 0;
        for (ControlConsoleBlockEntity.ConsoleWidget w : draftWidgets) {
            if (w.type == type) curDraft++;
        }
        int netAdded = curDraft - initialTypeCounts[type];
        return ControlConsoleBlockEntity.countItemInInventory(mc.player, cost) - netAdded;
    }

    private void addNewWidget(int type) {
        if (getRemainingAvailableForType(type) <= 0) {
            net.minecraft.world.item.Item cost = ControlConsoleBlockEntity.getWidgetCostItem(type);
            String itemName = cost != null ? cost.getDescription().getString() : "对应物品";
            costWarningMsg = "背包缺少「" + itemName + "」，生存模式添加「"
                    + ControlConsoleBlockEntity.TYPE_NAMES[type] + "」需消耗 1 个";
            costWarningUntilMs = System.currentTimeMillis() + 3000L;
            return;
        }
        saveInspectorFields();
        int[] b = ControlConsoleBlockEntity.getSizeBounds(type);
        int totalW = console.getTotalGridW();
        int totalH = console.getTotalGridH();
        int minX = ControlConsoleBlockEntity.MARGIN_SIDE;
        int maxX = Math.max(minX + 4, totalW - ControlConsoleBlockEntity.MARGIN_SIDE);
        int minY = ControlConsoleBlockEntity.MARGIN_BACK;
        int maxY = Math.max(minY + 4, totalH - ControlConsoleBlockEntity.MARGIN_FRONT);
        int placeX = minX;
        int placeY = minY;
        outer:
        for (int y = minY; y <= maxY - b[1]; y += 2) {
            for (int x = minX; x <= maxX - b[0]; x += 2) {
                if (!overlapsAny(-1, x, y, b[0], b[1])) {
                    placeX = x;
                    placeY = y;
                    break outer;
                }
            }
        }
        int nextId = 1;
        for (ControlConsoleBlockEntity.ConsoleWidget w : draftWidgets) {
            nextId = Math.max(nextId, w.id + 1);
        }
        ControlConsoleBlockEntity.ConsoleWidget created = new ControlConsoleBlockEntity.ConsoleWidget(nextId, type, placeX, placeY);
        draftWidgets.add(created);
        selectedIndex = draftWidgets.size() - 1;
        refreshPanelWidgets();
    }

    private boolean overlapsAny(int ignoreIndex, int x, int y, int w, int h) {
        for (int i = 0; i < draftWidgets.size(); i++) {
            if (i == ignoreIndex) continue;
            ControlConsoleBlockEntity.ConsoleWidget o = draftWidgets.get(i);
            if (x < o.gx + o.gw && x + w > o.gx && y < o.gy + o.gh && y + h > o.gy) {
                return true;
            }
        }
        return false;
    }

    private void refreshPanelWidgets() {
        this.clearWidgets();
        if (selectedIndex >= draftWidgets.size()) {
            selectedIndex = draftWidgets.size() - 1;
        }

        // 右侧属性侧边栏坐标先算，确保顶部工具栏按钮绝不越界重叠右侧输入框
        int sideW = 166;
        int rx = this.width - sideW - 6;

        // 顶部工具栏：9 种设备快速添加按钮（自动在右侧边栏左边界前换行，杜绝重叠）
        addTypeBtns.clear();
        addTypeBtnTypes.clear();
        int bx = 8;
        int by = 22;
        int maxToolbarX = Math.max(120, rx - 8);
        int[] types = {
                ControlConsoleBlockEntity.TYPE_BUTTON,
                ControlConsoleBlockEntity.TYPE_LEVER,
                ControlConsoleBlockEntity.TYPE_SWITCH,
                ControlConsoleBlockEntity.TYPE_SLIDER,
                ControlConsoleBlockEntity.TYPE_DIAL,
                ControlConsoleBlockEntity.TYPE_GAUGE,
                ControlConsoleBlockEntity.TYPE_LAMP,
                ControlConsoleBlockEntity.TYPE_MINI_DISPLAY,
                ControlConsoleBlockEntity.TYPE_KEYPAD
        };
        for (int t : types) {
            String lbl = "+" + ControlConsoleBlockEntity.TYPE_NAMES[t];
            int bw = Math.max(36, this.font.width(lbl) + 8);
            if (bx > 8 && bx + bw > maxToolbarX) {
                bx = 8;
                by += 19;
            }
            final int type = t;
            CreateStyleButton addBtn = this.addRenderableWidget(new CreateStyleButton(bx, by, bw, 17, Component.literal(lbl),
                    b -> addNewWidget(type), CreateStyleButton.Style.WOOD));
            addTypeBtns.add(addBtn);
            addTypeBtnTypes.add(type);
            bx += bw + 3;
        }
        // 根据工具栏实际行数动态下移网格区域，避免与第二行按钮重叠
        int toolbarBottom = by + 22;
        if (this.gridY < toolbarBottom) {
            this.gridY = toolbarBottom;
        }
        int ry = 22;

        this.addRenderableWidget(new CreateStyleButton(rx + 6, ry + 21, sideW - 12, 16,
                Component.literal("自动分组: " + (draftAutoGroup ? "开启" : "关闭")), b -> {
            saveInspectorFields();
            draftAutoGroup = !draftAutoGroup;
            refreshPanelWidgets();
        }, CreateStyleButton.Style.WOOD));
        this.titleBox = new EditBox(this.font, rx + 42, ry + 4, sideW - 48, 15, Component.literal("标题"));
        this.titleBox.setMaxLength(32);
        this.titleBox.setValue(draftTitle);
        this.addRenderableWidget(this.titleBox);

        if (selectedIndex >= 0 && selectedIndex < draftWidgets.size()) {
            ControlConsoleBlockEntity.ConsoleWidget cur = draftWidgets.get(selectedIndex);
            this.labelBox = new EditBox(this.font, rx + 42, ry + 42, sideW - 48, 15, Component.literal("标签"));
            this.labelBox.setMaxLength(16);
            this.labelBox.setValue(cur.label);
            this.addRenderableWidget(this.labelBox);

            this.channelBox = new EditBox(this.font, rx + 42, ry + 62, sideW - 48, 15, Component.literal("频道"));
            this.channelBox.setMaxLength(40);
            this.channelBox.setValue(cur.channel);
            this.addRenderableWidget(this.channelBox);

            this.minValBox = new EditBox(this.font, rx + 42, ry + 82, 50, 15, Component.literal("最小"));
            this.minValBox.setMaxLength(12);
            this.minValBox.setValue(DisplayMonitorBlockEntity.formatNum(cur.minValue));
            this.addRenderableWidget(this.minValBox);

            this.maxValBox = new EditBox(this.font, rx + 104, ry + 82, 54, 15, Component.literal("最大"));
            this.maxValBox.setMaxLength(12);
            this.maxValBox.setValue(DisplayMonitorBlockEntity.formatNum(cur.maxValue));
            this.addRenderableWidget(this.maxValBox);

            this.stepBox = new EditBox(this.font, rx + 42, ry + 102, sideW - 48, 15, Component.literal("步长"));
            this.stepBox.setMaxLength(12);
            this.stepBox.setValue(DisplayMonitorBlockEntity.formatNum(cur.step));
            this.addRenderableWidget(this.stepBox);

            boolean isScaleWidget = cur.type == ControlConsoleBlockEntity.TYPE_SLIDER
                    || cur.type == ControlConsoleBlockEntity.TYPE_GAUGE;
            if (isScaleWidget) {
                int lowPct = Math.round(cur.lowSplit * 100.0F);
                int highPct = Math.round(cur.highSplit * 100.0F);
                // 低/中/高三段颜色按钮（紧凑横排 3 列）
                int colW = (sideW - 18) / 3;
                this.addRenderableWidget(new CreateStyleButton(rx + 6, ry + 122, colW, 16,
                        Component.literal("低:" + ControlConsoleBlockEntity.COLOR_NAMES[cur.lowColorIndex]), b -> {
                    saveInspectorFields();
                    cur.lowColorIndex = (cur.lowColorIndex + 1) % ControlConsoleBlockEntity.WIDGET_COLORS.length;
                    refreshPanelWidgets();
                }, CreateStyleButton.Style.WOOD));
                this.addRenderableWidget(new CreateStyleButton(rx + 9 + colW, ry + 122, colW, 16,
                        Component.literal("中:" + ControlConsoleBlockEntity.COLOR_NAMES[cur.midColorIndex]), b -> {
                    saveInspectorFields();
                    cur.midColorIndex = (cur.midColorIndex + 1) % ControlConsoleBlockEntity.WIDGET_COLORS.length;
                    refreshPanelWidgets();
                }, CreateStyleButton.Style.WOOD));
                this.addRenderableWidget(new CreateStyleButton(rx + 12 + colW * 2, ry + 122, colW, 16,
                        Component.literal("高:" + ControlConsoleBlockEntity.COLOR_NAMES[cur.highColorIndex]), b -> {
                    saveInspectorFields();
                    cur.highColorIndex = (cur.highColorIndex + 1) % ControlConsoleBlockEntity.WIDGET_COLORS.length;
                    refreshPanelWidgets();
                }, CreateStyleButton.Style.WOOD));

                // 低段结束位置调节
                this.addRenderableWidget(new CreateStyleButton(rx + 6, ry + 141, 20, 16, Component.literal("-"), b -> {
                    saveInspectorFields();
                    cur.lowSplit = Math.round((cur.lowSplit - 0.05F) * 20.0F) / 20.0F;
                    cur.clampSplits();
                    refreshPanelWidgets();
                }, CreateStyleButton.Style.WOOD));
                this.addRenderableWidget(new CreateStyleButton(rx + 28, ry + 141, sideW - 56, 16,
                        Component.literal("低/中分界: " + lowPct + "%"), b -> {}, CreateStyleButton.Style.WOOD));
                this.addRenderableWidget(new CreateStyleButton(rx + sideW - 26, ry + 141, 20, 16, Component.literal("+"), b -> {
                    saveInspectorFields();
                    cur.lowSplit = Math.min(cur.highSplit - 0.05F, Math.round((cur.lowSplit + 0.05F) * 20.0F) / 20.0F);
                    cur.clampSplits();
                    refreshPanelWidgets();
                }, CreateStyleButton.Style.WOOD));

                // 高段起始位置调节
                this.addRenderableWidget(new CreateStyleButton(rx + 6, ry + 160, 20, 16, Component.literal("-"), b -> {
                    saveInspectorFields();
                    cur.highSplit = Math.max(cur.lowSplit + 0.05F, Math.round((cur.highSplit - 0.05F) * 20.0F) / 20.0F);
                    cur.clampSplits();
                    refreshPanelWidgets();
                }, CreateStyleButton.Style.WOOD));
                this.addRenderableWidget(new CreateStyleButton(rx + 28, ry + 160, sideW - 56, 16,
                        Component.literal("中/高分界: " + highPct + "%"), b -> {}, CreateStyleButton.Style.WOOD));
                this.addRenderableWidget(new CreateStyleButton(rx + sideW - 26, ry + 160, 20, 16, Component.literal("+"), b -> {
                    saveInspectorFields();
                    cur.highSplit = Math.round((cur.highSplit + 0.05F) * 20.0F) / 20.0F;
                    cur.clampSplits();
                    refreshPanelWidgets();
                }, CreateStyleButton.Style.WOOD));
            } else {
                this.addRenderableWidget(new CreateStyleButton(rx + 6, ry + 124, sideW - 12, 17,
                        Component.literal("设备颜色: " + ControlConsoleBlockEntity.COLOR_NAMES[cur.colorIndex]), b -> {
                    saveInspectorFields();
                    cur.colorIndex = (cur.colorIndex + 1) % ControlConsoleBlockEntity.WIDGET_COLORS.length;
                    refreshPanelWidgets();
                }, CreateStyleButton.Style.WOOD));
            }

            this.addRenderableWidget(new CreateStyleButton(rx + 6, ry + 182, sideW - 12, 17,
                    Component.literal("删除选中组件"), b -> {
                draftWidgets.remove(selectedIndex);
                selectedIndex = Math.min(selectedIndex, draftWidgets.size() - 1);
                refreshPanelWidgets();
            }, CreateStyleButton.Style.WOOD));
        } else {
            this.labelBox = null;
            this.channelBox = null;
            this.minValBox = null;
            this.maxValBox = null;
            this.stepBox = null;
        }

        this.addRenderableWidget(new CreateStyleButton(rx + 6, this.height - 28, 72, 18,
                Component.literal("取消"), b -> this.onClose(), CreateStyleButton.Style.WOOD));
        this.addRenderableWidget(new CreateStyleButton(rx + 84, this.height - 28, 76, 18,
                Component.literal("保存布局"), b -> {
            saveInspectorFields();
            ModMessages.sendToServer(new UpdateControlConsolePacket(console.getBlockPos(), draftTitle, draftWidgets, draftAutoGroup));
            this.onClose();
        }, CreateStyleButton.Style.BRASS));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button == 0 && mouseX >= gridX && mouseX <= gridX + gridPixelW
                && mouseY >= gridY && mouseY <= gridY + gridPixelH) {
            double gx = (mouseX - gridX) / cellPx;
            double gy = (mouseY - gridY) / cellPx;

            // 先检查当前选中控件的右下角/右边/底边缩放手柄
            if (selectedIndex >= 0 && selectedIndex < draftWidgets.size()) {
                ControlConsoleBlockEntity.ConsoleWidget sel = draftWidgets.get(selectedIndex);
                double sx2 = gridX + (sel.gx + sel.gw) * cellPx;
                double sy2 = gridY + (sel.gy + sel.gh) * cellPx;
                double sx1 = gridX + sel.gx * cellPx;
                double sy1 = gridY + sel.gy * cellPx;
                if (Math.abs(mouseX - sx2) <= 6 && Math.abs(mouseY - sy2) <= 6) {
                    beginDrag(sel, 2, mouseX, mouseY);
                    return true;
                }
                if (Math.abs(mouseX - sx2) <= 5 && mouseY >= sy1 && mouseY <= sy2) {
                    beginDrag(sel, 3, mouseX, mouseY);
                    return true;
                }
                if (Math.abs(mouseY - sy2) <= 5 && mouseX >= sx1 && mouseX <= sx2) {
                    beginDrag(sel, 4, mouseX, mouseY);
                    return true;
                }
            }

            // 命中某个控件 -> 选中并开始拖拽移动
            for (int i = draftWidgets.size() - 1; i >= 0; i--) {
                ControlConsoleBlockEntity.ConsoleWidget w = draftWidgets.get(i);
                if (gx >= w.gx && gx <= w.gx + w.gw && gy >= w.gy && gy <= w.gy + w.gh) {
                    if (selectedIndex != i) {
                        saveInspectorFields();
                        selectedIndex = i;
                        refreshPanelWidgets();
                    }
                    beginDrag(draftWidgets.get(selectedIndex), 1, mouseX, mouseY);
                    return true;
                }
            }
            saveInspectorFields();
            selectedIndex = -1;
            refreshPanelWidgets();
            return true;
        }
        return false;
    }

    private void beginDrag(ControlConsoleBlockEntity.ConsoleWidget w, int mode, double mx, double my) {
        this.dragMode = mode;
        this.dragStartMouseX = mx;
        this.dragStartMouseY = my;
        this.dragStartGX = w.gx;
        this.dragStartGY = w.gy;
        this.dragStartGW = w.gw;
        this.dragStartGH = w.gh;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (dragMode > 0 && button == 0 && selectedIndex >= 0 && selectedIndex < draftWidgets.size()) {
            ControlConsoleBlockEntity.ConsoleWidget w = draftWidgets.get(selectedIndex);
            int dgx = (int) Math.round((mouseX - dragStartMouseX) / cellPx);
            int dgy = (int) Math.round((mouseY - dragStartMouseY) / cellPx);
            int totalW = console.getTotalGridW();
            int totalH = console.getTotalGridH();
            int[] b = ControlConsoleBlockEntity.getSizeBounds(w.type);

            int minX = ControlConsoleBlockEntity.MARGIN_SIDE;
            int maxX = Math.max(minX + 4, totalW - ControlConsoleBlockEntity.MARGIN_SIDE);
            int minY = ControlConsoleBlockEntity.MARGIN_BACK;
            int maxY = Math.max(minY + 4, totalH - ControlConsoleBlockEntity.MARGIN_FRONT);
            if (dragMode == 1) {
                int nx = Math.max(minX, Math.min(maxX - w.gw, dragStartGX + dgx));
                int ny = Math.max(minY, Math.min(maxY - w.gh, dragStartGY + dgy));
                if (!overlapsAny(selectedIndex, nx, ny, w.gw, w.gh)) {
                    w.gx = nx;
                    w.gy = ny;
                }
            } else {
                int nw = dragStartGW;
                int nh = dragStartGH;
                if (dragMode == 2 || dragMode == 3) {
                    nw = Math.max(b[2], Math.min(Math.min(b[4], maxX - w.gx), dragStartGW + dgx));
                }
                if (dragMode == 2 || dragMode == 4) {
                    nh = Math.max(b[3], Math.min(Math.min(b[5], maxY - w.gy), dragStartGH + dgy));
                }
                if (!overlapsAny(selectedIndex, w.gx, w.gy, nw, nh)) {
                    w.gw = nw;
                    w.gh = nh;
                }
            }
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (dragMode > 0 && button == 0) {
            dragMode = 0;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        // 半透明顶栏与侧边栏，保留俯视 3D 世界视野
        gui.fill(0, 0, this.width, 42, 0xCC241C16);
        gui.drawString(this.font, "控制台俯视编辑 (" + console.getSpanW() + "×" + console.getSpanD() + " 方块 = "
                + console.getTotalGridW() + "×" + console.getTotalGridH() + " 格) — 拖拽移动，拖右下角/边缘缩放",
                10, 7, 0xFFF2D272, false);

        // 32×32 俯视交互面板底图
        gui.fill(gridX - 3, gridY - 3, gridX + gridPixelW + 3, gridY + gridPixelH + 3, ControlTerminalScreen.COL_BRASS_ACCENT);
        gui.fill(gridX, gridY, gridX + gridPixelW, gridY + gridPixelH, 0xCC1E2228);

        int totalW = console.getTotalGridW();
        int totalH = console.getTotalGridH();
        // 每 4 格绘制辅线，每 32 格（方块边界）绘制亮线
        for (int gx = 0; gx <= totalW; gx += 4) {
            int px = gridX + (int) Math.round(gx * cellPx);
            int col = (gx % 32 == 0) ? 0x66F2D272 : 0x22FFFFFF;
            gui.fill(px, gridY, px + 1, gridY + gridPixelH, col);
        }
        for (int gy = 0; gy <= totalH; gy += 4) {
            int py = gridY + (int) Math.round(gy * cellPx);
            int col = (gy % 32 == 0) ? 0x66F2D272 : 0x22FFFFFF;
            gui.fill(gridX, py, gridX + gridPixelW, py + 1, col);
        }

        // 标示外框禁放区（后挡板 / 左右阶梯侧翼 / 前沿压条）与有效台面黄铜内框
        int safeX1 = gridX + (int) Math.round(ControlConsoleBlockEntity.MARGIN_SIDE * cellPx);
        int safeX2 = gridX + (int) Math.round((totalW - ControlConsoleBlockEntity.MARGIN_SIDE) * cellPx);
        int safeY1 = gridY + (int) Math.round(ControlConsoleBlockEntity.MARGIN_BACK * cellPx);
        int safeY2 = gridY + (int) Math.round((totalH - ControlConsoleBlockEntity.MARGIN_FRONT) * cellPx);
        int deadCol = 0xAA101318;
        gui.fill(gridX, gridY, gridX + gridPixelW, safeY1, deadCol);
        gui.fill(gridX, safeY2, gridX + gridPixelW, gridY + gridPixelH, deadCol);
        gui.fill(gridX, safeY1, safeX1, safeY2, deadCol);
        gui.fill(safeX2, safeY1, gridX + gridPixelW, safeY2, deadCol);
        int safeBorder = 0xCCF2D272;
        gui.fill(safeX1, safeY1, safeX2, safeY1 + 1, safeBorder);
        gui.fill(safeX1, safeY2 - 1, safeX2, safeY2, safeBorder);
        gui.fill(safeX1, safeY1, safeX1 + 1, safeY2, safeBorder);
        gui.fill(safeX2 - 1, safeY1, safeX2, safeY2, safeBorder);

        // 绘制所有已放置的组件
        for (int i = 0; i < draftWidgets.size(); i++) {
            ControlConsoleBlockEntity.ConsoleWidget w = draftWidgets.get(i);
            int x1 = gridX + (int) Math.round(w.gx * cellPx);
            int y1 = gridY + (int) Math.round(w.gy * cellPx);
            int x2 = gridX + (int) Math.round((w.gx + w.gw) * cellPx);
            int y2 = gridY + (int) Math.round((w.gy + w.gh) * cellPx);
            boolean sel = (i == selectedIndex);

            int fillCol = (w.getColorRgb() & 0x00FFFFFF) | 0x66000000;
            gui.fill(x1 + 1, y1 + 1, x2 - 1, y2 - 1, fillCol);

            // 滑杆/表盘显示三段刻度颜色条预览
            if (w.type == ControlConsoleBlockEntity.TYPE_SLIDER || w.type == ControlConsoleBlockEntity.TYPE_GAUGE) {
                int bw = Math.max(3, (x2 - x1 - 4) / 3);
                gui.fill(x1 + 2, y1 + 2, x1 + 2 + bw, y1 + 5, w.getLowColorRgb());
                gui.fill(x1 + 2 + bw, y1 + 2, x1 + 2 + bw * 2, y1 + 5, w.getMidColorRgb());
                gui.fill(x1 + 2 + bw * 2, y1 + 2, x2 - 2, y1 + 5, w.getHighColorRgb());
            }

            int border = sel ? 0xFFF2D272 : 0xCC9A8A72;
            gui.fill(x1, y1, x2, y1 + 1, border);
            gui.fill(x1, y2 - 1, x2, y2, border);
            gui.fill(x1, y1, x1 + 1, y2, border);
            gui.fill(x2 - 1, y1, x2, y2, border);

            String title = (w.label == null || w.label.isBlank()) ? ControlConsoleBlockEntity.TYPE_NAMES[w.type] : w.label;
            gui.drawString(this.font, title, x1 + 3, y1 + 7, 0xFFFFFFFF, true);
            if (sel) {
                // 右下角缩放手柄 + 尺寸显示
                gui.fill(x2 - 5, y2 - 5, x2 + 1, y2 + 1, 0xFFF2D272);
                gui.drawString(this.font, w.gw + "×" + w.gh, x1 + 3, Math.max(y1 + 16, y2 - 10), 0xFFF2D272, false);
            }
        }

        // 右侧属性栏（机械动力物流木板 + 蓝钢顶条 + 凹陷木槽）
        int sideW = 166;
        int rx = this.width - sideW - 6;
        int ry = 22;
        int sideH = Math.max(60, this.height - 8 - ry);
        CreateLogisticsGuiHelper.drawWoodPlankBody(gui, rx - 2, ry - 2, sideW + 4, sideH + 4);
        CreateLogisticsGuiHelper.drawRecessedTray(gui, rx + 2, ry + 22, sideW - 4, Math.max(24, sideH - 54));
        gui.drawString(this.font, "面板:", rx + 6, ry + 8, 0xFFF2E6D0, false);

        if (selectedIndex >= 0 && selectedIndex < draftWidgets.size()) {
            ControlConsoleBlockEntity.ConsoleWidget cur = draftWidgets.get(selectedIndex);
            int[] b = ControlConsoleBlockEntity.getSizeBounds(cur.type);
            gui.drawString(this.font, ControlConsoleBlockEntity.TYPE_NAMES[cur.type]
                    + " (" + cur.gw + "×" + cur.gh + ", 限 " + b[2] + "~" + b[4] + ")", rx + 6, ry + 26, 0xFFF2D272, false);
            gui.drawString(this.font, "标签:", rx + 6, ry + 46, 0xFFF2E6D0, false);
            gui.drawString(this.font, "频道:", rx + 6, ry + 66, 0xFFF2E6D0, false);
            gui.drawString(this.font, "范围:", rx + 6, ry + 86, 0xFFF2E6D0, false);
            gui.drawString(this.font, "~", rx + 95, ry + 86, 0xFFF2E6D0, false);
            gui.drawString(this.font, "步长:", rx + 6, ry + 106, 0xFFF2E6D0, false);
        } else {
            gui.drawString(this.font, "点击左侧组件编辑", rx + 10, ry + 40, 0xFFB8A98F, false);
            gui.drawString(this.font, "或点顶部按钮添加", rx + 10, ry + 54, 0xFFB8A98F, false);
        }

        super.render(gui, mouseX, mouseY, partialTick);

        if (!costWarningMsg.isEmpty() && System.currentTimeMillis() < costWarningUntilMs) {
            int tw = this.font.width(costWarningMsg);
            int wx = Math.max(8, (this.width - tw) / 2 - 8);
            int wy = 44;
            gui.fill(wx - 4, wy - 3, wx + tw + 6, wy + 12, 0xE8641E1E);
            gui.drawString(this.font, costWarningMsg, wx + 1, wy, 0xFFFFD4D4, false);
        }

        // 悬停顶部添加按钮时显示所需物品与当前背包剩余数量
        Minecraft mc = Minecraft.getInstance();
        boolean creative = mc.player != null && mc.player.isCreative();
        for (int i = 0; i < addTypeBtns.size(); i++) {
            CreateStyleButton btn = addTypeBtns.get(i);
            if (btn.isHoveredOrFocused()) {
                int t = addTypeBtnTypes.get(i);
                net.minecraft.world.item.Item cost = ControlConsoleBlockEntity.getWidgetCostItem(t);
                if (cost != null) {
                    String tip = creative
                            ? ("消耗: 1×" + cost.getDescription().getString() + "（创造模式免消耗）")
                            : ("消耗: 1×" + cost.getDescription().getString() + "（可用: " + Math.max(0, getRemainingAvailableForType(t)) + "）");
                    gui.renderTooltip(this.font, Component.literal(tip), mouseX, mouseY);
                }
                break;
            }
        }
    }
}
