package com.minecart.create_electronic_revolution.client.screen;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.content.graph.GraphNode;
import com.minecart.create_electronic_revolution.content.graph.GraphWire;
import com.minecart.create_electronic_revolution.content.graph.NodeGraph;
import com.minecart.create_electronic_revolution.content.graph.NodeType;
import com.minecart.create_electronic_revolution.content.rack.ComputerState;
import com.minecart.create_electronic_revolution.content.rack.ControlTerminalBlockEntity;
import com.minecart.create_electronic_revolution.content.rack.RackClusterSnapshot;
import com.minecart.create_electronic_revolution.content.rack.menu.ControlTerminalMenu;
import com.minecart.create_electronic_revolution.network.ModMessages;
import com.minecart.create_electronic_revolution.network.packet.SaveGraphPacket;
import com.minecart.create_electronic_revolution.network.packet.TerminalActionPacket;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 控制终端：机械动力风格节点图编辑器（支持机械蓝图 / Scratch直白双风格、设置浮层、编辑/布线双模式、
 * 重叠连线自动变色、线节点折点、常数拖入运算自动融合、变量读写、右键菜单及拉长大中小范围封装）。
 */
public class ControlTerminalScreen extends AbstractContainerScreen<ControlTerminalMenu> {

    private static final int TOP_BAR_H = 34;
    private static final int PALETTE_W = 116;
    private static final int NODE_W = 114;
    private static final int HEADER_H = 15;
    private static final int PIN_ROW_H = 14;
    private static final int PARAM_ROW_H = 16;
    private static final int FOOTER_H = 13;
    private static final int PIN_HIT_RADIUS = 8;

    private static final int COL_PARCHMENT_TOP = 0xFFE8DFC9;
    private static final int COL_PARCHMENT_MID = 0xFFD9CCB2;
    private static final int COL_PARCHMENT_SHADOW = 0xFFA6967A;
    private static final int COL_WOOD_OUTER = 0xFF2B1C14;
    private static final int COL_WOOD_LIGHT = 0xFF83604B;
    private static final int COL_WOOD_PANEL = 0xFF634636;
    private static final int COL_WOOD_WELL = 0xFF473125;
    private static final int COL_CANVAS_BG = 0xFF343538;
    private static final int COL_CANVAS_DOT = 0xFF4B4D52;
    private static final int COL_BRASS_ACCENT = 0xFFC8A458;
    private static final int COL_SELECT_GOLD = 0xFFF2D272;

    // 重叠连线自动分色调色板
    private static final int[] OVERLAP_WIRE_PALETTE = {
            0xFF5CC8E8, // 天蓝
            0xFFE87A5C, // 珊瑚橙
            0xFFB87BE8, // 紫罗兰
            0xFF8CE068, // 嫩绿
            0xFFF2B84B, // 琥珀黄
            0xFFE86EA8  // 玫红
    };

    private NodeGraph localGraph = new NodeGraph();
    private NodeType.Category selectedCategory = NodeType.Category.IO;

    // 编辑模式 vs 布线模式（布线模式锁定节点位置，点线创建折点/线节点）
    private boolean routingMode = false;
    private GraphWire draggingWaypointWire = null;
    private int draggingWaypointIndex = -1;

    // 设置浮层开关
    private boolean settingsOpen = false;
    private CreateStyleButton settingStyleBtn;
    private CreateStyleButton settingMouseBtn;
    private CreateStyleButton settingFuseBtn;
    private CreateStyleButton settingWireColorBtn;
    private CreateStyleButton settingCloseBtn;

    // 右键快捷菜单
    private boolean contextMenuOpen = false;
    private int contextMenuX;
    private int contextMenuY;
    private double contextWorldX;
    private double contextWorldY;
    private int contextTargetNodeId = -1;
    private final List<ContextMenuItem> contextMenuItems = new ArrayList<>();
    private double rightPressStartX;
    private double rightPressStartY;
    private boolean rightPressPendingMenu = false;
    private int rightPressNodeId = -1;

    // 封装范围编辑模式状态
    private GraphNode editingModule = null;
    private GraphNode editingCanvasInstance = null;
    private int editingScopeTier = 1; // 0=小 440x210, 1=中 680x300, 2=大 960x420
    private double savedMainPanX = 24.0;
    private double savedMainPanY = 24.0;
    private float savedMainZoom = 1.0F;

    // 视角平移与缩放（20% ~ 200%）
    private double panX = 24.0;
    private double panY = 24.0;
    private float zoom = 1.0F;

    private boolean panning = false;
    private double panStartMouseX;
    private double panStartMouseY;
    private double panStartX;
    private double panStartY;

    // 多选与框选
    private final Set<Integer> selectedNodeIds = new HashSet<>();
    private boolean boxSelecting = false;
    private double boxStartX;
    private double boxStartY;
    private double boxEndX;
    private double boxEndY;

    // 双击检测
    private int lastClickedNodeId = -1;
    private long lastClickTimeMs = 0L;

    // 多节点联动拖拽
    private boolean draggingSelection = false;
    private double dragStartWorldX;
    private double dragStartWorldY;
    private final Map<Integer, int[]> dragInitialPos = new HashMap<>();

    // 连线状态
    private int wiringFromNodeId = -1;
    private int wiringFromPin = -1;
    private double wireStartMouseX;
    private double wireStartMouseY;

    // 文本编辑（频段名 / 变量名 / 封装端口名 / 模块名）
    private GraphNode editingTextNode = null;
    private boolean editingModuleTitle = false;
    private EditBox textEditBox;
    private CreateStyleButton textApplyBtn;

    // 顶栏按钮
    private CreateStyleButton powerButton;
    private CreateStyleButton autoBootButton;
    private CreateStyleButton burnDiskButton;
    private CreateStyleButton loadDiskButton;
    private CreateStyleButton packButton;
    private CreateStyleButton modeToggleButton;
    private CreateStyleButton settingsButton;
    private CreateStyleButton resetViewButton;

    // 封装编辑模式顶栏按钮（独立 小/中/大 按钮 + 改名/完成/取消）
    private CreateStyleButton scopeSmallBtn;
    private CreateStyleButton scopeMediumBtn;
    private CreateStyleButton scopeLargeBtn;
    private CreateStyleButton renameModuleButton;
    private CreateStyleButton finishModuleButton;
    private CreateStyleButton cancelModuleButton;

    // 左侧元件栏
    private final List<CreateStyleButton> categoryButtons = new ArrayList<>();
    private final List<PaletteRow> paletteRows = new ArrayList<>();
    private double paletteScroll = 0.0;
    private int paletteContentHeight = 0;

    private String statusToast = "";
    private int statusToastTicks = 0;

    private static final class PaletteRow {
        final CreateStyleButton primary;
        final CreateStyleButton secondary;

        PaletteRow(CreateStyleButton primary, CreateStyleButton secondary) {
            this.primary = primary;
            this.secondary = secondary;
        }
    }

    private static final class ContextMenuItem {
        final String label;
        final Runnable action;

        ContextMenuItem(String label, Runnable action) {
            this.label = label;
            this.action = action;
        }
    }

    public ControlTerminalScreen(ControlTerminalMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    private boolean isLeftPanMode() {
        return !Config.SPEC.isLoaded() || Config.EDITOR_LEFT_DRAG_PANS.get();
    }

    private boolean isScratchStyle() {
        return Config.SPEC.isLoaded() && Config.EDITOR_SCRATCH_STYLE.get();
    }

    private boolean isAutoFuseEnabled() {
        return !Config.SPEC.isLoaded() || Config.EDITOR_AUTO_FUSE_CONSTANT.get();
    }

    private boolean isOverlapWireColorEnabled() {
        return !Config.SPEC.isLoaded() || Config.EDITOR_OVERLAP_WIRE_COLOR.get();
    }

    private int panMouseButton() {
        return isLeftPanMode() ? 0 : 1;
    }

    private int selectMouseButton() {
        return isLeftPanMode() ? 1 : 0;
    }

    private NodeGraph activeGraph() {
        if (editingModule != null) {
            if (editingModule.subGraph == null) {
                editingModule.subGraph = new NodeGraph();
            }
            return editingModule.subGraph;
        }
        return localGraph;
    }

    @Override
    protected void init() {
        this.imageWidth = Math.min(this.width - 18, 496);
        this.imageHeight = Math.min(this.height - 18, 306);
        super.init();

        ControlTerminalBlockEntity be = menu.getBlockEntity();
        if (be != null && localGraph.isEmpty() && localGraph.getModuleLibrary().isEmpty()
                && (!be.getNodeGraph().isEmpty() || !be.getNodeGraph().getModuleLibrary().isEmpty())) {
            this.localGraph = be.getNodeGraph().copy();
        }

        int x = this.leftPos;
        int y = this.topPos;
        int btnY = y + 8;
        int rx = x + imageWidth - 5;

        // 通用右侧三键：复位(⌂) | 设置(⚙) | 模式(编辑/布线)
        rx -= 19;
        this.resetViewButton = addRenderableWidget(new CreateStyleButton(
                rx, btnY, 18, 18,
                Component.literal("⌂"),
                b -> {
                    panX = 24.0;
                    panY = 24.0;
                    zoom = 1.0F;
                },
                CreateStyleButton.Style.WOOD));

        rx -= 20;
        this.settingsButton = addRenderableWidget(new CreateStyleButton(
                rx, btnY, 18, 18,
                Component.literal("⚙"),
                b -> {
                    closeContextMenu();
                    settingsOpen = !settingsOpen;
                    refreshSettingsWidgets();
                },
                CreateStyleButton.Style.WOOD));

        rx -= 34;
        this.modeToggleButton = addRenderableWidget(new CreateStyleButton(
                rx, btnY, 32, 18,
                Component.translatable("gui.create_electronic_revolution.button.mode_edit"),
                b -> {
                    routingMode = !routingMode;
                    draggingSelection = false;
                    wiringFromNodeId = -1;
                    wiringFromPin = -1;
                    updateModeButtonVisual();
                    if (routingMode) {
                        showToast(Component.translatable("gui.create_electronic_revolution.toast.route_hint").getString());
                    }
                },
                CreateStyleButton.Style.WOOD));

        // 主模式顶栏按钮
        int mainRx = rx;
        mainRx -= 32;
        this.packButton = addRenderableWidget(new CreateStyleButton(
                mainRx, btnY, 30, 18,
                Component.translatable("gui.create_electronic_revolution.button.pack"),
                b -> handlePackButton(),
                CreateStyleButton.Style.WOOD));

        mainRx -= 32;
        this.loadDiskButton = addRenderableWidget(new CreateStyleButton(
                mainRx, btnY, 30, 18,
                Component.translatable("gui.create_electronic_revolution.button.load_disk"),
                b -> {
                    ModMessages.sendToServer(new TerminalActionPacket(menu.getBlockPos(), TerminalActionPacket.Action.LOAD_FROM_DISK));
                    showToast(Component.translatable("gui.create_electronic_revolution.toast.loading_disk").getString());
                },
                CreateStyleButton.Style.WOOD));

        mainRx -= 32;
        this.burnDiskButton = addRenderableWidget(new CreateStyleButton(
                mainRx, btnY, 30, 18,
                Component.translatable("gui.create_electronic_revolution.button.burn_disk"),
                b -> {
                    syncGraphToServer();
                    ModMessages.sendToServer(new TerminalActionPacket(menu.getBlockPos(), TerminalActionPacket.Action.BURN_TO_DISK));
                    showToast(Component.translatable("gui.create_electronic_revolution.toast.burning_disk").getString());
                },
                CreateStyleButton.Style.WOOD));

        mainRx -= 46;
        this.autoBootButton = addRenderableWidget(new CreateStyleButton(
                mainRx, btnY, 44, 18,
                Component.translatable("gui.create_electronic_revolution.button.auto_boot_short_off"),
                b -> ModMessages.sendToServer(new TerminalActionPacket(menu.getBlockPos(), TerminalActionPacket.Action.TOGGLE_AUTO_BOOT)),
                CreateStyleButton.Style.WOOD));

        mainRx -= 34;
        this.powerButton = addRenderableWidget(new CreateStyleButton(
                mainRx, btnY, 32, 18,
                Component.translatable("gui.create_electronic_revolution.button.boot_short"),
                b -> {
                    syncGraphToServer();
                    ControlTerminalBlockEntity terminal = menu.getBlockEntity();
                    boolean active = terminal != null && terminal.getComputerState().isActive();
                    ModMessages.sendToServer(new TerminalActionPacket(
                            menu.getBlockPos(),
                            active ? TerminalActionPacket.Action.SHUTDOWN : TerminalActionPacket.Action.BOOT));
                },
                CreateStyleButton.Style.BRASS));

        // 封装编辑模式顶栏按钮：小 | 中 | 大 | 改名 | 完成 | 取消
        int subRx = rx;
        subRx -= 32;
        this.cancelModuleButton = addRenderableWidget(new CreateStyleButton(
                subRx, btnY, 30, 18,
                Component.translatable("gui.create_electronic_revolution.button.cancel_pack"),
                b -> cancelModuleEdit(),
                CreateStyleButton.Style.WOOD));

        subRx -= 34;
        this.finishModuleButton = addRenderableWidget(new CreateStyleButton(
                subRx, btnY, 32, 18,
                Component.translatable("gui.create_electronic_revolution.button.finish_pack"),
                b -> finishModuleEdit(),
                CreateStyleButton.Style.BRASS));

        subRx -= 32;
        this.renameModuleButton = addRenderableWidget(new CreateStyleButton(
                subRx, btnY, 30, 18,
                Component.literal("改名"),
                b -> beginModuleTitleEdit(),
                CreateStyleButton.Style.WOOD));

        subRx -= 20;
        this.scopeLargeBtn = addRenderableWidget(new CreateStyleButton(
                subRx, btnY, 18, 18,
                Component.literal("大"),
                b -> setScopeSize(2),
                CreateStyleButton.Style.WOOD));

        subRx -= 20;
        this.scopeMediumBtn = addRenderableWidget(new CreateStyleButton(
                subRx, btnY, 18, 18,
                Component.literal("中"),
                b -> setScopeSize(1),
                CreateStyleButton.Style.WOOD));

        subRx -= 20;
        this.scopeSmallBtn = addRenderableWidget(new CreateStyleButton(
                subRx, btnY, 18, 18,
                Component.literal("小"),
                b -> setScopeSize(0),
                CreateStyleButton.Style.WOOD));

        // 左侧 6 大分类按钮（3×2 对称网格）
        categoryButtons.clear();
        NodeType.Category[] cats = NodeType.Category.values();
        int catY = y + TOP_BAR_H + 6;
        for (int i = 0; i < cats.length; i++) {
            NodeType.Category cat = cats[i];
            int cx = x + 5 + (i % 2) * 54;
            int cy = catY + (i / 2) * 17;
            CreateStyleButton cb = addRenderableWidget(new CreateStyleButton(
                    cx, cy, 52, 15,
                    Component.translatable(cat.getTranslationKey()),
                    b -> {
                        selectedCategory = cat;
                        paletteScroll = 0.0;
                        updateCategorySelection();
                        rebuildPaletteButtons();
                    },
                    CreateStyleButton.Style.WOOD));
            cb.setSelected(cat == selectedCategory);
            categoryButtons.add(cb);
        }

        // 设置浮层内的配置按钮（单独渲染与派发事件，避免被画布或普通按钮遮挡）
        int sx = this.leftPos + (this.imageWidth - 250) / 2;
        int sy = this.topPos + (this.imageHeight - 148) / 2;
        this.settingStyleBtn = new CreateStyleButton(sx + 122, sy + 28, 114, 18, Component.empty(), b -> {
            if (Config.SPEC.isLoaded()) {
                Config.EDITOR_SCRATCH_STYLE.set(!Config.EDITOR_SCRATCH_STYLE.get());
                Config.SPEC.save();
            }
            refreshSettingsWidgets();
        }, CreateStyleButton.Style.WOOD);

        this.settingMouseBtn = new CreateStyleButton(sx + 122, sy + 52, 114, 18, Component.empty(), b -> {
            if (Config.SPEC.isLoaded()) {
                Config.EDITOR_LEFT_DRAG_PANS.set(!Config.EDITOR_LEFT_DRAG_PANS.get());
                Config.SPEC.save();
            }
            refreshSettingsWidgets();
        }, CreateStyleButton.Style.WOOD);

        this.settingFuseBtn = new CreateStyleButton(sx + 122, sy + 76, 114, 18, Component.empty(), b -> {
            if (Config.SPEC.isLoaded()) {
                Config.EDITOR_AUTO_FUSE_CONSTANT.set(!Config.EDITOR_AUTO_FUSE_CONSTANT.get());
                Config.SPEC.save();
            }
            refreshSettingsWidgets();
        }, CreateStyleButton.Style.WOOD);

        this.settingWireColorBtn = new CreateStyleButton(sx + 122, sy + 100, 114, 18, Component.empty(), b -> {
            if (Config.SPEC.isLoaded()) {
                Config.EDITOR_OVERLAP_WIRE_COLOR.set(!Config.EDITOR_OVERLAP_WIRE_COLOR.get());
                Config.SPEC.save();
            }
            refreshSettingsWidgets();
        }, CreateStyleButton.Style.WOOD);

        this.settingCloseBtn = new CreateStyleButton(sx + 92, sy + 124, 66, 18, Component.literal("完成"), b -> {
            settingsOpen = false;
            refreshSettingsWidgets();
        }, CreateStyleButton.Style.BRASS);

        // 底部名称编辑浮框
        int editY = y + imageHeight - 24;
        this.textEditBox = new EditBox(this.font, x + PALETTE_W + 10, editY, 160, 16,
                Component.translatable("gui.create_electronic_revolution.channel_hint"));
        this.textEditBox.setMaxLength(40);
        this.textEditBox.setVisible(false);
        this.addRenderableWidget(this.textEditBox);

        this.textApplyBtn = addRenderableWidget(new CreateStyleButton(
                x + PALETTE_W + 174, editY - 1, 40, 18,
                Component.translatable("gui.create_electronic_revolution.button.apply"),
                b -> commitTextEdit(),
                CreateStyleButton.Style.BRASS));
        this.textApplyBtn.visible = false;

        updateModeButtonVisual();
        updateTopBarModeVisibility();
        refreshSettingsWidgets();
        rebuildPaletteButtons();
    }

    private void refreshSettingsWidgets() {
        settingsButton.setSelected(settingsOpen);
        settingStyleBtn.setMessage(Component.literal(isScratchStyle() ? "Scratch 直白积木" : "机械动力蓝图"));
        settingStyleBtn.setSelected(isScratchStyle());
        settingMouseBtn.setMessage(Component.literal(isLeftPanMode() ? "左键移动 / 右键选择" : "左键选择 / 右键移动"));
        settingFuseBtn.setMessage(Component.literal(isAutoFuseEnabled() ? "已开启" : "已关闭"));
        settingFuseBtn.setSelected(isAutoFuseEnabled());
        settingWireColorBtn.setMessage(Component.literal(isOverlapWireColorEnabled() ? "已开启" : "已关闭"));
        settingWireColorBtn.setSelected(isOverlapWireColorEnabled());
    }

    private void updateModeButtonVisual() {
        modeToggleButton.setMessage(Component.translatable(routingMode
                ? "gui.create_electronic_revolution.button.mode_route"
                : "gui.create_electronic_revolution.button.mode_edit"));
        modeToggleButton.setSelected(routingMode);
    }

    private void updateTopBarModeVisibility() {
        boolean inSub = (editingModule != null);
        powerButton.visible = !inSub;
        autoBootButton.visible = !inSub;
        burnDiskButton.visible = !inSub;
        loadDiskButton.visible = !inSub;
        packButton.visible = !inSub;

        scopeSmallBtn.visible = inSub;
        scopeMediumBtn.visible = inSub;
        scopeLargeBtn.visible = inSub;
        renameModuleButton.visible = inSub;
        finishModuleButton.visible = inSub;
        cancelModuleButton.visible = inSub;

        if (inSub) {
            scopeSmallBtn.setSelected(editingScopeTier == 0);
            scopeMediumBtn.setSelected(editingScopeTier == 1);
            scopeLargeBtn.setSelected(editingScopeTier == 2);
        }
    }

    private void updateCategorySelection() {
        NodeType.Category[] cats = NodeType.Category.values();
        for (int i = 0; i < categoryButtons.size() && i < cats.length; i++) {
            categoryButtons.get(i).setSelected(cats[i] == selectedCategory);
        }
    }

    private int paletteListLeft() { return this.leftPos + 4; }
    private int paletteListRight() { return this.leftPos + PALETTE_W - 3; }
    private int paletteDividerY() { return this.topPos + TOP_BAR_H + 59; }
    private int paletteListTop() { return this.topPos + TOP_BAR_H + 65; }
    private int paletteListBottom() { return this.topPos + this.imageHeight - 6; }

    private boolean insidePaletteList(double mx, double my) {
        return mx >= paletteListLeft() && mx <= paletteListRight()
                && my >= paletteListTop() && my <= paletteListBottom();
    }

    private double maxPaletteScroll() {
        int viewH = Math.max(1, paletteListBottom() - paletteListTop());
        return Math.max(0.0, paletteContentHeight - viewH);
    }

    private void updatePaletteButtonPositions() {
        int startY = paletteListTop() + 2 - (int) Math.round(paletteScroll);
        int step = 21;
        for (int i = 0; i < paletteRows.size(); i++) {
            PaletteRow row = paletteRows.get(i);
            int yPos = startY + i * step;
            row.primary.setY(yPos);
            if (row.secondary != null) {
                row.secondary.setY(yPos);
            }
        }
    }

    private void rebuildPaletteButtons() {
        paletteRows.clear();
        int btnH = 19;
        int step = 21;
        int fullW = PALETTE_W - 15;

        if (selectedCategory == NodeType.Category.MODULE) {
            if (editingModule != null) {
                CreateStyleButton inBtn = new CreateStyleButton(
                        this.leftPos + 5, 0, fullW, btnH,
                        Component.translatable(NodeType.SUB_INPUT.getTranslationKey()),
                        b -> addNodeToCanvas(NodeType.SUB_INPUT),
                        CreateStyleButton.Style.PALETTE_ITEM).withAccent(0xFF56B87A);
                paletteRows.add(new PaletteRow(inBtn, null));

                CreateStyleButton outBtn = new CreateStyleButton(
                        this.leftPos + 5, 0, fullW, btnH,
                        Component.translatable(NodeType.SUB_OUTPUT.getTranslationKey()),
                        b -> addNodeToCanvas(NodeType.SUB_OUTPUT),
                        CreateStyleButton.Style.PALETTE_ITEM).withAccent(0xFFD98B48);
                paletteRows.add(new PaletteRow(outBtn, null));
            } else {
                CreateStyleButton newBtn = new CreateStyleButton(
                        this.leftPos + 5, 0, fullW, btnH,
                        Component.translatable("gui.create_electronic_revolution.button.new_module"),
                        b -> openNewModuleEditor(),
                        CreateStyleButton.Style.BRASS);
                paletteRows.add(new PaletteRow(newBtn, null));

                int editW = 19;
                int modW = fullW - editW - 2;
                for (GraphNode mod : localGraph.getModuleLibrary()) {
                    String title = (mod.textParam == null || mod.textParam.isBlank()) ? "封装模块" : mod.textParam;
                    CreateStyleButton placeBtn = new CreateStyleButton(
                            this.leftPos + 5, 0, modW, btnH,
                            Component.literal(title),
                            b -> placeLibraryModuleOnCanvas(mod),
                            CreateStyleButton.Style.PALETTE_ITEM).withAccent(NodeType.Category.MODULE.getHeaderColor());
                    CreateStyleButton editBtn = new CreateStyleButton(
                            this.leftPos + 5 + modW + 2, 0, editW, btnH,
                            Component.translatable("gui.create_electronic_revolution.button.edit_short"),
                            b -> openModuleEditor(mod.copy(), null),
                            CreateStyleButton.Style.WOOD);
                    paletteRows.add(new PaletteRow(placeBtn, editBtn));
                }
            }
        } else {
            for (NodeType type : NodeType.values()) {
                if (type == NodeType.SUBGRAPH || type == NodeType.SUB_INPUT || type == NodeType.SUB_OUTPUT) {
                    continue;
                }
                if (type.getCategory() == selectedCategory) {
                    CreateStyleButton nb = new CreateStyleButton(
                            this.leftPos + 5, 0, fullW, btnH,
                            Component.translatable(type.getTranslationKey()),
                            b -> addNodeToCanvas(type),
                            CreateStyleButton.Style.PALETTE_ITEM)
                            .withAccent(isScratchStyle() ? type.getCategory().getScratchColor() : type.getCategory().getHeaderColor());
                    paletteRows.add(new PaletteRow(nb, null));
                }
            }
        }

        paletteContentHeight = paletteRows.isEmpty() ? 0 : (paletteRows.size() * step + 2);
        paletteScroll = Math.max(0.0, Math.min(paletteScroll, maxPaletteScroll()));
        updatePaletteButtonPositions();
    }

    // ==================== 封装工作流 ====================

    private void handlePackButton() {
        if (selectedNodeIds.size() == 1) {
            GraphNode only = localGraph.getNode(selectedNodeIds.iterator().next());
            if (only != null && only.type == NodeType.SUBGRAPH) {
                openSubgraphNodeForEdit(only);
                return;
            }
        }
        if (!selectedNodeIds.isEmpty()) {
            GraphNode created = localGraph.encapsulate(selectedNodeIds, null, editingScopeTier);
            if (created != null) {
                selectedNodeIds.clear();
                syncGraphToServer();
                openSubgraphNodeForEdit(created);
                return;
            }
        }
        openNewModuleEditor();
    }

    private void openNewModuleEditor() {
        GraphNode blank = localGraph.createBlankModuleTemplate(editingScopeTier, null);
        openModuleEditor(blank, null);
    }

    private void openSubgraphNodeForEdit(GraphNode canvasNode) {
        GraphNode template = localGraph.findModule(canvasNode.moduleId);
        GraphNode toEdit = (template != null ? template.copy() : canvasNode.copy());
        if (toEdit.subGraph == null) {
            toEdit.subGraph = new NodeGraph();
        }
        openModuleEditor(toEdit, canvasNode);
    }

    private void openModuleEditor(GraphNode moduleCopy, GraphNode canvasInstance) {
        closeContextMenu();
        if (this.editingModule == null) {
            this.savedMainPanX = this.panX;
            this.savedMainPanY = this.panY;
            this.savedMainZoom = this.zoom;
        }
        this.editingModule = moduleCopy;
        this.editingCanvasInstance = canvasInstance;
        this.editingScopeTier = Math.max(0, Math.min(2, (int) Math.round(moduleCopy.paramA)));
        this.selectedNodeIds.clear();
        this.wiringFromNodeId = -1;
        this.wiringFromPin = -1;
        this.draggingSelection = false;
        this.boxSelecting = false;

        fitScopeToView();
        this.selectedCategory = NodeType.Category.MODULE;
        this.paletteScroll = 0.0;
        updateCategorySelection();
        updateTopBarModeVisibility();
        rebuildPaletteButtons();
        showToast(Component.translatable("gui.create_electronic_revolution.toast.editing_module").getString());
    }

    private void fitScopeToView() {
        int sw = GraphNode.scopeWidth(editingScopeTier);
        int sh = GraphNode.scopeHeight(editingScopeTier);
        int canvasW = canvasRight() - canvasLeft();
        int canvasH = canvasBottom() - canvasTop();
        this.zoom = Math.min(1.0F, Math.min((canvasW - 22.0F) / sw, (canvasH - 28.0F) / sh));
        this.zoom = Math.max(0.2F, this.zoom);
        this.panX = (canvasW - sw * this.zoom) / 2.0;
        this.panY = (canvasH - sh * this.zoom) / 2.0;
    }

    private void setScopeSize(int tier) {
        if (editingModule == null) {
            return;
        }
        editingScopeTier = Math.max(0, Math.min(2, tier));
        editingModule.paramA = editingScopeTier;
        updateTopBarModeVisibility();

        int sw = GraphNode.scopeWidth(editingScopeTier);
        int sh = GraphNode.scopeHeight(editingScopeTier);
        for (GraphNode n : activeGraph().getNodes()) {
            int nh = getNodeHeight(n);
            n.x = Math.max(6, Math.min(Math.max(6, sw - NODE_W - 6), n.x));
            n.y = Math.max(6, Math.min(Math.max(6, sh - nh - 6), n.y));
        }
        fitScopeToView();
    }

    private void finishModuleEdit() {
        if (editingModule == null) {
            return;
        }
        commitTextEditIfOpen();
        editingModule.paramA = editingScopeTier;
        editingModule.rebuildSubgraphPortsFromInner();
        GraphNode saved = localGraph.saveOrUpdateModule(editingModule);

        if (editingCanvasInstance != null && (editingCanvasInstance.moduleId == null || editingCanvasInstance.moduleId.isEmpty())) {
            editingCanvasInstance.moduleId = saved.moduleId;
            localGraph.syncInstancesFromModule(saved);
        }

        exitModuleEditView();
        this.selectedCategory = NodeType.Category.MODULE;
        updateCategorySelection();
        rebuildPaletteButtons();
        syncGraphToServer();
        showToast(Component.translatable("gui.create_electronic_revolution.toast.module_saved").getString());
    }

    private void cancelModuleEdit() {
        commitTextEditIfOpen();
        exitModuleEditView();
        rebuildPaletteButtons();
    }

    private void exitModuleEditView() {
        this.editingModule = null;
        this.editingCanvasInstance = null;
        this.selectedNodeIds.clear();
        this.wiringFromNodeId = -1;
        this.wiringFromPin = -1;
        this.panX = this.savedMainPanX;
        this.panY = this.savedMainPanY;
        this.zoom = this.savedMainZoom;
        updateTopBarModeVisibility();
    }

    private void placeLibraryModuleOnCanvas(GraphNode template) {
        ControlTerminalBlockEntity be = menu.getBlockEntity();
        int maxNodes = be != null ? Math.max(1, be.getSnapshot().maxNodes) : 8;
        if (localGraph.getNodeCount() >= maxNodes) {
            showToast(Component.translatable("gui.create_electronic_revolution.toast.node_limit", maxNodes).getString());
            return;
        }
        int canvasW = canvasRight() - canvasLeft();
        int canvasH = canvasBottom() - canvasTop();
        int spawnX = (int) Math.round(((canvasW / 2.0) - panX) / zoom) - NODE_W / 2 + (localGraph.getNodeCount() % 4) * 18;
        int spawnY = (int) Math.round(((canvasH / 2.0) - panY) / zoom) - 30 + (localGraph.getNodeCount() % 3) * 18;
        GraphNode added = localGraph.instantiateModule(template, spawnX, spawnY);
        selectedNodeIds.clear();
        selectedNodeIds.add(added.id);
        syncGraphToServer();
    }

    private void addNodeToCanvas(NodeType type) {
        int spawnX;
        int spawnY;
        NodeGraph target = activeGraph();
        if (editingModule != null) {
            int sw = GraphNode.scopeWidth(editingScopeTier);
            int sh = GraphNode.scopeHeight(editingScopeTier);
            if (type == NodeType.SUB_INPUT) {
                spawnX = 16;
                spawnY = Math.min(sh - 60, 20 + (target.getNodeCount() % 5) * 44);
            } else if (type == NodeType.SUB_OUTPUT) {
                spawnX = Math.max(16, sw - NODE_W - 16);
                spawnY = Math.min(sh - 60, 20 + (target.getNodeCount() % 5) * 44);
            } else {
                spawnX = Math.max(16, sw / 2 - NODE_W / 2 + (target.getNodeCount() % 3) * 18 - 18);
                spawnY = Math.max(16, sh / 2 - 30 + (target.getNodeCount() % 3) * 18 - 18);
            }
        } else {
            int canvasW = canvasRight() - canvasLeft();
            int canvasH = canvasBottom() - canvasTop();
            spawnX = (int) Math.round(((canvasW / 2.0) - panX) / zoom) - NODE_W / 2 + (target.getNodeCount() % 4) * 18;
            spawnY = (int) Math.round(((canvasH / 2.0) - panY) / zoom) - 30 + (target.getNodeCount() % 3) * 18;
        }
        addNodeAtWorld(type, spawnX, spawnY);
    }

    private void addNodeAtWorld(NodeType type, int wx, int wy) {
        NodeGraph target = activeGraph();
        if (editingModule == null) {
            ControlTerminalBlockEntity be = menu.getBlockEntity();
            int maxNodes = be != null ? Math.max(1, be.getSnapshot().maxNodes) : 8;
            if (target.getNodeCount() >= maxNodes) {
                showToast(Component.translatable("gui.create_electronic_revolution.toast.node_limit", maxNodes).getString());
                return;
            }
        }
        GraphNode added = target.addNode(type, wx, wy);
        selectedNodeIds.clear();
        selectedNodeIds.add(added.id);
        if (editingModule == null) {
            syncGraphToServer();
        }
    }

    // ==================== 右键菜单 ====================

    private void closeContextMenu() {
        contextMenuOpen = false;
        contextMenuItems.clear();
        contextTargetNodeId = -1;
    }

    private void openContextMenu(int sx, int sy, double wx, double wy, int nodeId) {
        contextMenuItems.clear();
        contextTargetNodeId = nodeId;
        contextWorldX = wx;
        contextWorldY = wy;
        NodeGraph target = activeGraph();

        if (nodeId >= 0) {
            GraphNode node = target.getNode(nodeId);
            if (node == null) {
                closeContextMenu();
                return;
            }
            if (node.type == NodeType.SUBGRAPH && editingModule == null) {
                contextMenuItems.add(new ContextMenuItem("查看 / 编辑内部", () -> openSubgraphNodeForEdit(node)));
            }
            if (node.hasFusedConstant()) {
                contextMenuItems.add(new ContextMenuItem("拆分融合常数", () -> {
                    if (node.inlineConstA) {
                        GraphNode c = target.addNode(NodeType.CONSTANT, node.x - NODE_W - 14, node.y);
                        c.paramA = node.inlineValA;
                        node.inlineConstA = false;
                    }
                    if (node.inlineConstB) {
                        GraphNode c = target.addNode(NodeType.CONSTANT, node.x - NODE_W - 14, node.y + 38);
                        c.paramA = node.inlineValB;
                        node.inlineConstB = false;
                    }
                    if (editingModule == null) syncGraphToServer();
                }));
            }
            contextMenuItems.add(new ContextMenuItem("复制节点", () -> {
                GraphNode copy = target.addNode(node.type, node.x + 22, node.y + 22);
                copy.paramA = node.paramA;
                copy.paramB = node.paramB;
                copy.textParam = node.textParam;
                copy.inlineConstA = node.inlineConstA;
                copy.inlineValA = node.inlineValA;
                copy.inlineConstB = node.inlineConstB;
                copy.inlineValB = node.inlineValB;
                if (node.type == NodeType.SUBGRAPH && node.subGraph != null) {
                    copy.moduleId = node.moduleId;
                    copy.subGraph = node.subGraph.copy();
                    copy.rebuildSubgraphPortsFromInner();
                }
                selectedNodeIds.clear();
                selectedNodeIds.add(copy.id);
                if (editingModule == null) syncGraphToServer();
            }));
            contextMenuItems.add(new ContextMenuItem("断开全部连线", () -> {
                target.getWires().removeIf(w -> w.fromNodeId == node.id || w.toNodeId == node.id);
                if (editingModule == null) syncGraphToServer();
            }));
            contextMenuItems.add(new ContextMenuItem("删除节点", () -> {
                target.removeNode(node.id);
                selectedNodeIds.remove(node.id);
                if (editingModule == null) syncGraphToServer();
            }));
        } else {
            int spawnX = (int) Math.round(wx) - NODE_W / 2;
            int spawnY = (int) Math.round(wy) - 20;
            contextMenuItems.add(new ContextMenuItem("添加常数", () -> addNodeAtWorld(NodeType.CONSTANT, spawnX, spawnY)));
            contextMenuItems.add(new ContextMenuItem("添加读取变量", () -> addNodeAtWorld(NodeType.VAR_GET, spawnX, spawnY)));
            contextMenuItems.add(new ContextMenuItem("添加写入变量", () -> addNodeAtWorld(NodeType.VAR_SET, spawnX, spawnY)));
            if (editingModule != null) {
                contextMenuItems.add(new ContextMenuItem("添加封装输入", () -> addNodeAtWorld(NodeType.SUB_INPUT, spawnX, spawnY)));
                contextMenuItems.add(new ContextMenuItem("添加封装输出", () -> addNodeAtWorld(NodeType.SUB_OUTPUT, spawnX, spawnY)));
            } else {
                contextMenuItems.add(new ContextMenuItem("新建封装模块", this::openNewModuleEditor));
            }
            contextMenuItems.add(new ContextMenuItem(routingMode ? "切回编辑模式" : "切换布线模式", () -> {
                routingMode = !routingMode;
                updateModeButtonVisual();
            }));
            contextMenuItems.add(new ContextMenuItem("打开界面设置", () -> {
                settingsOpen = true;
                refreshSettingsWidgets();
            }));
        }

        int menuW = 92;
        int menuH = contextMenuItems.size() * 16 + 4;
        contextMenuX = Math.min(sx, this.leftPos + this.imageWidth - menuW - 4);
        contextMenuY = Math.min(sy, this.topPos + this.imageHeight - menuH - 4);
        contextMenuOpen = true;
    }

    private void syncGraphToServer() {
        ModMessages.sendToServer(new SaveGraphPacket(menu.getBlockPos(), localGraph));
    }

    private void showToast(String msg) {
        this.statusToast = msg;
        this.statusToastTicks = 60;
    }

    private void beginTextEdit(GraphNode node) {
        this.editingModuleTitle = false;
        this.editingTextNode = node;
        this.textEditBox.setValue(node.textParam == null ? "" : node.textParam);
        this.textEditBox.setVisible(true);
        this.textEditBox.setFocused(true);
        this.setFocused(this.textEditBox);
        this.textApplyBtn.visible = true;
    }

    private void beginModuleTitleEdit() {
        if (editingModule == null) {
            return;
        }
        this.editingTextNode = null;
        this.editingModuleTitle = true;
        this.textEditBox.setValue(editingModule.textParam == null ? "" : editingModule.textParam);
        this.textEditBox.setVisible(true);
        this.textEditBox.setFocused(true);
        this.setFocused(this.textEditBox);
        this.textApplyBtn.visible = true;
    }

    private void commitTextEditIfOpen() {
        if (editingTextNode != null || editingModuleTitle) {
            commitTextEdit();
        }
    }

    private void commitTextEdit() {
        String val = textEditBox.getValue().trim();
        if (editingModuleTitle && editingModule != null) {
            if (!val.isEmpty()) {
                editingModule.textParam = val;
            }
        } else if (editingTextNode != null) {
            editingTextNode.textParam = val;
            if (editingModule == null) {
                syncGraphToServer();
            }
        }
        editingTextNode = null;
        editingModuleTitle = false;
        textEditBox.setVisible(false);
        textEditBox.setFocused(false);
        textApplyBtn.visible = false;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (textEditBox != null) {
            textEditBox.tick();
        }
        if (statusToastTicks > 0) {
            statusToastTicks--;
        }
        ControlTerminalBlockEntity be = menu.getBlockEntity();
        if (be == null) {
            return;
        }
        if (editingModule == null && !draggingSelection && wiringFromNodeId < 0
                && editingTextNode == null && !editingModuleTitle
                && be.getNodeGraph().getNodeCount() != localGraph.getNodeCount()
                && !be.getNodeGraph().isEmpty() && statusToastTicks > 40) {
            this.localGraph = be.getNodeGraph().copy();
            selectedNodeIds.clear();
            rebuildPaletteButtons();
        }

        boolean active = be.getComputerState().isActive();
        powerButton.setMessage(Component.translatable(active
                ? "gui.create_electronic_revolution.button.shutdown_short"
                : "gui.create_electronic_revolution.button.boot_short"));
        powerButton.setStyle(active ? CreateStyleButton.Style.WOOD : CreateStyleButton.Style.BRASS);
        autoBootButton.setMessage(Component.translatable(be.isAutoBoot()
                ? "gui.create_electronic_revolution.button.auto_boot_short_on"
                : "gui.create_electronic_revolution.button.auto_boot_short_off"));
        autoBootButton.setSelected(be.isAutoBoot());
    }

    private int canvasLeft() { return this.leftPos + PALETTE_W + 2; }
    private int canvasTop() { return this.topPos + TOP_BAR_H + 2; }
    private int canvasRight() { return this.leftPos + this.imageWidth - 4; }
    private int canvasBottom() { return this.topPos + this.imageHeight - 4; }

    private boolean insideCanvas(double mx, double my) {
        return mx >= canvasLeft() && mx <= canvasRight() && my >= canvasTop() && my <= canvasBottom();
    }

    private double screenToWorldX(double sx) { return (sx - canvasLeft() - panX) / zoom; }
    private double screenToWorldY(double sy) { return (sy - canvasTop() - panY) / zoom; }

    private int getNodeHeight(GraphNode node) {
        int rows = Math.max(node.getInputCount(), node.getOutputCount());
        int paramExtra = hasParamRow(node.type) ? PARAM_ROW_H : 0;
        return HEADER_H + Math.max(1, rows) * PIN_ROW_H + paramExtra + FOOTER_H;
    }

    private boolean hasParamRow(NodeType type) {
        return switch (type) {
            case CONSTANT, VAR_GET, VAR_SET, COMPARE, CLAMP, MAP, HYSTERESIS,
                 DELAY, PULSE, CLOCK, SMOOTH, CHANNEL_IN, CHANNEL_OUT,
                 SUB_INPUT, SUB_OUTPUT, SUBGRAPH -> true;
            default -> false;
        };
    }

    private int inputPinWorldX(GraphNode node) { return node.x; }
    private int inputPinWorldY(GraphNode node, int pinIdx) { return node.y + HEADER_H + pinIdx * PIN_ROW_H + 7; }
    private int outputPinWorldX(GraphNode node) { return node.x + NODE_W; }
    private int outputPinWorldY(GraphNode node, int pinIdx) { return node.y + HEADER_H + pinIdx * PIN_ROW_H + 7; }

    private boolean isPinFused(GraphNode node, int pinIdx) {
        return (pinIdx == 0 && node.inlineConstA) || (pinIdx == 1 && node.inlineConstB);
    }

    private boolean tryConnectToInputAt(double wx, double wy) {
        NodeGraph target = activeGraph();
        double hit = (PIN_HIT_RADIUS + 2) / zoom;
        for (GraphNode node : target.getNodes()) {
            for (int p = 0; p < node.getInputCount(); p++) {
                if (isPinFused(node, p)) {
                    continue;
                }
                if (Math.abs(wx - inputPinWorldX(node)) <= hit && Math.abs(wy - inputPinWorldY(node, p)) <= hit) {
                    if (target.connect(wiringFromNodeId, wiringFromPin, node.id, p)) {
                        if (editingModule == null) {
                            syncGraphToServer();
                        }
                    } else {
                        showToast(Component.translatable("gui.create_electronic_revolution.toast.cycle_blocked").getString());
                    }
                    wiringFromNodeId = -1;
                    wiringFromPin = -1;
                    return true;
                }
            }
        }
        return false;
    }

    // ==================== 布线折点与线段几何 ====================

    private List<int[]> buildWirePolyline(GraphWire wire, NodeGraph graph) {
        GraphNode from = graph.getNode(wire.fromNodeId);
        GraphNode to = graph.getNode(wire.toNodeId);
        if (from == null || to == null) {
            return List.of();
        }
        List<int[]> pts = new ArrayList<>();
        int sx = outputPinWorldX(from);
        int sy = outputPinWorldY(from, wire.fromPin);
        int ex = inputPinWorldX(to);
        int ey = inputPinWorldY(to, wire.toPin);
        pts.add(new int[]{sx, sy});

        int prevX = sx;
        int prevY = sy;
        for (int[] wp : wire.waypoints) {
            int midX = (prevX + wp[0]) / 2;
            pts.add(new int[]{midX, prevY});
            pts.add(new int[]{midX, wp[1]});
            pts.add(new int[]{wp[0], wp[1]});
            prevX = wp[0];
            prevY = wp[1];
        }
        int lastMidX = (prevX + ex) / 2;
        pts.add(new int[]{lastMidX, prevY});
        pts.add(new int[]{lastMidX, ey});
        pts.add(new int[]{ex, ey});
        return pts;
    }

    private static double distToSegment(double px, double py, double x1, double y1, double x2, double y2) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double lenSq = dx * dx + dy * dy;
        if (lenSq < 1e-4) {
            return Math.hypot(px - x1, py - y1);
        }
        double t = Math.max(0.0, Math.min(1.0, ((px - x1) * dx + (py - y1) * dy) / lenSq));
        return Math.hypot(px - (x1 + t * dx), py - (y1 + t * dy));
    }

    private boolean handleRoutingModeClick(double wx, double wy, int button) {
        NodeGraph target = activeGraph();
        double wpHit = 7.0 / zoom;
        // 1. 先检查是否点到已有线节点（折点）
        for (GraphWire wire : target.getWires()) {
            for (int i = 0; i < wire.waypoints.size(); i++) {
                int[] wp = wire.waypoints.get(i);
                if (Math.hypot(wx - wp[0], wy - wp[1]) <= wpHit) {
                    if (button == 1) {
                        wire.waypoints.remove(i);
                        if (editingModule == null) syncGraphToServer();
                        return true;
                    }
                    if (button == 0) {
                        draggingWaypointWire = wire;
                        draggingWaypointIndex = i;
                        return true;
                    }
                }
            }
        }
        // 2. 左键点到任意连线 -> 在点击位置插入新线节点并立即支持拖动
        if (button == 0) {
            double lineHit = 6.0 / zoom;
            for (GraphWire wire : target.getWires()) {
                List<int[]> poly = buildWirePolyline(wire, target);
                for (int i = 0; i + 1 < poly.size(); i++) {
                    int[] a = poly.get(i);
                    int[] b = poly.get(i + 1);
                    if (distToSegment(wx, wy, a[0], a[1], b[0], b[1]) <= lineHit) {
                        int insertIdx = Math.min(wire.waypoints.size(), i / 3);
                        int[] newWp = new int[]{(int) Math.round(wx), (int) Math.round(wy)};
                        wire.waypoints.add(insertIdx, newWp);
                        draggingWaypointWire = wire;
                        draggingWaypointIndex = insertIdx;
                        if (editingModule == null) syncGraphToServer();
                        return true;
                    }
                }
            }
        }
        return false;
    }

    // ==================== 常数拖入运算自动融合 ====================

    private boolean tryFuseConstantOnDrop(NodeGraph target) {
        if (!isAutoFuseEnabled() || selectedNodeIds.size() != 1) {
            return false;
        }
        int draggedId = selectedNodeIds.iterator().next();
        GraphNode constNode = target.getNode(draggedId);
        if (constNode == null || constNode.type != NodeType.CONSTANT) {
            return false;
        }
        double cx = constNode.x + NODE_W / 2.0;
        double cy = constNode.y + getNodeHeight(constNode) / 2.0;

        for (GraphNode other : target.getNodes()) {
            if (other.id == constNode.id || !other.type.supportsConstantFusion()) {
                continue;
            }
            int oh = getNodeHeight(other);
            if (cx >= other.x && cx <= other.x + NODE_W && cy >= other.y && cy <= other.y + oh) {
                boolean fused = false;
                if (!other.inlineConstB) {
                    other.inlineConstB = true;
                    other.inlineValB = constNode.paramA;
                    target.disconnectInput(other.id, 1);
                    fused = true;
                } else if (!other.inlineConstA) {
                    other.inlineConstA = true;
                    other.inlineValA = constNode.paramA;
                    target.disconnectInput(other.id, 0);
                    fused = true;
                }
                if (fused) {
                    target.removeNode(constNode.id);
                    selectedNodeIds.clear();
                    selectedNodeIds.add(other.id);
                    showToast(Component.translatable("gui.create_electronic_revolution.toast.const_fused").getString());
                    return true;
                }
            }
        }
        return false;
    }

    // ==================== 输入事件 ====================

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (settingsOpen) {
            return true;
        }
        closeContextMenu();
        if (insidePaletteList(mouseX, mouseY)) {
            double maxScroll = maxPaletteScroll();
            if (maxScroll > 0.0) {
                paletteScroll = Math.max(0.0, Math.min(maxScroll, paletteScroll - delta * 18.0));
                updatePaletteButtonPositions();
            }
            return true;
        }
        if (insideCanvas(mouseX, mouseY)) {
            double wxBefore = screenToWorldX(mouseX);
            double wyBefore = screenToWorldY(mouseY);
            float factor = delta > 0 ? 1.12F : 0.89F;
            zoom = Math.max(0.2F, Math.min(2.0F, zoom * factor));
            panX = mouseX - canvasLeft() - wxBefore * zoom;
            panY = mouseY - canvasTop() - wyBefore * zoom;
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // 1. 设置浮层优先拦截全部点击
        if (settingsOpen) {
            if (settingStyleBtn.mouseClicked(mouseX, mouseY, button)
                    || settingMouseBtn.mouseClicked(mouseX, mouseY, button)
                    || settingFuseBtn.mouseClicked(mouseX, mouseY, button)
                    || settingWireColorBtn.mouseClicked(mouseX, mouseY, button)
                    || settingCloseBtn.mouseClicked(mouseX, mouseY, button)) {
                return true;
            }
            int sx = this.leftPos + (this.imageWidth - 250) / 2;
            int sy = this.topPos + (this.imageHeight - 148) / 2;
            if (mouseX < sx || mouseX > sx + 250 || mouseY < sy || mouseY > sy + 148) {
                settingsOpen = false;
                refreshSettingsWidgets();
            }
            return true;
        }

        // 2. 右键快捷菜单优先拦截点击
        if (contextMenuOpen) {
            int menuW = 92;
            int menuH = contextMenuItems.size() * 16 + 4;
            if (button == 0 && mouseX >= contextMenuX && mouseX <= contextMenuX + menuW
                    && mouseY >= contextMenuY && mouseY <= contextMenuY + menuH) {
                int idx = (int) ((mouseY - contextMenuY - 2) / 16);
                if (idx >= 0 && idx < contextMenuItems.size()) {
                    Runnable act = contextMenuItems.get(idx).action;
                    closeContextMenu();
                    act.run();
                    return true;
                }
            }
            closeContextMenu();
            if (button == 0) {
                return true;
            }
        }

        if (insidePaletteList(mouseX, mouseY)) {
            for (PaletteRow row : paletteRows) {
                if (row.secondary != null && row.secondary.mouseClicked(mouseX, mouseY, button)) {
                    return true;
                }
                if (row.primary.mouseClicked(mouseX, mouseY, button)) {
                    return true;
                }
            }
            return true;
        }

        for (GuiEventListener child : this.children()) {
            if (child.mouseClicked(mouseX, mouseY, button)) {
                this.setFocused(child);
                if (button == 0) {
                    this.setDragging(true);
                }
                return true;
            }
        }
        this.setFocused(null);

        if (!insideCanvas(mouseX, mouseY)) {
            wiringFromNodeId = -1;
            wiringFromPin = -1;
            return false;
        }

        double wx = screenToWorldX(mouseX);
        double wy = screenToWorldY(mouseY);
        double pinHit = PIN_HIT_RADIUS / zoom;
        NodeGraph target = activeGraph();

        if (wiringFromNodeId >= 0) {
            if (button == 0 && tryConnectToInputAt(wx, wy)) {
                return true;
            }
            wiringFromNodeId = -1;
            wiringFromPin = -1;
            if (button == 1) {
                return true;
            }
        }

        if (button == 2) {
            startPanning(mouseX, mouseY);
            return true;
        }

        // 布线模式下优先检测折点与连线点击
        if (routingMode && handleRoutingModeClick(wx, wy, button)) {
            return true;
        }

        int panBtn = panMouseButton();
        int selBtn = selectMouseButton();

        List<GraphNode> nodes = target.getNodes();
        for (int i = nodes.size() - 1; i >= 0; i--) {
            GraphNode node = nodes.get(i);
            int nx = node.x;
            int ny = node.y;
            int nh = getNodeHeight(node);

            // 1. 输出引脚（左键连线）
            for (int p = 0; p < node.getOutputCount(); p++) {
                if (button == 0 && Math.abs(wx - outputPinWorldX(node)) <= pinHit
                        && Math.abs(wy - outputPinWorldY(node, p)) <= pinHit) {
                    wiringFromNodeId = node.id;
                    wiringFromPin = p;
                    wireStartMouseX = mouseX;
                    wireStartMouseY = mouseY;
                    return true;
                }
            }

            // 2. 输入引脚（右键断线）
            for (int p = 0; p < node.getInputCount(); p++) {
                if (!isPinFused(node, p) && button == 1 && Math.abs(wx - inputPinWorldX(node)) <= pinHit
                        && Math.abs(wy - inputPinWorldY(node, p)) <= pinHit) {
                    target.disconnectInput(node.id, p);
                    if (editingModule == null) syncGraphToServer();
                    return true;
                }
            }

            if (wx >= nx && wx <= nx + NODE_W && wy >= ny && wy <= ny + nh) {
                // 3. 删除按钮
                if (button == 0 && wx >= nx + NODE_W - 14 && wy <= ny + HEADER_H) {
                    target.removeNode(node.id);
                    selectedNodeIds.remove(node.id);
                    if (editingTextNode == node) commitTextEdit();
                    if (editingModule == null) syncGraphToServer();
                    return true;
                }

                // 4. 参数行点击
                if (button == 0 && !Screen.hasControlDown() && hasParamRow(node.type)) {
                    int rows = Math.max(1, Math.max(node.getInputCount(), node.getOutputCount()));
                    int paramY = ny + HEADER_H + rows * PIN_ROW_H;
                    if (wy >= paramY && wy <= paramY + PARAM_ROW_H) {
                        handleNodeParamClick(node, wx - nx);
                        return true;
                    }
                }

                // 5. 双击封装模块节点 -> 查看/编辑内部结构
                if (button == 0 && editingModule == null && node.type == NodeType.SUBGRAPH) {
                    long now = Util.getMillis();
                    if (lastClickedNodeId == node.id && (now - lastClickTimeMs) <= 350L) {
                        lastClickedNodeId = -1;
                        openSubgraphNodeForEdit(node);
                        return true;
                    }
                    lastClickedNodeId = node.id;
                    lastClickTimeMs = now;
                } else if (button == 0) {
                    lastClickedNodeId = node.id;
                    lastClickTimeMs = Util.getMillis();
                }

                // 6. 右键点击节点：记录位置，若松开未拖动则弹出右键菜单（同时选中）
                if (button == 1) {
                    rightPressPendingMenu = true;
                    rightPressStartX = mouseX;
                    rightPressStartY = mouseY;
                    rightPressNodeId = node.id;
                }

                // 7. 选择与节点拖动（布线模式下禁止移动节点）
                if (button == selBtn) {
                    if (Screen.hasControlDown()) {
                        if (selectedNodeIds.contains(node.id)) {
                            selectedNodeIds.remove(node.id);
                        } else {
                            selectedNodeIds.add(node.id);
                        }
                    } else if (!selectedNodeIds.contains(node.id)) {
                        selectedNodeIds.clear();
                        selectedNodeIds.add(node.id);
                    }
                    if (selBtn == 0 && !routingMode) {
                        beginDragSelection(wx, wy);
                    }
                    return true;
                }

                if (button == 0 && !routingMode) {
                    if (!selectedNodeIds.contains(node.id)) {
                        selectedNodeIds.clear();
                        selectedNodeIds.add(node.id);
                    }
                    beginDragSelection(wx, wy);
                    return true;
                }
                return true;
            }
        }

        // 空白画布右键：记录以便短按弹出右键菜单、长拖执行框选或平移
        if (button == 1) {
            rightPressPendingMenu = true;
            rightPressStartX = mouseX;
            rightPressStartY = mouseY;
            rightPressNodeId = -1;
        }

        if (button == panBtn) {
            startPanning(mouseX, mouseY);
            return true;
        }
        if (button == selBtn) {
            if (!Screen.hasControlDown()) {
                selectedNodeIds.clear();
            }
            boxSelecting = true;
            boxStartX = mouseX;
            boxStartY = mouseY;
            boxEndX = mouseX;
            boxEndY = mouseY;
            return true;
        }
        return false;
    }

    private void beginDragSelection(double wx, double wy) {
        NodeGraph target = activeGraph();
        draggingSelection = true;
        dragStartWorldX = wx;
        dragStartWorldY = wy;
        dragInitialPos.clear();
        for (int sid : selectedNodeIds) {
            GraphNode sn = target.getNode(sid);
            if (sn != null) {
                dragInitialPos.put(sid, new int[]{sn.x, sn.y});
            }
        }
    }

    private void startPanning(double mouseX, double mouseY) {
        panning = true;
        panStartMouseX = mouseX;
        panStartMouseY = mouseY;
        panStartX = panX;
        panStartY = panY;
    }

    private void handleNodeParamClick(GraphNode node, double localX) {
        double step = Screen.hasShiftDown() ? 10.0 : 1.0;
        switch (node.type) {
            case CONSTANT -> {
                node.paramA += (localX < NODE_W / 2.0) ? -step : step;
                if (editingModule == null) syncGraphToServer();
            }
            case DELAY, PULSE -> {
                double next = node.paramA + ((localX < NODE_W / 2.0) ? -step : step);
                node.paramA = Math.max(1.0, Math.min(200.0, next));
                if (editingModule == null) syncGraphToServer();
            }
            case CLOCK -> {
                double next = node.paramA + ((localX < NODE_W / 2.0) ? -step * 2.0 : step * 2.0);
                node.paramA = Math.max(2.0, Math.min(200.0, next));
                if (editingModule == null) syncGraphToServer();
            }
            case SMOOTH -> {
                double next = node.paramA + ((localX < NODE_W / 2.0) ? -0.1 : 0.1);
                node.paramA = Math.max(0.05, Math.min(1.0, next));
                if (editingModule == null) syncGraphToServer();
            }
            case COMPARE -> {
                node.paramA = (Math.floorMod((int) Math.round(node.paramA), 5) + 1) % 5;
                if (editingModule == null) syncGraphToServer();
            }
            case MAP -> {
                node.paramA = (Math.floorMod((int) Math.round(node.paramA), 3) + 1) % 3;
                if (editingModule == null) syncGraphToServer();
            }
            case CLAMP -> {
                if (node.paramA == 0 && node.paramB == 15) {
                    node.paramA = 0; node.paramB = 1;
                } else if (node.paramA == 0 && node.paramB == 1) {
                    node.paramA = 0; node.paramB = 100;
                } else if (node.paramA == 0 && node.paramB == 100) {
                    node.paramA = -256; node.paramB = 256;
                } else {
                    node.paramA = 0; node.paramB = 15;
                }
                if (editingModule == null) syncGraphToServer();
            }
            case HYSTERESIS -> {
                if (node.paramA == 4 && node.paramB == 10) {
                    node.paramA = 2; node.paramB = 8;
                } else if (node.paramA == 2 && node.paramB == 8) {
                    node.paramA = 25; node.paramB = 75;
                } else if (node.paramA == 25 && node.paramB == 75) {
                    node.paramA = 0.2; node.paramB = 0.8;
                } else {
                    node.paramA = 4; node.paramB = 10;
                }
                if (editingModule == null) syncGraphToServer();
            }
            case CHANNEL_IN, CHANNEL_OUT, VAR_GET, VAR_SET, SUB_INPUT, SUB_OUTPUT, SUBGRAPH -> beginTextEdit(node);
            default -> {
            }
        }
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (settingsOpen) {
            return true;
        }
        if (button == 1 && rightPressPendingMenu
                && Math.hypot(mouseX - rightPressStartX, mouseY - rightPressStartY) > 4.0) {
            rightPressPendingMenu = false;
        }
        if (draggingWaypointWire != null && button == 0) {
            if (draggingWaypointIndex >= 0 && draggingWaypointIndex < draggingWaypointWire.waypoints.size()) {
                int[] wp = draggingWaypointWire.waypoints.get(draggingWaypointIndex);
                wp[0] = (int) Math.round(screenToWorldX(mouseX));
                wp[1] = (int) Math.round(screenToWorldY(mouseY));
            }
            return true;
        }
        if (draggingSelection && button == 0 && !routingMode) {
            NodeGraph target = activeGraph();
            double wx = screenToWorldX(mouseX);
            double wy = screenToWorldY(mouseY);
            int dx = (int) Math.round(wx - dragStartWorldX);
            int dy = (int) Math.round(wy - dragStartWorldY);
            int sw = editingModule != null ? GraphNode.scopeWidth(editingScopeTier) : 0;
            int sh = editingModule != null ? GraphNode.scopeHeight(editingScopeTier) : 0;
            for (Map.Entry<Integer, int[]> entry : dragInitialPos.entrySet()) {
                GraphNode sn = target.getNode(entry.getKey());
                if (sn != null) {
                    int nx = entry.getValue()[0] + dx;
                    int ny = entry.getValue()[1] + dy;
                    if (editingModule != null) {
                        int nh = getNodeHeight(sn);
                        nx = Math.max(4, Math.min(Math.max(4, sw - NODE_W - 4), nx));
                        ny = Math.max(4, Math.min(Math.max(4, sh - nh - 4), ny));
                    }
                    sn.x = nx;
                    sn.y = ny;
                }
            }
            return true;
        }
        if (boxSelecting && button == selectMouseButton()) {
            boxEndX = mouseX;
            boxEndY = mouseY;
            return true;
        }
        if (panning && (button == panMouseButton() || button == 2)) {
            panX = panStartX + (mouseX - panStartMouseX);
            panY = panStartY + (mouseY - panStartMouseY);
            return true;
        }
        if (wiringFromNodeId >= 0 && button == 0) {
            return true;
        }
        if (this.getFocused() != null && this.isDragging() && button == 0) {
            return this.getFocused().mouseDragged(mouseX, mouseY, button, dragX, dragY);
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        this.setDragging(false);
        if (draggingWaypointWire != null && button == 0) {
            draggingWaypointWire = null;
            draggingWaypointIndex = -1;
            if (editingModule == null) syncGraphToServer();
            return true;
        }
        if (draggingSelection && button == 0) {
            draggingSelection = false;
            dragInitialPos.clear();
            tryFuseConstantOnDrop(activeGraph());
            if (editingModule == null) syncGraphToServer();
            return true;
        }
        if (boxSelecting && button == selectMouseButton()) {
            boxSelecting = false;
            double minWX = screenToWorldX(Math.min(boxStartX, boxEndX));
            double maxWX = screenToWorldX(Math.max(boxStartX, boxEndX));
            double minWY = screenToWorldY(Math.min(boxStartY, boxEndY));
            double maxWY = screenToWorldY(Math.max(boxStartY, boxEndY));
            if (Math.abs(boxEndX - boxStartX) > 4 || Math.abs(boxEndY - boxStartY) > 4) {
                for (GraphNode node : activeGraph().getNodes()) {
                    int nh = getNodeHeight(node);
                    boolean overlap = node.x + NODE_W >= minWX && node.x <= maxWX
                            && node.y + nh >= minWY && node.y <= maxWY;
                    if (overlap) {
                        selectedNodeIds.add(node.id);
                    }
                }
            }
        }
        if (panning && (button == panMouseButton() || button == 2)) {
            panning = false;
        }
        // 右键短按（未拖动）-> 弹出右键上下文菜单
        if (button == 1 && rightPressPendingMenu) {
            rightPressPendingMenu = false;
            if (insideCanvas(mouseX, mouseY) && !settingsOpen) {
                openContextMenu((int) mouseX, (int) mouseY, screenToWorldX(mouseX), screenToWorldY(mouseY), rightPressNodeId);
            }
            return true;
        }
        if (wiringFromNodeId >= 0 && button == 0) {
            double wx = screenToWorldX(mouseX);
            double wy = screenToWorldY(mouseY);
            if (tryConnectToInputAt(wx, wy)) {
                return true;
            }
            double movedSq = (mouseX - wireStartMouseX) * (mouseX - wireStartMouseX)
                    + (mouseY - wireStartMouseY) * (mouseY - wireStartMouseY);
            if (movedSq > 36.0) {
                wiringFromNodeId = -1;
                wiringFromPin = -1;
            }
            return true;
        }
        if (this.getFocused() != null) {
            return this.getFocused().mouseReleased(mouseX, mouseY, button);
        }
        return false;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256 && settingsOpen) {
            settingsOpen = false;
            refreshSettingsWidgets();
            return true;
        }
        if (keyCode == 256 && contextMenuOpen) {
            closeContextMenu();
            return true;
        }
        if (textEditBox != null && textEditBox.isVisible() && textEditBox.isFocused()) {
            if (keyCode == 257 || keyCode == 335) {
                commitTextEdit();
                return true;
            }
            if (keyCode == 256) {
                editingTextNode = null;
                editingModuleTitle = false;
                textEditBox.setVisible(false);
                textEditBox.setFocused(false);
                textApplyBtn.visible = false;
                return true;
            }
            return textEditBox.keyPressed(keyCode, scanCode, modifiers) || true;
        }
        if (keyCode == 256 && wiringFromNodeId >= 0) {
            wiringFromNodeId = -1;
            wiringFromPin = -1;
            return true;
        }
        if (keyCode == 256 && editingModule != null) {
            cancelModuleEdit();
            return true;
        }
        if ((keyCode == 261 || keyCode == 259) && !selectedNodeIds.isEmpty()) {
            NodeGraph target = activeGraph();
            for (int sid : new ArrayList<>(selectedNodeIds)) {
                target.removeNode(sid);
            }
            selectedNodeIds.clear();
            if (editingModule == null) syncGraphToServer();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // ==================== 渲染 ====================

    @Override
    protected void renderBg(GuiGraphics gui, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;

        // 1. 胡桃木主外框
        gui.fill(x - 3, y - 3, x + imageWidth + 3, y + imageHeight + 3, COL_WOOD_OUTER);
        gui.fill(x - 2, y - 2, x + imageWidth + 2, y + imageHeight + 2, COL_WOOD_LIGHT);
        gui.fill(x - 1, y - 1, x + imageWidth + 1, y + imageHeight + 1, COL_WOOD_PANEL);
        gui.fill(x, y, x + imageWidth, y + imageHeight, COL_WOOD_PANEL);

        // 2. 羊皮纸顶栏
        gui.fill(x - 4, y - 2, x + imageWidth + 4, y + TOP_BAR_H, COL_WOOD_OUTER);
        gui.fill(x - 3, y - 1, x + imageWidth + 3, y + TOP_BAR_H - 1, COL_PARCHMENT_MID);
        gui.fill(x - 3, y - 1, x + imageWidth + 3, y + 1, COL_PARCHMENT_TOP);
        gui.fill(x - 3, y + TOP_BAR_H - 3, x + imageWidth + 3, y + TOP_BAR_H - 1, COL_PARCHMENT_SHADOW);
        gui.fill(x, y + 2, x + 2, y + 4, COL_BRASS_ACCENT);
        gui.fill(x + imageWidth - 2, y + 2, x + imageWidth, y + 4, COL_BRASS_ACCENT);

        // 3. 左侧元件栏 + 黄铜分隔线 + 滚轮列表
        gui.fill(x + 2, y + TOP_BAR_H + 2, x + PALETTE_W - 1, y + imageHeight - 3, COL_WOOD_OUTER);
        gui.fill(x + 3, y + TOP_BAR_H + 3, x + PALETTE_W - 2, y + imageHeight - 4, COL_WOOD_WELL);

        int divY = paletteDividerY();
        gui.fill(x + 4, divY, x + PALETTE_W - 3, divY + 1, COL_WOOD_OUTER);
        gui.fill(x + 6, divY + 1, x + PALETTE_W - 5, divY + 2, COL_BRASS_ACCENT);
        gui.fill(x + 4, divY + 2, x + PALETTE_W - 3, divY + 3, COL_WOOD_LIGHT);

        int plLeft = paletteListLeft();
        int plTop = paletteListTop();
        int plRight = paletteListRight();
        int plBottom = paletteListBottom();
        gui.fill(plLeft, plTop, plRight, plBottom, 0xFF3A271D);
        gui.enableScissor(plLeft, plTop, plRight, plBottom);
        boolean mouseInPalette = !settingsOpen && !contextMenuOpen && insidePaletteList(mouseX, mouseY);
        int mx = mouseInPalette ? mouseX : -9999;
        int my = mouseInPalette ? mouseY : -9999;
        for (PaletteRow row : paletteRows) {
            row.primary.render(gui, mx, my, partialTick);
            if (row.secondary != null) {
                row.secondary.render(gui, mx, my, partialTick);
            }
        }
        gui.disableScissor();

        double maxScroll = maxPaletteScroll();
        int trackX = plRight - 4;
        gui.fill(trackX, plTop + 2, trackX + 3, plBottom - 2, 0xFF281A12);
        if (maxScroll > 0.0) {
            int trackH = Math.max(8, (plBottom - 2) - (plTop + 2));
            int viewH = Math.max(1, plBottom - plTop);
            int thumbH = Math.max(14, (int) Math.round(trackH * (viewH / (double) Math.max(viewH, paletteContentHeight))));
            int thumbY = plTop + 2 + (int) Math.round((trackH - thumbH) * (paletteScroll / maxScroll));
            gui.fill(trackX, thumbY, trackX + 3, thumbY + thumbH, COL_BRASS_ACCENT);
            gui.fill(trackX, thumbY, trackX + 2, thumbY + 1, 0xFFF2D272);
        }

        // 4. 右侧点阵工作区
        int cl = canvasLeft();
        int ct = canvasTop();
        int cr = canvasRight();
        int cb = canvasBottom();
        gui.fill(cl - 1, ct - 1, cr + 1, cb + 1, routingMode ? COL_BRASS_ACCENT : COL_WOOD_OUTER);

        gui.enableScissor(cl, ct, cr, cb);
        int bgCol = isScratchStyle()
                ? (editingModule != null ? 0xFFE6ECF2 : 0xFFF2F5F8)
                : (editingModule != null ? 0xFF2B2D32 : COL_CANVAS_BG);
        int dotCol = isScratchStyle() ? 0xFFC5CFD8 : COL_CANVAS_DOT;
        gui.fill(cl, ct, cr, cb, bgCol);

        double step = 16.0 * zoom;
        if (step >= 5.0) {
            double startX = cl + ((panX % step) + step) % step;
            double startY = ct + ((panY % step) + step) % step;
            for (double gx = startX; gx < cr; gx += step) {
                for (double gy = startY; gy < cb; gy += step) {
                    gui.fill((int) gx, (int) gy, (int) gx + 1, (int) gy + 1, dotCol);
                }
            }
        }

        gui.pose().pushPose();
        gui.pose().translate(cl + panX, ct + panY, 0.0F);
        gui.pose().scale(zoom, zoom, 1.0F);

        if (editingModule != null) {
            int sw = GraphNode.scopeWidth(editingScopeTier);
            int sh = GraphNode.scopeHeight(editingScopeTier);
            gui.fill(-2, -2, sw + 2, sh + 2, COL_BRASS_ACCENT);
            gui.fill(0, 0, sw, sh, isScratchStyle() ? 0xFFFAFBFD : 0xFF34363C);
            String scopeHeader = "封装范围 [" + GraphNode.scopeTierLabel(editingScopeTier) + " " + sw + "×" + sh + "] - "
                    + (editingModule.textParam == null ? "封装模块" : editingModule.textParam);
            gui.drawString(this.font, scopeHeader, 4, -12, isScratchStyle() ? 0xFF6B4A1E : COL_SELECT_GOLD, false);
        }

        ControlTerminalBlockEntity be = menu.getBlockEntity();
        Map<Integer, Double> live = (editingModule == null && be != null) ? be.getLiveValues() : Map.of();
        boolean timingUnlocked = be != null && be.getSnapshot().timingUnlocked;
        double wxMouse = screenToWorldX(mouseX);
        double wyMouse = screenToWorldY(mouseY);
        NodeGraph target = activeGraph();

        // 预计算全部连线折线，并检测重叠线段以自动分色
        List<GraphWire> wires = target.getWires();
        List<List<int[]>> polylines = new ArrayList<>(wires.size());
        for (GraphWire wire : wires) {
            polylines.add(buildWirePolyline(wire, target));
        }

        boolean autoColor = isOverlapWireColorEnabled();
        int overlapCounter = 0;
        for (int wi = 0; wi < wires.size(); wi++) {
            GraphWire wire = wires.get(wi);
            List<int[]> poly = polylines.get(wi);
            if (poly.size() < 2) {
                continue;
            }
            boolean overlapsEarlier = false;
            if (autoColor) {
                for (int prev = 0; prev < wi && !overlapsEarlier; prev++) {
                    if (polylinesOverlap(poly, polylines.get(prev))) {
                        overlapsEarlier = true;
                    }
                }
            }
            double val = live.getOrDefault(wire.fromNodeId, 0.0);
            int wireColor;
            if (overlapsEarlier) {
                wireColor = OVERLAP_WIRE_PALETTE[(overlapCounter++) % OVERLAP_WIRE_PALETTE.length];
            } else {
                wireColor = Math.abs(val) > 1e-4 ? 0xFF56C97E : COL_BRASS_ACCENT;
            }

            for (int si = 0; si + 1 < poly.size(); si++) {
                int[] a = poly.get(si);
                int[] b = poly.get(si + 1);
                if (a[1] == b[1]) {
                    drawHLine(gui, a[0], b[0], a[1], wireColor);
                } else {
                    drawVLine(gui, a[0], a[1], b[1], wireColor);
                }
            }

            // 绘制线节点（折点）
            for (int[] wp : wire.waypoints) {
                boolean hoverWp = Math.hypot(wxMouse - wp[0], wyMouse - wp[1]) <= 7.0 / zoom;
                int r = (routingMode || hoverWp) ? 4 : 3;
                gui.fill(wp[0] - r, wp[1] - r, wp[0] + r, wp[1] + r, 0xFF1A1B1E);
                gui.fill(wp[0] - r + 1, wp[1] - r + 1, wp[0] + r - 1, wp[1] + r - 1,
                        hoverWp ? 0xFFFFFFFF : wireColor);
            }
        }

        if (wiringFromNodeId >= 0) {
            GraphNode from = target.getNode(wiringFromNodeId);
            if (from != null) {
                drawSteppedWire(gui,
                        outputPinWorldX(from), outputPinWorldY(from, wiringFromPin),
                        (int) Math.round(wxMouse), (int) Math.round(wyMouse),
                        isScratchStyle() ? 0xFF2B2D33 : 0xFFFFFFFF);
            }
        }

        for (GraphNode node : target.getNodes()) {
            renderNode(gui, node, live.getOrDefault(node.id, 0.0), timingUnlocked, wxMouse, wyMouse);
        }

        gui.pose().popPose();

        if (boxSelecting) {
            int x1 = (int) Math.min(boxStartX, boxEndX);
            int y1 = (int) Math.min(boxStartY, boxEndY);
            int x2 = (int) Math.max(boxStartX, boxEndX);
            int y2 = (int) Math.max(boxStartY, boxEndY);
            gui.fill(x1, y1, x2, y2, 0x33F2D272);
            gui.fill(x1, y1, x2, y1 + 1, COL_SELECT_GOLD);
            gui.fill(x1, y2 - 1, x2, y2, COL_SELECT_GOLD);
            gui.fill(x1, y1, x1 + 1, y2, COL_SELECT_GOLD);
            gui.fill(x2 - 1, y1, x2, y2, COL_SELECT_GOLD);
        }

        gui.disableScissor();
    }

    private static boolean polylinesOverlap(List<int[]> p1, List<int[]> p2) {
        for (int i = 0; i + 1 < p1.size(); i++) {
            int[] a1 = p1.get(i), b1 = p1.get(i + 1);
            boolean h1 = (a1[1] == b1[1]);
            for (int j = 0; j + 1 < p2.size(); j++) {
                int[] a2 = p2.get(j), b2 = p2.get(j + 1);
                boolean h2 = (a2[1] == b2[1]);
                if (h1 && h2 && Math.abs(a1[1] - a2[1]) <= 3) {
                    int min1 = Math.min(a1[0], b1[0]), max1 = Math.max(a1[0], b1[0]);
                    int min2 = Math.min(a2[0], b2[0]), max2 = Math.max(a2[0], b2[0]);
                    if (Math.min(max1, max2) - Math.max(min1, min2) >= 6) {
                        return true;
                    }
                } else if (!h1 && !h2 && Math.abs(a1[0] - a2[0]) <= 3) {
                    int min1 = Math.min(a1[1], b1[1]), max1 = Math.max(a1[1], b1[1]);
                    int min2 = Math.min(a2[1], b2[1]), max2 = Math.max(a2[1], b2[1]);
                    if (Math.min(max1, max2) - Math.max(min1, min2) >= 6) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private void renderNode(GuiGraphics gui, GraphNode node, double liveValue, boolean timingUnlocked,
                            double wxMouse, double wyMouse) {
        int nx = node.x;
        int ny = node.y;
        int nh = getNodeHeight(node);
        boolean selected = selectedNodeIds.contains(node.id);
        boolean scratch = isScratchStyle();

        // 投影与外框
        gui.fill(nx + 2, ny + 2, nx + NODE_W + 2, ny + nh + 2, scratch ? 0x33000000 : 0x66000000);
        if (selected) {
            gui.fill(nx - 2, ny - 2, nx + NODE_W + 2, ny + nh + 2, COL_SELECT_GOLD);
        }

        int headerCol;
        if (scratch) {
            headerCol = switch (node.type) {
                case SUB_INPUT -> 0xFF39B56A;
                case SUB_OUTPUT -> 0xFFE68432;
                default -> node.type.getCategory().getScratchColor();
            };
            // Scratch 积木风：彩色圆润积木体 + 顶部/底部积木凸榫装饰
            gui.fill(nx - 1, ny - 1, nx + NODE_W + 1, ny + nh + 1, selected ? 0xFFFFF0B0 : 0x66000000);
            gui.fill(nx, ny, nx + NODE_W, ny + nh, headerCol);
            gui.fill(nx + 10, ny - 2, nx + 26, ny, headerCol); // 顶部积木卡榫
            gui.fill(nx + 10, ny + nh, nx + 26, ny + nh + 2, headerCol); // 底部积木卡榫
            gui.fill(nx, ny, nx + NODE_W, ny + 2, 0x33FFFFFF);
            gui.fill(nx, ny + nh - 2, nx + NODE_W, ny + nh, 0x33000000);
        } else {
            gui.fill(nx - 1, ny - 1, nx + NODE_W + 1, ny + nh + 1, selected ? 0xFFFFF0B0 : COL_WOOD_OUTER);
            gui.fill(nx, ny, nx + NODE_W, ny + nh, 0xFF28292D);
            headerCol = switch (node.type) {
                case SUB_INPUT -> 0xFF3E7A55;
                case SUB_OUTPUT -> 0xFF9C6434;
                case SUBGRAPH -> 0xFF8C5B38;
                default -> node.type.getCategory().getHeaderColor();
            };
            gui.fill(nx, ny, nx + NODE_W, ny + HEADER_H, headerCol);
            gui.fill(nx, ny + HEADER_H - 1, nx + NODE_W, ny + HEADER_H, 0x44000000);
        }

        String titleStr;
        if (node.hasFusedConstant()) {
            titleStr = node.getFusedDisplayTitle();
        } else if (node.type == NodeType.SUBGRAPH) {
            titleStr = (node.textParam == null || node.textParam.isBlank()) ? "封装模块" : node.textParam;
        } else if (scratch) {
            titleStr = getScratchLabel(node);
        } else {
            titleStr = Component.translatable(node.type.getTranslationKey()).getString();
        }
        if (titleStr.length() > 12) {
            titleStr = titleStr.substring(0, 12) + "..";
        }
        gui.drawString(this.font, titleStr, nx + 4, ny + 4, 0xFFFFFFFF, scratch);

        boolean hoverDel = wxMouse >= nx + NODE_W - 14 && wxMouse <= nx + NODE_W
                && wyMouse >= ny && wyMouse <= ny + HEADER_H;
        gui.drawString(this.font, "×", nx + NODE_W - 9, ny + 4, hoverDel ? 0xFFFF4444 : 0xFFFFD8D0, false);

        double pinHit = PIN_HIT_RADIUS / zoom;

        // 输入引脚
        String[] inNames = node.getInputNames();
        for (int i = 0; i < inNames.length; i++) {
            int py = inputPinWorldY(node, i);
            boolean fused = isPinFused(node, i);
            if (fused) {
                gui.fill(nx + 4, py - 5, nx + 44, py + 5, scratch ? 0x55FFFFFF : 0xFF3E3122);
                gui.drawString(this.font, inNames[i], nx + 6, py - 4, scratch ? 0xFFFFFFFF : 0xFFF2D272, false);
            } else {
                boolean hoverPin = Math.abs(wxMouse - nx) <= pinHit && Math.abs(wyMouse - py) <= pinHit;
                int outer = hoverPin ? 0xFFFFFFFF : (wiringFromNodeId >= 0 ? 0xFF7BE0FF : (scratch ? 0xFFFFFFFF : COL_BRASS_ACCENT));
                gui.fill(nx - 4, py - 4, nx + 4, py + 4, outer);
                gui.fill(nx - 2, py - 2, nx + 2, py + 2, hoverPin ? 0xFF7BE09C : 0xFF2B2D33);
                gui.drawString(this.font, inNames[i], nx + 6, py - 4, scratch ? 0xFFFFFFFF : 0xFFD8D4C8, false);
            }
        }

        // 输出引脚
        String[] outNames = node.getOutputNames();
        for (int i = 0; i < outNames.length; i++) {
            int py = outputPinWorldY(node, i);
            int px = outputPinWorldX(node);
            boolean hoverPin = Math.abs(wxMouse - px) <= pinHit && Math.abs(wyMouse - py) <= pinHit;
            int pinColor = hoverPin ? 0xFFFFFFFF : (Math.abs(liveValue) > 1e-4 ? 0xFF7BE09C : (scratch ? 0xFFFFEE99 : COL_BRASS_ACCENT));
            gui.fill(px - 4, py - 4, px + 4, py + 4, 0xFF1A1B1E);
            gui.fill(px - 3, py - 3, px + 3, py + 3, pinColor);
            int tw = this.font.width(outNames[i]);
            gui.drawString(this.font, outNames[i], px - tw - 6, py - 4, scratch ? 0xFFFFFFFF : 0xFFEAE4D5, false);
        }

        // 参数行
        int rows = Math.max(1, Math.max(inNames.length, outNames.length));
        int paramY = ny + HEADER_H + rows * PIN_ROW_H;
        if (hasParamRow(node.type)) {
            boolean hoverParam = wxMouse >= nx + 4 && wxMouse <= nx + NODE_W - 4
                    && wyMouse >= paramY && wyMouse <= paramY + PARAM_ROW_H;
            int paramBg = scratch ? (hoverParam ? 0x44000000 : 0x2B000000) : (hoverParam ? 0xFF3A3C42 : 0xFF1E2024);
            gui.fill(nx + 4, paramY + 1, nx + NODE_W - 4, paramY + PARAM_ROW_H - 1, paramBg);
            String paramText = switch (node.type) {
                case CONSTANT -> String.format("-  %.1f  +", node.paramA);
                case DELAY, PULSE -> String.format("-  %d刻  +", (int) Math.round(node.paramA));
                case CLOCK -> String.format("- 周期%d +", (int) Math.round(node.paramA));
                case SMOOTH -> String.format("- %.2f +", node.paramA);
                case COMPARE -> "[ " + node.getCompareSymbol() + " ] (点击切换)";
                case MAP -> node.getMapLabel();
                case CLAMP, HYSTERESIS -> String.format("[%.1f ~ %.1f]", node.paramA, node.paramB);
                case CHANNEL_IN, CHANNEL_OUT -> {
                    String ch = (node.textParam == null || node.textParam.isEmpty()) ? "(点设频段)" : node.textParam;
                    yield ch.length() > 11 ? ch.substring(0, 11) + ".." : ch;
                }
                case VAR_GET, VAR_SET -> {
                    String vn = (node.textParam == null || node.textParam.isEmpty()) ? "(点设变量)" : ("$" + node.textParam);
                    yield vn.length() > 11 ? vn.substring(0, 11) + ".." : vn;
                }
                case SUB_INPUT, SUB_OUTPUT -> {
                    String pn = (node.textParam == null || node.textParam.isEmpty()) ? "(点改端口名)" : ("端口: " + node.textParam);
                    yield pn.length() > 11 ? pn.substring(0, 11) + ".." : pn;
                }
                case SUBGRAPH -> "双击查看内部 (改名)";
                default -> "";
            };
            int tw = this.font.width(paramText);
            gui.drawString(this.font, paramText, nx + (NODE_W - tw) / 2, paramY + 4,
                    scratch ? 0xFFFFFFFF : 0xFFE6CFA0, false);
        }

        // 底部实时值回显
        int footY = ny + nh - FOOTER_H;
        gui.fill(nx, footY, nx + NODE_W, ny + nh, scratch ? 0x33000000 : 0xFF1E2024);
        if (node.type == NodeType.SUB_INPUT || node.type == NodeType.SUB_OUTPUT) {
            gui.drawString(this.font, node.type == NodeType.SUB_INPUT ? "外部输入引脚" : "外部输出引脚",
                    nx + 5, footY + 3, scratch ? 0xFFE8FFF0 : 0xFF9AC8A8, false);
        } else if (node.type.requiresTiming() && !timingUnlocked) {
            gui.drawString(this.font, "需紫水晶晶体管", nx + 6, footY + 3, 0xFFD28EFF, false);
        } else {
            // 常数节点即便未开机也直接回显其设定值，开机后显示服务端实时输出
            double displayVal = (node.type == NodeType.CONSTANT && Math.abs(liveValue) < 1e-6) ? node.paramA : liveValue;
            String valStr = (node.type == NodeType.PROBE ? "实时: " : "= ") + formatValue(displayVal);
            int col = node.type == NodeType.PROBE
                    ? (Math.abs(displayVal) > 1e-4 ? 0xFF7BE09C : 0xFFE88672)
                    : (scratch ? 0xFFF5F5F5 : 0xFFAFA89C);
            gui.drawString(this.font, valStr, nx + 5, footY + 3, col, false);
        }
    }

    private static String getScratchLabel(GraphNode node) {
        return switch (node.type) {
            case CONSTANT -> "数字 " + formatValue(node.paramA);
            case VAR_GET -> "取变量";
            case VAR_SET -> "存变量";
            case REDSTONE_IN -> "读取红石强度";
            case REDSTONE_OUT -> "输出红石信号";
            case CHANNEL_IN -> "接收频段信号";
            case CHANNEL_OUT -> "广播频段信号";
            case ADD -> "A 加上 B";
            case SUB -> "A 减去 B";
            case MUL -> "A 乘以 B";
            case DIV -> "A 除以 B";
            case COMPARE -> "判断 A " + node.getCompareSymbol() + " B";
            case AND -> "A 且 B 都成立";
            case OR -> "A 或 B 成立";
            case NOT -> "取反（非）";
            case SWITCH -> "条件二选一";
            case DELAY -> "延迟等待";
            case LATCH -> "保持开关状态";
            case PULSE -> "发出短脉冲";
            case COUNTER -> "次数累加器";
            case CLOCK -> "定时节拍器";
            case PROBE -> "数值监视窗";
            default -> Component.translatable(node.type.getTranslationKey()).getString();
        };
    }

    private void drawSteppedWire(GuiGraphics gui, int x1, int y1, int x2, int y2, int color) {
        int midX = (x1 + x2) / 2;
        drawHLine(gui, x1, midX, y1, color);
        drawVLine(gui, midX, y1, y2, color);
        drawHLine(gui, midX, x2, y2, color);
    }

    private void drawHLine(GuiGraphics gui, int x1, int x2, int y, int color) {
        gui.fill(Math.min(x1, x2), y - 1, Math.max(x1, x2) + 1, y + 1, color);
    }

    private void drawVLine(GuiGraphics gui, int x, int y1, int y2, int color) {
        gui.fill(x - 1, Math.min(y1, y2), x + 1, Math.max(y1, y2) + 1, color);
    }

    private static String formatValue(double v) {
        if (Math.abs(v - Math.rint(v)) < 1e-3) {
            return Long.toString(Math.round(v));
        }
        return String.format("%.2f", v);
    }

    @Override
    protected void renderLabels(GuiGraphics gui, int mouseX, int mouseY) {
        if (editingModule != null) {
            String modName = (editingModule.textParam == null || editingModule.textParam.isBlank())
                    ? "封装模块" : editingModule.textParam;
            gui.drawString(this.font, "[封装] " + modName, 8, 6, 0xFF3A2618, false);
            gui.drawString(this.font, "在【封装】栏添加输入/输出端口", 8, 18, 0xFF5D4635, false);
        } else {
            ControlTerminalBlockEntity be = menu.getBlockEntity();
            if (be != null) {
                RackClusterSnapshot snap = be.getSnapshot();
                ComputerState state = be.getComputerState();
                Component stateText = Component.translatable(state.getTranslationKey());
                String modeTag = snap.mainframeMode ? "大型机" : "迷你核";
                String topLine = String.format("[%s] %s | %d/%d | %d FE",
                        modeTag, stateText.getString(), localGraph.getNodeCount(), snap.maxNodes, snap.totalEnergyStored);
                gui.drawString(this.font, topLine, 8, 6, 0xFF3A2618, false);

                String subLine = String.format("%.1fHz | 频段%d | %dFE/t | 时序:%s",
                        snap.getClockHz(), snap.maxChannels, snap.energyPerTick, snap.timingUnlocked ? "开" : "锁");
                gui.drawString(this.font, subLine, 8, 18, 0xFF5D4635, false);
            }
        }

        String zoomStr = Math.round(zoom * 100) + "%";
        gui.drawString(this.font, zoomStr, imageWidth - this.font.width(zoomStr) - 8, imageHeight - 14,
                isScratchStyle() ? 0xFF3A4452 : 0xFFD9CCB2, false);

        if (statusToastTicks > 0 && !statusToast.isEmpty()) {
            gui.drawString(this.font, statusToast, PALETTE_W + 8, imageHeight - 14, 0xFFF2D272, false);
        } else if (editingTextNode == null && !editingModuleTitle) {
            String hint;
            if (wiringFromNodeId >= 0) {
                hint = "点击左侧输入引脚完成连线（右键取消）";
            } else if (routingMode) {
                hint = "【布线模式】点线加折点 | 拖折点整理 | 右键删折点（节点已锁定）";
            } else if (isLeftPanMode()) {
                hint = "左拖平移 | 右键菜单/框选 | 拖常数到运算可融合 | 双击封装看内部";
            } else {
                hint = "左拖框选 | 右键菜单/平移 | 拖常数到运算可融合 | 双击封装看内部";
            }
            gui.drawString(this.font, hint, PALETTE_W + 6, imageHeight - 14,
                    isScratchStyle() ? 0xFF4B5666 : 0xFFAFA89C, false);
        }
    }

    private void renderSettingsOverlay(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        gui.fill(this.leftPos, this.topPos, this.leftPos + imageWidth, this.topPos + imageHeight, 0x88000000);
        int w = 250;
        int h = 148;
        int sx = this.leftPos + (this.imageWidth - w) / 2;
        int sy = this.topPos + (this.imageHeight - h) / 2;

        gui.fill(sx - 2, sy - 2, sx + w + 2, sy + h + 2, COL_WOOD_OUTER);
        gui.fill(sx - 1, sy - 1, sx + w + 1, sy + h + 1, COL_WOOD_LIGHT);
        gui.fill(sx, sy, sx + w, sy + h, COL_WOOD_PANEL);
        gui.fill(sx, sy, sx + w, sy + 20, COL_PARCHMENT_MID);
        gui.fill(sx, sy + 19, sx + w, sy + 20, COL_WOOD_OUTER);
        gui.drawString(this.font, "控制终端编辑器设置", sx + 10, sy + 6, 0xFF3A2618, false);

        gui.drawString(this.font, "节点界面风格:", sx + 12, sy + 33, 0xFFF2E6D0, false);
        gui.drawString(this.font, "鼠标操作方式:", sx + 12, sy + 57, 0xFFF2E6D0, false);
        gui.drawString(this.font, "常数拖入融合:", sx + 12, sy + 81, 0xFFF2E6D0, false);
        gui.drawString(this.font, "重叠连线分色:", sx + 12, sy + 105, 0xFFF2E6D0, false);

        settingStyleBtn.render(gui, mouseX, mouseY, partialTick);
        settingMouseBtn.render(gui, mouseX, mouseY, partialTick);
        settingFuseBtn.render(gui, mouseX, mouseY, partialTick);
        settingWireColorBtn.render(gui, mouseX, mouseY, partialTick);
        settingCloseBtn.render(gui, mouseX, mouseY, partialTick);
    }

    private void renderContextMenuOverlay(GuiGraphics gui, int mouseX, int mouseY) {
        int menuW = 92;
        int menuH = contextMenuItems.size() * 16 + 4;
        gui.fill(contextMenuX - 1, contextMenuY - 1, contextMenuX + menuW + 1, contextMenuY + menuH + 1, COL_WOOD_OUTER);
        gui.fill(contextMenuX, contextMenuY, contextMenuX + menuW, contextMenuY + menuH, COL_WOOD_WELL);
        for (int i = 0; i < contextMenuItems.size(); i++) {
            int iy = contextMenuY + 2 + i * 16;
            boolean hov = mouseX >= contextMenuX && mouseX <= contextMenuX + menuW
                    && mouseY >= iy && mouseY < iy + 16;
            if (hov) {
                gui.fill(contextMenuX + 1, iy, contextMenuX + menuW - 1, iy + 15, COL_BRASS_ACCENT);
            }
            gui.drawString(this.font, contextMenuItems.get(i).label,
                    contextMenuX + 6, iy + 4, hov ? 0xFF2B1C14 : 0xFFF2E6D0, false);
        }
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(gui);
        super.render(gui, mouseX, mouseY, partialTick);
        if (contextMenuOpen) {
            renderContextMenuOverlay(gui, mouseX, mouseY);
        }
        if (settingsOpen) {
            renderSettingsOverlay(gui, mouseX, mouseY, partialTick);
        }
        this.renderTooltip(gui, mouseX, mouseY);
    }
}
