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
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 控制终端：机械动力蓝图风格的可视化节点图编辑器。
 *
 * <p>交互方式：
 * <ul>
 *   <li>左侧按 5 大分类点击添加节点；</li>
 *   <li>左键拖拽节点移动位置，左键拖拽空白蓝图平移画布；</li>
 *   <li>支持从右侧输出引脚拖拽或点击连线到左侧输入引脚，右键输入引脚断开连线；</li>
 *   <li>点击节点右上角 × 删除节点，点击参数栏修改数值/符号/延时/信道名。</li>
 * </ul></p>
 */
public class ControlTerminalScreen extends AbstractContainerScreen<ControlTerminalMenu> {

    private static final int TOP_BAR_H = 30;
    private static final int PALETTE_W = 104;
    private static final int NODE_W = 108;
    private static final int HEADER_H = 15;
    private static final int PIN_ROW_H = 14;
    private static final int PARAM_ROW_H = 16;
    private static final int FOOTER_H = 13;
    private static final int PIN_HIT_RADIUS = 8;

    private NodeGraph localGraph = new NodeGraph();
    private NodeType.Category selectedCategory = NodeType.Category.IO;

    private int panX = 20;
    private int panY = 20;
    private boolean panning = false;
    private double panStartMouseX;
    private double panStartMouseY;
    private int panStartX;
    private int panStartY;

    private GraphNode draggingNode = null;
    private int dragOffsetX;
    private int dragOffsetY;

    private int wiringFromNodeId = -1;
    private int wiringFromPin = -1;
    private double wireStartMouseX;
    private double wireStartMouseY;

    private GraphNode editingChannelNode = null;
    private EditBox channelEditBox;
    private Button channelApplyBtn;

    private Button powerButton;
    private Button autoBootButton;
    private Button burnDiskButton;
    private Button loadDiskButton;

    private final List<Button> paletteButtons = new ArrayList<>();
    private final List<Button> categoryButtons = new ArrayList<>();
    private String statusToast = "";
    private int statusToastTicks = 0;

    public ControlTerminalScreen(ControlTerminalMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    @Override
    protected void init() {
        this.imageWidth = Math.min(this.width - 24, 460);
        this.imageHeight = Math.min(this.height - 24, 290);
        super.init();

        ControlTerminalBlockEntity be = menu.getBlockEntity();
        if (be != null && localGraph.isEmpty() && !be.getNodeGraph().isEmpty()) {
            this.localGraph = be.getNodeGraph().copy();
        }

        int x = this.leftPos;
        int y = this.topPos;

        // 顶部黄铜控制栏按钮
        int btnY = y + 5;
        int rx = x + imageWidth - 6;

        rx -= 44;
        this.loadDiskButton = addRenderableWidget(Button.builder(
                        Component.translatable("gui.create_electronic_revolution.button.load_disk"),
                        b -> {
                            ModMessages.sendToServer(new TerminalActionPacket(menu.getBlockPos(), TerminalActionPacket.Action.LOAD_FROM_DISK));
                            showToast(Component.translatable("gui.create_electronic_revolution.toast.loading_disk").getString());
                        })
                .bounds(rx, btnY, 42, 18).build());

        rx -= 46;
        this.burnDiskButton = addRenderableWidget(Button.builder(
                        Component.translatable("gui.create_electronic_revolution.button.burn_disk"),
                        b -> {
                            syncGraphToServer();
                            ModMessages.sendToServer(new TerminalActionPacket(menu.getBlockPos(), TerminalActionPacket.Action.BURN_TO_DISK));
                            showToast(Component.translatable("gui.create_electronic_revolution.toast.burning_disk").getString());
                        })
                .bounds(rx, btnY, 44, 18).build());

        rx -= 58;
        this.autoBootButton = addRenderableWidget(Button.builder(
                        Component.translatable("gui.create_electronic_revolution.button.auto_boot_short_off"),
                        b -> ModMessages.sendToServer(new TerminalActionPacket(menu.getBlockPos(), TerminalActionPacket.Action.TOGGLE_AUTO_BOOT)))
                .bounds(rx, btnY, 56, 18).build());

        rx -= 50;
        this.powerButton = addRenderableWidget(Button.builder(
                        Component.translatable("gui.create_electronic_revolution.button.boot_short"),
                        b -> {
                            syncGraphToServer();
                            ControlTerminalBlockEntity terminal = menu.getBlockEntity();
                            boolean active = terminal != null && terminal.getComputerState().isActive();
                            ModMessages.sendToServer(new TerminalActionPacket(
                                    menu.getBlockPos(),
                                    active ? TerminalActionPacket.Action.SHUTDOWN : TerminalActionPacket.Action.BOOT));
                        })
                .bounds(rx, btnY, 48, 18).build());

        // 左侧分类切换按钮
        categoryButtons.clear();
        NodeType.Category[] cats = NodeType.Category.values();
        int catY = y + TOP_BAR_H + 4;
        for (int i = 0; i < cats.length; i++) {
            NodeType.Category cat = cats[i];
            int cx = x + 4 + (i % 2) * 48;
            int cy = catY + (i / 2) * 18;
            Button cb = addRenderableWidget(Button.builder(
                            Component.translatable(cat.getTranslationKey()),
                            b -> {
                                selectedCategory = cat;
                                rebuildPaletteButtons();
                            })
                    .bounds(cx, cy, 46, 16).build());
            categoryButtons.add(cb);
        }

        // 底部信道名编辑浮框（默认隐藏）
        int editY = y + imageHeight - 24;
        this.channelEditBox = new EditBox(this.font, x + PALETTE_W + 10, editY, 150, 16,
                Component.translatable("gui.create_electronic_revolution.channel_hint"));
        this.channelEditBox.setMaxLength(40);
        this.channelEditBox.setVisible(false);
        this.addRenderableWidget(this.channelEditBox);

        this.channelApplyBtn = addRenderableWidget(Button.builder(
                        Component.translatable("gui.create_electronic_revolution.button.apply"),
                        b -> commitChannelEdit())
                .bounds(x + PALETTE_W + 164, editY - 1, 40, 18).build());
        this.channelApplyBtn.visible = false;

        rebuildPaletteButtons();
    }

    private void rebuildPaletteButtons() {
        for (Button btn : paletteButtons) {
            this.removeWidget(btn);
        }
        paletteButtons.clear();

        int x = this.leftPos + 4;
        int startY = this.topPos + TOP_BAR_H + 62;
        int idx = 0;
        for (NodeType type : NodeType.values()) {
            if (type.getCategory() != selectedCategory) {
                continue;
            }
            int by = startY + idx * 20;
            if (by + 18 > this.topPos + imageHeight - 6) {
                break;
            }
            Button nb = addRenderableWidget(Button.builder(
                            Component.translatable(type.getTranslationKey()),
                            b -> addNodeToCanvas(type))
                    .bounds(x, by, PALETTE_W - 8, 18).build());
            paletteButtons.add(nb);
            idx++;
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
        int spawnX = (canvasW / 2) - panX - NODE_W / 2 + (localGraph.getNodeCount() % 4) * 18;
        int spawnY = (canvasH / 2) - panY - 30 + (localGraph.getNodeCount() % 3) * 18;
        localGraph.addNode(type, spawnX, spawnY);
        syncGraphToServer();
    }

    private void syncGraphToServer() {
        ModMessages.sendToServer(new SaveGraphPacket(menu.getBlockPos(), localGraph));
    }

    private void showToast(String msg) {
        this.statusToast = msg;
        this.statusToastTicks = 60;
    }

    private void beginChannelEdit(GraphNode node) {
        this.editingChannelNode = node;
        this.channelEditBox.setValue(node.textParam == null ? "" : node.textParam);
        this.channelEditBox.setVisible(true);
        this.channelEditBox.setFocused(true);
        this.setFocused(this.channelEditBox);
        this.channelApplyBtn.visible = true;
    }

    private void commitChannelEdit() {
        if (editingChannelNode != null) {
            editingChannelNode.textParam = channelEditBox.getValue().trim();
            syncGraphToServer();
        }
        editingChannelNode = null;
        channelEditBox.setVisible(false);
        channelEditBox.setFocused(false);
        channelApplyBtn.visible = false;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (channelEditBox != null) {
            channelEditBox.tick();
        }
        if (statusToastTicks > 0) {
            statusToastTicks--;
        }
        ControlTerminalBlockEntity be = menu.getBlockEntity();
        if (be == null) {
            return;
        }
        // 当从磁盘加载新图时，若服务端节点数量变化且当前没在交互，自动同步最新图
        if (draggingNode == null && wiringFromNodeId < 0 && editingChannelNode == null
                && be.getNodeGraph().getNodeCount() != localGraph.getNodeCount()
                && !be.getNodeGraph().isEmpty() && statusToastTicks > 40) {
            this.localGraph = be.getNodeGraph().copy();
        }

        boolean active = be.getComputerState().isActive();
        powerButton.setMessage(Component.translatable(active
                ? "gui.create_electronic_revolution.button.shutdown_short"
                : "gui.create_electronic_revolution.button.boot_short"));
        autoBootButton.setMessage(Component.translatable(be.isAutoBoot()
                ? "gui.create_electronic_revolution.button.auto_boot_short_on"
                : "gui.create_electronic_revolution.button.auto_boot_short_off"));
    }

    private int canvasLeft() {
        return this.leftPos + PALETTE_W;
    }

    private int canvasTop() {
        return this.topPos + TOP_BAR_H;
    }

    private int canvasRight() {
        return this.leftPos + this.imageWidth - 2;
    }

    private int canvasBottom() {
        return this.topPos + this.imageHeight - 2;
    }

    private int getNodeHeight(GraphNode node) {
        int rows = Math.max(node.type.getInputCount(), node.type.getOutputCount());
        int paramExtra = hasParamRow(node.type) ? PARAM_ROW_H : 0;
        return HEADER_H + Math.max(1, rows) * PIN_ROW_H + paramExtra + FOOTER_H;
    }

    private boolean hasParamRow(NodeType type) {
        return type == NodeType.CONSTANT || type == NodeType.COMPARE || type == NodeType.CLAMP
                || type == NodeType.DELAY || type == NodeType.PULSE
                || type == NodeType.CHANNEL_IN || type == NodeType.CHANNEL_OUT;
    }

    private int nodeScreenX(GraphNode node) {
        return canvasLeft() + panX + node.x;
    }

    private int nodeScreenY(GraphNode node) {
        return canvasTop() + panY + node.y;
    }

    private int inputPinX(GraphNode node) {
        return nodeScreenX(node);
    }

    private int inputPinY(GraphNode node, int pinIdx) {
        return nodeScreenY(node) + HEADER_H + pinIdx * PIN_ROW_H + 7;
    }

    private int outputPinX(GraphNode node) {
        return nodeScreenX(node) + NODE_W;
    }

    private int outputPinY(GraphNode node, int pinIdx) {
        return nodeScreenY(node) + HEADER_H + pinIdx * PIN_ROW_H + 7;
    }

    private boolean tryConnectToInputAt(double mouseX, double mouseY) {
        for (GraphNode node : localGraph.getNodes()) {
            for (int p = 0; p < node.type.getInputCount(); p++) {
                int px = inputPinX(node);
                int py = inputPinY(node, p);
                if (Math.abs(mouseX - px) <= PIN_HIT_RADIUS + 2 && Math.abs(mouseY - py) <= PIN_HIT_RADIUS + 2) {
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
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // 关键修复：直接派发给按钮/输入框等子组件，避免 AbstractContainerScreen.mouseClicked 无条件返回 true 吞掉蓝图画布交互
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

        if (mouseX < canvasLeft() || mouseX > canvasRight() || mouseY < canvasTop() || mouseY > canvasBottom()) {
            wiringFromNodeId = -1;
            wiringFromPin = -1;
            return false;
        }

        // 若处于点击连线模式：左键点击输入引脚完成连线，右键或点击空白取消连线
        if (wiringFromNodeId >= 0) {
            if (button == 0 && tryConnectToInputAt(mouseX, mouseY)) {
                return true;
            }
            if (button == 1) {
                wiringFromNodeId = -1;
                wiringFromPin = -1;
                return true;
            }
            wiringFromNodeId = -1;
            wiringFromPin = -1;
        }

        // 从后往前检查节点（后渲染的在上层）
        List<GraphNode> nodes = localGraph.getNodes();
        for (int i = nodes.size() - 1; i >= 0; i--) {
            GraphNode node = nodes.get(i);
            int nx = nodeScreenX(node);
            int ny = nodeScreenY(node);
            int nh = getNodeHeight(node);

            // 1. 检查输出引脚（左键拖拽或点击开始连线）
            for (int p = 0; p < node.type.getOutputCount(); p++) {
                int px = outputPinX(node);
                int py = outputPinY(node, p);
                if (button == 0 && Math.abs(mouseX - px) <= PIN_HIT_RADIUS && Math.abs(mouseY - py) <= PIN_HIT_RADIUS) {
                    wiringFromNodeId = node.id;
                    wiringFromPin = p;
                    wireStartMouseX = mouseX;
                    wireStartMouseY = mouseY;
                    return true;
                }
            }

            // 2. 检查输入引脚（右键断线）
            for (int p = 0; p < node.type.getInputCount(); p++) {
                int px = inputPinX(node);
                int py = inputPinY(node, p);
                if (button == 1 && Math.abs(mouseX - px) <= PIN_HIT_RADIUS && Math.abs(mouseY - py) <= PIN_HIT_RADIUS) {
                    localGraph.disconnectInput(node.id, p);
                    syncGraphToServer();
                    return true;
                }
            }

            if (mouseX >= nx && mouseX <= nx + NODE_W && mouseY >= ny && mouseY <= ny + nh) {
                // 3. 删除按钮 (右上角 ×，或右键标题栏快速删除)
                if ((button == 0 && mouseX >= nx + NODE_W - 14 && mouseY <= ny + HEADER_H)
                        || (button == 1 && mouseY <= ny + HEADER_H)) {
                    localGraph.removeNode(node.id);
                    if (editingChannelNode == node) {
                        commitChannelEdit();
                    }
                    syncGraphToServer();
                    return true;
                }

                // 4. 节点内参数点击交互
                if (button == 0 && hasParamRow(node.type)) {
                    int rows = Math.max(1, Math.max(node.type.getInputCount(), node.type.getOutputCount()));
                    int paramY = ny + HEADER_H + rows * PIN_ROW_H;
                    if (mouseY >= paramY && mouseY <= paramY + PARAM_ROW_H) {
                        handleNodeParamClick(node, mouseX - nx);
                        return true;
                    }
                }

                // 5. 拖拽节点（标题栏或节点主体空白处均可拖拽，手感更顺畅）
                if (button == 0) {
                    draggingNode = node;
                    dragOffsetX = (int) mouseX - nx;
                    dragOffsetY = (int) mouseY - ny;
                    return true;
                }
                return true;
            }
        }

        // 空白画布左键拖拽平移
        if (button == 0) {
            panning = true;
            panStartMouseX = mouseX;
            panStartMouseY = mouseY;
            panStartX = panX;
            panStartY = panY;
            return true;
        }
        return false;
    }

    private void handleNodeParamClick(GraphNode node, double localX) {
        double step = Screen.hasShiftDown() ? 10.0 : 1.0;
        switch (node.type) {
            case CONSTANT -> {
                if (localX < NODE_W / 2.0) {
                    node.paramA -= step;
                } else {
                    node.paramA += step;
                }
                syncGraphToServer();
            }
            case DELAY, PULSE -> {
                if (localX < NODE_W / 2.0) {
                    node.paramA = Math.max(1.0, node.paramA - step);
                } else {
                    node.paramA = Math.min(200.0, node.paramA + step);
                }
                syncGraphToServer();
            }
            case COMPARE -> {
                node.paramA = (Math.floorMod((int) Math.round(node.paramA), 5) + 1) % 5;
                syncGraphToServer();
            }
            case CLAMP -> {
                // 在常用限幅范围间快速循环（红石 0..15 / 开关 0..1 / 百分比 0..100 / 转速 -256..256）
                if (node.paramA == 0 && node.paramB == 15) {
                    node.paramA = 0;
                    node.paramB = 1;
                } else if (node.paramA == 0 && node.paramB == 1) {
                    node.paramA = 0;
                    node.paramB = 100;
                } else if (node.paramA == 0 && node.paramB == 100) {
                    node.paramA = -256;
                    node.paramB = 256;
                } else {
                    node.paramA = 0;
                    node.paramB = 15;
                }
                syncGraphToServer();
            }
            case CHANNEL_IN, CHANNEL_OUT -> beginChannelEdit(node);
            default -> {
            }
        }
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingNode != null && button == 0) {
            draggingNode.x = (int) mouseX - canvasLeft() - panX - dragOffsetX;
            draggingNode.y = (int) mouseY - canvasTop() - panY - dragOffsetY;
            return true;
        }
        if (panning && button == 0) {
            panX = panStartX + (int) (mouseX - panStartMouseX);
            panY = panStartY + (int) (mouseY - panStartMouseY);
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
        if (draggingNode != null && button == 0) {
            draggingNode = null;
            syncGraphToServer();
            return true;
        }
        if (panning && button == 0) {
            panning = false;
            return true;
        }
        if (wiringFromNodeId >= 0 && button == 0) {
            if (tryConnectToInputAt(mouseX, mouseY)) {
                return true;
            }
            // 若玩家几乎没移动鼠标（单击输出引脚），则保持“点击连线”模式等待下次点击输入引脚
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
        if (channelEditBox != null && channelEditBox.isVisible() && channelEditBox.isFocused()) {
            if (keyCode == 257 || keyCode == 335) { // Enter
                commitChannelEdit();
                return true;
            }
            if (keyCode == 256) { // ESC
                editingChannelNode = null;
                channelEditBox.setVisible(false);
                channelEditBox.setFocused(false);
                channelApplyBtn.visible = false;
                return true;
            }
            return channelEditBox.keyPressed(keyCode, scanCode, modifiers) || true;
        }
        if (keyCode == 256 && wiringFromNodeId >= 0) {
            wiringFromNodeId = -1;
            wiringFromPin = -1;
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    protected void renderBg(GuiGraphics gui, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;

        // 机械动力黄铜外框 + 深铁顶栏 + 左侧元件栏
        gui.fill(x - 2, y - 2, x + imageWidth + 2, y + imageHeight + 2, 0xFFB69048);
        gui.fill(x, y, x + imageWidth, y + imageHeight, 0xFF1C2026);
        gui.fill(x, y + TOP_BAR_H - 1, x + imageWidth, y + TOP_BAR_H, 0xFF8C6B32);
        gui.fill(x + PALETTE_W - 1, y + TOP_BAR_H, x + PALETTE_W, y + imageHeight, 0xFF8C6B32);

        // 蓝图画布区域（带裁剪）
        int cl = canvasLeft();
        int ct = canvasTop();
        int cr = canvasRight();
        int cb = canvasBottom();

        gui.enableScissor(cl, ct, cr, cb);
        gui.fill(cl, ct, cr, cb, 0xFF1B4973);

        // 蓝图网格线
        int gridStep = 16;
        int offsetX = Math.floorMod(panX, gridStep);
        int offsetY = Math.floorMod(panY, gridStep);
        for (int gx = cl + offsetX; gx < cr; gx += gridStep) {
            gui.fill(gx, ct, gx + 1, cb, 0xFF245B8C);
        }
        for (int gy = ct + offsetY; gy < cb; gy += gridStep) {
            gui.fill(cl, gy, cr, gy + 1, 0xFF245B8C);
        }

        ControlTerminalBlockEntity be = menu.getBlockEntity();
        Map<Integer, Double> live = be != null ? be.getLiveValues() : Map.of();
        boolean timingUnlocked = be != null && be.getSnapshot().timingUnlocked;

        // 绘制已连接的信号线
        for (GraphWire wire : localGraph.getWires()) {
            GraphNode from = localGraph.getNode(wire.fromNodeId);
            GraphNode to = localGraph.getNode(wire.toNodeId);
            if (from == null || to == null) {
                continue;
            }
            double val = live.getOrDefault(from.id, 0.0);
            int wireColor = Math.abs(val) > 1e-4 ? 0xFF55FFAA : 0xFFD9B46A;
            drawSteppedWire(gui, outputPinX(from), outputPinY(from, wire.fromPin),
                    inputPinX(to), inputPinY(to, wire.toPin), wireColor);
        }

        // 正在拖拽/点击的预览连线
        if (wiringFromNodeId >= 0) {
            GraphNode from = localGraph.getNode(wiringFromNodeId);
            if (from != null) {
                drawSteppedWire(gui, outputPinX(from), outputPinY(from, wiringFromPin),
                        mouseX, mouseY, 0xFFFFFFFF);
            }
        }

        // 绘制全部节点
        for (GraphNode node : localGraph.getNodes()) {
            renderNode(gui, node, live.getOrDefault(node.id, 0.0), timingUnlocked, mouseX, mouseY);
        }

        gui.disableScissor();
    }

    private void renderNode(GuiGraphics gui, GraphNode node, double liveValue, boolean timingUnlocked,
                            int mouseX, int mouseY) {
        int nx = nodeScreenX(node);
        int ny = nodeScreenY(node);
        int nh = getNodeHeight(node);

        // 节点阴影与黄铜描边
        gui.fill(nx + 2, ny + 2, nx + NODE_W + 2, ny + nh + 2, 0x55000000);
        int borderCol = (draggingNode == node) ? 0xFFFFE08A : 0xFFB69048;
        gui.fill(nx - 1, ny - 1, nx + NODE_W + 1, ny + nh + 1, borderCol);
        gui.fill(nx, ny, nx + NODE_W, ny + nh, 0xFF1F252E);

        // 标题栏
        gui.fill(nx, ny, nx + NODE_W, ny + HEADER_H, node.type.getCategory().getHeaderColor());
        Component title = Component.translatable(node.type.getTranslationKey());
        gui.drawString(this.font, title, nx + 4, ny + 4, 0xFFFFFFFF, false);

        boolean hoverDel = mouseX >= nx + NODE_W - 14 && mouseX <= nx + NODE_W
                && mouseY >= ny && mouseY <= ny + HEADER_H;
        gui.drawString(this.font, "×", nx + NODE_W - 9, ny + 4, hoverDel ? 0xFFFF4444 : 0xFFFFB0B0, false);

        // 输入引脚
        String[] inNames = node.type.getInputNames();
        for (int i = 0; i < inNames.length; i++) {
            int py = inputPinY(node, i);
            boolean hoverPin = Math.abs(mouseX - nx) <= PIN_HIT_RADIUS && Math.abs(mouseY - py) <= PIN_HIT_RADIUS;
            int outer = hoverPin ? 0xFFFFFFFF : (wiringFromNodeId >= 0 ? 0xFF66EEFF : 0xFFB69048);
            gui.fill(nx - 4, py - 4, nx + 4, py + 4, outer);
            gui.fill(nx - 2, py - 2, nx + 2, py + 2, hoverPin ? 0xFF55FFAA : 0xFF283442);
            gui.drawString(this.font, inNames[i], nx + 6, py - 4, 0xFFD0D8E0, false);
        }

        // 输出引脚
        String[] outNames = node.type.getOutputNames();
        for (int i = 0; i < outNames.length; i++) {
            int py = outputPinY(node, i);
            int px = outputPinX(node);
            boolean hoverPin = Math.abs(mouseX - px) <= PIN_HIT_RADIUS && Math.abs(mouseY - py) <= PIN_HIT_RADIUS;
            int pinColor = hoverPin ? 0xFFFFFFFF : (Math.abs(liveValue) > 1e-4 ? 0xFF55FFAA : 0xFFE6C27A);
            gui.fill(px - 4, py - 4, px + 4, py + 4, 0xFF14181F);
            gui.fill(px - 3, py - 3, px + 3, py + 3, pinColor);
            int tw = this.font.width(outNames[i]);
            gui.drawString(this.font, outNames[i], px - tw - 6, py - 4, 0xFFE8EEF5, false);
        }

        // 参数行
        int rows = Math.max(1, Math.max(inNames.length, outNames.length));
        int paramY = ny + HEADER_H + rows * PIN_ROW_H;
        if (hasParamRow(node.type)) {
            boolean hoverParam = mouseX >= nx + 4 && mouseX <= nx + NODE_W - 4
                    && mouseY >= paramY && mouseY <= paramY + PARAM_ROW_H;
            gui.fill(nx + 4, paramY + 1, nx + NODE_W - 4, paramY + PARAM_ROW_H - 1,
                    hoverParam ? 0xFF233042 : 0xFF141920);
            String paramText = switch (node.type) {
                case CONSTANT -> String.format("-  %.1f  +", node.paramA);
                case DELAY, PULSE -> String.format("-  %d刻  +", (int) Math.round(node.paramA));
                case COMPARE -> "[ " + node.getCompareSymbol() + " ] (点击切换)";
                case CLAMP -> String.format("[%.0f ~ %.0f]", node.paramA, node.paramB);
                case CHANNEL_IN, CHANNEL_OUT -> {
                    String ch = (node.textParam == null || node.textParam.isEmpty()) ? "(点击设信道)" : node.textParam;
                    yield ch.length() > 12 ? ch.substring(0, 12) + ".." : ch;
                }
                default -> "";
            };
            int tw = this.font.width(paramText);
            gui.drawString(this.font, paramText, nx + (NODE_W - tw) / 2, paramY + 4, 0xFF9AD8FF, false);
        }

        // 底部实时值回显 / 时序锁定提示
        int footY = ny + nh - FOOTER_H;
        gui.fill(nx, footY, nx + NODE_W, ny + nh, 0xFF14181F);
        if (node.type.requiresTiming() && !timingUnlocked) {
            gui.drawString(this.font, "需紫水晶晶体管", nx + 6, footY + 3, 0xFFD28EFF, false);
        } else {
            String valStr = (node.type == NodeType.PROBE ? "实时: " : "= ") + formatValue(liveValue);
            int col = node.type == NodeType.PROBE
                    ? (Math.abs(liveValue) > 1e-4 ? 0xFF55FF88 : 0xFFFF8866)
                    : 0xFF98A6B5;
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
        int lo = Math.min(x1, x2);
        int hi = Math.max(x1, x2);
        gui.fill(lo, y - 1, hi + 1, y + 1, color);
    }

    private void drawVLine(GuiGraphics gui, int x, int y1, int y2, int color) {
        int lo = Math.min(y1, y2);
        int hi = Math.max(y1, y2);
        gui.fill(x - 1, lo, x + 1, hi + 1, color);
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

        // 顶部状态简报
        Component stateText = Component.translatable(state.getTranslationKey());
        String modeTag = snap.mainframeMode ? "大型机" : "迷你核";
        String topLine = String.format("[%s] %s | 节点 %d/%d | %d/%d FE",
                modeTag, stateText.getString(), localGraph.getNodeCount(), snap.maxNodes,
                snap.totalEnergyStored, snap.totalEnergyCapacity);
        gui.drawString(this.font, topLine, 8, 6, state.getColor(), false);

        String subLine = String.format("时钟 %.1fHz | 功耗 %d FE/t | 时序:%s",
                snap.getClockHz(), snap.energyPerTick, snap.timingUnlocked ? "开" : "锁");
        gui.drawString(this.font, subLine, 8, 17, 0xFFB8C4D0, false);

        // 底部操作提示或短暂状态通知
        if (statusToastTicks > 0 && !statusToast.isEmpty()) {
            gui.drawString(this.font, statusToast, PALETTE_W + 8, imageHeight - 13, 0xFFFFDD66, false);
        } else if (editingChannelNode == null) {
            String hint = wiringFromNodeId >= 0
                    ? "点击左侧输入引脚完成连线（右键取消）"
                    : "左键拖节点移动 | 拖/点引脚连线 | 右键输入断线 | 拖空白平移";
            gui.drawString(this.font, hint, PALETTE_W + 6, imageHeight - 12, 0xFF9AC4E8, false);
        }
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(gui);
        super.render(gui, mouseX, mouseY, partialTick);
        this.renderTooltip(gui, mouseX, mouseY);
    }
}
