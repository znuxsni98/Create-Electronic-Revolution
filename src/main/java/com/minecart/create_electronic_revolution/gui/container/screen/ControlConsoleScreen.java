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
 * - 左侧为 9 种组件一键布置栏；
 * - 中央为 32×32 精细网格俯视图，以真实微缩 2D 模型（而非纯色方框）展示所有控件；
 * - 右侧为属性栏，支持旋钮 2~8 段小灯 / >8 段(最细 1%) 弧形刻度表精度调节。
 */
public class ControlConsoleScreen extends Screen {

    private static final int LEFT_PALETTE_W = 86;
    private static final int RIGHT_SIDE_W = 166;
    private static final int[] DIAL_SEGMENT_PRESETS = {2, 3, 4, 5, 6, 7, 8, 10, 20, 25, 50, 100};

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
    private boolean cancelled = false;
    private boolean committedOnClose = false;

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
        int centerLeft = LEFT_PALETTE_W + 14;
        int centerRight = this.width - RIGHT_SIDE_W - 14;
        int availW = Math.max(120, centerRight - centerLeft);
        int availH = Math.max(120, this.height - 36);
        this.cellPx = Math.min((double) availW / totalW, (double) availH / totalH);
        this.gridPixelW = (int) Math.round(totalW * cellPx);
        this.gridPixelH = (int) Math.round(totalH * cellPx);
        this.gridX = centerLeft + Math.max(0, (availW - gridPixelW) / 2);
        this.gridY = 26 + Math.max(0, (availH - gridPixelH) / 2);

        refreshPanelWidgets();
    }

    @Override
    public void onClose() {
        if (!cancelled && !committedOnClose) {
            saveInspectorFields();
            ModMessages.sendToServer(new UpdateControlConsolePacket(console.getBlockPos(), draftTitle, draftWidgets, draftAutoGroup));
            committedOnClose = true;
        }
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
        int minX = console.getMarginSide();
        int maxX = Math.max(minX + 4, totalW - console.getMarginSide());
        int minY = console.getMarginBack();
        int maxY = Math.max(minY + 4, totalH - console.getMarginFront());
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
        created.channel = ControlConsoleBlockEntity.TYPE_NAMES[type] + "-" + nextId;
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

    private static int stepDialSegments(int current, int dir) {
        int idx = 0;
        for (int i = 0; i < DIAL_SEGMENT_PRESETS.length; i++) {
            if (DIAL_SEGMENT_PRESETS[i] <= current) idx = i;
        }
        int next = Math.max(0, Math.min(DIAL_SEGMENT_PRESETS.length - 1, idx + dir));
        return DIAL_SEGMENT_PRESETS[next];
    }

    private void refreshPanelWidgets() {
        this.clearWidgets();
        if (selectedIndex >= draftWidgets.size()) {
            selectedIndex = draftWidgets.size() - 1;
        }

        // 左侧垂直组件布置栏（9 种控件竖向排列，点击即添加）
        addTypeBtns.clear();
        addTypeBtnTypes.clear();
        int lx = 10;
        int ly = 36;
        int btnW = LEFT_PALETTE_W - 8;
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
            final int type = t;
            CreateStyleButton addBtn = this.addRenderableWidget(new CreateStyleButton(lx, ly, btnW, 17, Component.literal(lbl),
                    b -> addNewWidget(type), CreateStyleButton.Style.WOOD));
            addTypeBtns.add(addBtn);
            addTypeBtnTypes.add(type);
            ly += 19;
        }

        // 右侧属性侧边栏
        int sideW = RIGHT_SIDE_W;
        int rx = this.width - sideW - 6;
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
            int deleteBtnY = ry + 182;

            if (cur.type == ControlConsoleBlockEntity.TYPE_DIAL) {
                int segs = Math.max(2, Math.min(100, cur.dialSegments));
                String segLabel = (segs <= 8)
                        ? ("精度:" + segs + "段(小灯)")
                        : (segs == 100 ? "精度:1%(弧表)" : ("精度:" + segs + "段(弧表)"));
                this.addRenderableWidget(new CreateStyleButton(rx + 6, ry + 122, 20, 16, Component.literal("-"), b -> {
                    saveInspectorFields();
                    cur.dialSegments = stepDialSegments(cur.dialSegments, -1);
                    refreshPanelWidgets();
                }, CreateStyleButton.Style.WOOD));
                this.addRenderableWidget(new CreateStyleButton(rx + 28, ry + 122, sideW - 56, 16,
                        Component.literal(segLabel), b -> {}, CreateStyleButton.Style.WOOD));
                this.addRenderableWidget(new CreateStyleButton(rx + sideW - 26, ry + 122, 20, 16, Component.literal("+"), b -> {
                    saveInspectorFields();
                    cur.dialSegments = stepDialSegments(cur.dialSegments, 1);
                    refreshPanelWidgets();
                }, CreateStyleButton.Style.WOOD));

                this.addRenderableWidget(new CreateStyleButton(rx + 6, ry + 142, sideW - 12, 16,
                        Component.literal("指针颜色: " + ControlConsoleBlockEntity.COLOR_NAMES[cur.colorIndex]), b -> {
                    saveInspectorFields();
                    cur.colorIndex = (cur.colorIndex + 1) % ControlConsoleBlockEntity.WIDGET_COLORS.length;
                    refreshPanelWidgets();
                }, CreateStyleButton.Style.WOOD));
                deleteBtnY = ry + 164;
            } else if (isScaleWidget) {
                int lowPct = Math.round(cur.lowSplit * 100.0F);
                int highPct = Math.round(cur.highSplit * 100.0F);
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
                deleteBtnY = ry + 148;
            }

            this.addRenderableWidget(new CreateStyleButton(rx + 6, deleteBtnY, sideW - 12, 17,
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
                Component.literal("取消"), b -> {
            this.cancelled = true;
            this.onClose();
        }, CreateStyleButton.Style.WOOD));
        this.addRenderableWidget(new CreateStyleButton(rx + 84, this.height - 28, 76, 18,
                Component.literal("保存布局"), b -> {
            saveInspectorFields();
            ModMessages.sendToServer(new UpdateControlConsolePacket(console.getBlockPos(), draftTitle, draftWidgets, draftAutoGroup));
            this.committedOnClose = true;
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

            int minX = console.getMarginSide();
            int maxX = Math.max(minX + 4, totalW - console.getMarginSide());
            int minY = console.getMarginBack();
            int maxY = Math.max(minY + 4, totalH - console.getMarginFront());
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
        // 顶部简洁标题条
        gui.fill(0, 0, this.width, 20, 0xCC1E222A);
        gui.drawString(this.font, "控制台布置 (" + console.getSpanW() + "×" + console.getSpanD() + " = "
                + console.getTotalGridW() + "×" + console.getTotalGridH() + "格) — 左侧点选添加，拖拽移动/缩放",
                10, 6, 0xFFF2D272, false);

        // 左侧组件布置面板底框
        int leftH = Math.min(this.height - 28, 198);
        CreateLogisticsGuiHelper.drawWoodPlankBody(gui, 4, 22, LEFT_PALETTE_W + 4, leftH);
        gui.drawString(this.font, "组件布置", 12, 25, 0xFFF2D272, false);

        // 32×32 俯视交互面板底图
        gui.fill(gridX - 3, gridY - 3, gridX + gridPixelW + 3, gridY + gridPixelH + 3, ControlTerminalScreen.COL_BRASS_ACCENT);
        gui.fill(gridX, gridY, gridX + gridPixelW, gridY + gridPixelH, 0xD820242C);

        int totalW = console.getTotalGridW();
        int totalH = console.getTotalGridH();
        for (int gx = 0; gx <= totalW; gx += 4) {
            int px = gridX + (int) Math.round(gx * cellPx);
            int col = (gx % 32 == 0) ? 0x55F2D272 : 0x1AFFFFFF;
            gui.fill(px, gridY, px + 1, gridY + gridPixelH, col);
        }
        for (int gy = 0; gy <= totalH; gy += 4) {
            int py = gridY + (int) Math.round(gy * cellPx);
            int col = (gy % 32 == 0) ? 0x55F2D272 : 0x1AFFFFFF;
            gui.fill(gridX, py, gridX + gridPixelW, py + 1, col);
        }

        // 标示外框禁放区（水平有 1px 斜围边，垂直无围边）
        int safeX1 = gridX + (int) Math.round(console.getMarginSide() * cellPx);
        int safeX2 = gridX + (int) Math.round((totalW - console.getMarginSide()) * cellPx);
        int safeY1 = gridY + (int) Math.round(console.getMarginBack() * cellPx);
        int safeY2 = gridY + (int) Math.round((totalH - console.getMarginFront()) * cellPx);
        int deadCol = 0xAA101318;
        gui.fill(gridX, gridY, gridX + gridPixelW, safeY1, deadCol);
        gui.fill(gridX, safeY2, gridX + gridPixelW, gridY + gridPixelH, deadCol);
        gui.fill(gridX, safeY1, safeX1, safeY2, deadCol);
        gui.fill(safeX2, safeY1, gridX + gridPixelW, safeY2, deadCol);
        int safeBorder = 0xAAF2D272;
        gui.fill(safeX1, safeY1, safeX2, safeY1 + 1, safeBorder);
        gui.fill(safeX1, safeY2 - 1, safeX2, safeY2, safeBorder);
        gui.fill(safeX1, safeY1, safeX1 + 1, safeY2, safeBorder);
        gui.fill(safeX2 - 1, safeY1, safeX2, safeY2, safeBorder);

        // 以微缩 2D 实物模型绘制所有已放置的组件
        for (int i = 0; i < draftWidgets.size(); i++) {
            ControlConsoleBlockEntity.ConsoleWidget w = draftWidgets.get(i);
            int x1 = gridX + (int) Math.round(w.gx * cellPx);
            int y1 = gridY + (int) Math.round(w.gy * cellPx);
            int x2 = gridX + (int) Math.round((w.gx + w.gw) * cellPx);
            int y2 = gridY + (int) Math.round((w.gy + w.gh) * cellPx);
            boolean sel = (i == selectedIndex);

            renderWidgetModelPreview(gui, w, x1, y1, x2, y2);

            if (sel) {
                int border = 0xFFF2D272;
                gui.fill(x1, y1, x2, y1 + 1, border);
                gui.fill(x1, y2 - 1, x2, y2, border);
                gui.fill(x1, y1, x1 + 1, y2, border);
                gui.fill(x2 - 1, y1, x2, y2, border);
                gui.fill(x2 - 5, y2 - 5, x2 + 1, y2 + 1, 0xFFF2D272);
            }

            // 底部小标签（仅当空间够宽时显示）
            int boxW = x2 - x1;
            int boxH = y2 - y1;
            if (boxW >= 22 && boxH >= 18) {
                String title = (w.label == null || w.label.isBlank()) ? ControlConsoleBlockEntity.TYPE_NAMES[w.type] : w.label;
                if (title.length() > 5) title = title.substring(0, 5);
                int tw = this.font.width(title);
                if (tw <= boxW - 2) {
                    gui.drawString(this.font, title, x1 + (boxW - tw) / 2, y2 - 9, 0xFFEFE6D5, true);
                }
            }
        }

        // 右侧属性栏
        int sideW = RIGHT_SIDE_W;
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
                    + " (" + cur.gw + "×" + cur.gh + ", 限" + b[2] + "~" + b[4] + ")", rx + 6, ry + 26, 0xFFF2D272, false);
            gui.drawString(this.font, "标签:", rx + 6, ry + 46, 0xFFF2E6D0, false);
            gui.drawString(this.font, "频道:", rx + 6, ry + 66, 0xFFF2E6D0, false);
            gui.drawString(this.font, "范围:", rx + 6, ry + 86, 0xFFF2E6D0, false);
            gui.drawString(this.font, "~", rx + 95, ry + 86, 0xFFF2E6D0, false);
            gui.drawString(this.font, "步长:", rx + 6, ry + 106, 0xFFF2E6D0, false);
        } else {
            gui.drawString(this.font, "点击中央模型编辑", rx + 10, ry + 44, 0xFFB8A98F, false);
            gui.drawString(this.font, "或点左侧按钮布置", rx + 10, ry + 58, 0xFFB8A98F, false);
        }

        super.render(gui, mouseX, mouseY, partialTick);

        if (!costWarningMsg.isEmpty() && System.currentTimeMillis() < costWarningUntilMs) {
            int tw = this.font.width(costWarningMsg);
            int wx = Math.max(8, (this.width - tw) / 2 - 8);
            int wy = 24;
            gui.fill(wx - 4, wy - 3, wx + tw + 6, wy + 12, 0xE8641E1E);
            gui.drawString(this.font, costWarningMsg, wx + 1, wy, 0xFFFFD4D4, false);
        }

        // 悬停左侧添加按钮时显示所需物品与当前背包剩余数量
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

    /**
     * 在布置网格上绘制逼真的俯视微缩 2D 实物模型（替代单调纯色方框）。
     */
    private void renderWidgetModelPreview(GuiGraphics gui, ControlConsoleBlockEntity.ConsoleWidget w,
                                          int x1, int y1, int x2, int y2) {
        int bw = Math.max(6, x2 - x1);
        int bh = Math.max(6, y2 - y1);
        int cx = (x1 + x2) / 2;
        int cy = (y1 + y2) / 2;
        int col = w.getColorRgb();
        int darkCol = darken(col, 0.55F);
        int hiCol = brighten(col, 1.25F);

        // 工业深灰金属底座 + 立体倒角边
        gui.fill(x1 + 1, y1 + 1, x2 - 1, y2 - 1, 0xFF2A2F38);
        gui.fill(x1 + 1, y1 + 1, x2 - 1, y1 + 2, 0xFF454D5C);
        gui.fill(x1 + 1, y2 - 2, x2 - 1, y2 - 1, 0xFF171A20);

        switch (w.type) {
            case ControlConsoleBlockEntity.TYPE_BUTTON -> {
                int padX = Math.max(2, bw / 6);
                int padY = Math.max(2, bh / 6);
                gui.fill(x1 + padX - 1, y1 + padY - 1, x2 - padX + 1, y2 - padY + 1, 0xFF14171D);
                gui.fill(x1 + padX, y1 + padY, x2 - padX, y2 - padY, col);
                gui.fill(x1 + padX, y1 + padY, x2 - padX, y1 + padY + 2, hiCol);
                gui.fill(x1 + padX, y2 - padY - 2, x2 - padX, y2 - padY, darkCol);
            }
            case ControlConsoleBlockEntity.TYPE_LEVER -> {
                int slotW = Math.max(3, bw / 4);
                gui.fill(cx - slotW / 2, y1 + 3, cx + slotW / 2 + 1, y2 - 3, 0xFF121419);
                // 黄铜杆身
                gui.fill(cx - 1, cy - bh / 4, cx + 2, cy + 2, 0xFFC8A04A);
                // 顶部彩色拉球
                int kr = Math.max(3, Math.min(bw, bh) / 5);
                gui.fill(cx - kr, y1 + 3, cx + kr, y1 + 3 + kr * 2, col);
                gui.fill(cx - kr, y1 + 3, cx + kr, y1 + 4, hiCol);
            }
            case ControlConsoleBlockEntity.TYPE_SWITCH -> {
                int padX = Math.max(2, bw / 6);
                int padY = Math.max(2, bh / 6);
                // 翘板外壳
                gui.fill(x1 + padX, y1 + padY, x2 - padX, y2 - padY, 0xFF3E444F);
                gui.fill(x1 + padX, cy, x2 - padX, y2 - padY, 0xFF282C34);
                // 发光指示条
                gui.fill(x1 + padX + 2, y1 + padY + 2, x2 - padX - 2, y1 + padY + 5, col);
            }
            case ControlConsoleBlockEntity.TYPE_SLIDER -> {
                boolean horiz = bw >= bh;
                if (horiz) {
                    int tx1 = x1 + 3;
                    int tx2 = x2 - 3;
                    int segs = 9;
                    int sw = Math.max(1, (tx2 - tx1) / segs);
                    for (int s = 0; s < segs; s++) {
                        float f = (s + 0.5F) / segs;
                        gui.fill(tx1 + s * sw, y1 + 3, tx1 + (s + 1) * sw - 1, y1 + Math.max(5, bh / 3), w.getScaleColorForFraction(f));
                    }
                    // 滑槽 + 黄铜滑块
                    gui.fill(tx1, cy + 1, tx2, cy + Math.max(3, bh / 6), 0xFF101317);
                    int kx = (tx1 + tx2) / 2;
                    gui.fill(kx - 3, cy - 2, kx + 3, y2 - 3, 0xFFD4AC52);
                    gui.fill(kx - 3, cy - 2, kx + 3, cy - 1, 0xFFF2D272);
                } else {
                    int ty1 = y1 + 3;
                    int ty2 = y2 - 3;
                    int segs = 9;
                    int sh = Math.max(1, (ty2 - ty1) / segs);
                    for (int s = 0; s < segs; s++) {
                        float f = 1.0F - (s + 0.5F) / segs;
                        gui.fill(x1 + 3, ty1 + s * sh, x1 + Math.max(5, bw / 3), ty1 + (s + 1) * sh - 1, w.getScaleColorForFraction(f));
                    }
                    gui.fill(cx + 1, ty1, cx + Math.max(3, bw / 6), ty2, 0xFF101317);
                    int ky = (ty1 + ty2) / 2;
                    gui.fill(cx - 2, ky - 3, x2 - 3, ky + 3, 0xFFD4AC52);
                }
            }
            case ControlConsoleBlockEntity.TYPE_DIAL -> {
                int r = Math.max(4, Math.min(bw, bh) * 3 / 10);
                int tickR = Math.max(r + 2, Math.min(bw, bh) * 42 / 100);
                int segs = Math.max(2, Math.min(100, w.dialSegments));
                if (segs <= 8) {
                    // 2~8 段小灯预览
                    for (int t = 0; t < segs; t++) {
                        float tf = t / (float) (segs - 1);
                        double rad = Math.toRadians(-135.0 + tf * 270.0);
                        int lx = cx + (int) Math.round(Math.sin(rad) * tickR);
                        int ly = cy - (int) Math.round(Math.cos(rad) * tickR);
                        int sc = w.getScaleColorForFraction(tf);
                        gui.fill(lx - 2, ly - 2, lx + 2, ly + 2, 0xFF111419);
                        gui.fill(lx - 1, ly - 1, lx + 1, ly + 1, sc);
                    }
                } else {
                    // >8 段平滑弧形刻度表预览
                    int pts = 28;
                    for (int s = 0; s < pts; s++) {
                        float tf = (s + 0.5F) / pts;
                        double rad = Math.toRadians(-135.0 + tf * 270.0);
                        int ax = cx + (int) Math.round(Math.sin(rad) * tickR);
                        int ay = cy - (int) Math.round(Math.cos(rad) * tickR);
                        int sc = (tf <= 0.65F) ? w.getScaleColorForFraction(tf) : 0xFF20252E;
                        gui.fill(ax - 1, ay - 1, ax + 2, ay + 2, sc);
                    }
                }
                // 正八边形黄铜旋钮（用十字切角近似正八边形）
                int cut = Math.max(1, r / 3);
                gui.fill(cx - r + cut, cy - r, cx + r - cut, cy + r, 0xFFC89E46);
                gui.fill(cx - r, cy - r + cut, cx + r, cy + r - cut, 0xFFC89E46);
                gui.fill(cx - r + cut, cy - r, cx + r - cut, cy - r + 1, 0xFFF0CC74);
                // 指针条
                gui.fill(cx - 1, cy - r + 1, cx + 1, cy + 1, col);
            }
            case ControlConsoleBlockEntity.TYPE_GAUGE -> {
                int r = Math.max(4, Math.min(bw, bh) * 4 / 10);
                // 象牙色表盘
                gui.fill(cx - r, cy - r, cx + r, cy + r, 0xFFE5DFC8);
                for (int t = 0; t <= 10; t++) {
                    float tf = t / 10.0F;
                    double rad = Math.toRadians(-135.0 + tf * 270.0);
                    int tx = cx + (int) Math.round(Math.sin(rad) * (r * 0.78));
                    int ty = cy - (int) Math.round(Math.cos(rad) * (r * 0.78));
                    gui.fill(tx - 1, ty - 1, tx + 1, ty + 1, w.getScaleColorForFraction(tf));
                }
                // 红色指针 + 黄铜轴心
                gui.fill(cx - 1, cy - r + 3, cx + 1, cy + 1, 0xFFD92B24);
                gui.fill(cx - 2, cy - 2, cx + 2, cy + 2, 0xFFC2963E);
            }
            case ControlConsoleBlockEntity.TYPE_LAMP -> {
                int padX = Math.max(2, bw / 5);
                int padY = Math.max(2, bh / 5);
                gui.fill(x1 + padX - 1, y1 + padY - 1, x2 - padX + 1, y2 - padY + 1, 0xFF14181E);
                gui.fill(x1 + padX, y1 + padY, x2 - padX, y2 - padY, col);
                gui.fill(x1 + padX + 1, y1 + padY + 1, cx, cy, hiCol);
            }
            case ControlConsoleBlockEntity.TYPE_MINI_DISPLAY -> {
                gui.fill(x1 + 3, y1 + 3, x2 - 3, y2 - 3, 0xFF0A1114);
                gui.fill(x1 + 5, cy - 2, x2 - 5, cy, col);
                gui.fill(x1 + 5, cy + 2, cx + 2, cy + 3, darkCol);
            }
            case ControlConsoleBlockEntity.TYPE_KEYPAD -> {
                int dispH = Math.max(4, bh / 5);
                gui.fill(x1 + 3, y1 + 3, x2 - 3, y1 + 3 + dispH, 0xFF0C1814);
                gui.fill(x1 + 5, y1 + 5, x2 - 5, y1 + 3 + dispH - 2, col);
                int padY1 = y1 + 5 + dispH;
                int padY2 = y2 - 3;
                int cellW = Math.max(2, (bw - 6) / 3);
                int cellH = Math.max(2, (padY2 - padY1) / 4);
                for (int r = 0; r < 4; r++) {
                    for (int c = 0; c < 3; c++) {
                        int idx = r * 3 + c;
                        int kx1 = x1 + 3 + c * cellW + 1;
                        int ky1 = padY1 + r * cellH + 1;
                        int kx2 = Math.max(kx1 + 1, x1 + 3 + (c + 1) * cellW - 1);
                        int ky2 = Math.max(ky1 + 1, padY1 + (r + 1) * cellH - 1);
                        int kCol = (idx == 9) ? 0xFFB83636 : (idx == 11 ? 0xFF34A853 : 0xFF565E6B);
                        gui.fill(kx1, ky1, kx2, ky2, kCol);
                    }
                }
            }
            default -> {}
        }
    }

    private static int darken(int argb, float factor) {
        int a = (argb >>> 24) & 0xFF;
        int r = Math.max(0, Math.min(255, Math.round(((argb >> 16) & 0xFF) * factor)));
        int g = Math.max(0, Math.min(255, Math.round(((argb >> 8) & 0xFF) * factor)));
        int b = Math.max(0, Math.min(255, Math.round((argb & 0xFF) * factor)));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int brighten(int argb, float factor) {
        return darken(argb, factor);
    }
}
