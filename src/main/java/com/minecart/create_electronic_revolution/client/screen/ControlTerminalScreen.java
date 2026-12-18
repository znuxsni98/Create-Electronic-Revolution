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
 * 控制终端：纯正机械动力风格（羊皮纸顶栏 + 胡桃木边框 + 深灰工程点阵工作区）节点图编辑器。
 *
 * <p>支持 20%~200% 滚轮缩放、可配置左键移动/右键框选、6 分类（含可复用封装模块库）元件栏滚轮滚动、
 * 封装范围大小选择、封装内可改名输入/输出端口、双击查看/修改内部结构及选择栏右侧快捷修改按钮。</p>
 */
public class ControlTerminalScreen extends AbstractContainerScreen<ControlTerminalMenu> {

    private static final int TOP_BAR_H = 34;
    private static final int PALETTE_W = 116;
    private static final int NODE_W = 110;
    private static final int HEADER_H = 15;
    private static final int PIN_ROW_H = 14;
    private static final int PARAM_ROW_H = 16;
    private static final int FOOTER_H = 13;
    private static final int PIN_HIT_RADIUS = 8;

    // 机械动力 6.0 原版配色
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

    private NodeGraph localGraph = new NodeGraph();
    private NodeType.Category selectedCategory = NodeType.Category.IO;

    // 封装范围编辑模式状态（editingModule != null 表示正在封装内部视图）
    private GraphNode editingModule = null;
    private GraphNode editingCanvasInstance = null;
    private int editingScopeTier = 1; // 0=小, 1=中, 2=大
    private double savedMainPanX = 24.0;
    private double savedMainPanY = 24.0;
    private float savedMainZoom = 1.0F;

    // 视角平移与缩放（支持 20% ~ 200%）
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

    // 双击检测（用于双击封装节点查看/编辑内部结构）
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

    // 文本编辑（频段名 / 封装端口名 / 封装模块名）
    private GraphNode editingTextNode = null;
    private boolean editingModuleTitle = false;
    private EditBox textEditBox;
    private CreateStyleButton textApplyBtn;

    // 主模式顶栏按钮
    private CreateStyleButton powerButton;
    private CreateStyleButton autoBootButton;
    private CreateStyleButton burnDiskButton;
    private CreateStyleButton loadDiskButton;
    private CreateStyleButton packButton;
    private CreateStyleButton resetViewButton;

    // 封装编辑模式顶栏按钮
    private CreateStyleButton scopeSizeButton;
    private CreateStyleButton renameModuleButton;
    private CreateStyleButton finishModuleButton;
    private CreateStyleButton cancelModuleButton;

    // 左侧元件栏（支持主按钮 + 模块右侧修改按钮 + 滚轮滚动）
    private final List<CreateStyleButton> categoryButtons = new ArrayList<>();
    private final List<PaletteRow> paletteRows = new ArrayList<>();
    private double paletteScroll = 0.0;
    private int paletteContentHeight = 0;

    private String statusToast = "";
    private int statusToastTicks = 0;

    private static final class PaletteRow {
        final CreateStyleButton primary;
        final CreateStyleButton secondary; // 模块右侧“改”按钮，普通节点为 null

        PaletteRow(CreateStyleButton primary, CreateStyleButton secondary) {
            this.primary = primary;
            this.secondary = secondary;
        }
    }

    public ControlTerminalScreen(ControlTerminalMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    private boolean isLeftPanMode() {
        return !Config.SPEC.isLoaded() || Config.EDITOR_LEFT_DRAG_PANS.get();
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
        int rx = x + imageWidth - 6;

        // 视图复位按钮（两种模式共用）
        rx -= 20;
        this.resetViewButton = addRenderableWidget(new CreateStyleButton(
                rx, btnY, 18, 18,
                Component.literal("⌂"),
                b -> {
                    panX = 24.0;
                    panY = 24.0;
                    zoom = 1.0F;
                },
                CreateStyleButton.Style.WOOD));

        // 主模式顶栏按钮
        int mainRx = rx;
        mainRx -= 38;
        this.packButton = addRenderableWidget(new CreateStyleButton(
                mainRx, btnY, 36, 18,
                Component.translatable("gui.create_electronic_revolution.button.pack"),
                b -> handlePackButton(),
                CreateStyleButton.Style.WOOD));

        mainRx -= 36;
        this.loadDiskButton = addRenderableWidget(new CreateStyleButton(
                mainRx, btnY, 34, 18,
                Component.translatable("gui.create_electronic_revolution.button.load_disk"),
                b -> {
                    ModMessages.sendToServer(new TerminalActionPacket(menu.getBlockPos(), TerminalActionPacket.Action.LOAD_FROM_DISK));
                    showToast(Component.translatable("gui.create_electronic_revolution.toast.loading_disk").getString());
                },
                CreateStyleButton.Style.WOOD));

        mainRx -= 36;
        this.burnDiskButton = addRenderableWidget(new CreateStyleButton(
                mainRx, btnY, 34, 18,
                Component.translatable("gui.create_electronic_revolution.button.burn_disk"),
                b -> {
                    syncGraphToServer();
                    ModMessages.sendToServer(new TerminalActionPacket(menu.getBlockPos(), TerminalActionPacket.Action.BURN_TO_DISK));
                    showToast(Component.translatable("gui.create_electronic_revolution.toast.burning_disk").getString());
                },
                CreateStyleButton.Style.WOOD));

        mainRx -= 50;
        this.autoBootButton = addRenderableWidget(new CreateStyleButton(
                mainRx, btnY, 48, 18,
                Component.translatable("gui.create_electronic_revolution.button.auto_boot_short_off"),
                b -> ModMessages.sendToServer(new TerminalActionPacket(menu.getBlockPos(), TerminalActionPacket.Action.TOGGLE_AUTO_BOOT)),
                CreateStyleButton.Style.WOOD));

        mainRx -= 38;
        this.powerButton = addRenderableWidget(new CreateStyleButton(
                mainRx, btnY, 36, 18,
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

        // 封装编辑模式顶栏按钮
        int subRx = rx;
        subRx -= 38;
        this.cancelModuleButton = addRenderableWidget(new CreateStyleButton(
                subRx, btnY, 36, 18,
                Component.translatable("gui.create_electronic_revolution.button.cancel_pack"),
                b -> cancelModuleEdit(),
                CreateStyleButton.Style.WOOD));

        subRx -= 40;
        this.finishModuleButton = addRenderableWidget(new CreateStyleButton(
                subRx, btnY, 38, 18,
                Component.translatable("gui.create_electronic_revolution.button.finish_pack"),
                b -> finishModuleEdit(),
                CreateStyleButton.Style.BRASS));

        subRx -= 38;
        this.renameModuleButton = addRenderableWidget(new CreateStyleButton(
                subRx, btnY, 36, 18,
                Component.literal("改名"),
                b -> beginModuleTitleEdit(),
                CreateStyleButton.Style.WOOD));

        subRx -= 56;
        this.scopeSizeButton = addRenderableWidget(new CreateStyleButton(
                subRx, btnY, 54, 18,
                Component.literal("范围:中"),
                b -> cycleScopeSize(),
                CreateStyleButton.Style.WOOD));

        // 左侧 6 大分类按钮（3×2 完美对称网格：输入输出/数学/逻辑/时序/调试/封装）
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

        // 底部名称编辑浮框（频段名 / 封装端口名 / 模块名）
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

        updateTopBarModeVisibility();
        rebuildPaletteButtons();
    }

    private void updateTopBarModeVisibility() {
        boolean inSub = (editingModule != null);
        powerButton.visible = !inSub;
        autoBootButton.visible = !inSub;
        burnDiskButton.visible = !inSub;
        loadDiskButton.visible = !inSub;
        packButton.visible = !inSub;

        scopeSizeButton.visible = inSub;
        renameModuleButton.visible = inSub;
        finishModuleButton.visible = inSub;
        cancelModuleButton.visible = inSub;

        if (inSub) {
            scopeSizeButton.setMessage(Component.literal("范围:" + GraphNode.scopeTierLabel(editingScopeTier)));
        }
    }

    private void updateCategorySelection() {
        NodeType.Category[] cats = NodeType.Category.values();
        for (int i = 0; i < categoryButtons.size() && i < cats.length; i++) {
            categoryButtons.get(i).setSelected(cats[i] == selectedCategory);
        }
    }

    private int paletteListLeft() {
        return this.leftPos + 4;
    }

    private int paletteListRight() {
        return this.leftPos + PALETTE_W - 3;
    }

    private int paletteDividerY() {
        return this.topPos + TOP_BAR_H + 59;
    }

    private int paletteListTop() {
        return this.topPos + TOP_BAR_H + 65;
    }

    private int paletteListBottom() {
        return this.topPos + this.imageHeight - 6;
    }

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
        int fullW = PALETTE_W - 15; // 右侧留 4px 给滚动条

        if (selectedCategory == NodeType.Category.MODULE) {
            if (editingModule != null) {
                // 封装编辑模式：提供专属输入/输出端口节点（可改名并显示在封装后引脚上）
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
                // 主模式「封装」选择栏：新建封装 + 已完成封装模块列表（右侧带“改”按钮）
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
                            .withAccent(type.getCategory().getHeaderColor());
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
        // 若选区恰好只有 1 个封装模块 -> 直接打开编辑其内部结构
        if (selectedNodeIds.size() == 1) {
            GraphNode only = localGraph.getNode(selectedNodeIds.iterator().next());
            if (only != null && only.type == NodeType.SUBGRAPH) {
                openSubgraphNodeForEdit(only);
                return;
            }
        }
        // 若选中了多个普通节点 -> 将其包装进新封装并立刻进入封装编辑模式，可自定义范围和端口名
        if (!selectedNodeIds.isEmpty()) {
            GraphNode created = localGraph.encapsulate(selectedNodeIds, null, editingScopeTier);
            if (created != null) {
                selectedNodeIds.clear();
                syncGraphToServer();
                openSubgraphNodeForEdit(created);
                return;
            }
        }
        // 未选中节点 -> 直接新建自定义范围大小的空白封装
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

        // 将封装范围框居中放入画布视野
        int sw = GraphNode.scopeWidth(editingScopeTier);
        int sh = GraphNode.scopeHeight(editingScopeTier);
        int canvasW = canvasRight() - canvasLeft();
        int canvasH = canvasBottom() - canvasTop();
        this.zoom = Math.min(1.0F, Math.min((canvasW - 24.0F) / sw, (canvasH - 28.0F) / sh));
        this.zoom = Math.max(0.2F, this.zoom);
        this.panX = (canvasW - sw * this.zoom) / 2.0;
        this.panY = (canvasH - sh * this.zoom) / 2.0;

        this.selectedCategory = NodeType.Category.MODULE;
        this.paletteScroll = 0.0;
        updateCategorySelection();
        updateTopBarModeVisibility();
        rebuildPaletteButtons();
        showToast(Component.translatable("gui.create_electronic_revolution.toast.editing_module").getString());
    }

    private void cycleScopeSize() {
        if (editingModule == null) {
            return;
        }
        editingScopeTier = (editingScopeTier + 1) % 3;
        editingModule.paramA = editingScopeTier;
        scopeSizeButton.setMessage(Component.literal("范围:" + GraphNode.scopeTierLabel(editingScopeTier)));

        // 确保内部节点不超出新范围边界
        int sw = GraphNode.scopeWidth(editingScopeTier);
        int sh = GraphNode.scopeHeight(editingScopeTier);
        for (GraphNode n : activeGraph().getNodes()) {
            int nh = getNodeHeight(n);
            n.x = Math.max(6, Math.min(Math.max(6, sw - NODE_W - 6), n.x));
            n.y = Math.max(6, Math.min(Math.max(6, sh - nh - 6), n.y));
        }
    }

    private void finishModuleEdit() {
        if (editingModule == null) {
            return;
        }
        commitTextEditIfOpen();
        editingModule.paramA = editingScopeTier;
        editingModule.rebuildSubgraphPortsFromInner();
        GraphNode saved = localGraph.saveOrUpdateModule(editingModule);

        // 若双击编辑的是未绑定 moduleId 的旧封装实例，也直接同步回该实例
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
        NodeGraph target = activeGraph();
        if (editingModule == null) {
            ControlTerminalBlockEntity be = menu.getBlockEntity();
            int maxNodes = be != null ? Math.max(1, be.getSnapshot().maxNodes) : 8;
            if (target.getNodeCount() >= maxNodes) {
                showToast(Component.translatable("gui.create_electronic_revolution.toast.node_limit", maxNodes).getString());
                return;
            }
        }
        int spawnX;
        int spawnY;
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
        GraphNode added = target.addNode(type, spawnX, spawnY);
        selectedNodeIds.clear();
        selectedNodeIds.add(added.id);
        if (editingModule == null) {
            syncGraphToServer();
        }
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

    private int canvasLeft() {
        return this.leftPos + PALETTE_W + 2;
    }

    private int canvasTop() {
        return this.topPos + TOP_BAR_H + 2;
    }

    private int canvasRight() {
        return this.leftPos + this.imageWidth - 4;
    }

    private int canvasBottom() {
        return this.topPos + this.imageHeight - 4;
    }

    private boolean insideCanvas(double mx, double my) {
        return mx >= canvasLeft() && mx <= canvasRight() && my >= canvasTop() && my <= canvasBottom();
    }

    private double screenToWorldX(double sx) {
        return (sx - canvasLeft() - panX) / zoom;
    }

    private double screenToWorldY(double sy) {
        return (sy - canvasTop() - panY) / zoom;
    }

    private int getNodeHeight(GraphNode node) {
        int rows = Math.max(node.getInputCount(), node.getOutputCount());
        int paramExtra = hasParamRow(node.type) ? PARAM_ROW_H : 0;
        return HEADER_H + Math.max(1, rows) * PIN_ROW_H + paramExtra + FOOTER_H;
    }

    private boolean hasParamRow(NodeType type) {
        return switch (type) {
            case CONSTANT, COMPARE, CLAMP, MAP, HYSTERESIS, DELAY, PULSE, CLOCK, SMOOTH,
                 CHANNEL_IN, CHANNEL_OUT, SUB_INPUT, SUB_OUTPUT, SUBGRAPH -> true;
            default -> false;
        };
    }

    private int inputPinWorldX(GraphNode node) {
        return node.x;
    }

    private int inputPinWorldY(GraphNode node, int pinIdx) {
        return node.y + HEADER_H + pinIdx * PIN_ROW_H + 7;
    }

    private int outputPinWorldX(GraphNode node) {
        return node.x + NODE_W;
    }

    private int outputPinWorldY(GraphNode node, int pinIdx) {
        return node.y + HEADER_H + pinIdx * PIN_ROW_H + 7;
    }

    private boolean tryConnectToInputAt(double wx, double wy) {
        NodeGraph target = activeGraph();
        double hit = (PIN_HIT_RADIUS + 2) / zoom;
        for (GraphNode node : target.getNodes()) {
            for (int p = 0; p < node.getInputCount(); p++) {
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

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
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
            // 缩小范围增大至 20%（0.2F ~ 2.0F）
            zoom = Math.max(0.2F, Math.min(2.0F, zoom * factor));
            panX = mouseX - canvasLeft() - wxBefore * zoom;
            panY = mouseY - canvasTop() - wyBefore * zoom;
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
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

        // 点击连线模式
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

        // 中键随时平移画布
        if (button == 2) {
            startPanning(mouseX, mouseY);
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

            // 1. 输出引脚（左键拖拽或点击连线）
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
                if (button == 1 && Math.abs(wx - inputPinWorldX(node)) <= pinHit
                        && Math.abs(wy - inputPinWorldY(node, p)) <= pinHit) {
                    target.disconnectInput(node.id, p);
                    if (editingModule == null) {
                        syncGraphToServer();
                    }
                    return true;
                }
            }

            if (wx >= nx && wx <= nx + NODE_W && wy >= ny && wy <= ny + nh) {
                // 3. 删除按钮（左键点右上角 ×）
                if (button == 0 && wx >= nx + NODE_W - 14 && wy <= ny + HEADER_H) {
                    target.removeNode(node.id);
                    selectedNodeIds.remove(node.id);
                    if (editingTextNode == node) {
                        commitTextEdit();
                    }
                    if (editingModule == null) {
                        syncGraphToServer();
                    }
                    return true;
                }

                // 4. 参数行点击（左键且未按 Ctrl）
                if (button == 0 && !Screen.hasControlDown() && hasParamRow(node.type)) {
                    int rows = Math.max(1, Math.max(node.getInputCount(), node.getOutputCount()));
                    int paramY = ny + HEADER_H + rows * PIN_ROW_H;
                    if (wy >= paramY && wy <= paramY + PARAM_ROW_H) {
                        handleNodeParamClick(node, wx - nx);
                        return true;
                    }
                }

                // 5. 双击封装模块节点 -> 直接查看/编辑内部结构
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

                // 6. 选择逻辑（遵循配置：默认右键选择 / Ctrl 多选，左键直接拖动节点）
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
                    if (selBtn == 0) {
                        beginDragSelection(wx, wy);
                    }
                    return true;
                }

                // 左键在“左键移动/右键选择”模式下拖动节点（若拖动未选中的节点，则只拖该节点）
                if (button == 0) {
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

        // 空白画布：遵循配置（默认左键平移画布、右键框选）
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
            case CHANNEL_IN, CHANNEL_OUT, SUB_INPUT, SUB_OUTPUT, SUBGRAPH -> beginTextEdit(node);
            default -> {
            }
        }
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingSelection && button == 0) {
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
        if (draggingSelection && button == 0) {
            draggingSelection = false;
            dragInitialPos.clear();
            if (editingModule == null) {
                syncGraphToServer();
            }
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
            return true;
        }
        if (panning && (button == panMouseButton() || button == 2)) {
            panning = false;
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
            if (editingModule == null) {
                syncGraphToServer();
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    protected void renderBg(GuiGraphics gui, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;

        // 1. 机械动力胡桃木主外框
        gui.fill(x - 3, y - 3, x + imageWidth + 3, y + imageHeight + 3, COL_WOOD_OUTER);
        gui.fill(x - 2, y - 2, x + imageWidth + 2, y + imageHeight + 2, COL_WOOD_LIGHT);
        gui.fill(x - 1, y - 1, x + imageWidth + 1, y + imageHeight + 1, COL_WOOD_PANEL);
        gui.fill(x, y, x + imageWidth, y + imageHeight, COL_WOOD_PANEL);

        // 2. 顶部机械动力羊皮纸横幅标题栏
        gui.fill(x - 4, y - 2, x + imageWidth + 4, y + TOP_BAR_H, COL_WOOD_OUTER);
        gui.fill(x - 3, y - 1, x + imageWidth + 3, y + TOP_BAR_H - 1, COL_PARCHMENT_MID);
        gui.fill(x - 3, y - 1, x + imageWidth + 3, y + 1, COL_PARCHMENT_TOP);
        gui.fill(x - 3, y + TOP_BAR_H - 3, x + imageWidth + 3, y + TOP_BAR_H - 1, COL_PARCHMENT_SHADOW);
        gui.fill(x, y + 2, x + 2, y + 4, COL_BRASS_ACCENT);
        gui.fill(x + imageWidth - 2, y + 2, x + imageWidth, y + 4, COL_BRASS_ACCENT);

        // 3. 左侧元件栏内嵌木槽 + 黄铜分隔线 + 可滚轮滚动元件列表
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
        boolean mouseInPalette = insidePaletteList(mouseX, mouseY);
        int mx = mouseInPalette ? mouseX : -9999;
        int my = mouseInPalette ? mouseY : -9999;
        for (PaletteRow row : paletteRows) {
            row.primary.render(gui, mx, my, partialTick);
            if (row.secondary != null) {
                row.secondary.render(gui, mx, my, partialTick);
            }
        }
        gui.disableScissor();

        // 滚动条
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

        // 4. 右侧工程点阵工作区
        int cl = canvasLeft();
        int ct = canvasTop();
        int cr = canvasRight();
        int cb = canvasBottom();
        gui.fill(cl - 1, ct - 1, cr + 1, cb + 1, COL_WOOD_OUTER);

        gui.enableScissor(cl, ct, cr, cb);
        gui.fill(cl, ct, cr, cb, editingModule != null ? 0xFF2B2D32 : COL_CANVAS_BG);

        // 随缩放自适应的点阵背景
        double step = 16.0 * zoom;
        if (step >= 5.0) {
            double startX = cl + ((panX % step) + step) % step;
            double startY = ct + ((panY % step) + step) % step;
            for (double gx = startX; gx < cr; gx += step) {
                for (double gy = startY; gy < cb; gy += step) {
                    gui.fill((int) gx, (int) gy, (int) gx + 1, (int) gy + 1, COL_CANVAS_DOT);
                }
            }
        }

        gui.pose().pushPose();
        gui.pose().translate(cl + panX, ct + panY, 0.0F);
        gui.pose().scale(zoom, zoom, 1.0F);

        // 封装编辑模式下绘制黄铜封装范围边界框
        if (editingModule != null) {
            int sw = GraphNode.scopeWidth(editingScopeTier);
            int sh = GraphNode.scopeHeight(editingScopeTier);
            gui.fill(-2, -2, sw + 2, sh + 2, COL_BRASS_ACCENT);
            gui.fill(0, 0, sw, sh, 0xFF34363C);
            String scopeHeader = "封装范围 [" + GraphNode.scopeTierLabel(editingScopeTier) + " " + sw + "×" + sh + "] - "
                    + (editingModule.textParam == null ? "封装模块" : editingModule.textParam);
            gui.drawString(this.font, scopeHeader, 4, -12, COL_SELECT_GOLD, false);
        }

        ControlTerminalBlockEntity be = menu.getBlockEntity();
        Map<Integer, Double> live = (editingModule == null && be != null) ? be.getLiveValues() : Map.of();
        boolean timingUnlocked = be != null && be.getSnapshot().timingUnlocked;
        double wxMouse = screenToWorldX(mouseX);
        double wyMouse = screenToWorldY(mouseY);
        NodeGraph target = activeGraph();

        for (GraphWire wire : target.getWires()) {
            GraphNode from = target.getNode(wire.fromNodeId);
            GraphNode to = target.getNode(wire.toNodeId);
            if (from == null || to == null) {
                continue;
            }
            double val = live.getOrDefault(from.id, 0.0);
            int wireColor = Math.abs(val) > 1e-4 ? 0xFF7BE09C : COL_BRASS_ACCENT;
            drawSteppedWire(gui,
                    outputPinWorldX(from), outputPinWorldY(from, wire.fromPin),
                    inputPinWorldX(to), inputPinWorldY(to, wire.toPin), wireColor);
        }

        if (wiringFromNodeId >= 0) {
            GraphNode from = target.getNode(wiringFromNodeId);
            if (from != null) {
                drawSteppedWire(gui,
                        outputPinWorldX(from), outputPinWorldY(from, wiringFromPin),
                        (int) Math.round(wxMouse), (int) Math.round(wyMouse), 0xFFFFFFFF);
            }
        }

        for (GraphNode node : target.getNodes()) {
            renderNode(gui, node, live.getOrDefault(node.id, 0.0), timingUnlocked, wxMouse, wyMouse);
        }

        gui.pose().popPose();

        // 框选矩形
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

    private void renderNode(GuiGraphics gui, GraphNode node, double liveValue, boolean timingUnlocked,
                            double wxMouse, double wyMouse) {
        int nx = node.x;
        int ny = node.y;
        int nh = getNodeHeight(node);
        boolean selected = selectedNodeIds.contains(node.id);

        gui.fill(nx + 2, ny + 2, nx + NODE_W + 2, ny + nh + 2, 0x66000000);
        if (selected) {
            gui.fill(nx - 2, ny - 2, nx + NODE_W + 2, ny + nh + 2, COL_SELECT_GOLD);
        }
        gui.fill(nx - 1, ny - 1, nx + NODE_W + 1, ny + nh + 1, selected ? 0xFFFFF0B0 : COL_WOOD_OUTER);
        gui.fill(nx, ny, nx + NODE_W, ny + nh, 0xFF28292D);

        int headerCol = switch (node.type) {
            case SUB_INPUT -> 0xFF3E7A55;
            case SUB_OUTPUT -> 0xFF9C6434;
            case SUBGRAPH -> 0xFF8C5B38;
            default -> node.type.getCategory().getHeaderColor();
        };
        gui.fill(nx, ny, nx + NODE_W, ny + HEADER_H, headerCol);
        gui.fill(nx, ny + HEADER_H - 1, nx + NODE_W, ny + HEADER_H, 0x44000000);
        String titleStr = node.type == NodeType.SUBGRAPH
                ? (node.textParam == null || node.textParam.isBlank() ? "封装模块" : node.textParam)
                : Component.translatable(node.type.getTranslationKey()).getString();
        if (titleStr.length() > 11) {
            titleStr = titleStr.substring(0, 11) + "..";
        }
        gui.drawString(this.font, titleStr, nx + 4, ny + 4, 0xFFF7F0E0, false);

        boolean hoverDel = wxMouse >= nx + NODE_W - 14 && wxMouse <= nx + NODE_W
                && wyMouse >= ny && wyMouse <= ny + HEADER_H;
        gui.drawString(this.font, "×", nx + NODE_W - 9, ny + 4, hoverDel ? 0xFFFF5555 : 0xFFE8B8B0, false);

        double pinHit = PIN_HIT_RADIUS / zoom;

        // 输入引脚
        String[] inNames = node.getInputNames();
        for (int i = 0; i < inNames.length; i++) {
            int py = inputPinWorldY(node, i);
            boolean hoverPin = Math.abs(wxMouse - nx) <= pinHit && Math.abs(wyMouse - py) <= pinHit;
            int outer = hoverPin ? 0xFFFFFFFF : (wiringFromNodeId >= 0 ? 0xFF7BE0FF : COL_BRASS_ACCENT);
            gui.fill(nx - 4, py - 4, nx + 4, py + 4, outer);
            gui.fill(nx - 2, py - 2, nx + 2, py + 2, hoverPin ? 0xFF7BE09C : 0xFF2B2D33);
            gui.drawString(this.font, inNames[i], nx + 6, py - 4, 0xFFD8D4C8, false);
        }

        // 输出引脚
        String[] outNames = node.getOutputNames();
        for (int i = 0; i < outNames.length; i++) {
            int py = outputPinWorldY(node, i);
            int px = outputPinWorldX(node);
            boolean hoverPin = Math.abs(wxMouse - px) <= pinHit && Math.abs(wyMouse - py) <= pinHit;
            int pinColor = hoverPin ? 0xFFFFFFFF : (Math.abs(liveValue) > 1e-4 ? 0xFF7BE09C : COL_BRASS_ACCENT);
            gui.fill(px - 4, py - 4, px + 4, py + 4, 0xFF1A1B1E);
            gui.fill(px - 3, py - 3, px + 3, py + 3, pinColor);
            int tw = this.font.width(outNames[i]);
            gui.drawString(this.font, outNames[i], px - tw - 6, py - 4, 0xFFEAE4D5, false);
        }

        // 参数行
        int rows = Math.max(1, Math.max(inNames.length, outNames.length));
        int paramY = ny + HEADER_H + rows * PIN_ROW_H;
        if (hasParamRow(node.type)) {
            boolean hoverParam = wxMouse >= nx + 4 && wxMouse <= nx + NODE_W - 4
                    && wyMouse >= paramY && wyMouse <= paramY + PARAM_ROW_H;
            gui.fill(nx + 4, paramY + 1, nx + NODE_W - 4, paramY + PARAM_ROW_H - 1,
                    hoverParam ? 0xFF3A3C42 : 0xFF1E2024);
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
                case SUB_INPUT, SUB_OUTPUT -> {
                    String pn = (node.textParam == null || node.textParam.isEmpty()) ? "(点改端口名)" : ("端口: " + node.textParam);
                    yield pn.length() > 11 ? pn.substring(0, 11) + ".." : pn;
                }
                case SUBGRAPH -> "双击查看内部 (改名)";
                default -> "";
            };
            int tw = this.font.width(paramText);
            gui.drawString(this.font, paramText, nx + (NODE_W - tw) / 2, paramY + 4, 0xFFE6CFA0, false);
        }

        // 底部状态行
        int footY = ny + nh - FOOTER_H;
        gui.fill(nx, footY, nx + NODE_W, ny + nh, 0xFF1E2024);
        if (node.type == NodeType.SUB_INPUT || node.type == NodeType.SUB_OUTPUT) {
            gui.drawString(this.font, node.type == NodeType.SUB_INPUT ? "外部输入引脚" : "外部输出引脚",
                    nx + 5, footY + 3, 0xFF9AC8A8, false);
        } else if (node.type.requiresTiming() && !timingUnlocked) {
            gui.drawString(this.font, "需紫水晶晶体管", nx + 6, footY + 3, 0xFFD28EFF, false);
        } else {
            String valStr = (node.type == NodeType.PROBE ? "实时: " : "= ") + formatValue(liveValue);
            int col = node.type == NodeType.PROBE
                    ? (Math.abs(liveValue) > 1e-4 ? 0xFF7BE09C : 0xFFE88672)
                    : 0xFFAFA89C;
            gui.drawString(this.font, valStr, nx + 5, footY + 3, col, false);
        }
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
            gui.drawString(this.font, "[封装编辑] " + modName, 8, 6, 0xFF3A2618, false);
            gui.drawString(this.font, "在【封装】栏添加输入/输出端口并点击端口改名", 8, 18, 0xFF5D4635, false);
        } else {
            ControlTerminalBlockEntity be = menu.getBlockEntity();
            if (be != null) {
                RackClusterSnapshot snap = be.getSnapshot();
                ComputerState state = be.getComputerState();
                Component stateText = Component.translatable(state.getTranslationKey());
                String modeTag = snap.mainframeMode ? "大型机" : "迷你核";
                String topLine = String.format("[%s] %s | 节点 %d/%d | %d/%d FE",
                        modeTag, stateText.getString(), localGraph.getNodeCount(), snap.maxNodes,
                        snap.totalEnergyStored, snap.totalEnergyCapacity);
                gui.drawString(this.font, topLine, 8, 6, 0xFF3A2618, false);

                String subLine = String.format("时钟 %.1fHz | 频段 %d | %d FE/t | 时序:%s",
                        snap.getClockHz(), snap.maxChannels, snap.energyPerTick, snap.timingUnlocked ? "开" : "锁");
                gui.drawString(this.font, subLine, 8, 18, 0xFF5D4635, false);
            }
        }

        // 右下角缩放倍率
        String zoomStr = Math.round(zoom * 100) + "%";
        gui.drawString(this.font, zoomStr, imageWidth - this.font.width(zoomStr) - 8, imageHeight - 14, 0xFFD9CCB2, false);

        // 底部提示栏
        if (statusToastTicks > 0 && !statusToast.isEmpty()) {
            gui.drawString(this.font, statusToast, PALETTE_W + 8, imageHeight - 14, 0xFFF2D272, false);
        } else if (editingTextNode == null && !editingModuleTitle) {
            String hint;
            if (wiringFromNodeId >= 0) {
                hint = "点击左侧输入引脚完成连线（右键取消）";
            } else if (editingModule != null) {
                hint = "滚轮缩放 | 左拖平移 | 右拖框选 | 点端口名可修改封装引脚显示";
            } else if (isLeftPanMode()) {
                hint = "滚轮缩放 | 左拖平移 | 右拖框选 | 双击封装看内部";
            } else {
                hint = "滚轮缩放 | 左拖框选 | 右拖平移 | 双击封装看内部";
            }
            gui.drawString(this.font, hint, PALETTE_W + 6, imageHeight - 14, 0xFFAFA89C, false);
        }
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(gui);
        super.render(gui, mouseX, mouseY, partialTick);
        this.renderTooltip(gui, mouseX, mouseY);
    }
}
