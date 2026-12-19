package com.minecart.create_electronic_revolution.client.screen;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.content.graph.GraphNode;
import com.minecart.create_electronic_revolution.content.graph.GroupTreeData;
import com.minecart.create_electronic_revolution.content.graph.GraphWire;
import com.minecart.create_electronic_revolution.content.graph.NodeGraph;
import com.minecart.create_electronic_revolution.content.graph.NodeType;
import com.minecart.create_electronic_revolution.content.rack.ComputerState;
import com.minecart.create_electronic_revolution.content.rack.ControlTerminalBlockEntity;
import com.minecart.create_electronic_revolution.content.rack.RackClusterSnapshot;
import com.minecart.create_electronic_revolution.content.rack.menu.ControlTerminalMenu;
import com.minecart.create_electronic_revolution.content.wireless.WirelessNetworkManager;
import com.minecart.create_electronic_revolution.network.ModMessages;
import com.minecart.create_electronic_revolution.network.packet.SaveGraphPacket;
import com.minecart.create_electronic_revolution.network.packet.TerminalActionPacket;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 控制终端：纯机械动力风格节点图编辑器（支持设置浮层、独立变量管理界面、编辑/布线双模式、
 * 重叠连线自动变色、线节点折点、常数拖入运算自动融合、Ctrl+左键多选与多选复制、
 * 封装尺寸调整确认弹窗及机械动力双物品无线发射节点）。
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
    private CreateStyleButton settingMouseBtn;
    private CreateStyleButton settingFuseBtn;
    private CreateStyleButton settingWireColorBtn;
    private CreateStyleButton settingCloseBtn;

    // 统一分类分组管理浮层（参考 FIB-mod 5层树形分组：0=变量, 1=封装, 2=网络）
    private boolean varManagerOpen = false;
    private int groupManagerTab = 0;
    private EditBox varNameBox;
    private EditBox varValueBox;
    private CreateStyleButton varCreateAssignBtn;
    private CreateStyleButton groupTabVarBtn;
    private CreateStyleButton groupTabModBtn;
    private CreateStyleButton groupTabNetBtn;
    private CreateStyleButton groupAddRootBtn;
    private CreateStyleButton varCloseBtn;
    private int varListScroll = 0;

    // 封装尺寸调整确认弹窗（当缩小范围会导致内部节点位置移动时弹出）
    private int pendingScopeTier = -1;
    private int pendingScopeAffectedCount = 0;
    private CreateStyleButton scopeConfirmYesBtn;
    private CreateStyleButton scopeConfirmNoBtn;

    // 机械动力无线发射节点（CREATE_LINK_OUT）双物品频段选择浮层
    private GraphNode pickingItemNode = null;
    private boolean pickingItemSlotB = false;
    private CreateStyleButton itemPickerClearBtn;
    private CreateStyleButton itemPickerManualBtn;
    private CreateStyleButton itemPickerCloseBtn;
    private boolean editingItemIdText = false;
    private boolean editingItemIdSlotB = false;

    // 多选复制剪贴板（支持 Ctrl+C / Ctrl+V / Ctrl+D 与右键多选复制）
    private final List<GraphNode> clipboardNodes = new ArrayList<>();
    private final List<GraphWire> clipboardWires = new ArrayList<>();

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

    // 多选与框选（Ctrl+左键点选/框选 或 选择键框选）
    private final Set<Integer> selectedNodeIds = new HashSet<>();
    private boolean boxSelecting = false;
    private int boxSelectButton = -1;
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
    private CreateStyleButton varManagerButton;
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

        rx -= 32;
        this.modeToggleButton = addRenderableWidget(new CreateStyleButton(
                rx, btnY, 30, 18,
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

        rx -= 30;
        this.varManagerButton = addRenderableWidget(new CreateStyleButton(
                rx, btnY, 28, 18,
                Component.literal("变量"),
                b -> {
                    if (varManagerOpen && groupManagerTab == 0) {
                        varManagerOpen = false;
                        refreshSettingsWidgets();
                    } else {
                        openGroupManager(0);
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
                b -> requestScopeSize(2),
                CreateStyleButton.Style.WOOD));

        subRx -= 20;
        this.scopeMediumBtn = addRenderableWidget(new CreateStyleButton(
                subRx, btnY, 18, 18,
                Component.literal("中"),
                b -> requestScopeSize(1),
                CreateStyleButton.Style.WOOD));

        subRx -= 20;
        this.scopeSmallBtn = addRenderableWidget(new CreateStyleButton(
                subRx, btnY, 18, 18,
                Component.literal("小"),
                b -> requestScopeSize(0),
                CreateStyleButton.Style.WOOD));

        // 左侧 7 大分类 + 分组管理（4×2 对称网格）
        categoryButtons.clear();
        NodeType.Category[] cats = NodeType.Category.values();
        int catY = y + TOP_BAR_H + 5;
        for (int i = 0; i < cats.length; i++) {
            NodeType.Category cat = cats[i];
            int cx = x + 5 + (i % 2) * 54;
            int cy = catY + (i / 2) * 15;
            CreateStyleButton cb = addRenderableWidget(new CreateStyleButton(
                    cx, cy, 52, 14,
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
        int grpSlot = cats.length;
        addRenderableWidget(new CreateStyleButton(
                x + 5 + (grpSlot % 2) * 54, catY + (grpSlot / 2) * 15, 52, 14,
                Component.literal("分类分组"),
                b -> {
                    int tab = selectedCategory == NodeType.Category.MODULE ? 1
                            : (selectedCategory == NodeType.Category.NETWORK ? 2 : 0);
                    openGroupManager(tab);
                },
                CreateStyleButton.Style.BRASS));

        // 设置浮层内的配置按钮（去除 Scratch 风格，保留纯机械动力蓝图风格）
        int sx = this.leftPos + (this.imageWidth - 250) / 2;
        int sy = this.topPos + (this.imageHeight - 124) / 2;
        this.settingMouseBtn = new CreateStyleButton(sx + 122, sy + 28, 114, 18, Component.empty(), b -> {
            if (Config.SPEC.isLoaded()) {
                Config.EDITOR_LEFT_DRAG_PANS.set(!Config.EDITOR_LEFT_DRAG_PANS.get());
                Config.SPEC.save();
            }
            refreshSettingsWidgets();
        }, CreateStyleButton.Style.WOOD);

        this.settingFuseBtn = new CreateStyleButton(sx + 122, sy + 52, 114, 18, Component.empty(), b -> {
            if (Config.SPEC.isLoaded()) {
                Config.EDITOR_AUTO_FUSE_CONSTANT.set(!Config.EDITOR_AUTO_FUSE_CONSTANT.get());
                Config.SPEC.save();
            }
            refreshSettingsWidgets();
        }, CreateStyleButton.Style.WOOD);

        this.settingWireColorBtn = new CreateStyleButton(sx + 122, sy + 76, 114, 18, Component.empty(), b -> {
            if (Config.SPEC.isLoaded()) {
                Config.EDITOR_OVERLAP_WIRE_COLOR.set(!Config.EDITOR_OVERLAP_WIRE_COLOR.get());
                Config.SPEC.save();
            }
            refreshSettingsWidgets();
        }, CreateStyleButton.Style.WOOD);

        this.settingCloseBtn = new CreateStyleButton(sx + 92, sy + 100, 66, 18, Component.literal("完成"), b -> {
            settingsOpen = false;
            refreshSettingsWidgets();
        }, CreateStyleButton.Style.BRASS);

        // 统一分类分组管理浮层控件（316×206，支持 变量 / 封装 / 网络 三大标签 + 5层树形分组）
        int vx = this.leftPos + (this.imageWidth - 316) / 2;
        int vy = this.topPos + (this.imageHeight - 206) / 2;
        this.groupTabVarBtn = new CreateStyleButton(vx + 8, vy + 23, 56, 16, Component.literal("变量分组"), b -> switchGroupTab(0), CreateStyleButton.Style.WOOD);
        this.groupTabModBtn = new CreateStyleButton(vx + 68, vy + 23, 56, 16, Component.literal("封装分组"), b -> switchGroupTab(1), CreateStyleButton.Style.WOOD);
        this.groupTabNetBtn = new CreateStyleButton(vx + 128, vy + 23, 56, 16, Component.literal("网络设备"), b -> switchGroupTab(2), CreateStyleButton.Style.WOOD);
        this.groupAddRootBtn = new CreateStyleButton(vx + 244, vy + 23, 64, 16, Component.literal("+ 新建组"), b -> {
            String name = varNameBox.getValue().trim();
            GroupTreeData tree = activeGroupTree();
            GroupTreeData.GroupNode created = tree.createGroup(null, name.isEmpty() ? null : name);
            if (created != null) {
                syncGraphToServer();
                rebuildPaletteButtons();
                showToast("已新建分组：" + created.name);
            }
        }, CreateStyleButton.Style.BRASS);

        this.varNameBox = new EditBox(this.font, vx + 10, vy + 45, 114, 16, Component.literal("名称/组名"));
        this.varNameBox.setMaxLength(24);
        this.varNameBox.setValue("x");
        this.varValueBox = new EditBox(this.font, vx + 130, vy + 45, 76, 16, Component.literal("数值"));
        this.varValueBox.setMaxLength(16);
        this.varValueBox.setValue("0");
        this.varCreateAssignBtn = new CreateStyleButton(vx + 212, vy + 44, 96, 18, Component.literal("创建 / 赋值变量"), b -> {
            commitVariableCreateOrAssign();
        }, CreateStyleButton.Style.BRASS);
        this.varCloseBtn = new CreateStyleButton(vx + 124, vy + 183, 68, 18, Component.literal("关闭"), b -> {
            varManagerOpen = false;
            refreshSettingsWidgets();
        }, CreateStyleButton.Style.WOOD);

        // 封装尺寸调整确认弹窗按钮
        int cx = this.leftPos + (this.imageWidth - 236) / 2;
        int cy = this.topPos + (this.imageHeight - 92) / 2;
        this.scopeConfirmYesBtn = new CreateStyleButton(cx + 34, cy + 64, 76, 18, Component.literal("确认调整"), b -> {
            int tier = pendingScopeTier;
            pendingScopeTier = -1;
            pendingScopeAffectedCount = 0;
            if (tier >= 0) {
                setScopeSize(tier);
            }
        }, CreateStyleButton.Style.BRASS);
        this.scopeConfirmNoBtn = new CreateStyleButton(cx + 126, cy + 64, 76, 18, Component.literal("取消"), b -> {
            pendingScopeTier = -1;
            pendingScopeAffectedCount = 0;
        }, CreateStyleButton.Style.WOOD);

        // 机械动力无线发射物品选择浮层按钮
        int ix = this.leftPos + (this.imageWidth - 236) / 2;
        int iy = this.topPos + (this.imageHeight - 146) / 2;
        this.itemPickerClearBtn = new CreateStyleButton(ix + 12, iy + 122, 62, 18, Component.literal("清空槽位"), b -> {
            if (pickingItemNode != null) {
                if (pickingItemSlotB) {
                    pickingItemNode.itemParamB = "";
                } else {
                    pickingItemNode.itemParamA = "";
                }
                if (editingModule == null) syncGraphToServer();
            }
            pickingItemNode = null;
        }, CreateStyleButton.Style.WOOD);
        this.itemPickerManualBtn = new CreateStyleButton(ix + 82, iy + 122, 74, 18, Component.literal("手动输入ID"), b -> {
            GraphNode targetNode = pickingItemNode;
            boolean slotB = pickingItemSlotB;
            pickingItemNode = null;
            if (targetNode != null) {
                beginItemIdTextEdit(targetNode, slotB);
            }
        }, CreateStyleButton.Style.WOOD);
        this.itemPickerCloseBtn = new CreateStyleButton(ix + 164, iy + 122, 60, 18, Component.literal("关闭"), b -> {
            pickingItemNode = null;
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
        if (varManagerButton != null) {
            varManagerButton.setSelected(varManagerOpen);
        }
        settingMouseBtn.setMessage(Component.literal(isLeftPanMode() ? "左键移动 / 右键选择" : "左键选择 / 右键移动"));
        settingFuseBtn.setMessage(Component.literal(isAutoFuseEnabled() ? "已开启" : "已关闭"));
        settingFuseBtn.setSelected(isAutoFuseEnabled());
        settingWireColorBtn.setMessage(Component.literal(isOverlapWireColorEnabled() ? "已开启" : "已关闭"));
        settingWireColorBtn.setSelected(isOverlapWireColorEnabled());
    }

    private boolean isAnyModalOpen() {
        return settingsOpen || varManagerOpen || pendingScopeTier >= 0 || pickingItemNode != null;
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
    private int paletteDividerY() { return this.topPos + TOP_BAR_H + 67; }
    private int paletteListTop() { return this.topPos + TOP_BAR_H + 73; }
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
                Map<String, GraphNode> modMap = new LinkedHashMap<>();
                for (GraphNode mod : localGraph.getModuleLibrary()) {
                    if (mod.moduleId != null && !mod.moduleId.isEmpty()) {
                        modMap.put(mod.moduleId, mod);
                    }
                }
                for (GroupTreeData.FlatRow row : localGraph.getModuleGroups().flatten(modMap.keySet())) {
                    if (row.isGroup() && row.group() != null) {
                        GroupTreeData.GroupNode grp = row.group();
                        String prefix = " ".repeat(Math.min(3, row.depth())) + (grp.collapsed ? "▶ " : "▼ ");
                        CreateStyleButton grpBtn = new CreateStyleButton(
                                this.leftPos + 5, 0, fullW, btnH,
                                Component.literal(prefix + grp.name + " (" + row.groupItemCount() + ")"),
                                b -> {
                                    localGraph.getModuleGroups().toggleCollapse(grp.id);
                                    rebuildPaletteButtons();
                                },
                                CreateStyleButton.Style.WOOD);
                        paletteRows.add(new PaletteRow(grpBtn, null));
                    } else if (row.itemKey() != null) {
                        GraphNode mod = modMap.get(row.itemKey());
                        if (mod == null) continue;
                        String title = (mod.textParam == null || mod.textParam.isBlank()) ? "封装模块" : mod.textParam;
                        CreateStyleButton placeBtn = new CreateStyleButton(
                                this.leftPos + 5, 0, modW, btnH,
                                Component.literal((row.depth() > 0 ? "· " : "") + title),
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
            if (selectedCategory == NodeType.Category.NETWORK) {
                ControlTerminalBlockEntity be = menu.getBlockEntity();
                List<WirelessNetworkManager.NetworkDeviceInfo> devices = be != null ? be.getNetworkDevices() : List.of();
                Map<String, WirelessNetworkManager.NetworkDeviceInfo> devMap = new LinkedHashMap<>();
                for (WirelessNetworkManager.NetworkDeviceInfo d : devices) {
                    devMap.put(d.deviceKey(), d);
                }
                int actW = 20;
                int devW = fullW - actW - 2;
                for (GroupTreeData.FlatRow row : localGraph.getNetworkGroups().flatten(devMap.keySet())) {
                    if (row.isGroup() && row.group() != null) {
                        GroupTreeData.GroupNode grp = row.group();
                        String prefix = " ".repeat(Math.min(3, row.depth())) + (grp.collapsed ? "▶ " : "▼ ");
                        CreateStyleButton grpBtn = new CreateStyleButton(
                                this.leftPos + 5, 0, fullW, btnH,
                                Component.literal(prefix + grp.name + " (" + row.groupItemCount() + ")"),
                                b -> {
                                    localGraph.getNetworkGroups().toggleCollapse(grp.id);
                                    rebuildPaletteButtons();
                                },
                                CreateStyleButton.Style.WOOD);
                        paletteRows.add(new PaletteRow(grpBtn, null));
                    } else if (row.itemKey() != null) {
                        WirelessNetworkManager.NetworkDeviceInfo dev = devMap.get(row.itemKey());
                        if (dev == null) continue;
                        String shortLabel = dev.label().length() > 6 ? dev.label().substring(0, 6) + ".." : dev.label();
                        int accent = dev.online() ? 0xFF56C97E : 0xFFC85A4B;
                        CreateStyleButton readBtn = new CreateStyleButton(
                                this.leftPos + 5, 0, devW, btnH,
                                Component.literal((dev.online() ? "●" : "○") + shortLabel),
                                b -> spawnNetworkDeviceNode(dev.actuator() ? NodeType.NET_DEVICE_ACTUATE : NodeType.NET_DEVICE_READ, dev),
                                CreateStyleButton.Style.PALETTE_ITEM).withAccent(accent);
                        CreateStyleButton opBtn = new CreateStyleButton(
                                this.leftPos + 5 + devW + 2, 0, actW, btnH,
                                Component.literal(dev.actuator() ? "控" : "读"),
                                b -> spawnNetworkDeviceNode(dev.actuator() ? NodeType.NET_DEVICE_ACTUATE : NodeType.NET_DEVICE_READ, dev),
                                CreateStyleButton.Style.WOOD);
                        paletteRows.add(new PaletteRow(readBtn, opBtn));
                    }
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

    private void requestScopeSize(int tier) {
        if (editingModule == null) {
            return;
        }
        int clampedTier = Math.max(0, Math.min(2, tier));
        if (clampedTier == editingScopeTier) {
            return;
        }
        int sw = GraphNode.scopeWidth(clampedTier);
        int sh = GraphNode.scopeHeight(clampedTier);
        int affected = 0;
        for (GraphNode n : activeGraph().getNodes()) {
            int nh = getNodeHeight(n);
            int nx = Math.max(6, Math.min(Math.max(6, sw - NODE_W - 6), n.x));
            int ny = Math.max(6, Math.min(Math.max(6, sh - nh - 6), n.y));
            if (nx != n.x || ny != n.y) {
                affected++;
            }
        }
        if (affected > 0) {
            pendingScopeTier = clampedTier;
            pendingScopeAffectedCount = affected;
            closeContextMenu();
            return;
        }
        setScopeSize(clampedTier);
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
            boolean multiSel = selectedNodeIds.contains(node.id) && selectedNodeIds.size() > 1;
            if (multiSel) {
                int count = selectedNodeIds.size();
                contextMenuItems.add(new ContextMenuItem("复制已选 (" + count + ")", () -> {
                    duplicateNodeSet(target, new LinkedHashSet<>(selectedNodeIds), 24, 24);
                }));
                contextMenuItems.add(new ContextMenuItem("删除已选 (" + count + ")", () -> {
                    for (int sid : new ArrayList<>(selectedNodeIds)) {
                        target.removeNode(sid);
                    }
                    selectedNodeIds.clear();
                    if (editingModule == null) syncGraphToServer();
                }));
            } else {
                contextMenuItems.add(new ContextMenuItem("复制节点", () -> {
                    duplicateNodeSet(target, Set.of(node.id), 22, 22);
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
            }
        } else {
            int spawnX = (int) Math.round(wx) - NODE_W / 2;
            int spawnY = (int) Math.round(wy) - 20;
            if (!selectedNodeIds.isEmpty()) {
                contextMenuItems.add(new ContextMenuItem("复制已选 (" + selectedNodeIds.size() + ")", () -> {
                    duplicateNodeSet(target, new LinkedHashSet<>(selectedNodeIds), 24, 24);
                }));
            }
            contextMenuItems.add(new ContextMenuItem("添加常数", () -> addNodeAtWorld(NodeType.CONSTANT, spawnX, spawnY)));
            contextMenuItems.add(new ContextMenuItem("变量管理面板", () -> {
                varManagerOpen = true;
                varNameBox.setFocused(true);
                varValueBox.setFocused(false);
                refreshSettingsWidgets();
            }));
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

    private void duplicateNodeSet(NodeGraph target, Set<Integer> sourceIds, int offsetX, int offsetY) {
        if (sourceIds == null || sourceIds.isEmpty()) {
            return;
        }
        List<GraphNode> toCopy = new ArrayList<>();
        for (GraphNode n : target.getNodes()) {
            if (sourceIds.contains(n.id)) {
                toCopy.add(n);
            }
        }
        if (toCopy.isEmpty()) {
            return;
        }
        if (editingModule == null) {
            ControlTerminalBlockEntity be = menu.getBlockEntity();
            int maxNodes = be != null ? Math.max(1, be.getSnapshot().maxNodes) : 8;
            if (target.getNodeCount() + toCopy.size() > maxNodes) {
                showToast(Component.translatable("gui.create_electronic_revolution.toast.node_limit", maxNodes).getString());
                return;
            }
        }

        int sw = editingModule != null ? GraphNode.scopeWidth(editingScopeTier) : 0;
        int sh = editingModule != null ? GraphNode.scopeHeight(editingScopeTier) : 0;
        Map<Integer, Integer> idMap = new HashMap<>();
        Set<Integer> newSelection = new LinkedHashSet<>();

        for (GraphNode orig : toCopy) {
            int nx = orig.x + offsetX;
            int ny = orig.y + offsetY;
            if (editingModule != null) {
                int nh = getNodeHeight(orig);
                nx = Math.max(6, Math.min(Math.max(6, sw - NODE_W - 6), nx));
                ny = Math.max(6, Math.min(Math.max(6, sh - nh - 6), ny));
            }
            GraphNode copy = target.addNode(orig.type, nx, ny);
            copyNodeProps(orig, copy);
            idMap.put(orig.id, copy.id);
            newSelection.add(copy.id);
        }

        List<GraphWire> existingWires = new ArrayList<>(target.getWires());
        for (GraphWire w : existingWires) {
            Integer nf = idMap.get(w.fromNodeId);
            Integer nt = idMap.get(w.toNodeId);
            if (nf != null && nt != null) {
                if (target.connect(nf, w.fromPin, nt, w.toPin)) {
                    GraphWire addedWire = target.getWires().get(target.getWires().size() - 1);
                    for (int[] wp : w.waypoints) {
                        addedWire.waypoints.add(new int[]{wp[0] + offsetX, wp[1] + offsetY});
                    }
                }
            }
        }

        selectedNodeIds.clear();
        selectedNodeIds.addAll(newSelection);
        if (editingModule == null) {
            syncGraphToServer();
        }
        showToast("已复制 " + newSelection.size() + " 个节点");
    }

    private void copyNodeProps(GraphNode orig, GraphNode copy) {
        copy.paramA = orig.paramA;
        copy.paramB = orig.paramB;
        copy.textParam = orig.textParam;
        copy.itemParamA = orig.itemParamA;
        copy.itemParamB = orig.itemParamB;
        copy.inlineConstA = orig.inlineConstA;
        copy.inlineValA = orig.inlineValA;
        copy.inlineConstB = orig.inlineConstB;
        copy.inlineValB = orig.inlineValB;
        if (orig.type == NodeType.SUBGRAPH && orig.subGraph != null) {
            copy.moduleId = orig.moduleId;
            copy.subGraph = orig.subGraph.copy();
            copy.rebuildSubgraphPortsFromInner();
        }
    }

    private void copySelectionToClipboard() {
        NodeGraph target = activeGraph();
        if (selectedNodeIds.isEmpty()) {
            return;
        }
        clipboardNodes.clear();
        clipboardWires.clear();
        for (GraphNode n : target.getNodes()) {
            if (selectedNodeIds.contains(n.id)) {
                clipboardNodes.add(n.copy());
            }
        }
        for (GraphWire w : target.getWires()) {
            if (selectedNodeIds.contains(w.fromNodeId) && selectedNodeIds.contains(w.toNodeId)) {
                clipboardWires.add(w.copy());
            }
        }
        showToast("已复制 " + clipboardNodes.size() + " 个节点到剪贴板");
    }

    private void pasteClipboard() {
        if (clipboardNodes.isEmpty()) {
            return;
        }
        NodeGraph target = activeGraph();
        if (editingModule == null) {
            ControlTerminalBlockEntity be = menu.getBlockEntity();
            int maxNodes = be != null ? Math.max(1, be.getSnapshot().maxNodes) : 8;
            if (target.getNodeCount() + clipboardNodes.size() > maxNodes) {
                showToast(Component.translatable("gui.create_electronic_revolution.toast.node_limit", maxNodes).getString());
                return;
            }
        }
        int sw = editingModule != null ? GraphNode.scopeWidth(editingScopeTier) : 0;
        int sh = editingModule != null ? GraphNode.scopeHeight(editingScopeTier) : 0;
        Map<Integer, Integer> idMap = new HashMap<>();
        Set<Integer> newSel = new LinkedHashSet<>();

        for (GraphNode orig : clipboardNodes) {
            int nx = orig.x + 24;
            int ny = orig.y + 24;
            if (editingModule != null) {
                int nh = getNodeHeight(orig);
                nx = Math.max(6, Math.min(Math.max(6, sw - NODE_W - 6), nx));
                ny = Math.max(6, Math.min(Math.max(6, sh - nh - 6), ny));
            }
            GraphNode copy = target.addNode(orig.type, nx, ny);
            copyNodeProps(orig, copy);
            idMap.put(orig.id, copy.id);
            newSel.add(copy.id);
            // 连续粘贴时递增偏移
            orig.x = nx;
            orig.y = ny;
        }
        for (GraphWire w : clipboardWires) {
            Integer nf = idMap.get(w.fromNodeId);
            Integer nt = idMap.get(w.toNodeId);
            if (nf != null && nt != null) {
                if (target.connect(nf, w.fromPin, nt, w.toPin)) {
                    GraphWire addedWire = target.getWires().get(target.getWires().size() - 1);
                    for (int[] wp : w.waypoints) {
                        wp[0] += 24;
                        wp[1] += 24;
                        addedWire.waypoints.add(new int[]{wp[0], wp[1]});
                    }
                }
            }
        }
        selectedNodeIds.clear();
        selectedNodeIds.addAll(newSel);
        if (editingModule == null) {
            syncGraphToServer();
        }
        showToast("已粘贴 " + newSel.size() + " 个节点");
    }

    private void commitVariableCreateOrAssign() {
        String name = varNameBox.getValue().trim();
        if (name.isEmpty()) {
            showToast("请输入变量名");
            return;
        }
        double val = 0.0;
        try {
            String raw = varValueBox.getValue().trim();
            if (!raw.isEmpty()) {
                val = Double.parseDouble(raw);
            }
        } catch (NumberFormatException e) {
            showToast("数值格式无效");
            return;
        }
        localGraph.setVariable(name, val);
        syncGraphToServer();
        showToast("变量 $" + name + " = " + formatValue(val));
    }

    private void openGroupManager(int tab) {
        closeContextMenu();
        settingsOpen = false;
        pickingItemNode = null;
        pendingScopeTier = -1;
        varManagerOpen = true;
        switchGroupTab(tab);
        refreshSettingsWidgets();
    }

    private void switchGroupTab(int tab) {
        groupManagerTab = Math.max(0, Math.min(2, tab));
        varListScroll = 0;
        if (groupTabVarBtn != null) groupTabVarBtn.setSelected(groupManagerTab == 0);
        if (groupTabModBtn != null) groupTabModBtn.setSelected(groupManagerTab == 1);
        if (groupTabNetBtn != null) groupTabNetBtn.setSelected(groupManagerTab == 2);
        if (varNameBox != null) {
            varNameBox.setFocused(true);
            if (groupManagerTab != 0 && "x".equals(varNameBox.getValue())) {
                varNameBox.setValue("");
            }
        }
        if (varValueBox != null) {
            varValueBox.setFocused(false);
        }
    }

    private GroupTreeData activeGroupTree() {
        return switch (groupManagerTab) {
            case 1 -> localGraph.getModuleGroups();
            case 2 -> localGraph.getNetworkGroups();
            default -> localGraph.getVariableGroups();
        };
    }

    private void spawnNetworkDeviceNode(NodeType type, WirelessNetworkManager.NetworkDeviceInfo dev) {
        varManagerOpen = false;
        refreshSettingsWidgets();
        addNodeToCanvas(type);
        NodeGraph target = activeGraph();
        if (!target.getNodes().isEmpty()) {
            GraphNode last = target.getNodes().get(target.getNodes().size() - 1);
            if (last.type == type) {
                last.textParam = (dev.frequency() == null || dev.frequency().isEmpty()) ? "link_1" : dev.frequency();
                last.itemParamA = dev.label();
                if (editingModule == null) syncGraphToServer();
            }
        }
    }

    private void spawnVarNodeFromManager(NodeType type, String varName) {
        varManagerOpen = false;
        refreshSettingsWidgets();
        addNodeToCanvas(type);
        NodeGraph target = activeGraph();
        if (!target.getNodes().isEmpty()) {
            GraphNode last = target.getNodes().get(target.getNodes().size() - 1);
            if (last.type == type) {
                last.textParam = varName;
                if (editingModule == null) syncGraphToServer();
            }
        }
    }

    private List<Map.Entry<String, double[]>> collectVariableEntries() {
        // value[0] = declared/initial, value[1] = live runtime (or declared if offline)
        Map<String, double[]> merged = new LinkedHashMap<>();
        for (Map.Entry<String, Double> e : localGraph.getDeclaredVariables().entrySet()) {
            merged.put(e.getKey(), new double[]{e.getValue(), e.getValue()});
        }
        ControlTerminalBlockEntity be = menu.getBlockEntity();
        if (be != null) {
            for (Map.Entry<String, Double> e : be.getLiveVariables().entrySet()) {
                double[] pair = merged.computeIfAbsent(e.getKey(), k -> new double[]{e.getValue(), e.getValue()});
                pair[1] = e.getValue();
            }
        }
        return new ArrayList<>(merged.entrySet());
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
        this.editingItemIdText = false;
        this.editingTextNode = node;
        this.textEditBox.setValue(node.textParam == null ? "" : node.textParam);
        this.textEditBox.setVisible(true);
        this.textEditBox.setFocused(true);
        this.setFocused(this.textEditBox);
        this.textApplyBtn.visible = true;
    }

    private void beginItemIdTextEdit(GraphNode node, boolean slotB) {
        this.editingModuleTitle = false;
        this.editingItemIdText = true;
        this.editingItemIdSlotB = slotB;
        this.editingTextNode = node;
        String current = slotB ? node.itemParamB : node.itemParamA;
        this.textEditBox.setValue(current == null ? "" : current);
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
            if (editingItemIdText) {
                if (editingItemIdSlotB) {
                    editingTextNode.itemParamB = val;
                } else {
                    editingTextNode.itemParamA = val;
                }
            } else {
                editingTextNode.textParam = val;
            }
            if (editingModule == null) {
                syncGraphToServer();
            }
        }
        editingTextNode = null;
        editingModuleTitle = false;
        editingItemIdText = false;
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
        if (varNameBox != null) {
            varNameBox.tick();
        }
        if (varValueBox != null) {
            varValueBox.tick();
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
                 DELAY, PULSE, CLOCK, SMOOTH, CHANNEL_IN, CHANNEL_OUT, CREATE_LINK_OUT,
                 NET_DEVICE_READ, NET_DEVICE_ACTUATE,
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
        double hitX = (PIN_HIT_RADIUS + 2) / zoom;
        double hitY = Math.min((PIN_HIT_RADIUS + 2) / zoom, PIN_ROW_H * 0.5);
        GraphNode bestNode = null;
        int bestPin = -1;
        double bestDistSq = Double.MAX_VALUE;
        for (GraphNode node : target.getNodes()) {
            for (int p = 0; p < node.getInputCount(); p++) {
                if (isPinFused(node, p)) {
                    continue;
                }
                double dx = wx - inputPinWorldX(node);
                double dy = wy - inputPinWorldY(node, p);
                if (Math.abs(dx) <= hitX && Math.abs(dy) <= hitY) {
                    double dSq = dx * dx + dy * dy;
                    if (dSq < bestDistSq) {
                        bestDistSq = dSq;
                        bestNode = node;
                        bestPin = p;
                    }
                }
            }
        }
        if (bestNode != null) {
            if (target.connect(wiringFromNodeId, wiringFromPin, bestNode.id, bestPin)) {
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
        if (varManagerOpen) {
            int totalRows = collectCurrentGroupFlatRows().size();
            int maxScroll = Math.max(0, totalRows - 6);
            varListScroll = Math.max(0, Math.min(maxScroll, varListScroll + (delta > 0 ? -1 : 1)));
            return true;
        }
        if (isAnyModalOpen()) {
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
        // 0a. 封装范围确认弹窗优先拦截
        if (pendingScopeTier >= 0) {
            if (scopeConfirmYesBtn.mouseClicked(mouseX, mouseY, button)
                    || scopeConfirmNoBtn.mouseClicked(mouseX, mouseY, button)) {
                return true;
            }
            return true;
        }

        // 0b. 机械动力无线物品选择浮层
        if (pickingItemNode != null) {
            if (itemPickerClearBtn.mouseClicked(mouseX, mouseY, button)
                    || itemPickerManualBtn.mouseClicked(mouseX, mouseY, button)
                    || itemPickerCloseBtn.mouseClicked(mouseX, mouseY, button)) {
                return true;
            }
            if (button == 0 && handleItemPickerSlotClick(mouseX, mouseY)) {
                return true;
            }
            int ix = this.leftPos + (this.imageWidth - 236) / 2;
            int iy = this.topPos + (this.imageHeight - 146) / 2;
            if (mouseX < ix || mouseX > ix + 236 || mouseY < iy || mouseY > iy + 146) {
                pickingItemNode = null;
            }
            return true;
        }

        // 0c. 统一分类分组管理浮层（变量 / 封装 / 网络）
        if (varManagerOpen) {
            if (groupTabVarBtn.mouseClicked(mouseX, mouseY, button)
                    || groupTabModBtn.mouseClicked(mouseX, mouseY, button)
                    || groupTabNetBtn.mouseClicked(mouseX, mouseY, button)
                    || groupAddRootBtn.mouseClicked(mouseX, mouseY, button)
                    || varCloseBtn.mouseClicked(mouseX, mouseY, button)) {
                return true;
            }
            if (varNameBox.mouseClicked(mouseX, mouseY, button)) {
                varNameBox.setFocused(true);
                varValueBox.setFocused(false);
                return true;
            }
            if (groupManagerTab == 0 && varValueBox.mouseClicked(mouseX, mouseY, button)) {
                varValueBox.setFocused(true);
                varNameBox.setFocused(false);
                return true;
            }
            if (groupManagerTab == 0 && varCreateAssignBtn.mouseClicked(mouseX, mouseY, button)) {
                return true;
            }
            if (button == 0 && handleVarManagerRowClick(mouseX, mouseY)) {
                return true;
            }
            int vx = this.leftPos + (this.imageWidth - 316) / 2;
            int vy = this.topPos + (this.imageHeight - 206) / 2;
            if (mouseX < vx || mouseX > vx + 316 || mouseY < vy || mouseY > vy + 206) {
                varManagerOpen = false;
                refreshSettingsWidgets();
            }
            return true;
        }

        // 1. 设置浮层优先拦截全部点击
        if (settingsOpen) {
            if (settingMouseBtn.mouseClicked(mouseX, mouseY, button)
                    || settingFuseBtn.mouseClicked(mouseX, mouseY, button)
                    || settingWireColorBtn.mouseClicked(mouseX, mouseY, button)
                    || settingCloseBtn.mouseClicked(mouseX, mouseY, button)) {
                return true;
            }
            int sx = this.leftPos + (this.imageWidth - 250) / 2;
            int sy = this.topPos + (this.imageHeight - 124) / 2;
            if (mouseX < sx || mouseX > sx + 250 || mouseY < sy || mouseY > sy + 124) {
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
        double pinHitY = Math.min(pinHit, PIN_ROW_H * 0.5);

        // 1. 优先精确命中最近的输出引脚（左键开始连线）
        if (button == 0) {
            GraphNode bestOutNode = null;
            int bestOutPin = -1;
            double bestDistSq = Double.MAX_VALUE;
            for (GraphNode node : nodes) {
                for (int p = 0; p < node.getOutputCount(); p++) {
                    double dx = wx - outputPinWorldX(node);
                    double dy = wy - outputPinWorldY(node, p);
                    if (Math.abs(dx) <= pinHit && Math.abs(dy) <= pinHitY) {
                        double dSq = dx * dx + dy * dy;
                        if (dSq < bestDistSq) {
                            bestDistSq = dSq;
                            bestOutNode = node;
                            bestOutPin = p;
                        }
                    }
                }
            }
            if (bestOutNode != null) {
                wiringFromNodeId = bestOutNode.id;
                wiringFromPin = bestOutPin;
                wireStartMouseX = mouseX;
                wireStartMouseY = mouseY;
                return true;
            }
        }

        // 2. 优先精确命中最近的输入引脚（右键断线）
        if (button == 1) {
            GraphNode bestInNode = null;
            int bestInPin = -1;
            double bestDistSq = Double.MAX_VALUE;
            for (GraphNode node : nodes) {
                for (int p = 0; p < node.getInputCount(); p++) {
                    if (isPinFused(node, p)) continue;
                    double dx = wx - inputPinWorldX(node);
                    double dy = wy - inputPinWorldY(node, p);
                    if (Math.abs(dx) <= pinHit && Math.abs(dy) <= pinHitY) {
                        double dSq = dx * dx + dy * dy;
                        if (dSq < bestDistSq) {
                            bestDistSq = dSq;
                            bestInNode = node;
                            bestInPin = p;
                        }
                    }
                }
            }
            if (bestInNode != null) {
                target.disconnectInput(bestInNode.id, bestInPin);
                if (editingModule == null) syncGraphToServer();
                return true;
            }
        }

        for (int i = nodes.size() - 1; i >= 0; i--) {
            GraphNode node = nodes.get(i);
            int nx = node.x;
            int ny = node.y;
            int nh = getNodeHeight(node);

            if (wx >= nx && wx <= nx + NODE_W && wy >= ny && wy <= ny + nh) {
                // 3. 删除按钮
                if (button == 0 && !Screen.hasControlDown() && wx >= nx + NODE_W - 14 && wy <= ny + HEADER_H) {
                    target.removeNode(node.id);
                    selectedNodeIds.remove(node.id);
                    if (editingTextNode == node) commitTextEdit();
                    if (editingModule == null) syncGraphToServer();
                    return true;
                }

                // 4. Ctrl+左键：切换多选（不受左右键平移配置影响）
                if (button == 0 && Screen.hasControlDown()) {
                    if (selectedNodeIds.contains(node.id)) {
                        selectedNodeIds.remove(node.id);
                    } else {
                        selectedNodeIds.add(node.id);
                    }
                    return true;
                }

                // 5. 参数行点击
                if (button == 0 && hasParamRow(node.type)) {
                    int rows = Math.max(1, Math.max(node.getInputCount(), node.getOutputCount()));
                    int paramY = ny + HEADER_H + rows * PIN_ROW_H;
                    if (wy >= paramY && wy <= paramY + PARAM_ROW_H) {
                        handleNodeParamClick(node, wx - nx);
                        return true;
                    }
                }

                // 6. 双击封装模块节点 -> 查看/编辑内部结构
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

                // 7. 右键点击节点：记录位置，若松开未拖动则弹出右键菜单（若未选中则单选）
                if (button == 1) {
                    rightPressPendingMenu = true;
                    rightPressStartX = mouseX;
                    rightPressStartY = mouseY;
                    rightPressNodeId = node.id;
                    if (!selectedNodeIds.contains(node.id)) {
                        selectedNodeIds.clear();
                        selectedNodeIds.add(node.id);
                    }
                    return true;
                }

                // 8. 左键拖动已选节点（布线模式下禁止移动节点）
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

        // 空白画布 Ctrl+左键拖拽 -> 累加多选框选
        if (button == 0 && Screen.hasControlDown()) {
            boxSelecting = true;
            boxSelectButton = 0;
            boxStartX = mouseX;
            boxStartY = mouseY;
            boxEndX = mouseX;
            boxEndY = mouseY;
            return true;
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
            boxSelectButton = selBtn;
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
            case CREATE_LINK_OUT -> {
                pickingItemNode = node;
                pickingItemSlotB = (localX >= NODE_W / 2.0);
                closeContextMenu();
            }
            case CHANNEL_IN, CHANNEL_OUT, NET_DEVICE_READ, NET_DEVICE_ACTUATE, VAR_GET, VAR_SET, SUB_INPUT, SUB_OUTPUT, SUBGRAPH -> beginTextEdit(node);
            default -> {
            }
        }
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (isAnyModalOpen()) {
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
        if (boxSelecting && button == boxSelectButton) {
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
        if (boxSelecting && button == boxSelectButton) {
            boxSelecting = false;
            boxSelectButton = -1;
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
            if (insideCanvas(mouseX, mouseY) && !isAnyModalOpen()) {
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
        if (pendingScopeTier >= 0) {
            if (keyCode == 256) {
                pendingScopeTier = -1;
                pendingScopeAffectedCount = 0;
                return true;
            }
            return true;
        }
        if (pickingItemNode != null) {
            if (keyCode == 256) {
                pickingItemNode = null;
                return true;
            }
            return true;
        }
        if (varManagerOpen) {
            if (keyCode == 256) {
                varManagerOpen = false;
                refreshSettingsWidgets();
                return true;
            }
            if (keyCode == 257 || keyCode == 335) {
                if (groupManagerTab == 0) {
                    commitVariableCreateOrAssign();
                } else {
                    String gname = varNameBox.getValue().trim();
                    GroupTreeData.GroupNode created = activeGroupTree().createGroup(null, gname.isEmpty() ? null : gname);
                    if (created != null) {
                        syncGraphToServer();
                        rebuildPaletteButtons();
                        showToast("已新建分组：" + created.name);
                    }
                }
                return true;
            }
            if (varNameBox.isFocused()) {
                return varNameBox.keyPressed(keyCode, scanCode, modifiers) || true;
            }
            if (varValueBox.isFocused()) {
                return varValueBox.keyPressed(keyCode, scanCode, modifiers) || true;
            }
            return true;
        }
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
                editingItemIdText = false;
                textEditBox.setVisible(false);
                textEditBox.setFocused(false);
                textApplyBtn.visible = false;
                return true;
            }
            return textEditBox.keyPressed(keyCode, scanCode, modifiers) || true;
        }
        if (Screen.hasControlDown()) {
            if (keyCode == 67 && !selectedNodeIds.isEmpty()) { // Ctrl+C
                copySelectionToClipboard();
                return true;
            }
            if (keyCode == 86 && !clipboardNodes.isEmpty()) { // Ctrl+V
                pasteClipboard();
                return true;
            }
            if (keyCode == 68 && !selectedNodeIds.isEmpty()) { // Ctrl+D
                duplicateNodeSet(activeGraph(), new LinkedHashSet<>(selectedNodeIds), 24, 24);
                return true;
            }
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

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (varManagerOpen) {
            if (varNameBox.isFocused()) {
                return varNameBox.charTyped(codePoint, modifiers);
            }
            if (varValueBox.isFocused()) {
                return varValueBox.charTyped(codePoint, modifiers);
            }
            return true;
        }
        return super.charTyped(codePoint, modifiers);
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
        boolean mouseInPalette = !isAnyModalOpen() && !contextMenuOpen && insidePaletteList(mouseX, mouseY);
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
        int bgCol = editingModule != null ? 0xFF2B2D32 : COL_CANVAS_BG;
        int dotCol = COL_CANVAS_DOT;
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
                        0xFFFFFFFF);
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

        // 投影与外框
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

        String titleStr;
        if (node.hasFusedConstant()) {
            titleStr = node.getFusedDisplayTitle();
        } else if (node.type == NodeType.SUBGRAPH) {
            titleStr = (node.textParam == null || node.textParam.isBlank()) ? "封装模块" : node.textParam;
        } else {
            titleStr = Component.translatable(node.type.getTranslationKey()).getString();
        }
        if (titleStr.length() > 12) {
            titleStr = titleStr.substring(0, 12) + "..";
        }
        gui.drawString(this.font, titleStr, nx + 4, ny + 4, 0xFFFFFFFF, false);

        boolean hoverDel = wxMouse >= nx + NODE_W - 14 && wxMouse <= nx + NODE_W
                && wyMouse >= ny && wyMouse <= ny + HEADER_H;
        gui.drawString(this.font, "×", nx + NODE_W - 9, ny + 4, hoverDel ? 0xFFFF4444 : 0xFFFFD8D0, false);

        double pinHitX = PIN_HIT_RADIUS / zoom;
        double pinHitY = Math.min(PIN_HIT_RADIUS / zoom, PIN_ROW_H * 0.5);

        // 输入引脚
        String[] inNames = node.getInputNames();
        for (int i = 0; i < inNames.length; i++) {
            int py = inputPinWorldY(node, i);
            boolean fused = isPinFused(node, i);
            if (fused) {
                gui.fill(nx + 4, py - 5, nx + 44, py + 5, 0xFF3E3122);
                gui.drawString(this.font, inNames[i], nx + 6, py - 4, 0xFFF2D272, false);
            } else {
                boolean hoverPin = Math.abs(wxMouse - nx) <= pinHitX && Math.abs(wyMouse - py) <= pinHitY;
                int outer = hoverPin ? 0xFFFFFFFF : (wiringFromNodeId >= 0 ? 0xFF7BE0FF : COL_BRASS_ACCENT);
                gui.fill(nx - 4, py - 4, nx + 4, py + 4, outer);
                gui.fill(nx - 2, py - 2, nx + 2, py + 2, hoverPin ? 0xFF7BE09C : 0xFF2B2D33);
                gui.drawString(this.font, inNames[i], nx + 6, py - 4, 0xFFD8D4C8, false);
            }
        }

        // 输出引脚
        String[] outNames = node.getOutputNames();
        for (int i = 0; i < outNames.length; i++) {
            int py = outputPinWorldY(node, i);
            int px = outputPinWorldX(node);
            boolean hoverPin = Math.abs(wxMouse - px) <= pinHitX && Math.abs(wyMouse - py) <= pinHitY;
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
            if (node.type == NodeType.CREATE_LINK_OUT) {
                int halfW = (NODE_W - 10) / 2;
                int sxA = nx + 4;
                int sxB = nx + 6 + halfW;
                boolean hovA = wxMouse >= sxA && wxMouse <= sxA + halfW && wyMouse >= paramY && wyMouse <= paramY + PARAM_ROW_H;
                boolean hovB = wxMouse >= sxB && wxMouse <= sxB + halfW && wyMouse >= paramY && wyMouse <= paramY + PARAM_ROW_H;
                gui.fill(sxA, paramY + 1, sxA + halfW, paramY + PARAM_ROW_H - 1, hovA ? 0xFF454852 : 0xFF1E2024);
                gui.fill(sxB, paramY + 1, sxB + halfW, paramY + PARAM_ROW_H - 1, hovB ? 0xFF454852 : 0xFF1E2024);
                String nameA = shortItemLabel(node.itemParamA);
                String nameB = shortItemLabel(node.itemParamB);
                gui.drawString(this.font, nameA, sxA + Math.max(2, (halfW - this.font.width(nameA)) / 2), paramY + 4, 0xFFE6CFA0, false);
                gui.drawString(this.font, nameB, sxB + Math.max(2, (halfW - this.font.width(nameB)) / 2), paramY + 4, 0xFFC5BFA8, false);
            } else {
                boolean hoverParam = wxMouse >= nx + 4 && wxMouse <= nx + NODE_W - 4
                        && wyMouse >= paramY && wyMouse <= paramY + PARAM_ROW_H;
                int paramBg = hoverParam ? 0xFF3A3C42 : 0xFF1E2024;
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
                    case NET_DEVICE_READ, NET_DEVICE_ACTUATE -> {
                        String devLbl = (node.itemParamA != null && !node.itemParamA.isEmpty()) ? node.itemParamA : "";
                        String freq = (node.textParam == null || node.textParam.isEmpty()) ? "link_1" : node.textParam;
                        String txt = devLbl.isEmpty() ? ("频段:" + freq) : (devLbl + "[" + freq + "]");
                        yield txt.length() > 12 ? txt.substring(0, 12) + ".." : txt;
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
                gui.drawString(this.font, paramText, nx + (NODE_W - tw) / 2, paramY + 4, 0xFFE6CFA0, false);
            }
        }

        // 底部实时值回显
        int footY = ny + nh - FOOTER_H;
        gui.fill(nx, footY, nx + NODE_W, ny + nh, 0xFF1E2024);
        if (node.type == NodeType.SUB_INPUT || node.type == NodeType.SUB_OUTPUT) {
            gui.drawString(this.font, node.type == NodeType.SUB_INPUT ? "外部输入引脚" : "外部输出引脚",
                    nx + 5, footY + 3, 0xFF9AC8A8, false);
        } else if (node.type.requiresTiming() && !timingUnlocked) {
            gui.drawString(this.font, "需紫水晶晶体管", nx + 6, footY + 3, 0xFFD28EFF, false);
        } else if (node.type == NodeType.CREATE_LINK_OUT) {
            boolean active = Math.abs(liveValue) > 1e-4;
            gui.drawString(this.font, active ? "无线发射: 开(15)" : "无线发射: 关",
                    nx + 5, footY + 3, active ? 0xFF7BE09C : 0xFFAFA89C, false);
        } else {
            double displayVal = (node.type == NodeType.CONSTANT && Math.abs(liveValue) < 1e-6) ? node.paramA : liveValue;
            String valStr = (node.type == NodeType.PROBE ? "实时: " : "= ") + formatValue(displayVal);
            int col = node.type == NodeType.PROBE
                    ? (Math.abs(displayVal) > 1e-4 ? 0xFF7BE09C : 0xFFE88672)
                    : 0xFFAFA89C;
            gui.drawString(this.font, valStr, nx + 5, footY + 3, col, false);
        }
    }

    private String shortItemLabel(String itemId) {
        if (itemId == null || itemId.isBlank()) {
            return "(空)";
        }
        ResourceLocation rl = ResourceLocation.tryParse(itemId.trim());
        if (rl != null && BuiltInRegistries.ITEM.containsKey(rl)) {
            Item item = BuiltInRegistries.ITEM.get(rl);
            if (item != Items.AIR) {
                String n = new ItemStack(item).getHoverName().getString();
                return n.length() > 4 ? n.substring(0, 4) + ".." : n;
            }
        }
        String raw = itemId.contains(":") ? itemId.substring(itemId.indexOf(':') + 1) : itemId;
        return raw.length() > 5 ? raw.substring(0, 5) + ".." : raw;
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
                0xFFD9CCB2, false);

        if (statusToastTicks > 0 && !statusToast.isEmpty()) {
            gui.drawString(this.font, statusToast, PALETTE_W + 8, imageHeight - 14, 0xFFF2D272, false);
        } else if (editingTextNode == null && !editingModuleTitle) {
            String hint;
            if (wiringFromNodeId >= 0) {
                hint = "点击左侧输入引脚完成连线（右键取消）";
            } else if (routingMode) {
                hint = "【布线模式】点线加折点 | 拖折点整理 | 右键删折点（节点已锁定）";
            } else if (isLeftPanMode()) {
                hint = "左拖平移 | Ctrl+左键多选/框选 | Ctrl+C/V复制 | 右键菜单";
            } else {
                hint = "左拖框选 | Ctrl+左键多选 | Ctrl+C/V复制 | 右键菜单/平移";
            }
            gui.drawString(this.font, hint, PALETTE_W + 6, imageHeight - 14, 0xFFAFA89C, false);
        }
    }

    private void renderSettingsOverlay(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        gui.fill(this.leftPos, this.topPos, this.leftPos + imageWidth, this.topPos + imageHeight, 0x88000000);
        int w = 250;
        int h = 124;
        int sx = this.leftPos + (this.imageWidth - w) / 2;
        int sy = this.topPos + (this.imageHeight - h) / 2;

        gui.fill(sx - 2, sy - 2, sx + w + 2, sy + h + 2, COL_WOOD_OUTER);
        gui.fill(sx - 1, sy - 1, sx + w + 1, sy + h + 1, COL_WOOD_LIGHT);
        gui.fill(sx, sy, sx + w, sy + h, COL_WOOD_PANEL);
        gui.fill(sx, sy, sx + w, sy + 20, COL_PARCHMENT_MID);
        gui.fill(sx, sy + 19, sx + w, sy + 20, COL_WOOD_OUTER);
        gui.drawString(this.font, "控制终端编辑器设置", sx + 10, sy + 6, 0xFF3A2618, false);

        gui.drawString(this.font, "鼠标操作方式:", sx + 12, sy + 33, 0xFFF2E6D0, false);
        gui.drawString(this.font, "常数拖入融合:", sx + 12, sy + 57, 0xFFF2E6D0, false);
        gui.drawString(this.font, "重叠连线分色:", sx + 12, sy + 81, 0xFFF2E6D0, false);

        settingMouseBtn.render(gui, mouseX, mouseY, partialTick);
        settingFuseBtn.render(gui, mouseX, mouseY, partialTick);
        settingWireColorBtn.render(gui, mouseX, mouseY, partialTick);
        settingCloseBtn.render(gui, mouseX, mouseY, partialTick);
    }

    private List<GroupTreeData.FlatRow> collectCurrentGroupFlatRows() {
        if (groupManagerTab == 0) {
            List<String> keys = new ArrayList<>();
            for (Map.Entry<String, double[]> e : collectVariableEntries()) {
                keys.add(e.getKey());
            }
            return localGraph.getVariableGroups().flatten(keys);
        }
        if (groupManagerTab == 1) {
            List<String> keys = new ArrayList<>();
            for (GraphNode m : localGraph.getModuleLibrary()) {
                if (m.moduleId != null && !m.moduleId.isEmpty()) {
                    keys.add(m.moduleId);
                }
            }
            return localGraph.getModuleGroups().flatten(keys);
        }
        ControlTerminalBlockEntity be = menu.getBlockEntity();
        List<String> keys = new ArrayList<>();
        if (be != null) {
            for (WirelessNetworkManager.NetworkDeviceInfo d : be.getNetworkDevices()) {
                keys.add(d.deviceKey());
            }
        }
        return localGraph.getNetworkGroups().flatten(keys);
    }

    private boolean handleVarManagerRowClick(double mouseX, double mouseY) {
        int vx = this.leftPos + (this.imageWidth - 316) / 2;
        int vy = this.topPos + (this.imageHeight - 206) / 2;
        int listTop = vy + 78;
        int rowH = 16;
        List<GroupTreeData.FlatRow> rows = collectCurrentGroupFlatRows();
        GroupTreeData tree = activeGroupTree();

        for (int i = 0; i < 6; i++) {
            int idx = varListScroll + i;
            if (idx >= rows.size()) break;
            int ry = listTop + i * rowH;
            if (mouseY >= ry && mouseY < ry + rowH - 1) {
                GroupTreeData.FlatRow row = rows.get(idx);
                if (row.isGroup() && row.group() != null) {
                    GroupTreeData.GroupNode grp = row.group();
                    // 组行按钮：[++ 194..220] [名 224..246] [散 250..272] [× 276..298]
                    if (mouseX >= vx + 194 && mouseX <= vx + 220) {
                        if (tree.getGroupDepth(grp.id) < GroupTreeData.MAX_DEPTH) {
                            String subName = varNameBox.getValue().trim();
                            GroupTreeData.GroupNode sub = tree.createGroup(grp.id, subName.isEmpty() ? null : subName);
                            if (sub != null) {
                                syncGraphToServer();
                                rebuildPaletteButtons();
                                showToast("已建子组：" + sub.name);
                            }
                        } else {
                            showToast("已达最大 5 层嵌套深度");
                        }
                        return true;
                    }
                    if (mouseX >= vx + 224 && mouseX <= vx + 246) {
                        String newName = varNameBox.getValue().trim();
                        if (!newName.isEmpty() && tree.renameGroup(grp.id, newName)) {
                            syncGraphToServer();
                            rebuildPaletteButtons();
                            showToast("组已改名为：" + newName);
                        } else {
                            varNameBox.setValue(grp.name);
                            varNameBox.setFocused(true);
                            showToast("请在输入框输入新组名后再点「名」");
                        }
                        return true;
                    }
                    if (mouseX >= vx + 250 && mouseX <= vx + 272) {
                        tree.ungroup(grp.id);
                        syncGraphToServer();
                        rebuildPaletteButtons();
                        showToast("已解散分组：" + grp.name);
                        return true;
                    }
                    if (mouseX >= vx + 276 && mouseX <= vx + 298) {
                        tree.deleteGroup(grp.id);
                        syncGraphToServer();
                        rebuildPaletteButtons();
                        showToast("已删除分组：" + grp.name);
                        return true;
                    }
                    // 点击组标题区域折叠/展开
                    tree.toggleCollapse(grp.id);
                    rebuildPaletteButtons();
                    return true;
                }

                // 条目行点击
                String key = row.itemKey();
                if (key == null) return false;
                // 通用「组」迁移按钮 [166..190]
                if (mouseX >= vx + 166 && mouseX <= vx + 190) {
                    String dest = tree.cycleItemGroup(key);
                    if (dest == null) {
                        showToast("请先点右上角「+ 新建组」创建分组");
                    } else {
                        syncGraphToServer();
                        rebuildPaletteButtons();
                        showToast("已移至：" + dest);
                    }
                    return true;
                }

                if (groupManagerTab == 0) {
                    // 变量：[赋值 194..222] [读 226..248] [写 252..274] [删 278..300]
                    double curVal = 0.0;
                    for (Map.Entry<String, double[]> e : collectVariableEntries()) {
                        if (e.getKey().equals(key)) { curVal = e.getValue()[1]; break; }
                    }
                    if (mouseX >= vx + 194 && mouseX <= vx + 222) {
                        varNameBox.setValue(key);
                        varValueBox.setValue(formatValue(curVal));
                        varValueBox.setFocused(true);
                        varNameBox.setFocused(false);
                        return true;
                    }
                    if (mouseX >= vx + 226 && mouseX <= vx + 248) {
                        spawnVarNodeFromManager(NodeType.VAR_GET, key);
                        return true;
                    }
                    if (mouseX >= vx + 252 && mouseX <= vx + 274) {
                        spawnVarNodeFromManager(NodeType.VAR_SET, key);
                        return true;
                    }
                    if (mouseX >= vx + 278 && mouseX <= vx + 300) {
                        localGraph.removeVariable(key);
                        syncGraphToServer();
                        showToast("已删除变量 $" + key);
                        return true;
                    }
                } else if (groupManagerTab == 1) {
                    // 封装：[放置 194..226] [编辑 230..262] [删 266..298]
                    GraphNode mod = localGraph.findModule(key);
                    if (mod == null) return false;
                    if (mouseX >= vx + 194 && mouseX <= vx + 226) {
                        varManagerOpen = false;
                        refreshSettingsWidgets();
                        placeLibraryModuleOnCanvas(mod);
                        return true;
                    }
                    if (mouseX >= vx + 230 && mouseX <= vx + 262) {
                        varManagerOpen = false;
                        refreshSettingsWidgets();
                        openModuleEditor(mod.copy(), null);
                        return true;
                    }
                    if (mouseX >= vx + 266 && mouseX <= vx + 298) {
                        localGraph.removeModuleFromLibrary(key);
                        syncGraphToServer();
                        rebuildPaletteButtons();
                        showToast("已删除封装模块");
                        return true;
                    }
                } else {
                    // 网络设备：[读 194..242] [控 248..298]
                    ControlTerminalBlockEntity be = menu.getBlockEntity();
                    if (be == null) return false;
                    WirelessNetworkManager.NetworkDeviceInfo dev = null;
                    for (WirelessNetworkManager.NetworkDeviceInfo d : be.getNetworkDevices()) {
                        if (d.deviceKey().equals(key)) { dev = d; break; }
                    }
                    if (dev == null) return false;
                    if (mouseX >= vx + 194 && mouseX <= vx + 242) {
                        spawnNetworkDeviceNode(NodeType.NET_DEVICE_READ, dev);
                        return true;
                    }
                    if (mouseX >= vx + 248 && mouseX <= vx + 298) {
                        spawnNetworkDeviceNode(NodeType.NET_DEVICE_ACTUATE, dev);
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private void renderVarManagerOverlay(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        gui.fill(this.leftPos, this.topPos, this.leftPos + imageWidth, this.topPos + imageHeight, 0x88000000);
        int w = 316;
        int h = 206;
        int vx = this.leftPos + (this.imageWidth - w) / 2;
        int vy = this.topPos + (this.imageHeight - h) / 2;

        gui.fill(vx - 2, vy - 2, vx + w + 2, vy + h + 2, COL_WOOD_OUTER);
        gui.fill(vx - 1, vy - 1, vx + w + 1, vy + h + 1, COL_WOOD_LIGHT);
        gui.fill(vx, vy, vx + w, vy + h, COL_WOOD_PANEL);
        gui.fill(vx, vy, vx + w, vy + 20, COL_PARCHMENT_MID);
        gui.fill(vx, vy + 19, vx + w, vy + 20, COL_WOOD_OUTER);
        String headerTitle = switch (groupManagerTab) {
            case 1 -> "分类分组管理 — 封装模块库（支持 5 层嵌套分组）";
            case 2 -> "分类分组管理 — 无线网络设备（读取信息 / 远程操作）";
            default -> "分类分组管理 — 变量管理（创建 / 赋值 / 5 层分组）";
        };
        gui.drawString(this.font, headerTitle, vx + 10, vy + 6, 0xFF3A2618, false);

        groupTabVarBtn.render(gui, mouseX, mouseY, partialTick);
        groupTabModBtn.render(gui, mouseX, mouseY, partialTick);
        groupTabNetBtn.render(gui, mouseX, mouseY, partialTick);
        groupAddRootBtn.render(gui, mouseX, mouseY, partialTick);

        varNameBox.render(gui, mouseX, mouseY, partialTick);
        if (groupManagerTab == 0) {
            varValueBox.render(gui, mouseX, mouseY, partialTick);
            varCreateAssignBtn.render(gui, mouseX, mouseY, partialTick);
        } else {
            gui.drawString(this.font, "← 输入组名后点「+ 新建组」或组行「++」「名」", vx + 130, vy + 49, 0xFFD9CCB2, false);
        }

        gui.drawString(this.font, "树形分组列表（滚轮翻页，点「组」切换归属）:", vx + 10, vy + 66, 0xFFF2D272, false);
        int listTop = vy + 78;
        gui.fill(vx + 8, listTop - 2, vx + w - 8, listTop + 98, COL_WOOD_WELL);

        List<GroupTreeData.FlatRow> rows = collectCurrentGroupFlatRows();
        GroupTreeData tree = activeGroupTree();
        if (rows.isEmpty()) {
            String emptyHint = switch (groupManagerTab) {
                case 1 -> "暂无封装模块，可先新建分组或封装电路模块";
                case 2 -> "暂无已绑定的无线设备（用网络连接器右键控制终端后再贴附设备）";
                default -> "暂无变量，请在上方输入名称与数值后点击「创建 / 赋值变量」";
            };
            gui.drawString(this.font, emptyHint, vx + 14, listTop + 40, 0xFFAFA89C, false);
        } else {
            int maxScroll = Math.max(0, rows.size() - 6);
            if (varListScroll > maxScroll) varListScroll = maxScroll;

            Map<String, Double> varValMap = new HashMap<>();
            if (groupManagerTab == 0) {
                for (Map.Entry<String, double[]> e : collectVariableEntries()) {
                    varValMap.put(e.getKey(), e.getValue()[1]);
                }
            }
            Map<String, WirelessNetworkManager.NetworkDeviceInfo> devMap = new HashMap<>();
            if (groupManagerTab == 2 && menu.getBlockEntity() != null) {
                for (WirelessNetworkManager.NetworkDeviceInfo d : menu.getBlockEntity().getNetworkDevices()) {
                    devMap.put(d.deviceKey(), d);
                }
            }

            for (int i = 0; i < 6; i++) {
                int idx = varListScroll + i;
                if (idx >= rows.size()) break;
                int ry = listTop + i * 16;
                GroupTreeData.FlatRow row = rows.get(idx);
                int indent = Math.min(4, row.depth()) * 8;

                if (row.isGroup() && row.group() != null) {
                    GroupTreeData.GroupNode grp = row.group();
                    gui.fill(vx + 10, ry, vx + w - 10, ry + 15, 0xFF4B3728);
                    gui.fill(vx + 10, ry, vx + 12, ry + 15, COL_BRASS_ACCENT);
                    String gLabel = (grp.collapsed ? "▶ " : "▼ ") + grp.name + " (" + row.groupItemCount() + ")";
                    if (gLabel.length() > 18) gLabel = gLabel.substring(0, 18) + "..";
                    gui.drawString(this.font, gLabel, vx + 14 + indent, ry + 4, COL_SELECT_GOLD, false);

                    boolean canSub = tree.getGroupDepth(grp.id) < GroupTreeData.MAX_DEPTH;
                    drawMiniPill(gui, vx + 194, ry + 1, 26, 13, "++", mouseX, mouseY, canSub ? 0xFF3E5E48 : 0xFF383838);
                    drawMiniPill(gui, vx + 224, ry + 1, 22, 13, "名", mouseX, mouseY, 0xFF5A4A30);
                    drawMiniPill(gui, vx + 250, ry + 1, 22, 13, "散", mouseX, mouseY, 0xFF4E4A66);
                    drawMiniPill(gui, vx + 276, ry + 1, 22, 13, "×", mouseX, mouseY, 0xFF6B3532);
                } else if (row.itemKey() != null) {
                    String key = row.itemKey();
                    gui.fill(vx + 10, ry, vx + w - 10, ry + 15, (i % 2 == 0) ? 0xFF3A291F : 0xFF33241B);
                    drawMiniPill(gui, vx + 166, ry + 1, 24, 13, "组", mouseX, mouseY, 0xFF4C4338);

                    if (groupManagerTab == 0) {
                        double val = varValMap.getOrDefault(key, 0.0);
                        String label = "$" + key + " = " + formatValue(val);
                        if (label.length() > 16) label = label.substring(0, 16) + "..";
                        gui.drawString(this.font, label, vx + 14 + indent, ry + 4, 0xFFF2E6D0, false);

                        drawMiniPill(gui, vx + 194, ry + 1, 28, 13, "赋值", mouseX, mouseY, 0xFF5A4530);
                        drawMiniPill(gui, vx + 226, ry + 1, 22, 13, "读", mouseX, mouseY, 0xFF3B5A47);
                        drawMiniPill(gui, vx + 252, ry + 1, 22, 13, "写", mouseX, mouseY, 0xFF475066);
                        drawMiniPill(gui, vx + 278, ry + 1, 22, 13, "删", mouseX, mouseY, 0xFF6B3532);
                    } else if (groupManagerTab == 1) {
                        GraphNode mod = localGraph.findModule(key);
                        String title = (mod != null && mod.textParam != null && !mod.textParam.isBlank()) ? mod.textParam : "封装模块";
                        if (title.length() > 16) title = title.substring(0, 16) + "..";
                        gui.drawString(this.font, title, vx + 14 + indent, ry + 4, 0xFFE6CFA0, false);

                        drawMiniPill(gui, vx + 194, ry + 1, 32, 13, "放置", mouseX, mouseY, 0xFF3B5A47);
                        drawMiniPill(gui, vx + 230, ry + 1, 32, 13, "编辑", mouseX, mouseY, 0xFF5A4530);
                        drawMiniPill(gui, vx + 266, ry + 1, 32, 13, "删", mouseX, mouseY, 0xFF6B3532);
                    } else {
                        WirelessNetworkManager.NetworkDeviceInfo dev = devMap.get(key);
                        if (dev != null) {
                            String freqTag = (dev.frequency() != null && !dev.frequency().isEmpty()) ? ("[" + dev.frequency() + "]") : "";
                            String lbl = (dev.online() ? "● " : "○ ") + dev.label() + freqTag + "=" + formatValue(dev.liveValue());
                            if (lbl.length() > 17) lbl = lbl.substring(0, 17) + "..";
                            gui.drawString(this.font, lbl, vx + 14 + indent, ry + 4, dev.online() ? 0xFF9BE8B4 : 0xFFE89B90, false);

                            drawMiniPill(gui, vx + 194, ry + 1, 48, 13, "读信息", mouseX, mouseY, 0xFF3B5A47);
                            drawMiniPill(gui, vx + 248, ry + 1, 50, 13, "操作设备", mouseX, mouseY, 0xFF5A4530);
                        }
                    }
                }
            }
        }
        varCloseBtn.render(gui, mouseX, mouseY, partialTick);
    }

    private void drawMiniPill(GuiGraphics gui, int x, int y, int w, int h, String text, int mx, int my, int baseCol) {
        boolean hov = mx >= x && mx <= x + w && my >= y && my <= y + h;
        gui.fill(x, y, x + w, y + h, hov ? COL_BRASS_ACCENT : baseCol);
        int tw = this.font.width(text);
        gui.drawString(this.font, text, x + (w - tw) / 2, y + 3, hov ? 0xFF2B1C14 : 0xFFF2E6D0, false);
    }

    private void renderScopeConfirmOverlay(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        gui.fill(this.leftPos, this.topPos, this.leftPos + imageWidth, this.topPos + imageHeight, 0x99000000);
        int w = 236;
        int h = 92;
        int cx = this.leftPos + (this.imageWidth - w) / 2;
        int cy = this.topPos + (this.imageHeight - h) / 2;

        gui.fill(cx - 2, cy - 2, cx + w + 2, cy + h + 2, COL_WOOD_OUTER);
        gui.fill(cx - 1, cy - 1, cx + w + 1, cy + h + 1, COL_BRASS_ACCENT);
        gui.fill(cx, cy, cx + w, cy + h, COL_WOOD_PANEL);
        gui.fill(cx, cy, cx + w, cy + 20, COL_PARCHMENT_MID);
        gui.fill(cx, cy + 19, cx + w, cy + 20, COL_WOOD_OUTER);
        gui.drawString(this.font, "调整封装范围确认", cx + 10, cy + 6, 0xFF3A2618, false);

        String line1 = "切换为 [" + GraphNode.scopeTierLabel(pendingScopeTier) + "] 范围将移动 " + pendingScopeAffectedCount + " 个节点位置";
        gui.drawString(this.font, line1, cx + 12, cy + 30, 0xFFF2E6D0, false);
        gui.drawString(this.font, "超出边界的节点会被自动拉回框内，是否继续？", cx + 12, cy + 44, 0xFFD9CCB2, false);

        scopeConfirmYesBtn.render(gui, mouseX, mouseY, partialTick);
        scopeConfirmNoBtn.render(gui, mouseX, mouseY, partialTick);
    }

    private boolean handleItemPickerSlotClick(double mouseX, double mouseY) {
        if (pickingItemNode == null || this.minecraft == null || this.minecraft.player == null) {
            return false;
        }
        int ix = this.leftPos + (this.imageWidth - 236) / 2;
        int iy = this.topPos + (this.imageHeight - 146) / 2;
        int gridX = ix + 14;
        int gridY = iy + 36;
        Inventory inv = this.minecraft.player.getInventory();
        for (int slot = 0; slot < 36; slot++) {
            int col = slot % 9;
            int row = slot / 9;
            int sx = gridX + col * 23;
            int sy = gridY + row * 20;
            if (mouseX >= sx && mouseX <= sx + 18 && mouseY >= sy && mouseY <= sy + 18) {
                ItemStack stack = inv.getItem(slot);
                if (!stack.isEmpty()) {
                    ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
                    if (pickingItemSlotB) {
                        pickingItemNode.itemParamB = key.toString();
                    } else {
                        pickingItemNode.itemParamA = key.toString();
                    }
                    if (editingModule == null) syncGraphToServer();
                    pickingItemNode = null;
                    return true;
                }
            }
        }
        return false;
    }

    private void renderItemPickerOverlay(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        gui.fill(this.leftPos, this.topPos, this.leftPos + imageWidth, this.topPos + imageHeight, 0x88000000);
        int w = 236;
        int h = 146;
        int ix = this.leftPos + (this.imageWidth - w) / 2;
        int iy = this.topPos + (this.imageHeight - h) / 2;

        gui.fill(ix - 2, iy - 2, ix + w + 2, iy + h + 2, COL_WOOD_OUTER);
        gui.fill(ix - 1, iy - 1, ix + w + 1, iy + h + 1, COL_WOOD_LIGHT);
        gui.fill(ix, iy, ix + w, iy + h, COL_WOOD_PANEL);
        gui.fill(ix, iy, ix + w, iy + 20, COL_PARCHMENT_MID);
        gui.fill(ix, iy + 19, ix + w, iy + 20, COL_WOOD_OUTER);
        String title = pickingItemSlotB ? "选择机械无线频率物品 #2" : "选择机械无线频率物品 #1";
        gui.drawString(this.font, title, ix + 10, iy + 6, 0xFF3A2618, false);
        gui.drawString(this.font, "点击背包中的物品设为频率（兼容机械动力无线红石）", ix + 10, iy + 24, 0xFFD9CCB2, false);

        int gridX = ix + 14;
        int gridY = iy + 36;
        if (this.minecraft != null && this.minecraft.player != null) {
            Inventory inv = this.minecraft.player.getInventory();
            for (int slot = 0; slot < 36; slot++) {
                int col = slot % 9;
                int row = slot / 9;
                int sx = gridX + col * 23;
                int sy = gridY + row * 20;
                boolean hov = mouseX >= sx && mouseX <= sx + 18 && mouseY >= sy && mouseY <= sy + 18;
                gui.fill(sx, sy, sx + 18, sy + 18, hov ? COL_BRASS_ACCENT : COL_WOOD_WELL);
                gui.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0xFF2F241D);
                ItemStack stack = inv.getItem(slot);
                if (!stack.isEmpty()) {
                    gui.renderItem(stack, sx + 1, sy + 1);
                }
            }
        }

        itemPickerClearBtn.render(gui, mouseX, mouseY, partialTick);
        itemPickerManualBtn.render(gui, mouseX, mouseY, partialTick);
        itemPickerCloseBtn.render(gui, mouseX, mouseY, partialTick);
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
        if (varManagerOpen) {
            renderVarManagerOverlay(gui, mouseX, mouseY, partialTick);
        }
        if (pickingItemNode != null) {
            renderItemPickerOverlay(gui, mouseX, mouseY, partialTick);
        }
        if (pendingScopeTier >= 0) {
            renderScopeConfirmOverlay(gui, mouseX, mouseY, partialTick);
        }
        this.renderTooltip(gui, mouseX, mouseY);
    }
}
