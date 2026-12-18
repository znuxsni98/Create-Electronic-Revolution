package com.minecart.create_electronic_revolution.client.screen;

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
 * <p>支持滚轮缩放、Ctrl 多选、左键空白框选、右键/中键拖拽平移、以及多选节点一键封装/解封。</p>
 */
public class ControlTerminalScreen extends AbstractContainerScreen<ControlTerminalMenu> {

    private static final int TOP_BAR_H = 34;
    private static final int PALETTE_W = 114;
    private static final int NODE_W = 110;
    private static final int HEADER_H = 15;
    private static final int PIN_ROW_H = 14;
    private static final int PARAM_ROW_H = 16;
    private static final int FOOTER_H = 13;
    private static final int PIN_HIT_RADIUS = 8;

    // 机械动力 6.0 原版配色（参考仓库管理员 & 能工智人）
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

    // 视角平移与缩放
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

    // 文本编辑（频段名 / 封装模块名）
    private GraphNode editingTextNode = null;
    private EditBox textEditBox;
    private CreateStyleButton textApplyBtn;

    private CreateStyleButton powerButton;
    private CreateStyleButton autoBootButton;
    private CreateStyleButton burnDiskButton;
    private CreateStyleButton loadDiskButton;
    private CreateStyleButton packButton;
    private CreateStyleButton resetViewButton;

    private final List<CreateStyleButton> paletteButtons = new ArrayList<>();
    private final List<CreateStyleButton> categoryButtons = new ArrayList<>();
    private double paletteScroll = 0.0;
    private int paletteContentHeight = 0;
    private String statusToast = "";
    private int statusToastTicks = 0;

    public ControlTerminalScreen(ControlTerminalMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    @Override
    protected void init() {
        this.imageWidth = Math.min(this.width - 18, 492);
        this.imageHeight = Math.min(this.height - 18, 304);
        super.init();

        ControlTerminalBlockEntity be = menu.getBlockEntity();
        if (be != null && localGraph.isEmpty() && !be.getNodeGraph().isEmpty()) {
            this.localGraph = be.getNodeGraph().copy();
        }

        int x = this.leftPos;
        int y = this.topPos;
        int btnY = y + 8;
        int rx = x + imageWidth - 6;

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

        rx -= 38;
        this.packButton = addRenderableWidget(new CreateStyleButton(
                rx, btnY, 36, 18,
                Component.translatable("gui.create_electronic_revolution.button.pack"),
                b -> handlePackOrUnpack(),
                CreateStyleButton.Style.WOOD));

        rx -= 36;
        this.loadDiskButton = addRenderableWidget(new CreateStyleButton(
                rx, btnY, 34, 18,
                Component.translatable("gui.create_electronic_revolution.button.load_disk"),
                b -> {
                    ModMessages.sendToServer(new TerminalActionPacket(menu.getBlockPos(), TerminalActionPacket.Action.LOAD_FROM_DISK));
                    showToast(Component.translatable("gui.create_electronic_revolution.toast.loading_disk").getString());
                },
                CreateStyleButton.Style.WOOD));

        rx -= 36;
        this.burnDiskButton = addRenderableWidget(new CreateStyleButton(
                rx, btnY, 34, 18,
                Component.translatable("gui.create_electronic_revolution.button.burn_disk"),
                b -> {
                    syncGraphToServer();
                    ModMessages.sendToServer(new TerminalActionPacket(menu.getBlockPos(), TerminalActionPacket.Action.BURN_TO_DISK));
                    showToast(Component.translatable("gui.create_electronic_revolution.toast.burning_disk").getString());
                },
                CreateStyleButton.Style.WOOD));

        rx -= 50;
        this.autoBootButton = addRenderableWidget(new CreateStyleButton(
                rx, btnY, 48, 18,
                Component.translatable("gui.create_electronic_revolution.button.auto_boot_short_off"),
                b -> ModMessages.sendToServer(new TerminalActionPacket(menu.getBlockPos(), TerminalActionPacket.Action.TOGGLE_AUTO_BOOT)),
                CreateStyleButton.Style.WOOD));

        rx -= 38;
        this.powerButton = addRenderableWidget(new CreateStyleButton(
                rx, btnY, 36, 18,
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

        // 左侧 5 大分类按钮（机械动力木质标签 + 选中黄铜高亮）
        categoryButtons.clear();
        NodeType.Category[] cats = NodeType.Category.values();
        int catY = y + TOP_BAR_H + 6;
        for (int i = 0; i < cats.length; i++) {
            NodeType.Category cat = cats[i];
            int cx = x + 5 + (i % 2) * 53;
            int cy = catY + (i / 2) * 17;
            CreateStyleButton cb = addRenderableWidget(new CreateStyleButton(
                    cx, cy, 51, 15,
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

        // 底部频段名 / 封装名编辑浮框
        int editY = y + imageHeight - 24;
        this.textEditBox = new EditBox(this.font, x + PALETTE_W + 10, editY, 156, 16,
                Component.translatable("gui.create_electronic_revolution.channel_hint"));
        this.textEditBox.setMaxLength(40);
        this.textEditBox.setVisible(false);
        this.addRenderableWidget(this.textEditBox);

        this.textApplyBtn = addRenderableWidget(new CreateStyleButton(
                x + PALETTE_W + 170, editY - 1, 40, 18,
                Component.translatable("gui.create_electronic_revolution.button.apply"),
                b -> commitTextEdit(),
                CreateStyleButton.Style.BRASS));
        this.textApplyBtn.visible = false;

        rebuildPaletteButtons();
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
        for (int i = 0; i < paletteButtons.size(); i++) {
            paletteButtons.get(i).setY(startY + i * step);
        }
    }

    private void rebuildPaletteButtons() {
        paletteButtons.clear();

        List<NodeType> matching = new ArrayList<>();
        for (NodeType type : NodeType.values()) {
            if (type == NodeType.SUBGRAPH) {
                continue; // 封装模块由多选“封装”按钮生成，不从元件栏直接空白创建
            }
            if (type.getCategory() == selectedCategory) {
                matching.add(type);
            }
        }

        int btnH = 19;
        int step = 21;
        int btnW = PALETTE_W - 15; // 右侧留 4px 给滚动条
        paletteContentHeight = matching.isEmpty() ? 0 : (matching.size() * step + 2);
        paletteScroll = Math.max(0.0, Math.min(paletteScroll, maxPaletteScroll()));

        for (int idx = 0; idx < matching.size(); idx++) {
            NodeType type = matching.get(idx);
            CreateStyleButton nb = new CreateStyleButton(
                    this.leftPos + 5, paletteListTop() + 2 + idx * step, btnW, btnH,
                    Component.translatable(type.getTranslationKey()),
                    b -> addNodeToCanvas(type),
                    CreateStyleButton.Style.PALETTE_ITEM)
                    .withAccent(type.getCategory().getHeaderColor());
            paletteButtons.add(nb);
        }
        updatePaletteButtonPositions();
    }

    private void handlePackOrUnpack() {
        // 若只选中了 1 个封装模块 -> 解封展开
        if (selectedNodeIds.size() == 1) {
            int onlyId = selectedNodeIds.iterator().next();
            GraphNode node = localGraph.getNode(onlyId);
            if (node != null && node.type == NodeType.SUBGRAPH) {
                List<Integer> restored = localGraph.unpackSubgraph(onlyId);
                selectedNodeIds.clear();
                selectedNodeIds.addAll(restored);
                syncGraphToServer();
                showToast(Component.translatable("gui.create_electronic_revolution.toast.unpacked").getString());
                return;
            }
        }
        // 选中 >= 2 个节点 -> 封装为一个子图模块
        if (selectedNodeIds.size() >= 2) {
            GraphNode packed = localGraph.encapsulate(selectedNodeIds, "封装模块");
            if (packed != null) {
                selectedNodeIds.clear();
                selectedNodeIds.add(packed.id);
                syncGraphToServer();
                showToast(Component.translatable("gui.create_electronic_revolution.toast.packed").getString());
            }
        } else {
            showToast(Component.translatable("gui.create_electronic_revolution.toast.pack_need_two").getString());
        }
    }

    private void addNodeToCanvas(NodeType type) {
        ControlTerminalBlockEntity be = menu.getBlockEntity();
        int maxNodes = be != null ? Math.max(1, be.getSnapshot().maxNodes) : 8;
        if (localGraph.getNodeCount() >= maxNodes) {
            showToast(Component.translatable("gui.create_electronic_revolution.toast.node_limit", maxNodes).getString());
            return;
        }
        int canvasW = imageWidth - PALETTE_W;
        int canvasH = imageHeight - TOP_BAR_H;
        int spawnX = (int) Math.round(((canvasW / 2.0) - panX) / zoom) - NODE_W / 2 + (localGraph.getNodeCount() % 4) * 18;
        int spawnY = (int) Math.round(((canvasH / 2.0) - panY) / zoom) - 30 + (localGraph.getNodeCount() % 3) * 18;
        GraphNode added = localGraph.addNode(type, spawnX, spawnY);
        selectedNodeIds.clear();
        selectedNodeIds.add(added.id);
        syncGraphToServer();
    }

    private void syncGraphToServer() {
        ModMessages.sendToServer(new SaveGraphPacket(menu.getBlockPos(), localGraph));
    }

    private void showToast(String msg) {
        this.statusToast = msg;
        this.statusToastTicks = 60;
    }

    private void beginTextEdit(GraphNode node) {
        this.editingTextNode = node;
        this.textEditBox.setValue(node.textParam == null ? "" : node.textParam);
        this.textEditBox.setVisible(true);
        this.textEditBox.setFocused(true);
        this.setFocused(this.textEditBox);
        this.textApplyBtn.visible = true;
    }

    private void commitTextEdit() {
        if (editingTextNode != null) {
            editingTextNode.textParam = textEditBox.getValue().trim();
            syncGraphToServer();
        }
        editingTextNode = null;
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
        if (!draggingSelection && wiringFromNodeId < 0 && editingTextNode == null
                && be.getNodeGraph().getNodeCount() != localGraph.getNodeCount()
                && !be.getNodeGraph().isEmpty() && statusToastTicks > 40) {
            this.localGraph = be.getNodeGraph().copy();
            selectedNodeIds.clear();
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

        // 根据当前选区动态切换“封装 / 解封”按钮文字
        boolean canUnpack = false;
        if (selectedNodeIds.size() == 1) {
            GraphNode only = localGraph.getNode(selectedNodeIds.iterator().next());
            canUnpack = only != null && only.type == NodeType.SUBGRAPH;
        }
        packButton.setMessage(Component.translatable(canUnpack
                ? "gui.create_electronic_revolution.button.unpack"
                : "gui.create_electronic_revolution.button.pack"));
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
                 CHANNEL_IN, CHANNEL_OUT, SUBGRAPH -> true;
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
        double hit = (PIN_HIT_RADIUS + 2) / zoom;
        for (GraphNode node : localGraph.getNodes()) {
            for (int p = 0; p < node.getInputCount(); p++) {
                if (Math.abs(wx - inputPinWorldX(node)) <= hit && Math.abs(wy - inputPinWorldY(node, p)) <= hit) {
                    if (localGraph.connect(wiringFromNodeId, wiringFromPin, node.id, p)) {
                        syncGraphToServer();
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
                return true;
            }
            return true;
        }
        if (insideCanvas(mouseX, mouseY)) {
            double wxBefore = screenToWorldX(mouseX);
            double wyBefore = screenToWorldY(mouseY);
            float factor = delta > 0 ? 1.12F : 0.89F;
            zoom = Math.max(0.5F, Math.min(2.0F, zoom * factor));
            // 保持鼠标所指世界坐标在缩放后原地不动
            panX = mouseX - canvasLeft() - wxBefore * zoom;
            panY = mouseY - canvasTop() - wyBefore * zoom;
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (insidePaletteList(mouseX, mouseY)) {
            for (CreateStyleButton pb : paletteButtons) {
                if (pb.mouseClicked(mouseX, mouseY, button)) {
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

        List<GraphNode> nodes = localGraph.getNodes();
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
                    localGraph.disconnectInput(node.id, p);
                    syncGraphToServer();
                    return true;
                }
            }

            if (wx >= nx && wx <= nx + NODE_W && wy >= ny && wy <= ny + nh) {
                // 3. 删除按钮（× 或右键标题栏）
                if ((button == 0 && wx >= nx + NODE_W - 14 && wy <= ny + HEADER_H)
                        || (button == 1 && wy <= ny + HEADER_H)) {
                    localGraph.removeNode(node.id);
                    selectedNodeIds.remove(node.id);
                    if (editingTextNode == node) {
                        commitTextEdit();
                    }
                    syncGraphToServer();
                    return true;
                }

                // 4. 参数行点击（未按 Ctrl 时触发）
                if (button == 0 && !Screen.hasControlDown() && hasParamRow(node.type)) {
                    int rows = Math.max(1, Math.max(node.getInputCount(), node.getOutputCount()));
                    int paramY = ny + HEADER_H + rows * PIN_ROW_H;
                    if (wy >= paramY && wy <= paramY + PARAM_ROW_H) {
                        handleNodeParamClick(node, wx - nx);
                        return true;
                    }
                }

                // 5. Ctrl 多选 / 普通单选并开始联动拖拽
                if (button == 0) {
                    if (Screen.hasControlDown()) {
                        if (selectedNodeIds.contains(node.id)) {
                            selectedNodeIds.remove(node.id);
                            return true;
                        } else {
                            selectedNodeIds.add(node.id);
                        }
                    } else if (!selectedNodeIds.contains(node.id)) {
                        selectedNodeIds.clear();
                        selectedNodeIds.add(node.id);
                    }
                    draggingSelection = true;
                    dragStartWorldX = wx;
                    dragStartWorldY = wy;
                    dragInitialPos.clear();
                    for (int sid : selectedNodeIds) {
                        GraphNode sn = localGraph.getNode(sid);
                        if (sn != null) {
                            dragInitialPos.put(sid, new int[]{sn.x, sn.y});
                        }
                    }
                    return true;
                }
                return true;
            }
        }

        // 空白画布：左键按住框选，右键拖拽平移
        if (button == 0) {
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
        if (button == 1) {
            startPanning(mouseX, mouseY);
            return true;
        }
        return false;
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
                syncGraphToServer();
            }
            case DELAY, PULSE -> {
                double next = node.paramA + ((localX < NODE_W / 2.0) ? -step : step);
                node.paramA = Math.max(1.0, Math.min(200.0, next));
                syncGraphToServer();
            }
            case CLOCK -> {
                double next = node.paramA + ((localX < NODE_W / 2.0) ? -step * 2.0 : step * 2.0);
                node.paramA = Math.max(2.0, Math.min(200.0, next));
                syncGraphToServer();
            }
            case SMOOTH -> {
                double next = node.paramA + ((localX < NODE_W / 2.0) ? -0.1 : 0.1);
                node.paramA = Math.max(0.05, Math.min(1.0, next));
                syncGraphToServer();
            }
            case COMPARE -> {
                node.paramA = (Math.floorMod((int) Math.round(node.paramA), 5) + 1) % 5;
                syncGraphToServer();
            }
            case MAP -> {
                node.paramA = (Math.floorMod((int) Math.round(node.paramA), 3) + 1) % 3;
                syncGraphToServer();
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
                syncGraphToServer();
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
                syncGraphToServer();
            }
            case CHANNEL_IN, CHANNEL_OUT, SUBGRAPH -> beginTextEdit(node);
            default -> {
            }
        }
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingSelection && button == 0) {
            double wx = screenToWorldX(mouseX);
            double wy = screenToWorldY(mouseY);
            int dx = (int) Math.round(wx - dragStartWorldX);
            int dy = (int) Math.round(wy - dragStartWorldY);
            for (Map.Entry<Integer, int[]> entry : dragInitialPos.entrySet()) {
                GraphNode sn = localGraph.getNode(entry.getKey());
                if (sn != null) {
                    sn.x = entry.getValue()[0] + dx;
                    sn.y = entry.getValue()[1] + dy;
                }
            }
            return true;
        }
        if (boxSelecting && button == 0) {
            boxEndX = mouseX;
            boxEndY = mouseY;
            return true;
        }
        if (panning && (button == 1 || button == 2)) {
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
            syncGraphToServer();
            return true;
        }
        if (boxSelecting && button == 0) {
            boxSelecting = false;
            double minWX = screenToWorldX(Math.min(boxStartX, boxEndX));
            double maxWX = screenToWorldX(Math.max(boxStartX, boxEndX));
            double minWY = screenToWorldY(Math.min(boxStartY, boxEndY));
            double maxWY = screenToWorldY(Math.max(boxStartY, boxEndY));
            if (Math.abs(boxEndX - boxStartX) > 4 || Math.abs(boxEndY - boxStartY) > 4) {
                for (GraphNode node : localGraph.getNodes()) {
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
        if (panning && (button == 1 || button == 2)) {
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
        // Delete / Backspace 批量删除选中节点
        if ((keyCode == 261 || keyCode == 259) && !selectedNodeIds.isEmpty()) {
            for (int sid : new ArrayList<>(selectedNodeIds)) {
                localGraph.removeNode(sid);
            }
            selectedNodeIds.clear();
            syncGraphToServer();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    protected void renderBg(GuiGraphics gui, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;

        // 1. 机械动力胡桃木主外框（深褐描边 + 暖木高光 + 主木板）
        gui.fill(x - 3, y - 3, x + imageWidth + 3, y + imageHeight + 3, COL_WOOD_OUTER);
        gui.fill(x - 2, y - 2, x + imageWidth + 2, y + imageHeight + 2, COL_WOOD_LIGHT);
        gui.fill(x - 1, y - 1, x + imageWidth + 1, y + imageHeight + 1, COL_WOOD_PANEL);
        gui.fill(x, y, x + imageWidth, y + imageHeight, COL_WOOD_PANEL);

        // 2. 顶部机械动力羊皮纸横幅标题栏（参考仓库管理员）
        gui.fill(x - 4, y - 2, x + imageWidth + 4, y + TOP_BAR_H, COL_WOOD_OUTER);
        gui.fill(x - 3, y - 1, x + imageWidth + 3, y + TOP_BAR_H - 1, COL_PARCHMENT_MID);
        gui.fill(x - 3, y - 1, x + imageWidth + 3, y + 1, COL_PARCHMENT_TOP);
        gui.fill(x - 3, y + TOP_BAR_H - 3, x + imageWidth + 3, y + TOP_BAR_H - 1, COL_PARCHMENT_SHADOW);
        // 羊皮纸两端黄铜铆钉
        gui.fill(x, y + 2, x + 2, y + 4, COL_BRASS_ACCENT);
        gui.fill(x + imageWidth - 2, y + 2, x + imageWidth, y + 4, COL_BRASS_ACCENT);

        // 3. 左侧元件栏内嵌木槽（上部为分类区，中部为黄铜分隔线，下部为可滚轮滚动的节点区）
        gui.fill(x + 2, y + TOP_BAR_H + 2, x + PALETTE_W - 1, y + imageHeight - 3, COL_WOOD_OUTER);
        gui.fill(x + 3, y + TOP_BAR_H + 3, x + PALETTE_W - 2, y + imageHeight - 4, COL_WOOD_WELL);

        // 分类与节点模块之间的机械动力黄铜分隔线
        int divY = paletteDividerY();
        gui.fill(x + 4, divY, x + PALETTE_W - 3, divY + 1, COL_WOOD_OUTER);
        gui.fill(x + 6, divY + 1, x + PALETTE_W - 5, divY + 2, COL_BRASS_ACCENT);
        gui.fill(x + 4, divY + 2, x + PALETTE_W - 3, divY + 3, COL_WOOD_LIGHT);

        // 可滚轮滚动的元件按钮区（裁剪在分隔线以下）
        int plLeft = paletteListLeft();
        int plTop = paletteListTop();
        int plRight = paletteListRight();
        int plBottom = paletteListBottom();
        gui.fill(plLeft, plTop, plRight, plBottom, 0xFF3A271D);
        gui.enableScissor(plLeft, plTop, plRight, plBottom);
        boolean mouseInPalette = insidePaletteList(mouseX, mouseY);
        for (CreateStyleButton pb : paletteButtons) {
            pb.render(gui, mouseInPalette ? mouseX : -9999, mouseInPalette ? mouseY : -9999, partialTick);
        }
        gui.disableScissor();

        // 左侧元件栏滚动条（当节点数超出可视高度时显示黄铜滑块）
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

        // 4. 右侧工程点阵工作区（参考能工智人深灰点阵画布）
        int cl = canvasLeft();
        int ct = canvasTop();
        int cr = canvasRight();
        int cb = canvasBottom();
        gui.fill(cl - 1, ct - 1, cr + 1, cb + 1, COL_WOOD_OUTER);

        gui.enableScissor(cl, ct, cr, cb);
        gui.fill(cl, ct, cr, cb, COL_CANVAS_BG);

        // 随缩放自适应的点阵背景
        double step = 16.0 * zoom;
        if (step >= 6.0) {
            double startX = cl + ((panX % step) + step) % step;
            double startY = ct + ((panY % step) + step) % step;
            for (double gx = startX; gx < cr; gx += step) {
                for (double gy = startY; gy < cb; gy += step) {
                    gui.fill((int) gx, (int) gy, (int) gx + 1, (int) gy + 1, COL_CANVAS_DOT);
                }
            }
        }

        // 在缩放矩阵中绘制连线与全部节点
        gui.pose().pushPose();
        gui.pose().translate(cl + panX, ct + panY, 0.0F);
        gui.pose().scale(zoom, zoom, 1.0F);

        ControlTerminalBlockEntity be = menu.getBlockEntity();
        Map<Integer, Double> live = be != null ? be.getLiveValues() : Map.of();
        boolean timingUnlocked = be != null && be.getSnapshot().timingUnlocked;
        double wxMouse = screenToWorldX(mouseX);
        double wyMouse = screenToWorldY(mouseY);

        for (GraphWire wire : localGraph.getWires()) {
            GraphNode from = localGraph.getNode(wire.fromNodeId);
            GraphNode to = localGraph.getNode(wire.toNodeId);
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
            GraphNode from = localGraph.getNode(wiringFromNodeId);
            if (from != null) {
                drawSteppedWire(gui,
                        outputPinWorldX(from), outputPinWorldY(from, wiringFromPin),
                        (int) Math.round(wxMouse), (int) Math.round(wyMouse), 0xFFFFFFFF);
            }
        }

        for (GraphNode node : localGraph.getNodes()) {
            renderNode(gui, node, live.getOrDefault(node.id, 0.0), timingUnlocked, wxMouse, wyMouse);
        }

        gui.pose().popPose();

        // 框选矩形（屏幕空间绘制）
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

        // 投影 + 机械动力金属/黄铜边框
        gui.fill(nx + 2, ny + 2, nx + NODE_W + 2, ny + nh + 2, 0x66000000);
        if (selected) {
            gui.fill(nx - 2, ny - 2, nx + NODE_W + 2, ny + nh + 2, COL_SELECT_GOLD);
        }
        gui.fill(nx - 1, ny - 1, nx + NODE_W + 1, ny + nh + 1, selected ? 0xFFFFF0B0 : COL_WOOD_OUTER);
        gui.fill(nx, ny, nx + NODE_W, ny + nh, 0xFF28292D);

        // 标题栏
        int headerCol = node.type == NodeType.SUBGRAPH ? 0xFF8C5B38 : node.type.getCategory().getHeaderColor();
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
                case SUBGRAPH -> {
                    int cnt = node.subGraph != null ? node.subGraph.getNodeCount() : 0;
                    yield "内含 " + cnt + " 节点 (改名)";
                }
                default -> "";
            };
            int tw = this.font.width(paramText);
            gui.drawString(this.font, paramText, nx + (NODE_W - tw) / 2, paramY + 4, 0xFFE6CFA0, false);
        }

        // 底部实时值回显
        int footY = ny + nh - FOOTER_H;
        gui.fill(nx, footY, nx + NODE_W, ny + nh, 0xFF1E2024);
        if (node.type.requiresTiming() && !timingUnlocked) {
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
        ControlTerminalBlockEntity be = menu.getBlockEntity();
        if (be == null) {
            return;
        }
        RackClusterSnapshot snap = be.getSnapshot();
        ComputerState state = be.getComputerState();

        // 顶部羊皮纸深棕工业文字
        Component stateText = Component.translatable(state.getTranslationKey());
        String modeTag = snap.mainframeMode ? "大型机" : "迷你核";
        String topLine = String.format("[%s] %s | 节点 %d/%d | %d/%d FE",
                modeTag, stateText.getString(), localGraph.getNodeCount(), snap.maxNodes,
                snap.totalEnergyStored, snap.totalEnergyCapacity);
        gui.drawString(this.font, topLine, 8, 6, 0xFF3A2618, false);

        String subLine = String.format("时钟 %.1fHz | 频段 %d | %d FE/t | 时序:%s",
                snap.getClockHz(), snap.maxChannels, snap.energyPerTick, snap.timingUnlocked ? "开" : "锁");
        gui.drawString(this.font, subLine, 8, 18, 0xFF5D4635, false);

        // 右下角缩放倍率
        String zoomStr = Math.round(zoom * 100) + "%";
        gui.drawString(this.font, zoomStr, imageWidth - this.font.width(zoomStr) - 8, imageHeight - 14, 0xFFD9CCB2, false);

        // 底部提示栏
        if (statusToastTicks > 0 && !statusToast.isEmpty()) {
            gui.drawString(this.font, statusToast, PALETTE_W + 8, imageHeight - 14, 0xFFF2D272, false);
        } else if (editingTextNode == null) {
            String hint = wiringFromNodeId >= 0
                    ? "点击左侧输入引脚完成连线（右键取消）"
                    : "滚轮缩放 | 左拖框选 | Ctrl多选 | 右拖平移 | 选多节点点封装";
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
