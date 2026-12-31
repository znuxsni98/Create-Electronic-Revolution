package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.client.render.ClientDeviceLocator;

import com.minecart.create_electronic_revolution.gui.widget.CreateStyleButton;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.computer.graph.GraphNode;
import com.minecart.create_electronic_revolution.computer.graph.GroupTreeData;
import com.minecart.create_electronic_revolution.computer.graph.GraphWire;
import com.minecart.create_electronic_revolution.computer.graph.NodeGraph;
import com.minecart.create_electronic_revolution.computer.graph.NodeType;
import com.minecart.create_electronic_revolution.computer.ComputerState;
import com.minecart.create_electronic_revolution.init.blockentity.rack.ControlTerminalBlockEntity;
import com.minecart.create_electronic_revolution.init.item.ModItems;
import com.mojang.blaze3d.platform.InputConstants;
import com.simibubi.create.AllItems;
import org.lwjgl.glfw.GLFW;
import com.minecart.create_electronic_revolution.computer.RackClusterSnapshot;
import com.minecart.create_electronic_revolution.gui.container.menu.ControlTerminalMenu;
import com.minecart.create_electronic_revolution.wireless.WirelessNetworkManager;
import com.minecart.create_electronic_revolution.network.ModMessages;
import com.minecart.create_electronic_revolution.network.packet.SaveGraphPacket;
import com.minecart.create_electronic_revolution.network.packet.TerminalActionPacket;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import com.minecart.create_electronic_revolution.gui.widget.CreateStyleEditBox;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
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

    private static final int TOP_BAR_H = 50;
    private static final int TOOL_STRIP_W = 18;
    private static final int PALETTE_W = 114;

    private record CachedWire(GraphWire wire, List<int[]> poly, int overlapColor,
                              int minX, int minY, int maxX, int maxY) {}
    private final List<CachedWire> cachedWires = new ArrayList<>();
    private long lastWireCacheSig = Long.MIN_VALUE;
    private int lastNetworkDeviceSig = -1;
    static final int NODE_W = 114;
    static final int HEADER_H = 15;
    static final int PIN_ROW_H = 14;
    static final int PARAM_ROW_H = 16;
    private static final int ITEM_PARAM_ROW_H = 22;
    static final int FOOTER_H = 13;
    static final int PIN_HIT_RADIUS = 8;

    private static final int COL_PARCHMENT_TOP = 0xFFE8DFC9;
    static final int COL_PARCHMENT_MID = 0xFFD9CCB2;
    private static final int COL_PARCHMENT_SHADOW = 0xFFA6967A;
    static final int COL_WOOD_OUTER = 0xFF2B1C14;
    static final int COL_WOOD_LIGHT = 0xFF83604B;
    static final int COL_WOOD_PANEL = 0xFF634636;
    static final int COL_WOOD_WELL = 0xFF473125;
    private static final int COL_CANVAS_BG = 0xFF343538;
    private static final int COL_CANVAS_DOT = 0xFF4B4D52;
    static final int COL_BRASS_ACCENT = 0xFFC8A458;
    static final int COL_SELECT_GOLD = 0xFFF2D272;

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
    private boolean devicesTabSelected = false;
    private CreateStyleButton devicesTabBtn;
    private CreateStyleEditBox paletteSearchBox;
    private CreateStyleEditBox globalSearchBox;
    private CreateStyleButton globalSearchTypeBtn;
    private int globalSearchType = 0; // 0=全部 1=节点 2=变量 3=封装 4=设备 5=画布
    private static final String[] GLOBAL_SEARCH_TYPES = {"全部", "节点", "变量", "封装", "设备", "画布"};
    private boolean globalSearchOpen = false;
    private record SearchHit(String badge, String label, int badgeColor, Runnable action) {}
    private List<SearchHit> globalSearchHits = new ArrayList<>();

    // 编辑模式 vs 布线模式（布线模式锁定节点位置，点线创建折点/线节点）
    private boolean routingMode = false;
    private GraphWire draggingWaypointWire = null;
    private int draggingWaypointIndex = -1;

    // 独立浮层子组件（设置 / 统一三标签分组管理 / 封装确认 / 无线物品选择 / 右键菜单）
    private final TerminalSettingsOverlay settingsOverlay = new TerminalSettingsOverlay();
    private final TerminalGroupManagerOverlay groupManagerOverlay = new TerminalGroupManagerOverlay(this);
    private final TerminalScopeConfirmOverlay scopeConfirmOverlay = new TerminalScopeConfirmOverlay();
    private final TerminalItemPickerOverlay itemPickerOverlay = new TerminalItemPickerOverlay();
    private final TerminalContextMenuOverlay contextMenuOverlay = new TerminalContextMenuOverlay();
    private final TerminalProjectTreePanel projectTreePanel = new TerminalProjectTreePanel(this);
    private final TerminalProblemsOverlay problemsOverlay = new TerminalProblemsOverlay();

    // 储存值超限加载警告弹窗
    private boolean storageWarningOpen = false;
    private WirelessNetworkManager.NetworkDeviceInfo inspectingDevice = null;
    private int storageWarnNeeded = 0;
    private int storageWarnAvail = 0;

    // Z 功能按键状态（节点互换 / Z+左键重连线头 / Z+右键断开为灰色悬空线）
    private int zSwapFirstNodeId = -1;
    // X 功能按键状态（快速替换节点并删除被替换节点）
    private int xReplaceFirstNodeId = -1;
    // 接口不足时的二次确认状态
    private int pendingReplaceSourceId = -1;
    private int pendingReplaceTargetId = -1;
    private boolean pendingReplaceDelete = false;
    private long pendingReplaceExpireMs = 0L;
    private GraphWire zDraggingWire = null;
    private int zOrigFromNodeId = -1;
    private int zOrigFromPin = -1;
    private int zOrigToNodeId = -1;
    private int zOrigToPin = -1;
    private boolean zOrigDisconnected = false;
    private boolean zOrigDisconnectedFrom = false;
    private int zOrigFreeX = 0;
    private int zOrigFreeY = 0;

    public void showStorageOverflowPopup(int needed, int available) {
        this.storageWarnNeeded = needed;
        this.storageWarnAvail = available;
        this.storageWarningOpen = true;
    }

    private boolean isZKeyDown() {
        if (this.minecraft == null || this.minecraft.getWindow() == null) return false;
        return InputConstants.isKeyDown(this.minecraft.getWindow().getWindow(), GLFW.GLFW_KEY_Z);
    }

    private boolean isXKeyDown() {
        if (this.minecraft == null || this.minecraft.getWindow() == null) return false;
        return InputConstants.isKeyDown(this.minecraft.getWindow().getWindow(), GLFW.GLFW_KEY_X);
    }
    private boolean projectTreeMode = false;
    private boolean sidebarHidden = false;
    final Set<Integer> upstreamHighlightIds = new HashSet<>();
    final Set<Integer> downstreamHighlightIds = new HashSet<>();

    private boolean editingItemIdText = false;
    private boolean editingItemIdSlotB = false;
    private boolean editingNumericParam = false;
    private boolean editingLabelBoxTitle = false;
    private NodeGraph.LabelBox editingLabelBox = null;
    private NodeGraph.LabelBox draggingLabelBox = null;
    private NodeGraph.LabelBox resizingLabelBox = null;
    private int dragLabelStartX = 0;
    private int dragLabelStartY = 0;
    private int resizeLabelStartW = 0;
    private int resizeLabelStartH = 0;
    private boolean placingLabelBox = false;
    private boolean draggingNewLabelBox = false;
    private double newLabelStartWX, newLabelStartWY;
    private double newLabelCurWX, newLabelCurWY;
    private int rightPressLabelBoxId = -1;
    private int rightPressStickyNoteId = -1;
    private boolean editingStickyNoteText = false;
    private NodeGraph.StickyNote editingStickyNote = null;
    private NodeGraph.StickyNote draggingStickyNote = null;
    private int dragNoteStartX = 0;
    private int dragNoteStartY = 0;
    private int lastStickyClickId = -1;
    private long lastStickyClickMs = 0L;
    private static final int[] STICKY_NOTE_COLORS = {
            0xFFF6E27F, 0xFFB8E4B8, 0xFFAAD7F5, 0xFFF4B8C5, 0xFFD6C2F0, 0xFFE8D5B5
    };
    // 类画图软件 8 控制点框选调整模式（同时支持标签框与便签）
    // activeAdjustHandle: -1=无, 0=NW, 1=N, 2=NE, 3=E, 4=SE, 5=S, 6=SW, 7=W, 8=MOVE
    NodeGraph.LabelBox adjustingLabelBox = null;
    NodeGraph.StickyNote adjustingStickyNote = null;
    int activeAdjustHandle = -1;
    private int adjustStartX, adjustStartY, adjustStartW, adjustStartH;
    private final TerminalNodeHelpOverlay nodeHelpOverlay = new TerminalNodeHelpOverlay();
    private String lastHoveredPaletteKey = null;
    private long paletteHoverStartMs = 0L;
    private static final int[] LABEL_BOX_COLORS = {
            0xFF3E6E8E, 0xFF4A7C59, 0xFF8C6239, 0xFF7A4B6E, 0xFF8C4646, 0xFF5A5D66
    };

    // 多选复制剪贴板（支持 Ctrl+C / Ctrl+V / Ctrl+D 与右键多选复制）
    private final TerminalGraphActions graphActions = new TerminalGraphActions(this);
    private final TerminalNodeRenderer nodeRenderer = new TerminalNodeRenderer(this);
    net.minecraft.client.gui.Font getScreenFont() { return this.font; }
    private double rightPressStartX;
    private double rightPressStartY;
    private boolean rightPressPendingMenu = false;
    private int rightPressNodeId = -1;

    // 封装范围编辑模式状态
    GraphNode editingModule = null;
    private GraphNode editingCanvasInstance = null;
    int editingScopeTier = 1; // 0=小 440x210, 1=中 680x300, 2=大 960x420
    private double savedMainPanX = 24.0;
    private double savedMainPanY = 24.0;
    private float savedMainZoom = 1.0F;

    // 视角平移与缩放（20% ~ 200%）
    private static final java.util.Map<String, double[]> SAVED_VIEWPORTS = new java.util.HashMap<>();

    public static void clearClientCaches() {
        SAVED_VIEWPORTS.clear();
        TerminalGraphActions.clearPersistedHistory();
        TerminalProjectTreePanel.clearClipboard();
    }
    private double panX = 24.0;
    private double panY = 24.0;
    float zoom = 1.0F;

    private String viewportKey() {
        String fileId = (localGraph != null && localGraph.getProjectTree() != null && localGraph.getProjectTree().getActiveFileId() != null)
                ? localGraph.getProjectTree().getActiveFileId() : "main";
        return menu.getBlockPos().toShortString() + "|" + fileId;
    }

    private boolean viewportInitialized = false;
    private boolean graphLoadedFromBe = false;

    void saveCurrentViewport() {
        SAVED_VIEWPORTS.put(viewportKey(), new double[]{panX, panY, zoom});
    }

    void restoreSavedViewport() {
        double[] saved = SAVED_VIEWPORTS.get(viewportKey());
        if (saved != null && saved.length == 3) {
            this.panX = saved[0];
            this.panY = saved[1];
            this.zoom = (float) Math.max(0.2, Math.min(2.0, saved[2]));
        }
    }

    private boolean panning = false;
    private double panStartMouseX;
    private double panStartMouseY;
    private double panStartX;
    private double panStartY;

    // 多选与框选（Ctrl+左键点选/框选 或 选择键框选）
    final Set<Integer> selectedNodeIds = new HashSet<>();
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
    private CompoundTag pendingDragUndoSnapshot = null;

    // 撤销 / 重做快照栈（按控制终端坐标静态持久化，关闭界面后依然保留）
    private final Map<Integer, Integer> nodeItemScroll = new HashMap<>();

    // 连线状态
    int wiringFromNodeId = -1;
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
    private static List<NodeType.Category> LAST_CATEGORY_ORDER = null;
    private final List<NodeType.Category> categoryOrder = loadSavedCategoryOrder();

    private static List<NodeType.Category> loadSavedCategoryOrder() {
        List<NodeType.Category> result = new ArrayList<>();
        String raw = Config.getCategoryOrderRaw();
        if (raw != null && !raw.isBlank()) {
            for (String part : raw.split(",")) {
                String name = part.trim();
                if (name.isEmpty()) continue;
                try {
                    NodeType.Category cat = NodeType.Category.valueOf(name);
                    if (!result.contains(cat)) {
                        result.add(cat);
                    }
                } catch (IllegalArgumentException ignored) {}
            }
        } else if (LAST_CATEGORY_ORDER != null && !LAST_CATEGORY_ORDER.isEmpty()) {
            for (NodeType.Category cat : LAST_CATEGORY_ORDER) {
                if (!result.contains(cat)) {
                    result.add(cat);
                }
            }
        }
        for (NodeType.Category cat : NodeType.Category.values()) {
            if (!result.contains(cat)) {
                result.add(cat);
            }
        }
        return result;
    }

    private void saveCategoryOrder() {
        LAST_CATEGORY_ORDER = new ArrayList<>(categoryOrder);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < categoryOrder.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(categoryOrder.get(i).name());
        }
        Config.setCategoryOrderRaw(sb.toString());
    }
    private boolean categoryBarExpanded = false;
    private CreateStyleButton categoryExpandBtn;
    private int rightDraggingCatIdx = -1;
    private final List<PaletteRow> paletteRows = new ArrayList<>();
    private double paletteScroll = 0.0;
    private int paletteContentHeight = 0;

    private String statusToast = "";
    private int statusToastTicks = 0;
    private long lastLocalSyncMs = 0L;

    private static final class PaletteRow {
        final CreateStyleButton primary;
        final CreateStyleButton secondary;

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

    NodeGraph activeGraph() {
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
        this.imageWidth = this.width;
        this.imageHeight = this.height;
        super.init();

        ControlTerminalBlockEntity be = menu.getBlockEntity();
        if (be != null && !graphLoadedFromBe) {
            this.localGraph = be.getNodeGraph().copy();
            this.graphLoadedFromBe = true;
        }
        if (!viewportInitialized) {
            restoreSavedViewport();
            viewportInitialized = true;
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
                    settingsOverlay.toggle();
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

        this.varManagerButton = null;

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

        // 顶部第二行：全局搜索 + 类型筛选（独立行，避免与左侧状态文字和右侧按钮重叠）
        int searchTypeW = 34;
        int searchRowY = y + 31;
        int searchLeft = x + TOOL_STRIP_W + PALETTE_W + 2;
        int searchRight = x + imageWidth - 6;
        int searchBoxW = Math.max(60, searchRight - searchLeft - searchTypeW - 2);
        this.globalSearchTypeBtn = addRenderableWidget(new CreateStyleButton(
                searchLeft, searchRowY, searchTypeW, 15,
                Component.literal(GLOBAL_SEARCH_TYPES[globalSearchType]),
                b -> {
                    globalSearchType = (globalSearchType + 1) % GLOBAL_SEARCH_TYPES.length;
                    globalSearchTypeBtn.setMessage(Component.literal(GLOBAL_SEARCH_TYPES[globalSearchType]));
                    rebuildGlobalSearchHits();
                    globalSearchOpen = globalSearchBox != null && !globalSearchBox.getValue().trim().isEmpty();
                },
                CreateStyleButton.Style.WOOD));
        this.globalSearchBox = new CreateStyleEditBox(this.font,
                searchLeft + searchTypeW + 2, searchRowY, searchBoxW, 15,
                Component.literal("全局搜索")).withPlaceholder("搜索节点/变量/封装/设备...");
        this.globalSearchBox.setMaxLength(32);
        this.globalSearchBox.setResponder(s -> {
            rebuildGlobalSearchHits();
            globalSearchOpen = !s.trim().isEmpty();
        });
        this.addRenderableWidget(this.globalSearchBox);

        // 左侧分类标签栏：未展开时固定显示前 4 个分类；展开时向右侧弹出（前 4 个及设备/展开按钮位置严格不动）+ 右键拖拽调序
        categoryButtons.clear();
        int catY = y + TOP_BAR_H + 5;
        int catBaseX = x + TOOL_STRIP_W + 4;
        int visibleCollapsedCount = 4;
        int flyoutBaseX = x + TOOL_STRIP_W + PALETTE_W + 1;
        for (int i = 0; i < categoryOrder.size(); i++) {
            final int slotIdx = i;
            NodeType.Category cat = categoryOrder.get(i);
            int cx;
            int cy;
            if (i < visibleCollapsedCount) {
                cx = catBaseX + (i % 2) * 53;
                cy = catY + (i / 2) * 15;
            } else {
                // 向右展开：按 3 行对齐左侧固定分类区向右排布
                int extraIdx = i - visibleCollapsedCount;
                int col = extraIdx / 3;
                int row = extraIdx % 3;
                cx = flyoutBaseX + col * 53;
                cy = catY + row * 15;
            }
            CreateStyleButton cb = addRenderableWidget(new CreateStyleButton(
                    cx, cy, 51, 14,
                    Component.translatable(cat.getTranslationKey()),
                    b -> {
                        devicesTabSelected = false;
                        selectedCategory = categoryOrder.get(slotIdx);
                        paletteScroll = 0.0;
                        updateCategorySelection();
                        rebuildPaletteButtons();
                    },
                    CreateStyleButton.Style.WOOD));
            cb.setSelected(!devicesTabSelected && cat == selectedCategory);
            cb.visible = !sidebarHidden && !projectTreeMode && (categoryBarExpanded || i < visibleCollapsedCount);
            categoryButtons.add(cb);
        }
        // 第 3 行固定放「设备」与「展开▸ / 收起◂」按钮，保证未展开行坐标永远稳定
        boolean showPaletteWidgetsInit = !sidebarHidden && !projectTreeMode;
        int fixedRowY = catY + 2 * 15;
        this.devicesTabBtn = addRenderableWidget(new CreateStyleButton(
                catBaseX, fixedRowY, 51, 14,
                Component.literal("设备"),
                b -> {
                    devicesTabSelected = true;
                    paletteScroll = 0.0;
                    updateCategorySelection();
                    rebuildPaletteButtons();
                },
                CreateStyleButton.Style.WOOD));
        this.devicesTabBtn.setSelected(devicesTabSelected);
        this.devicesTabBtn.visible = showPaletteWidgetsInit;

        this.categoryExpandBtn = addRenderableWidget(new CreateStyleButton(
                catBaseX + 53, fixedRowY, 51, 14,
                Component.literal(categoryBarExpanded ? "收起◂" : "展开▸"),
                b -> {
                    categoryBarExpanded = !categoryBarExpanded;
                    updateCategoryBarVisibility();
                },
                CreateStyleButton.Style.BRASS));
        this.categoryExpandBtn.visible = showPaletteWidgetsInit;

        // 左侧栏内独立搜索框（只过滤当前栏）
        this.paletteSearchBox = new CreateStyleEditBox(this.font,
                x + TOOL_STRIP_W + 4, paletteDividerY() + 5, PALETTE_W - 8, 14,
                Component.literal("栏内搜索")).withPlaceholder("筛选本栏...");
        this.paletteSearchBox.setMaxLength(28);
        this.paletteSearchBox.setVisible(showPaletteWidgetsInit);
        this.paletteSearchBox.setResponder(s -> {
            paletteScroll = 0.0;
            rebuildPaletteButtons();
        });
        this.addRenderableWidget(this.paletteSearchBox);

        // 初始化类 IDEA 项目结构侧边栏
        projectTreePanel.init(this.font, x + TOOL_STRIP_W + 3, y + TOP_BAR_H + 3,
                PALETTE_W - 5, this.imageHeight - TOP_BAR_H - 7);

        // 初始化各独立浮层子组件
        settingsOverlay.init(this.leftPos, this.topPos, this.imageWidth, this.imageHeight, this::refreshSettingsWidgets);
        nodeHelpOverlay.init(this.leftPos, this.topPos, this.imageWidth, this.imageHeight);
        groupManagerOverlay.init(this.font, this.leftPos, this.topPos, this.imageWidth, this.imageHeight);
        scopeConfirmOverlay.init(this.leftPos, this.topPos, this.imageWidth, this.imageHeight, this::setScopeSize);
        itemPickerOverlay.init(this.leftPos, this.topPos, this.imageWidth, this.imageHeight,
                () -> { if (editingModule == null) syncGraphToServer(); },
                this::beginItemIdTextEdit);

        // 底部名称编辑浮框（置于状态栏上沿并抬高渲染层级，避免被节点遮挡）
        int editY = y + imageHeight - 20;
        this.textEditBox = new CreateStyleEditBox(this.font, x + TOOL_STRIP_W + PALETTE_W + 10, editY, 160, 16,
                Component.translatable("gui.create_electronic_revolution.channel_hint"));
        this.textEditBox.setMaxLength(40);
        this.textEditBox.setVisible(false);
        this.addRenderableWidget(this.textEditBox);

        this.textApplyBtn = addRenderableWidget(new CreateStyleButton(
                x + TOOL_STRIP_W + PALETTE_W + 174, editY - 1, 40, 18,
                Component.translatable("gui.create_electronic_revolution.button.apply"),
                b -> commitTextEdit(),
                CreateStyleButton.Style.BRASS));
        this.textApplyBtn.visible = false;

        updateModeButtonVisual();
        updateTopBarModeVisibility();
        syncPowerAndAutoBootButtons();
        refreshSettingsWidgets();
        rebuildPaletteButtons();
    }

    private void updateCategoryBarVisibility() {
        boolean showPaletteWidgets = !sidebarHidden && !projectTreeMode;
        for (int ci = 0; ci < categoryButtons.size(); ci++) {
            categoryButtons.get(ci).visible = showPaletteWidgets && (categoryBarExpanded || ci < 4);
        }
        if (categoryExpandBtn != null) {
            categoryExpandBtn.setMessage(Component.literal(categoryBarExpanded ? "收起◂" : "展开▸"));
            categoryExpandBtn.visible = showPaletteWidgets;
        }
    }

    private void syncPowerAndAutoBootButtons() {
        ControlTerminalBlockEntity be = menu.getBlockEntity();
        if (be == null || powerButton == null || autoBootButton == null) return;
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

    void refreshSettingsWidgets() {
        settingsButton.setSelected(settingsOverlay.isOpen());
        if (varManagerButton != null) {
            varManagerButton.setSelected(groupManagerOverlay.isOpen());
        }
        settingsOverlay.refreshWidgets();
    }

    NodeGraph getLocalGraph() {
        return localGraph;
    }

    private boolean isAnyModalOpen() {
        return settingsOverlay.isOpen() || groupManagerOverlay.isOpen()
                || scopeConfirmOverlay.isOpen() || itemPickerOverlay.isOpen()
                || nodeHelpOverlay.isOpen() || inspectingDevice != null;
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
        for (int i = 0; i < categoryButtons.size() && i < categoryOrder.size(); i++) {
            categoryButtons.get(i).setSelected(!devicesTabSelected && categoryOrder.get(i) == selectedCategory);
        }
        if (devicesTabBtn != null) {
            devicesTabBtn.setSelected(devicesTabSelected);
        }
    }

    private int paletteListLeft() { return this.leftPos + TOOL_STRIP_W + 4; }
    private int paletteListRight() { return this.leftPos + TOOL_STRIP_W + PALETTE_W - 3; }

    private void setLeftSidebarMode(boolean showProjectTree) {
        if (this.sidebarHidden) {
            this.sidebarHidden = false;
        } else if (this.projectTreeMode == showProjectTree) {
            // 再次点击当前已激活的标签 -> 折叠隐藏侧边栏
            this.sidebarHidden = true;
        }
        this.projectTreeMode = showProjectTree;
        boolean showPaletteWidgets = !sidebarHidden && !projectTreeMode;
        for (int ci = 0; ci < categoryButtons.size(); ci++) {
            categoryButtons.get(ci).visible = showPaletteWidgets && (categoryBarExpanded || ci < 4);
        }
        if (categoryExpandBtn != null) {
            categoryExpandBtn.visible = showPaletteWidgets;
        }
        if (devicesTabBtn != null) {
            devicesTabBtn.visible = showPaletteWidgets;
        }
        if (paletteSearchBox != null) {
            paletteSearchBox.setVisible(showPaletteWidgets);
        }
        if (!projectTreeMode) {
            projectTreePanel.cancelRename();
            projectTreePanel.setFocused(false);
        }
    }

    void onProjectFileSwitched() {
        selectedNodeIds.clear();
        wiringFromNodeId = -1;
        wiringFromPin = -1;
        editingTextNode = null;
        if (textEditBox != null) textEditBox.setVisible(false);
        if (textApplyBtn != null) textApplyBtn.visible = false;
        lastWireCacheSig = Long.MIN_VALUE;
    }
    private int paletteDividerY() { return this.topPos + TOP_BAR_H + 54; }
    private int paletteListTop() { return this.topPos + TOP_BAR_H + 76; }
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

    void rebuildPaletteButtons() {
        paletteRows.clear();
        int btnH = 19;
        int step = 21;
        int baseX = this.leftPos + TOOL_STRIP_W + 5;
        int fullW = PALETTE_W - 15;

        String pq = (paletteSearchBox == null) ? "" : paletteSearchBox.getValue().trim().toLowerCase();

        if (devicesTabSelected) {
            CreateStyleButton netGrpBtn = new CreateStyleButton(
                    baseX, 0, fullW, btnH,
                    Component.literal("⚙ 网络设备分组"),
                    b -> openGroupManager(2),
                    CreateStyleButton.Style.BRASS);
            paletteRows.add(new PaletteRow(netGrpBtn, null));

            ControlTerminalBlockEntity be = menu.getBlockEntity();
            List<WirelessNetworkManager.NetworkDeviceInfo> devices = be != null ? be.getNetworkDevices() : List.of();
            Map<String, WirelessNetworkManager.NetworkDeviceInfo> devMap = new LinkedHashMap<>();
            for (WirelessNetworkManager.NetworkDeviceInfo d : devices) {
                String lbl = d.label() == null ? "" : d.label().toLowerCase();
                String freq = d.frequency() == null ? "" : d.frequency().toLowerCase();
                if (pq.isEmpty() || lbl.contains(pq) || freq.contains(pq)) {
                    devMap.put(d.deviceKey(), d);
                }
            }
            int actW = 20;
            int devW = fullW - actW - 2;
            java.util.Map<String, String> autoGrpMap = new java.util.LinkedHashMap<>();
            for (WirelessNetworkManager.NetworkDeviceInfo info : devMap.values()) {
                autoGrpMap.put(info.deviceKey(), info.autoGroupName() == null ? "" : info.autoGroupName());
            }
            if (localGraph.getNetworkGroups().syncAutoGroups(autoGrpMap) && editingModule == null) { syncGraphToServer(); }
            List<GroupTreeData.FlatRow> flatDevRows = localGraph.getNetworkGroups().flatten(devMap.keySet());
            for (int rIdx = 0; rIdx < flatDevRows.size(); rIdx++) {
                GroupTreeData.FlatRow row = flatDevRows.get(rIdx);
                int rowIndent = Math.min(3, row.depth()) * 7;
                if (row.isGroup() && row.group() != null) {
                    if (!pq.isEmpty() && row.groupItemCount() == 0) continue;
                    GroupTreeData.GroupNode grp = row.group();
                    String prefix = (grp.collapsed ? "▶ " : "▼ ");
                    CreateStyleButton grpBtn = new CreateStyleButton(
                            baseX + rowIndent, 0, Math.max(36, fullW - rowIndent), btnH,
                            Component.literal(prefix + grp.name + " (" + row.groupItemCount() + ")"),
                            b -> {
                                localGraph.getNetworkGroups().toggleCollapse(grp.id);
                                syncGraphToServer();
                                rebuildPaletteButtons();
                            },
                            CreateStyleButton.Style.BRASS);
                    paletteRows.add(new PaletteRow(grpBtn, null));
                } else if (row.itemKey() != null) {
                    WirelessNetworkManager.NetworkDeviceInfo dev = devMap.get(row.itemKey());
                    if (dev == null) continue;
                    boolean inGroup = row.depth() > 0;
                    String treePrefix = "";
                    String displayName = dev.displayName();
                    String shortLabel = displayName;
                    int itemX = baseX + rowIndent;
                    int availW = Math.max(40, fullW - rowIndent);
                    if (!dev.bound()) {
                        int bindW = 24;
                        int scanDevW = Math.max(20, availW - bindW - 2);
                        CreateStyleButton scanBtn = new CreateStyleButton(
                                itemX, 0, scanDevW, btnH,
                                Component.literal(treePrefix + "◎" + shortLabel),
                                b -> requestBindScannedDevice(dev),
                                CreateStyleButton.Style.PALETTE_ITEM).withAccent(inGroup ? 0xFFE6B84C : 0xFF56B8D8);
                        CreateStyleButton bindBtn = new CreateStyleButton(
                                itemX + scanDevW + 2, 0, bindW, btnH,
                                Component.literal("接入"),
                                b -> requestBindScannedDevice(dev),
                                CreateStyleButton.Style.BRASS);
                        paletteRows.add(new PaletteRow(scanBtn, bindBtn));
                    } else {
                        int accent = inGroup
                                ? (dev.online() ? 0xFFE6B84C : 0xFFC85A4B)
                                : (dev.online() ? 0xFF56C97E : 0xFFC85A4B);
                        int curDevW = Math.max(20, availW - actW - 2);
                        NodeType targetType = "display_monitor".equals(dev.deviceType())
                                ? NodeType.DISPLAY_WRITE
                                : ("speaker".equals(dev.deviceType())
                                        ? NodeType.SPEAKER_BROADCAST
                                        : ("microphone".equals(dev.deviceType())
                                                ? NodeType.CHAT_READ
                                                : (dev.actuator() ? NodeType.NET_DEVICE_ACTUATE : NodeType.NET_DEVICE_READ)));
                        CreateStyleButton readBtn = new CreateStyleButton(
                                itemX, 0, curDevW, btnH,
                                Component.literal(treePrefix + (dev.online() ? "●" : "○") + shortLabel),
                                b -> spawnNetworkDeviceNode(targetType, dev),
                                CreateStyleButton.Style.PALETTE_ITEM).withAccent(accent);
                        CreateStyleButton locBtn = new CreateStyleButton(
                                itemX + curDevW + 2, 0, actW, btnH,
                                Component.literal("?"),
                                b -> {
                                    inspectingDevice = dev;
                                    closeContextMenu();
                                },
                                CreateStyleButton.Style.WOOD);
                        paletteRows.add(new PaletteRow(readBtn, locBtn));
                    }
                }
            }
        } else if (selectedCategory == NodeType.Category.MODULE) {
            if (editingModule != null) {
                CreateStyleButton inBtn = new CreateStyleButton(
                        baseX, 0, fullW, btnH,
                        Component.translatable(NodeType.SUB_INPUT.getTranslationKey()),
                        b -> addNodeToCanvas(NodeType.SUB_INPUT),
                        CreateStyleButton.Style.PALETTE_ITEM).withAccent(0xFF56B87A);
                paletteRows.add(new PaletteRow(inBtn, null));

                CreateStyleButton outBtn = new CreateStyleButton(
                        baseX, 0, fullW, btnH,
                        Component.translatable(NodeType.SUB_OUTPUT.getTranslationKey()),
                        b -> addNodeToCanvas(NodeType.SUB_OUTPUT),
                        CreateStyleButton.Style.PALETTE_ITEM).withAccent(0xFFD98B48);
                paletteRows.add(new PaletteRow(outBtn, null));
            } else {
                int halfW = (fullW - 2) / 2;
                CreateStyleButton newBtn = new CreateStyleButton(
                        baseX, 0, halfW, btnH,
                        Component.literal("+ 新建"),
                        b -> openNewModuleEditor(),
                        CreateStyleButton.Style.BRASS);
                CreateStyleButton grpMgrBtn = new CreateStyleButton(
                        baseX + halfW + 2, 0, fullW - halfW - 2, btnH,
                        Component.literal("封装分组"),
                        b -> openGroupManager(1),
                        CreateStyleButton.Style.WOOD);
                paletteRows.add(new PaletteRow(newBtn, grpMgrBtn));
                CreateStyleButton hubBtn = new CreateStyleButton(
                        baseX, 0, fullW, btnH,
                        Component.translatable(NodeType.BUS_HUB.getTranslationKey()),
                        b -> addNodeToCanvas(NodeType.BUS_HUB),
                        CreateStyleButton.Style.PALETTE_ITEM).withAccent(NodeType.Category.MODULE.getHeaderColor());
                paletteRows.add(new PaletteRow(hubBtn, null));

                int editW = 19;
                int modW = fullW - editW - 2;
                Map<String, GraphNode> modMap = new LinkedHashMap<>();
                for (GraphNode mod : localGraph.getModuleLibrary()) {
                    if (mod.moduleId != null && !mod.moduleId.isEmpty()) {
                        String title = (mod.textParam == null || mod.textParam.isBlank()) ? "封装模块" : mod.textParam;
                        if (pq.isEmpty() || title.toLowerCase().contains(pq) || mod.moduleId.toLowerCase().contains(pq)) {
                            modMap.put(mod.moduleId, mod);
                        }
                    }
                }
                for (GroupTreeData.FlatRow row : localGraph.getModuleGroups().flatten(modMap.keySet())) {
                    if (row.isGroup() && row.group() != null) {
                        if (!pq.isEmpty() && row.groupItemCount() == 0) continue;
                        GroupTreeData.GroupNode grp = row.group();
                        String prefix = " ".repeat(Math.min(3, row.depth())) + (grp.collapsed ? "▶ " : "▼ ");
                        CreateStyleButton grpBtn = new CreateStyleButton(
                                baseX, 0, fullW, btnH,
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
                                baseX, 0, modW, btnH,
                                Component.literal((row.depth() > 0 ? "· " : "") + title),
                                b -> placeLibraryModuleOnCanvas(mod),
                                CreateStyleButton.Style.PALETTE_ITEM).withAccent(NodeType.Category.MODULE.getHeaderColor());
                        CreateStyleButton editBtn = new CreateStyleButton(
                                baseX + modW + 2, 0, editW, btnH,
                                Component.translatable("gui.create_electronic_revolution.button.edit_short"),
                                b -> openModuleEditor(mod.copy(), null),
                                CreateStyleButton.Style.WOOD);
                        paletteRows.add(new PaletteRow(placeBtn, editBtn));
                    }
                }
            }
        } else {
            if (selectedCategory == NodeType.Category.IO) {
                CreateStyleButton varGrpBtn = new CreateStyleButton(
                        baseX, 0, fullW, btnH,
                        Component.literal("⚙ 变量与分组"),
                        b -> openGroupManager(0),
                        CreateStyleButton.Style.BRASS);
                paletteRows.add(new PaletteRow(varGrpBtn, null));
            }
            for (NodeType type : NodeType.values()) {
                if (type == NodeType.SUBGRAPH || type == NodeType.SUB_INPUT || type == NodeType.SUB_OUTPUT) {
                    continue;
                }
                if (type.getCategory() == selectedCategory) {
                    String name = Component.translatable(type.getTranslationKey()).getString();
                    if (!pq.isEmpty() && !name.toLowerCase().contains(pq) && !type.name().toLowerCase().contains(pq)) {
                        continue;
                    }
                    CreateStyleButton nb = new CreateStyleButton(
                            baseX, 0, fullW, btnH,
                            Component.literal(name),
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

    private void rebuildGlobalSearchHits() {
        globalSearchHits.clear();
        String q = (globalSearchBox == null) ? "" : globalSearchBox.getValue().trim().toLowerCase();
        if (q.isEmpty()) return;
        int t = globalSearchType; // 0=全部 1=节点 2=变量 3=封装 4=设备 5=画布

        if (t == 0 || t == 1) {
            for (NodeType nt : NodeType.values()) {
                if (nt == NodeType.SUBGRAPH || nt == NodeType.SUB_INPUT || nt == NodeType.SUB_OUTPUT) continue;
                String name = Component.translatable(nt.getTranslationKey()).getString();
                if (name.toLowerCase().contains(q) || nt.name().toLowerCase().contains(q)) {
                    globalSearchHits.add(new SearchHit("节点", name, nt.getCategory().getHeaderColor(), () -> {
                        addNodeToCanvas(nt);
                        clearGlobalSearch();
                    }));
                }
            }
        }
        if (t == 0 || t == 2) {
            for (Map.Entry<String, double[]> e : collectVariableEntries()) {
                String vn = e.getKey();
                if (vn.toLowerCase().contains(q)) {
                    globalSearchHits.add(new SearchHit("变量", "$" + vn, 0xFF4A6B82, () -> {
                        spawnVarNodeFromManager(NodeType.VAR_GET, vn);
                        clearGlobalSearch();
                    }));
                }
            }
        }
        if (t == 0 || t == 3) {
            for (GraphNode mod : localGraph.getModuleLibrary()) {
                String title = (mod.textParam == null || mod.textParam.isBlank()) ? "封装模块" : mod.textParam;
                if (title.toLowerCase().contains(q)) {
                    globalSearchHits.add(new SearchHit("封装", title, NodeType.Category.MODULE.getHeaderColor(), () -> {
                        placeLibraryModuleOnCanvas(mod);
                        clearGlobalSearch();
                    }));
                }
            }
        }
        if (t == 0 || t == 4) {
            ControlTerminalBlockEntity be = menu.getBlockEntity();
            if (be != null) {
                for (WirelessNetworkManager.NetworkDeviceInfo dev : be.getNetworkDevices()) {
                    String lbl = dev.label() == null ? "" : dev.label();
                    String freq = dev.frequency() == null ? "" : dev.frequency();
                    if (lbl.toLowerCase().contains(q) || freq.toLowerCase().contains(q)) {
                        String disp = lbl + (freq.isEmpty() ? "" : (" [" + freq + "]"));
                        globalSearchHits.add(new SearchHit("设备", disp, dev.online() ? 0xFF3E7A56 : 0xFF9E4B42, () -> {
                            if (!dev.bound()) {
                                requestBindScannedDevice(dev);
                            } else {
                                spawnNetworkDeviceNode(dev.actuator() ? NodeType.NET_DEVICE_ACTUATE : NodeType.NET_DEVICE_READ, dev);
                            }
                            clearGlobalSearch();
                        }));
                    }
                }
            }
        }
        if (t == 0 || t == 5) {
            for (GraphNode node : activeGraph().getNodes()) {
                String name = node.type == NodeType.SUBGRAPH && node.textParam != null && !node.textParam.isBlank()
                        ? node.textParam
                        : Component.translatable(node.type.getTranslationKey()).getString();
                String extra = node.textParam == null ? "" : node.textParam;
                if (name.toLowerCase().contains(q) || extra.toLowerCase().contains(q)) {
                    String disp = extra.isEmpty() || extra.equals(name) ? name : (name + " (" + extra + ")");
                    globalSearchHits.add(new SearchHit("画布", disp, 0xFFB88A38, () -> {
                        selectedNodeIds.clear();
                        selectedNodeIds.add(node.id);
                        int cw = canvasRight() - canvasLeft();
                        int ch = canvasBottom() - canvasTop();
                        panX = cw * 0.5 - (node.x + NODE_W * 0.5) * zoom;
                        panY = ch * 0.5 - (node.y + 30) * zoom;
                        clearGlobalSearch();
                    }));
                }
            }
        }
        if (globalSearchHits.size() > 8) {
            globalSearchHits = new ArrayList<>(globalSearchHits.subList(0, 8));
        }
    }

    private void clearGlobalSearch() {
        globalSearchOpen = false;
        globalSearchHits.clear();
        if (globalSearchBox != null) {
            globalSearchBox.setValue("");
            globalSearchBox.setFocused(false);
        }
    }

    private void openPaletteContextMenu(int mx, int my) {
        List<TerminalContextMenuOverlay.MenuItem> items = new ArrayList<>();
        if (devicesTabSelected) {
            items.add(new TerminalContextMenuOverlay.MenuItem("全部展开", () -> {
                localGraph.getNetworkGroups().setAllCollapsed(false);
                rebuildPaletteButtons();
            }));
            items.add(new TerminalContextMenuOverlay.MenuItem("全部折叠", () -> {
                localGraph.getNetworkGroups().setAllCollapsed(true);
                rebuildPaletteButtons();
            }));
            items.add(new TerminalContextMenuOverlay.MenuItem("设备分组管理", () -> openGroupManager(2)));
        } else if (selectedCategory == NodeType.Category.MODULE) {
            items.add(new TerminalContextMenuOverlay.MenuItem("全部展开", () -> {
                localGraph.getModuleGroups().setAllCollapsed(false);
                rebuildPaletteButtons();
            }));
            items.add(new TerminalContextMenuOverlay.MenuItem("全部折叠", () -> {
                localGraph.getModuleGroups().setAllCollapsed(true);
                rebuildPaletteButtons();
            }));
            items.add(new TerminalContextMenuOverlay.MenuItem("封装分组管理", () -> openGroupManager(1)));
        } else if (selectedCategory == NodeType.Category.IO) {
            items.add(new TerminalContextMenuOverlay.MenuItem("变量与分组管理", () -> openGroupManager(0)));
        } else if (selectedCategory == NodeType.Category.NETWORK) {
            items.add(new TerminalContextMenuOverlay.MenuItem("切到设备栏", () -> {
                devicesTabSelected = true;
                updateCategorySelection();
                rebuildPaletteButtons();
            }));
        }
        if (paletteSearchBox != null && !paletteSearchBox.getValue().isEmpty()) {
            items.add(new TerminalContextMenuOverlay.MenuItem("清空搜索", () -> {
                paletteSearchBox.setValue("");
                paletteScroll = 0.0;
                rebuildPaletteButtons();
            }));
        }
        contextMenuOverlay.open(mx, my, this.leftPos + this.imageWidth, this.topPos + this.imageHeight, items);
    }

    private int globalDropX() {
        return globalSearchBox != null ? globalSearchBox.getX() - 32 : this.leftPos + 160;
    }
    private int globalDropY() {
        return this.topPos + TOP_BAR_H + 1;
    }
    private int globalDropW() {
        return globalSearchBox != null ? Math.max(136, globalSearchBox.getWidth() + 34) : 140;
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

    void openModuleEditor(GraphNode moduleCopy, GraphNode canvasInstance) {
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
            scopeConfirmOverlay.open(clampedTier, affected);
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

    void placeLibraryModuleOnCanvas(GraphNode template) {
        ControlTerminalBlockEntity be = menu.getBlockEntity();
        int maxNodes = be != null ? Math.max(1, be.getSnapshot().maxStorage) : 8;
        if (localGraph.computeStorageUsage() >= maxNodes) {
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
            int maxNodes = be != null ? Math.max(1, be.getSnapshot().maxStorage) : 8;
            if (target.computeStorageUsage() >= maxNodes) {
                showToast(Component.translatable("gui.create_electronic_revolution.toast.node_limit", maxNodes).getString());
                return;
            }
        }
        pushUndoSnapshot();
        GraphNode added = target.addNode(type, wx, wy);
        selectedNodeIds.clear();
        selectedNodeIds.add(added.id);
        if (editingModule == null) {
            syncGraphToServer();
        }
    }

    // ==================== 右键菜单 ====================

    private void closeContextMenu() {
        contextMenuOverlay.close();
    }

    private void openContextMenu(int sx, int sy, double wx, double wy, int nodeId) {
        List<TerminalContextMenuOverlay.MenuItem> entries = new ArrayList<>();
        NodeGraph target = activeGraph();
        boolean collapseBoxMenu = !Config.SPEC.isLoaded() || Config.EDITOR_COLLAPSE_BOX_MENU.get();

        if (nodeId >= 0) {
            GraphNode node = target.getNode(nodeId);
            if (node == null) {
                closeContextMenu();
                return;
            }
            if (node.type == NodeType.CONSTANT) {
                entries.add(new TerminalContextMenuOverlay.MenuItem("命名常数", () -> {
                    beginTextEdit(node);
                    showToast("输入常数名称（显示在标题栏）");
                }));
            }
            if (node.type == NodeType.UI_SWITCH || node.type == NodeType.UI_BUTTON) {
                entries.add(new TerminalContextMenuOverlay.MenuItem("重命名开关/按钮", () -> {
                    beginTextEdit(node);
                    showToast("输入开关/按钮名称（显示在标题栏）");
                }));
            }
            if (node.type == NodeType.SUBGRAPH && editingModule == null) {
                entries.add(new TerminalContextMenuOverlay.MenuItem("查看 / 编辑内部", () -> openSubgraphNodeForEdit(node)));
            }
            if (node.hasFusedConstant()) {
                entries.add(new TerminalContextMenuOverlay.MenuItem("拆分融合常数", () -> {
                    pushUndoSnapshot();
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
                entries.add(new TerminalContextMenuOverlay.MenuItem("复制已选 (" + count + ")", () -> {
                    duplicateNodeSet(target, new LinkedHashSet<>(selectedNodeIds), 24, 24);
                }));
                entries.add(new TerminalContextMenuOverlay.MenuItem("删除已选 (" + count + ")", () -> {
                    pushUndoSnapshot();
                    for (int sid : new ArrayList<>(selectedNodeIds)) {
                        target.removeNode(sid);
                    }
                    selectedNodeIds.clear();
                    if (editingModule == null) syncGraphToServer();
                }));
            } else {
                entries.add(new TerminalContextMenuOverlay.MenuItem("复制节点", () -> {
                    duplicateNodeSet(target, Set.of(node.id), 22, 22);
                }));
                if (Config.isContextMenuItemVisible("node_focus")) {
                    entries.add(new TerminalContextMenuOverlay.MenuItem("定位居中节点", () -> focusOnNode(node)));
                }
                if (Config.isContextMenuItemVisible("node_select_rel")) {
                    entries.add(new TerminalContextMenuOverlay.MenuItem("选中全部上游", () -> {
                        recomputeUpstreamDownstream(target);
                        selectedNodeIds.addAll(upstreamHighlightIds);
                    }));
                    entries.add(new TerminalContextMenuOverlay.MenuItem("选中全部下游", () -> {
                        recomputeUpstreamDownstream(target);
                        selectedNodeIds.addAll(downstreamHighlightIds);
                    }));
                }
                if (Config.isContextMenuItemVisible("node_disconnect")) {
                    entries.add(new TerminalContextMenuOverlay.MenuItem("断开全部连线", () -> {
                        pushUndoSnapshot();
                        target.getWires().removeIf(w -> w.fromNodeId == node.id || w.toNodeId == node.id);
                        if (editingModule == null) syncGraphToServer();
                    }));
                }
                entries.add(new TerminalContextMenuOverlay.MenuItem("删除节点", () -> {
                    pushUndoSnapshot();
                    target.removeNode(node.id);
                    selectedNodeIds.remove(node.id);
                    if (editingModule == null) syncGraphToServer();
                }));
            }
        } else {
            NodeGraph.StickyNote hitNote = (rightPressStickyNoteId >= 0) ? findStickyNoteById(target, rightPressStickyNoteId) : findStickyNoteAt(target, wx, wy);
            if (hitNote != null) {
                final NodeGraph.StickyNote note = hitNote;
                List<TerminalContextMenuOverlay.MenuItem> noteActions = new ArrayList<>();
                noteActions.add(new TerminalContextMenuOverlay.MenuItem("调整大小 (拖拽)", () -> enterAdjustStickyNoteMode(note)));
                noteActions.add(new TerminalContextMenuOverlay.MenuItem("编辑便签内容", () -> beginStickyNoteEdit(note)));
                noteActions.add(new TerminalContextMenuOverlay.MenuItem("切换便签颜色", () -> {
                    pushUndoSnapshot();
                    int idx = 0;
                    for (int i = 0; i < STICKY_NOTE_COLORS.length; i++) {
                        if (STICKY_NOTE_COLORS[i] == note.color) { idx = (i + 1) % STICKY_NOTE_COLORS.length; break; }
                    }
                    note.color = STICKY_NOTE_COLORS[idx];
                    if (editingModule == null) syncGraphToServer();
                }));
                noteActions.add(new TerminalContextMenuOverlay.MenuItem("放大便签", () -> {
                    pushUndoSnapshot();
                    note.w += 36;
                    note.h += 24;
                    if (editingModule == null) syncGraphToServer();
                }));
                noteActions.add(new TerminalContextMenuOverlay.MenuItem("缩小便签", () -> {
                    pushUndoSnapshot();
                    note.w = Math.max(80, note.w - 36);
                    note.h = Math.max(50, note.h - 24);
                    if (editingModule == null) syncGraphToServer();
                }));
                noteActions.add(new TerminalContextMenuOverlay.MenuItem("删除便签", () -> {
                    pushUndoSnapshot();
                    if (adjustingStickyNote == note) exitAdjustMode(false);
                    target.removeStickyNote(note.id);
                    if (editingModule == null) syncGraphToServer();
                }));
                if (collapseBoxMenu) {
                    entries.add(TerminalContextMenuOverlay.MenuItem.submenu("便签操作", noteActions));
                } else {
                    entries.addAll(noteActions);
                }
            }

            NodeGraph.LabelBox hitLabel = (rightPressLabelBoxId >= 0) ? findLabelBoxById(target, rightPressLabelBoxId) : findLabelBoxAt(target, wx, wy);
            if (hitLabel != null) {
                final NodeGraph.LabelBox box = hitLabel;
                List<TerminalContextMenuOverlay.MenuItem> boxActions = new ArrayList<>();
                boxActions.add(new TerminalContextMenuOverlay.MenuItem("调整大小 (拖拽)", () -> enterAdjustLabelBoxMode(box)));
                boxActions.add(new TerminalContextMenuOverlay.MenuItem("标签改名 (支持§)", () -> beginLabelBoxTitleEdit(box)));
                boxActions.add(new TerminalContextMenuOverlay.MenuItem("切换标签颜色", () -> {
                    pushUndoSnapshot();
                    int idx = 0;
                    for (int i = 0; i < LABEL_BOX_COLORS.length; i++) {
                        if (LABEL_BOX_COLORS[i] == box.color) { idx = (i + 1) % LABEL_BOX_COLORS.length; break; }
                    }
                    box.color = LABEL_BOX_COLORS[idx];
                    if (editingModule == null) syncGraphToServer();
                }));
                boxActions.add(new TerminalContextMenuOverlay.MenuItem("放大标签框", () -> {
                    pushUndoSnapshot();
                    box.w += 48;
                    box.h += 32;
                    if (editingModule == null) syncGraphToServer();
                }));
                boxActions.add(new TerminalContextMenuOverlay.MenuItem("缩小标签框", () -> {
                    pushUndoSnapshot();
                    box.w = Math.max(80, box.w - 48);
                    box.h = Math.max(50, box.h - 32);
                    if (editingModule == null) syncGraphToServer();
                }));
                boxActions.add(new TerminalContextMenuOverlay.MenuItem("删除标签框", () -> {
                    pushUndoSnapshot();
                    if (adjustingLabelBox == box) exitAdjustMode(false);
                    target.removeLabelBox(box.id);
                    if (editingModule == null) syncGraphToServer();
                }));
                if (collapseBoxMenu) {
                    entries.add(TerminalContextMenuOverlay.MenuItem.submenu("标签框操作", boxActions));
                } else {
                    entries.addAll(boxActions);
                }
            }

            int spawnX = (int) Math.round(wx) - NODE_W / 2;
            int spawnY = (int) Math.round(wy) - 20;
            if (Config.isContextMenuItemVisible("sticky_note")) {
                entries.add(new TerminalContextMenuOverlay.MenuItem("新建便签", () -> {
                    pushUndoSnapshot();
                    NodeGraph.StickyNote created = target.addStickyNote(
                            (int) Math.round(wx) - 65, (int) Math.round(wy) - 38,
                            130, 76, "", STICKY_NOTE_COLORS[0]);
                    if (editingModule == null) syncGraphToServer();
                    beginStickyNoteEdit(created);
                }));
            }
            if (Config.isContextMenuItemVisible("label_box")) {
                entries.add(new TerminalContextMenuOverlay.MenuItem("新建标签框 (拖拉)", () -> {
                    placingLabelBox = true;
                    draggingNewLabelBox = false;
                    showToast("在画布按住左键拖出标签框大小 (Esc 取消)");
                }));
            }
            if (!selectedNodeIds.isEmpty()) {
                entries.add(new TerminalContextMenuOverlay.MenuItem("复制已选 (" + selectedNodeIds.size() + ")", () -> {
                    duplicateNodeSet(target, new LinkedHashSet<>(selectedNodeIds), 24, 24);
                }));
            }
            if (Config.isContextMenuItemVisible("add_const")) {
                entries.add(new TerminalContextMenuOverlay.MenuItem("添加常数", () -> addNodeAtWorld(NodeType.CONSTANT, spawnX, spawnY)));
            }
            if (Config.isContextMenuItemVisible("var_panel")) {
                entries.add(new TerminalContextMenuOverlay.MenuItem("变量管理面板", () -> openGroupManager(0)));
            }
            if (Config.isContextMenuItemVisible("var_get")) {
                entries.add(new TerminalContextMenuOverlay.MenuItem("添加读取变量", () -> addNodeAtWorld(NodeType.VAR_GET, spawnX, spawnY)));
            }
            if (Config.isContextMenuItemVisible("var_set")) {
                entries.add(new TerminalContextMenuOverlay.MenuItem("添加写入变量", () -> addNodeAtWorld(NodeType.VAR_SET, spawnX, spawnY)));
            }
            if (Config.isContextMenuItemVisible("module_ops")) {
                if (editingModule != null) {
                    entries.add(new TerminalContextMenuOverlay.MenuItem("添加封装输入", () -> addNodeAtWorld(NodeType.SUB_INPUT, spawnX, spawnY)));
                    entries.add(new TerminalContextMenuOverlay.MenuItem("添加封装输出", () -> addNodeAtWorld(NodeType.SUB_OUTPUT, spawnX, spawnY)));
                } else {
                    entries.add(new TerminalContextMenuOverlay.MenuItem("新建封装模块", this::openNewModuleEditor));
                }
            }
            if (Config.isContextMenuItemVisible("routing_mode")) {
                entries.add(new TerminalContextMenuOverlay.MenuItem(routingMode ? "切回编辑模式" : "切换布线模式", () -> {
                    routingMode = !routingMode;
                    updateModeButtonVisual();
                }));
            }
            if (Config.isContextMenuItemVisible("undo_redo")) {
                if (!undoDeque().isEmpty()) {
                    entries.add(new TerminalContextMenuOverlay.MenuItem("撤销 (Ctrl+Z)", this::performUndo));
                }
                if (!redoDeque().isEmpty()) {
                    entries.add(new TerminalContextMenuOverlay.MenuItem("重做 (Ctrl+Y)", this::performRedo));
                }
            }
            if (Config.isContextMenuItemVisible("open_settings")) {
                entries.add(new TerminalContextMenuOverlay.MenuItem("打开界面设置", () -> {
                    settingsOverlay.open();
                    refreshSettingsWidgets();
                }));
            }
        }

        contextMenuOverlay.open(sx, sy, this.leftPos + this.imageWidth, this.topPos + this.imageHeight, entries);
    }

    private void duplicateNodeSet(NodeGraph target, Set<Integer> sourceIds, int offsetX, int offsetY) { graphActions.duplicateNodeSet(target, sourceIds, offsetX, offsetY); }

    private void copyNodeProps(GraphNode orig, GraphNode copy) { TerminalGraphActions.copyNodeProps(orig, copy); }

    private void copySelectionToClipboard() { graphActions.copySelectionToClipboard(); }

    void openContextMenu(int sx, int sy, List<TerminalContextMenuOverlay.MenuItem> entries) {
        contextMenuOverlay.open(sx, sy, this.leftPos + this.imageWidth, this.topPos + this.imageHeight, entries);
    }

    private void pasteClipboard() { graphActions.pasteClipboard(); }

    private void openGroupManager(int tab) {
        closeContextMenu();
        settingsOverlay.close();
        itemPickerOverlay.close();
        nodeHelpOverlay.close();
        scopeConfirmOverlay.close();
        groupManagerOverlay.open(tab);
        refreshSettingsWidgets();
    }

    void spawnNetworkDeviceNode(NodeType type, WirelessNetworkManager.NetworkDeviceInfo dev) {
        NodeType effectiveType = ("display_monitor".equals(dev.deviceType())
                && (type == NodeType.NET_DEVICE_READ || type == NodeType.NET_DEVICE_ACTUATE))
                ? NodeType.DISPLAY_WRITE
                : (("speaker".equals(dev.deviceType())
                        && (type == NodeType.NET_DEVICE_READ || type == NodeType.NET_DEVICE_ACTUATE))
                        ? NodeType.SPEAKER_BROADCAST
                        : (("microphone".equals(dev.deviceType())
                                && (type == NodeType.NET_DEVICE_READ || type == NodeType.NET_DEVICE_ACTUATE))
                                ? NodeType.CHAT_READ : type));
        groupManagerOverlay.close();
        refreshSettingsWidgets();
        addNodeToCanvas(effectiveType);
        NodeGraph target = activeGraph();
        if (!target.getNodes().isEmpty()) {
            GraphNode last = target.getNodes().get(target.getNodes().size() - 1);
            if (last.type == effectiveType) {
                last.textParam = (dev.frequency() == null || dev.frequency().isEmpty()) ? "link_1" : dev.frequency();
                last.itemParamA = dev.label();
                if (editingModule == null) syncGraphToServer();
            }
        }
    }

    void spawnVarNodeFromManager(NodeType type, String varName) {
        groupManagerOverlay.close();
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

    List<Map.Entry<String, double[]>> collectVariableEntries() {
        // value[0] = declared/initial, value[1] = live runtime (or declared if offline)
        Map<String, double[]> merged = new LinkedHashMap<>();
        for (Map.Entry<String, Double> e : localGraph.getDeclaredVariables().entrySet()) {
            merged.put(e.getKey(), new double[]{e.getValue(), e.getValue()});
        }
        // 同步包含当前文件中所有 VAR_GET / VAR_SET 节点引用到的变量（即使尚未显式声明）
        for (GraphNode n : localGraph.getNodes()) {
            if ((n.type == NodeType.VAR_GET || n.type == NodeType.VAR_SET)
                    && n.textParam != null && !n.textParam.isBlank()) {
                merged.putIfAbsent(n.textParam.trim(), new double[]{0.0, 0.0});
            }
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

    /** 扫描计算机项目结构树中其他 .cer 文件里声明或引用的变量：key = 变量名, value = 来源文件名 */
    Map<String, String> collectOtherFileVariables() {
        Map<String, String> result = new LinkedHashMap<>();
        Set<String> localVars = new HashSet<>(localGraph.getDeclaredVariables().keySet());
        for (GraphNode n : localGraph.getNodes()) {
            if ((n.type == NodeType.VAR_GET || n.type == NodeType.VAR_SET)
                    && n.textParam != null && !n.textParam.isBlank()) {
                localVars.add(n.textParam.trim());
            }
        }
        com.minecart.create_electronic_revolution.computer.graph.ProjectFileTree tree = localGraph.getProjectTree();
        if (tree == null) return result;
        String activeId = tree.getActiveFileId();
        for (com.minecart.create_electronic_revolution.computer.graph.ProjectFileTree.Entry entry : tree.getEntries()) {
            if (entry.folder || entry.id.equals(activeId) || entry.graphNbt == null || entry.graphNbt.isEmpty()) {
                continue;
            }
            NodeGraph other = NodeGraph.fromNbt(entry.graphNbt);
            String fname = entry.name == null ? "其他文件" : entry.name;
            for (String vk : other.getDeclaredVariables().keySet()) {
                if (!vk.isBlank() && !localVars.contains(vk)) {
                    result.putIfAbsent(vk, fname);
                }
            }
            for (GraphNode n : other.getNodes()) {
                if ((n.type == NodeType.VAR_GET || n.type == NodeType.VAR_SET)
                        && n.textParam != null && !n.textParam.isBlank()) {
                    String vk = n.textParam.trim();
                    if (!localVars.contains(vk)) {
                        result.putIfAbsent(vk, fname);
                    }
                }
            }
        }
        return result;
    }

    void syncGraphToServer() {
        saveCurrentViewport();
        this.lastLocalSyncMs = System.currentTimeMillis();
        localGraph.getProjectTree().snapshotActiveFrom(localGraph);
        ModMessages.sendToServer(new SaveGraphPacket(menu.getBlockPos(), localGraph));
    }

    @Override
    public void removed() {
        commitTextEditIfOpen();
        saveCurrentViewport();
        super.removed();
    }

    void showToast(String msg) {
        this.statusToast = msg;
        this.statusToastTicks = 60;
    }



    private static final int MAX_UNDO_STEPS = TerminalGraphActions.MAX_UNDO_STEPS;
    private java.util.Deque<CompoundTag> undoDeque() { return graphActions.undoDeque(); }
    private java.util.Deque<CompoundTag> redoDeque() { return graphActions.redoDeque(); }
    private void pushUndoSnapshot() { graphActions.pushUndoSnapshot(); }

    private void performUndo() { graphActions.performUndo(); }

    private void performRedo() { graphActions.performRedo(); }

    private static boolean isSignalPulsesEnabled() {
        return !Config.SPEC.isLoaded() || Config.EDITOR_SIGNAL_PULSES.get();
    }

    static boolean isRelationHighlightEnabled() {
        return !Config.SPEC.isLoaded() || Config.EDITOR_RELATION_HIGHLIGHT.get();
    }

    static int getRelationHighlightDepth() {
        return Config.SPEC.isLoaded() ? Math.max(0, Config.EDITOR_RELATION_DEPTH.get()) : 0;
    }

    private void toggleSidebarHidden() {
        sidebarHidden = !sidebarHidden;
        boolean showPaletteWidgets = !sidebarHidden && !projectTreeMode;
        for (int ci = 0; ci < categoryButtons.size(); ci++) {
            categoryButtons.get(ci).visible = showPaletteWidgets && (categoryBarExpanded || ci < 4);
        }
        if (categoryExpandBtn != null) categoryExpandBtn.visible = showPaletteWidgets;
        if (devicesTabBtn != null) devicesTabBtn.visible = showPaletteWidgets;
        if (paletteSearchBox != null) paletteSearchBox.setVisible(showPaletteWidgets);
    }

    private int fullW() { return this.width; }
    private int fullH() { return this.height; }

    private void syncJeiBounds() {
        if (itemPickerOverlay.isOpen()) {
            net.minecraft.client.renderer.Rect2i area = itemPickerOverlay.getPanelArea();
            this.imageWidth = Math.min(this.width, area.getX() + area.getWidth() + 6);
        } else {
            this.imageWidth = this.width;
        }
    }

    private int sidebarToggleX() { return canvasLeft(); }
    private int sidebarToggleY() { return (categoryBarExpanded && !sidebarHidden) ? (canvasTop() + 56) : (canvasTop() + 4); }
    private static final int SIDEBAR_TOGGLE_W = 12;
    private static final int SIDEBAR_TOGGLE_H = 22;

    static ItemStack resolveDeviceIcon(WirelessNetworkManager.NetworkDeviceInfo dev) { return TerminalWireGeometry.resolveDeviceIcon(dev); }

    static int pinSignalColor(GraphNode node, boolean isOutput, int pinIndex) { return TerminalWireGeometry.pinSignalColor(node, isOutput, pinIndex); }

    static boolean isItemSlotNode(NodeType type) {
        return type == NodeType.ITEM_PARAM
                || type == NodeType.STOCK_ITEM_COUNT
                || type == NodeType.STOCK_READ
                || type == NodeType.STOCK_REQUEST;
    }

    private static boolean showsInlineItemIcons(GraphNode node) {
        return node != null && isItemSlotNode(node.type);
    }

    int nodeParamRowHeight(NodeType type) {
        return isItemSlotNode(type) ? ITEM_PARAM_ROW_H : PARAM_ROW_H;
    }

    int clampedItemScroll(int nodeId, int totalItems) {
        int maxOff = Math.max(0, totalItems - 4);
        int cur = nodeItemScroll.getOrDefault(nodeId, 0);
        if (cur < 0) cur = 0;
        if (cur > maxOff) cur = maxOff;
        return cur;
    }

    private int findInlineItemSlotAt(GraphNode node, double wx, double wy) {
        if (!showsInlineItemIcons(node)) return -1;
        int rows = Math.max(1, Math.max(node.getInputCount(), node.getOutputCount()));
        int paramY = node.y + HEADER_H + rows * PIN_ROW_H;
        if (wy < paramY + 2 || wy > paramY + 20) return -1;
        java.util.List<String> items = com.minecart.create_electronic_revolution.computer.graph.CreateFilterHelper.splitMulti(node.itemParamA);
        if (items.isEmpty()) return -1;
        int scroll = clampedItemScroll(node.id, items.size());
        int shown = Math.min(4, items.size() - scroll);
        for (int ii = 0; ii < shown; ii++) {
            int sx = node.x + 5 + ii * 20;
            if (wx >= sx && wx <= sx + 18) {
                return scroll + ii;
            }
        }
        return -1;
    }

    private void beginTextEdit(GraphNode node) {
        this.editingModuleTitle = false;
        this.editingItemIdText = false;
        this.editingNumericParam = false;
        this.editingLabelBoxTitle = false;
        this.editingLabelBox = null;
        this.editingTextNode = node;
        this.textEditBox.setValue(node.textParam == null ? "" : node.textParam);
        this.textEditBox.setVisible(true);
        this.textEditBox.setFocused(true);
        this.setFocused(this.textEditBox);
        this.textApplyBtn.visible = true;
    }

    private void beginItemIdTextEdit(GraphNode node, boolean slotB) {
        this.editingModuleTitle = false;
        this.editingNumericParam = false;
        this.editingLabelBoxTitle = false;
        this.editingLabelBox = null;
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

    private void beginNumericParamEdit(GraphNode node) {
        this.editingModuleTitle = false;
        this.editingItemIdText = false;
        this.editingLabelBoxTitle = false;
        this.editingLabelBox = null;
        this.editingNumericParam = true;
        this.editingTextNode = node;
        String init = switch (node.type) {
            case CONSTANT -> formatValue(node.paramA);
            case CLAMP, HYSTERESIS, PID -> formatValue(node.paramA) + ", " + formatValue(node.paramB);
            default -> formatValue(node.paramA);
        };
        this.textEditBox.setValue(init);
        this.textEditBox.setVisible(true);
        this.textEditBox.setFocused(true);
        this.setFocused(this.textEditBox);
        this.textApplyBtn.visible = true;
        showToast("输入数值 (双参数用逗号分隔)");
    }

    private void beginLabelBoxTitleEdit(NodeGraph.LabelBox box) {
        if (box == null) return;
        this.editingTextNode = null;
        this.editingModuleTitle = false;
        this.editingItemIdText = false;
        this.editingNumericParam = false;
        this.editingStickyNoteText = false;
        this.editingStickyNote = null;
        this.editingLabelBoxTitle = true;
        this.editingLabelBox = box;
        this.textEditBox.setMaxLength(128);
        this.textEditBox.setValue(box.title == null ? "" : box.title);
        this.textEditBox.setVisible(true);
        this.textEditBox.setFocused(true);
        this.setFocused(this.textEditBox);
        this.textApplyBtn.visible = true;
        showToast("支持 § 颜色代码，例如 §e主控区");
    }

    private void beginStickyNoteEdit(NodeGraph.StickyNote note) {
        if (note == null) return;
        this.editingTextNode = null;
        this.editingModuleTitle = false;
        this.editingItemIdText = false;
        this.editingNumericParam = false;
        this.editingLabelBoxTitle = false;
        this.editingLabelBox = null;
        this.editingStickyNoteText = true;
        this.editingStickyNote = note;
        this.textEditBox.setMaxLength(512);
        String display = note.text == null ? "" : note.text.replace("\n", "\\n");
        this.textEditBox.setValue(display);
        this.textEditBox.setVisible(true);
        this.textEditBox.setFocused(true);
        this.setFocused(this.textEditBox);
        this.textApplyBtn.visible = true;
        showToast("输入便签内容 (用 \\n 换行，支持 § 颜色，Enter 确认)");
    }

    private void enterAdjustLabelBoxMode(NodeGraph.LabelBox box) {
        this.adjustingStickyNote = null;
        this.adjustingLabelBox = box;
        this.activeAdjustHandle = -1;
        showToast("【调整模式】拖拽 8 个控制点缩放拉长，拖内部移动，点空白或按 Esc/Enter 完成");
    }

    private void enterAdjustStickyNoteMode(NodeGraph.StickyNote note) {
        this.adjustingLabelBox = null;
        this.adjustingStickyNote = note;
        this.activeAdjustHandle = -1;
        showToast("【调整模式】拖拽 8 个控制点缩放拉长，拖内部移动，点空白或按 Esc/Enter 完成");
    }

    private void exitAdjustMode(boolean showHint) {
        boolean wasActive = (adjustingLabelBox != null || adjustingStickyNote != null);
        this.adjustingLabelBox = null;
        this.adjustingStickyNote = null;
        this.activeAdjustHandle = -1;
        if (wasActive && showHint) {
            showToast("已完成框体大小调整");
        }
    }

    void commitTextEditIfOpen() {
        if (editingTextNode != null || editingModuleTitle || editingLabelBoxTitle || editingStickyNoteText) {
            commitTextEdit();
        }
    }

    private void commitTextEdit() {
        String val = textEditBox.getValue().trim();
        if (editingStickyNoteText && editingStickyNote != null) {
            pushUndoSnapshot();
            editingStickyNote.text = val.replace("\\n", "\n");
            if (editingModule == null) {
                syncGraphToServer();
            }
        } else if (editingLabelBoxTitle && editingLabelBox != null) {
            if (!val.isEmpty()) {
                pushUndoSnapshot();
                editingLabelBox.title = val;
            }
            if (editingModule == null) {
                syncGraphToServer();
            }
        } else if (editingModuleTitle && editingModule != null) {
            if (!val.isEmpty()) {
                editingModule.textParam = val;
            }
        } else if (editingTextNode != null) {
            pushUndoSnapshot();
            if (editingNumericParam) {
                applyNumericParamText(editingTextNode, val);
            } else if (editingItemIdText) {
                if (editingItemIdSlotB) {
                    editingTextNode.itemParamB = val;
                } else {
                    editingTextNode.itemParamA = val;
                }
            } else {
                String prevText = editingTextNode.textParam == null ? "" : editingTextNode.textParam.trim();
                editingTextNode.textParam = val;
                if (!val.equals(prevText) && (editingTextNode.type == NodeType.NET_DEVICE_READ
                        || editingTextNode.type == NodeType.NET_DEVICE_ACTUATE
                        || editingTextNode.type == NodeType.STOCK_READ
                        || editingTextNode.type == NodeType.STOCK_REQUEST
                        || editingTextNode.type == NodeType.TRAIN_STATUS)) {
                    String oldA = editingTextNode.itemParamA;
                    if (oldA != null && !oldA.isEmpty()
                            && !com.minecart.create_electronic_revolution.computer.graph.CreateFilterHelper.isFilterParam(oldA)
                            && !oldA.contains(":")) {
                        editingTextNode.itemParamA = "";
                    }
                }
            }
            if (editingModule == null) {
                syncGraphToServer();
            }
        }
        editingTextNode = null;
        editingModuleTitle = false;
        editingItemIdText = false;
        editingNumericParam = false;
        editingLabelBoxTitle = false;
        editingLabelBox = null;
        editingStickyNoteText = false;
        editingStickyNote = null;
        textEditBox.setVisible(false);
        textEditBox.setFocused(false);
        textApplyBtn.visible = false;
    }

    private void applyNumericParamText(GraphNode node, String raw) {
        if (raw == null || raw.isBlank()) return;
        String cleaned = raw.replace('，', ',').replace('~', ',').replace(' ', ',');
        String[] parts = cleaned.split(",+");
        try {
            if (node.type == NodeType.CONSTANT) {
                node.paramA = Double.parseDouble(parts[0].trim());
            } else if (node.type == NodeType.CLAMP || node.type == NodeType.HYSTERESIS || node.type == NodeType.PID) {
                if (parts.length >= 2) {
                    node.paramA = Double.parseDouble(parts[0].trim());
                    node.paramB = Double.parseDouble(parts[1].trim());
                } else if (parts.length == 1) {
                    node.paramB = Double.parseDouble(parts[0].trim());
                }
                if (node.type == NodeType.CLAMP && node.paramA > node.paramB) {
                    double tmp = node.paramA;
                    node.paramA = node.paramB;
                    node.paramB = tmp;
                }
            }
        } catch (NumberFormatException ignored) {
            showToast("数值格式无效");
        }
    }

    private void requestBindScannedDevice(WirelessNetworkManager.NetworkDeviceInfo dev) {
        ControlTerminalBlockEntity be = menu.getBlockEntity();
        if (be == null || dev == null) return;
        ModMessages.sendToServer(new TerminalActionPacket(
                be.getBlockPos(), TerminalActionPacket.Action.BIND_DEVICE, dev.pos()));
        String dn = dev.displayName();
        showToast("已请求接入: " + dn);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (selectedCategory == NodeType.Category.NETWORK && !projectTreeMode && editingModule == null) {
            ControlTerminalBlockEntity netBe = menu.getBlockEntity();
            if (netBe != null) {
                int sig = netBe.getNetworkDevices().hashCode();
                if (sig != lastNetworkDeviceSig) {
                    lastNetworkDeviceSig = sig;
                    rebuildPaletteButtons();
                }
            }
        }
        if (textEditBox != null) {
            textEditBox.tick();
        }
        groupManagerOverlay.tick();
        projectTreePanel.tick();
        if (statusToastTicks > 0) {
            statusToastTicks--;
        }
        ControlTerminalBlockEntity be = menu.getBlockEntity();
        if (be == null) {
            return;
        }
        if (editingModule == null && !draggingSelection && wiringFromNodeId < 0
                && editingTextNode == null && !editingModuleTitle && !projectTreeMode) {
            boolean lateInitialSync = (lastLocalSyncMs == 0L && !localGraph.hasAnyData() && be.getNodeGraph().hasAnyData());
            boolean postActionSync = (System.currentTimeMillis() - lastLocalSyncMs > 2500L)
                    && be.getNodeGraph().getNodeCount() != localGraph.getNodeCount()
                    && be.getNodeGraph().hasAnyData() && statusToastTicks > 40;
            if (lateInitialSync || postActionSync) {
                this.localGraph = be.getNodeGraph().copy();
                this.graphLoadedFromBe = true;
                selectedNodeIds.clear();
                rebuildPaletteButtons();
            }
        }

        syncPowerAndAutoBootButtons();
    }

    private int canvasLeft() { return this.leftPos + TOOL_STRIP_W + (sidebarHidden ? 2 : PALETTE_W + 2); }
    private int canvasTop() { return this.topPos + TOP_BAR_H + 2; }
    private int canvasRight() { return this.leftPos + fullW() - 4; }
    private int canvasBottom() { return this.topPos + fullH() - 17; }

    private boolean insideCanvas(double mx, double my) {
        return mx >= canvasLeft() && mx <= canvasRight() && my >= canvasTop() && my <= canvasBottom();
    }

    private double screenToWorldX(double sx) { return (sx - canvasLeft() - panX) / zoom; }
    private double screenToWorldY(double sy) { return (sy - canvasTop() - panY) / zoom; }

    int getNodeHeight(GraphNode node) {
        if (node.type == NodeType.OUTPUT_DISPLAY) {
            int rows = Math.max(2, node.getOutputCount());
            return HEADER_H + rows * PIN_ROW_H + FOOTER_H;
        }
        int rows = Math.max(node.getInputCount(), node.getOutputCount());
        int paramExtra = hasParamRow(node.type) ? nodeParamRowHeight(node.type) : 0;
        return HEADER_H + Math.max(1, rows) * PIN_ROW_H + paramExtra + FOOTER_H;
    }

    boolean hasParamRow(NodeType type) {
        return switch (type) {
            case CONSTANT, UI_BUTTON, UI_SWITCH, TEXT_CONST, VAR_GET, VAR_SET, COMPARE, CLAMP, MAP, HYSTERESIS,
                 DELAY, PULSE, CLOCK, SMOOTH, PID, CHANNEL_IN, CHANNEL_OUT, SPEAKER_BROADCAST, SPEAKER_VOLUME, SPEAKER_TRACK, AUDIO_PLAY_IMPORT, AUDIO_VOICE_CASSIE, BEACON_CONTROL,
                 DISPLAY_CONFIG, DISPLAY_WRITE, DISPLAY_BAR, DISPLAY_STATUS, DISPLAY_TEXT, DISPLAY_TITLE, DISPLAY_THEME, DISPLAY_CLEAR,
                 GFX_PIXEL, GFX_RECT, GFX_LINE, GFX_TEXT, GFX_IMAGE, CREATE_LINK_OUT, CREATE_LINK_IN,
                 ITEM_PARAM, ITEM_TAG_PARAM, STOCK_ITEM_COUNT,
                 NET_DEVICE_READ, NET_DEVICE_ACTUATE, STOCK_READ, STOCK_REQUEST, TRAIN_STATUS,
                 SUB_INPUT, SUB_OUTPUT, SUBGRAPH -> true;
            default -> false;
        };
    }

    int inputPinWorldX(GraphNode node) { return node.x; }
    int inputPinWorldY(GraphNode node, int pinIdx) { return node.y + HEADER_H + pinIdx * PIN_ROW_H + 7; }
    int outputPinWorldX(GraphNode node) { return node.x + NODE_W; }
    int outputPinWorldY(GraphNode node, int pinIdx) { return node.y + HEADER_H + pinIdx * PIN_ROW_H + 7; }

    boolean isPinFused(GraphNode node, int pinIdx) {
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
            CompoundTag beforeWire = target.toWorkingCanvasNbt();
            if (target.connect(wiringFromNodeId, wiringFromPin, bestNode.id, bestPin)) {
                undoDeque().push(beforeWire);
                while (undoDeque().size() > MAX_UNDO_STEPS) undoDeque().removeLast();
                redoDeque().clear();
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

    private List<int[]> buildWirePolyline(GraphWire wire, NodeGraph graph) { return TerminalWireGeometry.buildWirePolyline(this, wire, graph); }

    private static double distToSegment(double px, double py, double x1, double y1, double x2, double y2) { return TerminalWireGeometry.distToSegment(px, py, x1, y1, x2, y2); }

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
        if (problemsOverlay.mouseScrolledPanel(mouseX, mouseY, delta, this.leftPos + TOOL_STRIP_W + 2, this.topPos + this.imageHeight - 4, Math.min(340, this.imageWidth - TOOL_STRIP_W - 10))) {
            return true;
        }
        if (itemPickerOverlay.mouseScrolled(mouseX, mouseY, delta)) return true;
        if (itemPickerOverlay.isOpen()) return false; // 放行右侧滚动给 JEI/EMI 翻页
        if (groupManagerOverlay.mouseScrolled(delta)) {
            return true;
        }
        if (isAnyModalOpen()) {
            return true;
        }
        closeContextMenu();
        if (projectTreeMode && projectTreePanel.mouseScrolled(mouseX, mouseY, delta)) {
            return true;
        }
        if (!sidebarHidden && !projectTreeMode && insidePaletteList(mouseX, mouseY)) {
            double maxScroll = maxPaletteScroll();
            if (maxScroll > 0.0) {
                paletteScroll = Math.max(0.0, Math.min(maxScroll, paletteScroll - delta * 18.0));
                updatePaletteButtonPositions();
            }
            return true;
        }
        if (insideCanvas(mouseX, mouseY)) {
            double wx = screenToWorldX(mouseX);
            double wy = screenToWorldY(mouseY);
            List<GraphNode> allNodes = activeGraph().getNodes();
            for (int i = allNodes.size() - 1; i >= 0; i--) {
                GraphNode hn = allNodes.get(i);
                int nh = getNodeHeight(hn);
                if (wx >= hn.x && wx <= hn.x + NODE_W && wy >= hn.y && wy <= hn.y + nh) {
                    if (isItemSlotNode(hn.type)) {
                        java.util.List<String> items = com.minecart.create_electronic_revolution.computer.graph.CreateFilterHelper.splitMulti(hn.itemParamA);
                        if (items.size() > 4) {
                            int maxOff = items.size() - 4;
                            int cur = clampedItemScroll(hn.id, items.size());
                            int next = Math.max(0, Math.min(maxOff, cur + (delta > 0 ? -1 : 1)));
                            nodeItemScroll.put(hn.id, next);
                            return true;
                        }
                    }
                    break;
                }
            }
            float factor = delta > 0 ? 1.12F : 0.89F;
            zoom = Math.max(0.2F, Math.min(2.0F, zoom * factor));
            panX = mouseX - canvasLeft() - wx * zoom;
            panY = mouseY - canvasTop() - wy * zoom;
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // 0. 储存值超限弹窗最高优先级拦截
        if (storageWarningOpen) {
            int pw = 246, ph = 96;
            int px = (this.width - pw) / 2;
            int py = (this.height - ph) / 2;
            int bx = px + (pw - 76) / 2;
            int by = py + ph - 24;
            if (button == 0 && mouseX >= bx && mouseX <= bx + 76 && mouseY >= by && mouseY <= by + 18) {
                storageWarningOpen = false;
            }
            return true;
        }
        // 0.1 设备详情弹窗拦截
        if (inspectingDevice != null) {
            WirelessNetworkManager.NetworkDeviceInfo dev = inspectingDevice;
            int pw = 252, ph = 148;
            int px = (this.width - pw) / 2;
            int py = (this.height - ph) / 2;
            int by = py + ph - 24;
            int b1x = px + 10, b1w = 88;
            int b2x = b1x + b1w + 6, b2w = 78;
            int b3x = b2x + b2w + 6, b3w = 54;
            if (button == 0) {
                if (mouseX >= b1x && mouseX <= b1x + b1w && mouseY >= by && mouseY <= by + 18) {
                    String lbl = dev.displayName();
                    ClientDeviceLocator.locate(dev.pos(), lbl);
                    inspectingDevice = null;
                    onClose();
                    return true;
                }
                if (mouseX >= b2x && mouseX <= b2x + b2w && mouseY >= by && mouseY <= by + 18) {
                    NodeType targetType = "display_monitor".equals(dev.deviceType())
                            ? NodeType.DISPLAY_WRITE
                            : ("speaker".equals(dev.deviceType())
                                    ? NodeType.SPEAKER_BROADCAST
                                    : ("microphone".equals(dev.deviceType())
                                            ? NodeType.CHAT_READ
                                            : (dev.actuator() ? NodeType.NET_DEVICE_ACTUATE : NodeType.NET_DEVICE_READ)));
                    inspectingDevice = null;
                    spawnNetworkDeviceNode(targetType, dev);
                    return true;
                }
                if ((mouseX >= b3x && mouseX <= b3x + b3w && mouseY >= by && mouseY <= by + 18)
                        || mouseX < px || mouseX > px + pw || mouseY < py || mouseY > py + ph) {
                    inspectingDevice = null;
                    return true;
                }
            }
            return true;
        }

        // 0.3 右键拖拽分类标签调整分组排列顺序（未展开前 4 个位置固定）
        if (button == 1 && !projectTreeMode && !sidebarHidden) {
            for (int ci = 0; ci < categoryButtons.size(); ci++) {
                CreateStyleButton cb = categoryButtons.get(ci);
                if (cb.visible && cb.isMouseOver(mouseX, mouseY)) {
                    rightDraggingCatIdx = ci;
                    return true;
                }
            }
        }

        // 0.5 左下角类 IDEA 错误栏图标与面板拦截
        int probBtnX = this.leftPos + 2;
        int probBtnY = this.topPos + this.imageHeight - 20;
        if (button == 0 && problemsOverlay.hitIconButton(mouseX, mouseY, probBtnX, probBtnY)) {
            problemsOverlay.toggle();
            return true;
        }
        int probPanelX = this.leftPos + TOOL_STRIP_W + 2;
        int probPanelW = Math.min(340, this.imageWidth - TOOL_STRIP_W - 10);
        int probHitNode = problemsOverlay.mouseClickedPanel(mouseX, mouseY, probPanelX, probBtnY + 16, probPanelW);
        if (probHitNode != -2) {
            if (probHitNode >= 0) {
                GraphNode targetNode = activeGraph().getNode(probHitNode);
                if (targetNode != null) {
                    selectedNodeIds.clear();
                    selectedNodeIds.add(targetNode.id);
                    panX = (canvasRight() - canvasLeft()) / 2.0 - (targetNode.x + NODE_W / 2.0) * zoom;
                    panY = (canvasBottom() - canvasTop()) / 2.0 - (targetNode.y + getNodeHeight(targetNode) / 2.0) * zoom;
                }
            }
            return true;
        }

        // 0.8 Z 功能按键：画布内快速节点互换 / Z+左键重连输入线头 / Z+右键断开为灰色悬空线
        if (isZKeyDown() && insideCanvas(mouseX, mouseY) && !isAnyModalOpen()) {
            double wx = screenToWorldX(mouseX);
            double wy = screenToWorldY(mouseY);
            NodeGraph target = activeGraph();
            if (button == 0) {
                // 优先检测是否按住 Z+左键抓住了输入端线头或灰色悬空线端点
                GraphWire grabbed = findInputTipOrDanglingWire(target, wx, wy);
                if (grabbed != null) {
                    zDraggingWire = grabbed;
                    zOrigFromNodeId = grabbed.fromNodeId;
                    zOrigFromPin = grabbed.fromPin;
                    zOrigToNodeId = grabbed.toNodeId;
                    zOrigToPin = grabbed.toPin;
                    zOrigDisconnected = grabbed.disconnected;
                    zOrigDisconnectedFrom = grabbed.disconnectedFrom;
                    zOrigFreeX = grabbed.freeX;
                    zOrigFreeY = grabbed.freeY;
                    return true;
                }
                // 否则检测是否点击了节点 -> 高兼容快速替换（支持跨类型自动按连接匹配接口）
                GraphNode hitNode = findNodeAtWorld(target, wx, wy);
                if (hitNode != null) {
                    if (zSwapFirstNodeId < 0 || target.getNode(zSwapFirstNodeId) == null) {
                        zSwapFirstNodeId = hitNode.id;
                        clearPendingReplaceConfirm();
                        selectedNodeIds.clear();
                        selectedNodeIds.add(hitNode.id);
                        showToast("已选中替换节点 #" + hitNode.id + "，继续按住 Z 点击要替换的目标节点");
                        return true;
                    } else if (zSwapFirstNodeId == hitNode.id) {
                        zSwapFirstNodeId = -1;
                        clearPendingReplaceConfirm();
                        showToast("已取消节点替换选择");
                        return true;
                    } else {
                        GraphNode first = target.getNode(zSwapFirstNodeId);
                        if (first != null) {
                            handleNodeReplace(target, first, hitNode, false);
                        } else {
                            zSwapFirstNodeId = -1;
                            clearPendingReplaceConfirm();
                        }
                        return true;
                    }
                }
            } else if (button == 1) {
                // 按住 Z+右键：将连接中的线变为灰色未连接悬空线（无小方块）
                GraphWire hitWire = findConnectedWireAtInputOrBody(target, wx, wy);
                if (hitWire != null) {
                    pushUndoSnapshot();
                    hitWire.disconnected = true;
                    hitWire.disconnectedFrom = false;
                    hitWire.freeX = (int) Math.round(wx) - 10;
                    hitWire.freeY = (int) Math.round(wy);
                    lastWireCacheSig = Long.MIN_VALUE;
                    if (editingModule == null) syncGraphToServer();
                    showToast("已断开为未连接灰线（按住 Z+左键可拖回其他输入端）");
                    return true;
                }
            }
        }

        // 0.85 X 功能按键：与 Z 替换一致，但替换完成后会删除被替换的目标节点
        if (isXKeyDown() && insideCanvas(mouseX, mouseY) && !isAnyModalOpen() && button == 0) {
            double wx = screenToWorldX(mouseX);
            double wy = screenToWorldY(mouseY);
            NodeGraph target = activeGraph();
            GraphNode hitNode = findNodeAtWorld(target, wx, wy);
            if (hitNode != null) {
                if (xReplaceFirstNodeId < 0 || target.getNode(xReplaceFirstNodeId) == null) {
                    xReplaceFirstNodeId = hitNode.id;
                    clearPendingReplaceConfirm();
                    selectedNodeIds.clear();
                    selectedNodeIds.add(hitNode.id);
                    showToast("已选中替换节点 #" + hitNode.id + "，继续按住 X 点击要替换的目标节点（将删除目标）");
                    return true;
                } else if (xReplaceFirstNodeId == hitNode.id) {
                    xReplaceFirstNodeId = -1;
                    clearPendingReplaceConfirm();
                    showToast("已取消节点替换选择");
                    return true;
                } else {
                    GraphNode first = target.getNode(xReplaceFirstNodeId);
                    if (first != null) {
                        handleNodeReplace(target, first, hitNode, true);
                    } else {
                        xReplaceFirstNodeId = -1;
                        clearPendingReplaceConfirm();
                    }
                    return true;
                }
            }
        }

        // 浮层按优先级依次拦截点击
        if (scopeConfirmOverlay.mouseClicked(mouseX, mouseY, button)) return true;
        if (nodeHelpOverlay.mouseClicked(mouseX, mouseY, button)) return true;
        if (itemPickerOverlay.mouseClicked(this.minecraft, mouseX, mouseY, button)) {
            syncJeiBounds();
            return true;
        }
        if (itemPickerOverlay.isOpen()) return false; // 放行右侧点击给 JEI/EMI 列表与搜索框
        if (groupManagerOverlay.mouseClicked(mouseX, mouseY, button)) return true;
        if (settingsOverlay.mouseClicked(mouseX, mouseY, button)) return true;
        if (contextMenuOverlay.mouseClicked(mouseX, mouseY, button)) return true;

        // 最左侧类 IDEA 竖条：[节点] | [结构]
        if (button == 0 && mouseX >= this.leftPos + 2 && mouseX <= this.leftPos + TOOL_STRIP_W
                && mouseY >= this.topPos + TOP_BAR_H + 4 && mouseY <= this.topPos + TOP_BAR_H + 94) {
            int relY = (int) (mouseY - (this.topPos + TOP_BAR_H + 4));
            if (relY < 44) {
                setLeftSidebarMode(false);
                return true;
            } else if (relY >= 46 && relY < 90) {
                setLeftSidebarMode(true);
                return true;
            }
        }

        if (!sidebarHidden && projectTreeMode && projectTreePanel.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        projectTreePanel.setFocused(false);

        if (globalSearchOpen && !globalSearchHits.isEmpty()) {
            int dx = globalDropX();
            int dy = globalDropY();
            int dw = globalDropW();
            int dh = globalSearchHits.size() * 15 + 4;
            if (button == 0 && mouseX >= dx && mouseX <= dx + dw && mouseY >= dy && mouseY <= dy + dh) {
                int idx = (int) ((mouseY - dy - 2) / 15);
                if (idx >= 0 && idx < globalSearchHits.size()) {
                    globalSearchHits.get(idx).action().run();
                    return true;
                }
            }
            boolean inTopSearch = (globalSearchBox != null && globalSearchBox.isMouseOver(mouseX, mouseY))
                    || (globalSearchTypeBtn != null && globalSearchTypeBtn.isMouseOver(mouseX, mouseY));
            if (!inTopSearch) {
                globalSearchOpen = false;
            }
        }

        if (!sidebarHidden && !projectTreeMode && insidePaletteList(mouseX, mouseY)) {
            if (button == 1) {
                openPaletteContextMenu((int) mouseX, (int) mouseY);
                return true;
            }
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

        // 左侧栏右边缘折叠/展开开关
        if (button == 0 && !isAnyModalOpen() && !globalSearchOpen && !contextMenuOverlay.isOpen()) {
            int stx = sidebarToggleX();
            int sty = sidebarToggleY();
            if (mouseX >= stx && mouseX <= stx + SIDEBAR_TOGGLE_W && mouseY >= sty && mouseY <= sty + SIDEBAR_TOGGLE_H) {
                toggleSidebarHidden();
                return true;
            }
        }
        // 类画图软件 8 控制点调整模式：优先拦截画布内点击
        if ((adjustingLabelBox != null || adjustingStickyNote != null) && insideCanvas(mouseX, mouseY)) {
            if (button == 0) {
                double awx = screenToWorldX(mouseX);
                double awy = screenToWorldY(mouseY);
                int bx = adjustingLabelBox != null ? adjustingLabelBox.x : adjustingStickyNote.x;
                int by = adjustingLabelBox != null ? adjustingLabelBox.y : adjustingStickyNote.y;
                int bw = adjustingLabelBox != null ? adjustingLabelBox.w : adjustingStickyNote.w;
                int bh = adjustingLabelBox != null ? adjustingLabelBox.h : adjustingStickyNote.h;
                int handle = hitTestAdjustHandle(bx, by, bw, bh, awx, awy);
                if (handle >= 0) {
                    activeAdjustHandle = handle;
                    dragStartWorldX = awx;
                    dragStartWorldY = awy;
                    adjustStartX = bx;
                    adjustStartY = by;
                    adjustStartW = bw;
                    adjustStartH = bh;
                    pendingDragUndoSnapshot = activeGraph().toWorkingCanvasNbt();
                    return true;
                }
                if (awx >= bx && awx <= bx + bw && awy >= by && awy <= by + bh) {
                    activeAdjustHandle = 8; // 拖拽内部平移
                    dragStartWorldX = awx;
                    dragStartWorldY = awy;
                    adjustStartX = bx;
                    adjustStartY = by;
                    adjustStartW = bw;
                    adjustStartH = bh;
                    pendingDragUndoSnapshot = activeGraph().toWorkingCanvasNbt();
                    return true;
                }
                // 点击外部空白退出调整模式
                exitAdjustMode(true);
                return true;
            } else if (button == 1) {
                exitAdjustMode(true);
                return true;
            }
        }

        // 新建标签框拖拉模式：按住左键画矩形
        if (placingLabelBox && insideCanvas(mouseX, mouseY)) {
            if (button == 0) {
                draggingNewLabelBox = true;
                newLabelStartWX = screenToWorldX(mouseX);
                newLabelStartWY = screenToWorldY(mouseY);
                newLabelCurWX = newLabelStartWX;
                newLabelCurWY = newLabelStartWY;
                return true;
            } else if (button == 1) {
                placingLabelBox = false;
                draggingNewLabelBox = false;
                showToast("已取消新建标签框");
                return true;
            }
        }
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
                pushUndoSnapshot();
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
                // 3. 显示节点右上角 + / - 添加/减少输出引脚
                if (button == 0 && !Screen.hasControlDown() && node.type == NodeType.OUTPUT_DISPLAY && wy <= ny + HEADER_H) {
                    if (wx >= nx + NODE_W - 23 && wx < nx + NODE_W - 14) {
                        int cur = node.getDisplayChannelCount();
                        if (cur < 6) {
                            node.paramA = cur + 1;
                            if (editingModule == null) syncGraphToServer();
                        }
                        return true;
                    }
                    int cur = node.getDisplayChannelCount();
                    if (cur > 0 && wx >= nx + NODE_W - 32 && wx < nx + NODE_W - 23) {
                        int next = cur - 1;
                        node.paramA = next;
                        target.getWires().removeIf(w -> w.fromNodeId == node.id && w.fromPin >= next);
                        if (editingModule == null) syncGraphToServer();
                        return true;
                    }
                }

                // 3a. 问号帮助按钮 -> 打开图文详细介绍弹窗
                if (button == 0 && !Screen.hasControlDown() && node.type != NodeType.OUTPUT_DISPLAY
                        && wx >= nx + NODE_W - 24 && wx < nx + NODE_W - 14 && wy <= ny + HEADER_H) {
                    nodeHelpOverlay.open(node);
                    return true;
                }

                // 3b. 删除按钮
                if (button == 0 && !Screen.hasControlDown() && wx >= nx + NODE_W - 14 && wy <= ny + HEADER_H) {
                    pushUndoSnapshot();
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

                // 4b. 右键节点内单个物品图标 -> 直接移除该物品
                if (button == 1) {
                    int hitSlot = findInlineItemSlotAt(node, wx, wy);
                    if (hitSlot >= 0) {
                        java.util.List<String> items = new ArrayList<>(com.minecart.create_electronic_revolution.computer.graph.CreateFilterHelper.splitMulti(node.itemParamA));
                        if (hitSlot < items.size()) {
                            pushUndoSnapshot();
                            items.remove(hitSlot);
                            node.itemParamA = com.minecart.create_electronic_revolution.computer.graph.CreateFilterHelper.joinMulti(items);
                            if (editingModule == null) syncGraphToServer();
                            showToast("已移除物品");
                        }
                        return true;
                    }
                }

                // 5. 参数行点击
                if (button == 0 && hasParamRow(node.type)) {
                    int rows = Math.max(1, Math.max(node.getInputCount(), node.getOutputCount()));
                    int paramY = ny + HEADER_H + rows * PIN_ROW_H;
                    int pRowH = nodeParamRowHeight(node.type);
                    if (wy >= paramY && wy <= paramY + pRowH) {
                        handleNodeParamClick(node, wx - nx);
                        return true;
                    }
                }
                // 5b. 仓储节点底栏点击名称区域 -> 修改设备名称
                if (button == 0 && (node.type == NodeType.STOCK_READ || node.type == NodeType.STOCK_REQUEST || node.type == NodeType.STOCK_ITEM_COUNT)) {
                    int footY = ny + nh - FOOTER_H;
                    if (wy >= footY && wy <= ny + nh) {
                        beginTextEdit(node);
                        showToast("输入仓储连接器名称/ID");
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

        // 便签左键交互：双击编辑内容，单击拖拽移动
        if (button == 0 && !Screen.hasControlDown()) {
            NodeGraph.StickyNote hitNote = findStickyNoteAt(target, wx, wy);
            if (hitNote != null) {
                // 右上角图钉固定按钮（点击切换固定状态）
                if (wx >= hitNote.x + hitNote.w - 13 && wy <= hitNote.y + 12) {
                    hitNote.pinned = !hitNote.pinned;
                    syncGraphToServer();
                    showToast(hitNote.pinned ? "便签已固定（取消固定后可移动）" : "便签已取消固定");
                    return true;
                }
                long now = System.currentTimeMillis();
                if (lastStickyClickId == hitNote.id && (now - lastStickyClickMs) <= 360L) {
                    lastStickyClickId = -1;
                    beginStickyNoteEdit(hitNote);
                    return true;
                }
                lastStickyClickId = hitNote.id;
                lastStickyClickMs = now;
                if (hitNote.pinned) {
                    return true;
                }
                draggingStickyNote = hitNote;
                dragStartWorldX = wx;
                dragStartWorldY = wy;
                dragNoteStartX = hitNote.x;
                dragNoteStartY = hitNote.y;
                pendingDragUndoSnapshot = target.toWorkingCanvasNbt();
                return true;
            }
        }

        // 标签框右下角缩放手柄 / 标题栏左键拖拽
        if (button == 0 && !Screen.hasControlDown()) {
            NodeGraph.LabelBox hitLabel = findLabelBoxAt(target, wx, wy);
            if (hitLabel != null) {
                // 右上角图钉固定按钮（点击切换固定状态）
                if (wx >= hitLabel.x + hitLabel.w - 14 && wy <= hitLabel.y + 14) {
                    hitLabel.pinned = !hitLabel.pinned;
                    syncGraphToServer();
                    showToast(hitLabel.pinned ? "标签框已固定（取消固定后可移动）" : "标签框已取消固定");
                    return true;
                }
                if (hitLabel.pinned) {
                    return false;
                }
                boolean onResizeHandle = wx >= hitLabel.x + hitLabel.w - 12 && wy >= hitLabel.y + hitLabel.h - 12;
                if (onResizeHandle) {
                    resizingLabelBox = hitLabel;
                    dragStartWorldX = wx;
                    dragStartWorldY = wy;
                    resizeLabelStartW = hitLabel.w;
                    resizeLabelStartH = hitLabel.h;
                    pendingDragUndoSnapshot = target.toWorkingCanvasNbt();
                    return true;
                }
                if (wy <= hitLabel.y + 14) {
                    draggingLabelBox = hitLabel;
                    dragStartWorldX = wx;
                    dragStartWorldY = wy;
                    dragLabelStartX = hitLabel.x;
                    dragLabelStartY = hitLabel.y;
                    pendingDragUndoSnapshot = target.toWorkingCanvasNbt();
                    return true;
                }
            }
        }

        // 空白画布右键：记录以便短按弹出右键菜单、长拖执行框选或平移
        if (button == 1) {
            rightPressPendingMenu = true;
            rightPressStartX = mouseX;
            rightPressStartY = mouseY;
            rightPressNodeId = -1;
            NodeGraph.StickyNote hitNote = findStickyNoteAt(target, wx, wy);
            rightPressStickyNoteId = hitNote != null ? hitNote.id : -1;
            NodeGraph.LabelBox hitLabel = findLabelBoxAt(target, wx, wy);
            rightPressLabelBoxId = hitLabel != null ? hitLabel.id : -1;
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
        pendingDragUndoSnapshot = target.toWorkingCanvasNbt();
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
                if (localX < NODE_W * 0.30) {
                    node.paramA -= step;
                    if (editingModule == null) syncGraphToServer();
                } else if (localX > NODE_W * 0.70) {
                    node.paramA += step;
                    if (editingModule == null) syncGraphToServer();
                } else {
                    beginNumericParamEdit(node);
                }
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
            case CLAMP, HYSTERESIS, PID -> beginNumericParamEdit(node);
            case OUTPUT_DISPLAY -> {
                int cur = node.getDisplayChannelCount();
                int next = Math.max(1, Math.min(6, cur + ((localX < NODE_W / 2.0) ? -1 : 1)));
                if (next != cur) {
                    node.paramA = next;
                    NodeGraph target = activeGraph();
                    target.getWires().removeIf(w ->
                            (w.toNodeId == node.id && w.toPin >= next)
                                    || (w.fromNodeId == node.id && w.fromPin >= next));
                    if (editingModule == null) syncGraphToServer();
                }
            }
            case CREATE_LINK_OUT, CREATE_LINK_IN -> {
                itemPickerOverlay.open(node, localX >= NODE_W / 2.0);
                syncJeiBounds();
                closeContextMenu();
            }
            case ITEM_PARAM -> {
                itemPickerOverlay.open(node, false);
                syncJeiBounds();
                closeContextMenu();
            }
            case ITEM_TAG_PARAM -> {
                beginItemIdTextEdit(node, false);
                showToast("输入物品标签，例如 #forge:ingots/iron");
            }
            case STOCK_READ, STOCK_REQUEST, STOCK_ITEM_COUNT -> {
                itemPickerOverlay.open(node, false);
                syncJeiBounds();
                closeContextMenu();
            }
            case SPEAKER_BROADCAST -> { if (this.minecraft != null) this.minecraft.setScreen(new SpeakerNodeConfigScreen(this, node, this::syncGraphToServer)); }
            case AUDIO_VOICE_CASSIE -> { if (this.minecraft != null) this.minecraft.setScreen(new CassieNodeConfigScreen(this, node, this::syncGraphToServer)); }
            case DISPLAY_CONFIG -> { if (this.minecraft != null) this.minecraft.setScreen(DisplayMonitorScreen.forComputerNode(this, node, this::syncGraphToServer)); }
            case UI_BUTTON, UI_SWITCH -> {
                node.paramA = (node.paramA > 0.5) ? 0.0 : 1.0;
                if (editingModule == null) syncGraphToServer();
            }
            case TEXT_CONST, CHANNEL_IN, CHANNEL_OUT, SPEAKER_VOLUME, SPEAKER_TRACK, AUDIO_PLAY_IMPORT, BEACON_CONTROL, DISPLAY_WRITE, DISPLAY_BAR, DISPLAY_STATUS, DISPLAY_TEXT, DISPLAY_TITLE, DISPLAY_THEME, DISPLAY_CLEAR, GFX_PIXEL, GFX_RECT, GFX_LINE, GFX_TEXT, GFX_IMAGE, NET_DEVICE_READ, NET_DEVICE_ACTUATE, TRAIN_STATUS, VAR_GET, VAR_SET, SUB_INPUT, SUB_OUTPUT, SUBGRAPH -> beginTextEdit(node);
            default -> {
            }
        }
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (groupManagerOverlay.mouseDragged(mouseX, mouseY, button)) return true;
        if (isAnyModalOpen()) {
            return true;
        }
        if (button == 1 && rightPressPendingMenu
                && Math.hypot(mouseX - rightPressStartX, mouseY - rightPressStartY) > 4.0) {
            rightPressPendingMenu = false;
        }
        if (activeAdjustHandle >= 0 && button == 0 && (adjustingLabelBox != null || adjustingStickyNote != null)) {
            int dx = (int) Math.round(screenToWorldX(mouseX) - dragStartWorldX);
            int dy = (int) Math.round(screenToWorldY(mouseY) - dragStartWorldY);
            int nx = adjustStartX, ny = adjustStartY, nw = adjustStartW, nh = adjustStartH;
            int minW = 80, minH = 50;
            if (activeAdjustHandle == 8) {
                nx = adjustStartX + dx;
                ny = adjustStartY + dy;
            } else {
                // 左右方向：0=NW, 6=SW, 7=W 移动左边；2=NE, 3=E, 4=SE 移动右边
                if (activeAdjustHandle == 0 || activeAdjustHandle == 6 || activeAdjustHandle == 7) {
                    int maxDx = adjustStartW - minW;
                    int clampedDx = Math.min(dx, maxDx);
                    nx = adjustStartX + clampedDx;
                    nw = adjustStartW - clampedDx;
                } else if (activeAdjustHandle == 2 || activeAdjustHandle == 3 || activeAdjustHandle == 4) {
                    nw = Math.max(minW, adjustStartW + dx);
                }
                // 上下方向：0=NW, 1=N, 2=NE 移动顶边；4=SE, 5=S, 6=SW 移动底边
                if (activeAdjustHandle == 0 || activeAdjustHandle == 1 || activeAdjustHandle == 2) {
                    int maxDy = adjustStartH - minH;
                    int clampedDy = Math.min(dy, maxDy);
                    ny = adjustStartY + clampedDy;
                    nh = adjustStartH - clampedDy;
                } else if (activeAdjustHandle == 4 || activeAdjustHandle == 5 || activeAdjustHandle == 6) {
                    nh = Math.max(minH, adjustStartH + dy);
                }
            }
            if (adjustingLabelBox != null) {
                adjustingLabelBox.x = nx;
                adjustingLabelBox.y = ny;
                adjustingLabelBox.w = nw;
                adjustingLabelBox.h = nh;
            } else if (adjustingStickyNote != null) {
                adjustingStickyNote.x = nx;
                adjustingStickyNote.y = ny;
                adjustingStickyNote.w = nw;
                adjustingStickyNote.h = nh;
            }
            return true;
        }
        if (draggingStickyNote != null && button == 0) {
            draggingStickyNote.x = dragNoteStartX + (int) Math.round(screenToWorldX(mouseX) - dragStartWorldX);
            draggingStickyNote.y = dragNoteStartY + (int) Math.round(screenToWorldY(mouseY) - dragStartWorldY);
            return true;
        }
        if (draggingNewLabelBox && button == 0) {
            newLabelCurWX = screenToWorldX(mouseX);
            newLabelCurWY = screenToWorldY(mouseY);
            return true;
        }
        if (resizingLabelBox != null && button == 0) {
            resizingLabelBox.w = Math.max(80, resizeLabelStartW + (int) Math.round(screenToWorldX(mouseX) - dragStartWorldX));
            resizingLabelBox.h = Math.max(50, resizeLabelStartH + (int) Math.round(screenToWorldY(mouseY) - dragStartWorldY));
            return true;
        }
        if (draggingLabelBox != null && button == 0) {
            draggingLabelBox.x = dragLabelStartX + (int) Math.round(screenToWorldX(mouseX) - dragStartWorldX);
            draggingLabelBox.y = dragLabelStartY + (int) Math.round(screenToWorldY(mouseY) - dragStartWorldY);
            return true;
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
                    int stepDx = nx - sn.x;
                    int stepDy = ny - sn.y;
                    sn.x = nx;
                    sn.y = ny;
                    if (sn.type == NodeType.BUS_HUB && (stepDx != 0 || stepDy != 0)) {
                        TerminalHubAndCommentHelper.moveSnappedChildrenWithHub(target, sn, stepDx, stepDy);
                    }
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
        if (groupManagerOverlay.mouseReleased(mouseX, mouseY, button)) return true;
        if (button == 1 && rightDraggingCatIdx >= 0) {
            int fromIdx = rightDraggingCatIdx;
            rightDraggingCatIdx = -1;
            for (int ci = 0; ci < categoryButtons.size(); ci++) {
                CreateStyleButton cb = categoryButtons.get(ci);
                if (cb.visible && cb.isMouseOver(mouseX, mouseY) && ci != fromIdx && fromIdx < categoryOrder.size() && ci < categoryOrder.size()) {
                    NodeType.Category moved = categoryOrder.remove(fromIdx);
                    categoryOrder.add(ci, moved);
                    saveCategoryOrder();
                    for (int k = 0; k < categoryButtons.size() && k < categoryOrder.size(); k++) {
                        categoryButtons.get(k).setMessage(Component.translatable(categoryOrder.get(k).getTranslationKey()));
                    }
                    updateCategorySelection();
                    showToast("已调整节点分类顺序");
                    return true;
                }
            }
            return true;
        }
        if (button == 0 && draggingSelection && !selectedNodeIds.isEmpty()) {
            boolean snappedAny = false;
            for (int nid : selectedNodeIds) {
                GraphNode dn = activeGraph().getNode(nid);
                if (dn != null && TerminalHubAndCommentHelper.trySnapAndAutoWire(activeGraph(), dn)) {
                    snappedAny = true;
                }
            }
            if (snappedAny) {
                syncGraphToServer();
                showToast("已自动吸附至集线器并建立端口连线");
            }
        }
        this.setDragging(false);
        if (zDraggingWire != null && button == 0) {
            NodeGraph target = activeGraph();
            double wx = screenToWorldX(mouseX);
            double wy = screenToWorldY(mouseY);
            boolean transferred = false;
            if (zOrigDisconnectedFrom) {
                for (GraphNode node : target.getNodes()) {
                    if (node.id == zDraggingWire.toNodeId) continue;
                    int outCount = node.getOutputCount();
                    int px = outputPinWorldX(node);
                    for (int pin = 0; pin < outCount; pin++) {
                        int py = outputPinWorldY(node, pin);
                        if (Math.hypot(wx - px, wy - py) <= (PIN_HIT_RADIUS + 4) / zoom) {
                            pushUndoSnapshot();
                            zDraggingWire.fromNodeId = node.id;
                            zDraggingWire.fromPin = pin;
                            zDraggingWire.disconnected = false;
                            zDraggingWire.disconnectedFrom = false;
                            if (target.compileTopologicalOrder() == null) {
                                zDraggingWire.fromNodeId = zOrigFromNodeId;
                                zDraggingWire.fromPin = zOrigFromPin;
                                zDraggingWire.disconnected = zOrigDisconnected;
                                zDraggingWire.disconnectedFrom = zOrigDisconnectedFrom;
                                zDraggingWire.freeX = zOrigFreeX;
                                zDraggingWire.freeY = zOrigFreeY;
                                showToast("目标连线会形成闭环，已保持原连接");
                            } else {
                                transferred = true;
                                if (editingModule == null) syncGraphToServer();
                                showToast("已重新连接到新输出端");
                            }
                            break;
                        }
                    }
                    if (transferred) break;
                }
            } else {
                for (GraphNode node : target.getNodes()) {
                    if (node.id == zDraggingWire.fromNodeId) continue;
                    int inCount = node.getInputCount();
                    int px = inputPinWorldX(node);
                    for (int pin = 0; pin < inCount; pin++) {
                        int py = inputPinWorldY(node, pin);
                        if (Math.hypot(wx - px, wy - py) <= (PIN_HIT_RADIUS + 4) / zoom) {
                            pushUndoSnapshot();
                            // 移除该输入口原有的其他连线
                            final int tId = node.id, tPin = pin;
                            final GraphWire curW = zDraggingWire;
                            target.getWires().removeIf(w -> w != curW && !w.disconnected && w.toNodeId == tId && w.toPin == tPin);
                            zDraggingWire.toNodeId = tId;
                            zDraggingWire.toPin = tPin;
                            zDraggingWire.disconnected = false;
                            zDraggingWire.disconnectedFrom = false;
                            if (target.compileTopologicalOrder() == null) {
                                // 成环则还原
                                zDraggingWire.toNodeId = zOrigToNodeId;
                                zDraggingWire.toPin = zOrigToPin;
                                zDraggingWire.disconnected = zOrigDisconnected;
                                zDraggingWire.disconnectedFrom = zOrigDisconnectedFrom;
                                zDraggingWire.freeX = zOrigFreeX;
                                zDraggingWire.freeY = zOrigFreeY;
                                showToast("目标连线会形成闭环，已保持原连接");
                            } else {
                                transferred = true;
                                if (editingModule == null) syncGraphToServer();
                                showToast("已重新连接到新输入端");
                            }
                            break;
                        }
                    }
                    if (transferred) break;
                }
            }
            if (!transferred) {
                zDraggingWire.fromNodeId = zOrigFromNodeId;
                zDraggingWire.fromPin = zOrigFromPin;
                zDraggingWire.toNodeId = zOrigToNodeId;
                zDraggingWire.toPin = zOrigToPin;
                zDraggingWire.disconnected = zOrigDisconnected;
                zDraggingWire.disconnectedFrom = zOrigDisconnectedFrom;
                zDraggingWire.freeX = zOrigFreeX;
                zDraggingWire.freeY = zOrigFreeY;
                showToast(zOrigDisconnectedFrom ? "未连接到其他输出端，保持原连接不变" : "未连接到其他输入端，保持原连接不变");
            }
            zDraggingWire = null;
            lastWireCacheSig = Long.MIN_VALUE;
            return true;
        }
        if (activeAdjustHandle >= 0 && button == 0) {
            int cx = adjustingLabelBox != null ? adjustingLabelBox.x : (adjustingStickyNote != null ? adjustingStickyNote.x : adjustStartX);
            int cy = adjustingLabelBox != null ? adjustingLabelBox.y : (adjustingStickyNote != null ? adjustingStickyNote.y : adjustStartY);
            int cw = adjustingLabelBox != null ? adjustingLabelBox.w : (adjustingStickyNote != null ? adjustingStickyNote.w : adjustStartW);
            int ch = adjustingLabelBox != null ? adjustingLabelBox.h : (adjustingStickyNote != null ? adjustingStickyNote.h : adjustStartH);
            if ((cx != adjustStartX || cy != adjustStartY || cw != adjustStartW || ch != adjustStartH) && pendingDragUndoSnapshot != null) {
                undoDeque().push(pendingDragUndoSnapshot);
                while (undoDeque().size() > MAX_UNDO_STEPS) undoDeque().removeLast();
                redoDeque().clear();
            }
            pendingDragUndoSnapshot = null;
            activeAdjustHandle = -1;
            if (editingModule == null) syncGraphToServer();
            return true;
        }
        if (draggingStickyNote != null && button == 0) {
            if ((draggingStickyNote.x != dragNoteStartX || draggingStickyNote.y != dragNoteStartY) && pendingDragUndoSnapshot != null) {
                undoDeque().push(pendingDragUndoSnapshot);
                while (undoDeque().size() > MAX_UNDO_STEPS) undoDeque().removeLast();
                redoDeque().clear();
            }
            pendingDragUndoSnapshot = null;
            draggingStickyNote = null;
            if (editingModule == null) syncGraphToServer();
            return true;
        }
        if (draggingNewLabelBox && button == 0) {
            draggingNewLabelBox = false;
            placingLabelBox = false;
            int bx = (int) Math.round(Math.min(newLabelStartWX, newLabelCurWX));
            int by = (int) Math.round(Math.min(newLabelStartWY, newLabelCurWY));
            int bw = Math.max(80, (int) Math.round(Math.abs(newLabelCurWX - newLabelStartWX)));
            int bh = Math.max(50, (int) Math.round(Math.abs(newLabelCurWY - newLabelStartWY)));
            pushUndoSnapshot();
            NodeGraph.LabelBox created = activeGraph().addLabelBox(bx, by, bw, bh, "§e标签分组", LABEL_BOX_COLORS[0]);
            if (editingModule == null) syncGraphToServer();
            beginLabelBoxTitleEdit(created);
            return true;
        }
        if (resizingLabelBox != null && button == 0) {
            if ((resizingLabelBox.w != resizeLabelStartW || resizingLabelBox.h != resizeLabelStartH) && pendingDragUndoSnapshot != null) {
                undoDeque().push(pendingDragUndoSnapshot);
                while (undoDeque().size() > MAX_UNDO_STEPS) undoDeque().removeLast();
                redoDeque().clear();
            }
            pendingDragUndoSnapshot = null;
            resizingLabelBox = null;
            if (editingModule == null) syncGraphToServer();
            return true;
        }
        if (draggingLabelBox != null && button == 0) {
            if ((draggingLabelBox.x != dragLabelStartX || draggingLabelBox.y != dragLabelStartY) && pendingDragUndoSnapshot != null) {
                undoDeque().push(pendingDragUndoSnapshot);
                while (undoDeque().size() > MAX_UNDO_STEPS) undoDeque().removeLast();
                redoDeque().clear();
            }
            pendingDragUndoSnapshot = null;
            draggingLabelBox = null;
            if (editingModule == null) syncGraphToServer();
            return true;
        }
        if (draggingWaypointWire != null && button == 0) {
            draggingWaypointWire = null;
            draggingWaypointIndex = -1;
            if (editingModule == null) syncGraphToServer();
            return true;
        }
        if (draggingSelection && button == 0) {
            draggingSelection = false;
            boolean moved = false;
            NodeGraph dragTarget = activeGraph();
            for (Map.Entry<Integer, int[]> e : dragInitialPos.entrySet()) {
                GraphNode dn = dragTarget.getNode(e.getKey());
                if (dn != null && (dn.x != e.getValue()[0] || dn.y != e.getValue()[1])) {
                    moved = true;
                    break;
                }
            }
            if (moved && pendingDragUndoSnapshot != null) {
                undoDeque().push(pendingDragUndoSnapshot);
                while (undoDeque().size() > MAX_UNDO_STEPS) undoDeque().removeLast();
                redoDeque().clear();
            }
            pendingDragUndoSnapshot = null;
            dragInitialPos.clear();
            tryFuseConstantOnDrop(dragTarget);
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
        if (inspectingDevice != null) {
            if (keyCode == 256) {
                inspectingDevice = null;
            }
            return true;
        }
        if (scopeConfirmOverlay.keyPressed(keyCode)) return true;
        if (nodeHelpOverlay.keyPressed(keyCode)) return true;
        if ((adjustingLabelBox != null || adjustingStickyNote != null) && (keyCode == 256 || keyCode == 257 || keyCode == 335)) {
            exitAdjustMode(true);
            return true;
        }
        if (placingLabelBox && keyCode == 256) {
            placingLabelBox = false;
            draggingNewLabelBox = false;
            showToast("已取消新建标签框");
            return true;
        }
        if (itemPickerOverlay.keyPressed(keyCode)) return true;
        if (groupManagerOverlay.keyPressed(keyCode, scanCode, modifiers)) return true;
        if (settingsOverlay.keyPressed(keyCode)) return true;
        if (contextMenuOverlay.keyPressed(keyCode)) return true;
        if (projectTreeMode && projectTreePanel.keyPressed(keyCode, scanCode, modifiers)) return true;
        if (globalSearchBox != null && globalSearchBox.isFocused()) {
            if (keyCode == 256) {
                clearGlobalSearch();
                return true;
            }
            if ((keyCode == 257 || keyCode == 335) && !globalSearchHits.isEmpty()) {
                globalSearchHits.get(0).action().run();
                return true;
            }
            return globalSearchBox.keyPressed(keyCode, scanCode, modifiers) || true;
        }
        if (paletteSearchBox != null && paletteSearchBox.isVisible() && paletteSearchBox.isFocused()) {
            if (keyCode == 256) {
                paletteSearchBox.setValue("");
                paletteSearchBox.setFocused(false);
                rebuildPaletteButtons();
                return true;
            }
            return paletteSearchBox.keyPressed(keyCode, scanCode, modifiers) || true;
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
                editingNumericParam = false;
                editingLabelBoxTitle = false;
                editingLabelBox = null;
                editingStickyNoteText = false;
                editingStickyNote = null;
                textEditBox.setVisible(false);
                textEditBox.setFocused(false);
                textApplyBtn.visible = false;
                return true;
            }
            return textEditBox.keyPressed(keyCode, scanCode, modifiers) || true;
        }
        if (Screen.hasControlDown()) {
            if (keyCode == 90) { // Ctrl+Z / Ctrl+Shift+Z
                if (Screen.hasShiftDown()) {
                    performRedo();
                } else {
                    performUndo();
                }
                return true;
            }
            if (keyCode == 89) { // Ctrl+Y
                performRedo();
                return true;
            }
            if (keyCode == 67) { // Ctrl+C
                if (!selectedNodeIds.isEmpty()) {
                    copySelectionToClipboard();
                    return true;
                }
                if (projectTreeMode && !sidebarHidden && projectTreePanel.isFocused()) {
                    projectTreePanel.copySelected();
                    return true;
                }
            }
            if (keyCode == 86) { // Ctrl+V
                if (projectTreeMode && !sidebarHidden && projectTreePanel.isFocused() && projectTreePanel.hasClipboard()) {
                    projectTreePanel.pasteIntoSelected();
                    return true;
                }
                if (graphActions.hasClipboard()) {
                    pasteClipboard();
                    return true;
                }
                if (projectTreeMode && !sidebarHidden && projectTreePanel.hasClipboard()) {
                    projectTreePanel.pasteIntoSelected();
                    return true;
                }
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
            pushUndoSnapshot();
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
        if (groupManagerOverlay.charTyped(codePoint, modifiers)) {
            return true;
        }
        if (projectTreeMode && projectTreePanel.charTyped(codePoint, modifiers)) {
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    // ==================== 渲染 ====================

    @Override
    protected void renderBg(GuiGraphics gui, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;

        int fw = fullW();
        int fh = fullH();
        // 1. 胡桃木主外框
        gui.fill(x - 3, y - 3, x + fw + 3, y + fh + 3, COL_WOOD_OUTER);
        gui.fill(x - 2, y - 2, x + fw + 2, y + fh + 2, COL_WOOD_LIGHT);
        gui.fill(x - 1, y - 1, x + fw + 1, y + fh + 1, COL_WOOD_PANEL);
        gui.fill(x, y, x + fw, y + fh, COL_WOOD_PANEL);

        // 2. 羊皮纸顶栏
        gui.fill(x - 4, y - 2, x + fw + 4, y + TOP_BAR_H, COL_WOOD_OUTER);
        gui.fill(x - 3, y - 1, x + fw + 3, y + TOP_BAR_H - 1, COL_PARCHMENT_MID);
        gui.fill(x - 3, y - 1, x + fw + 3, y + 1, COL_PARCHMENT_TOP);
        gui.fill(x - 3, y + TOP_BAR_H - 3, x + fw + 3, y + TOP_BAR_H - 1, COL_PARCHMENT_SHADOW);
        gui.fill(x, y + 2, x + 2, y + 4, COL_BRASS_ACCENT);
        gui.fill(x + fw - 2, y + 2, x + fw, y + 4, COL_BRASS_ACCENT);

        // 3a. 最左侧类 IDEA 竖条：[节点] | [结构]
        int stripX = x + 2;
        int stripY = y + TOP_BAR_H + 2;
        gui.fill(stripX, stripY, x + TOOL_STRIP_W + 1, y + imageHeight - 3, COL_WOOD_OUTER);
        gui.fill(stripX + 1, stripY + 1, x + TOOL_STRIP_W, y + imageHeight - 4, 0xFF2B2018);

        int tab1Y = y + TOP_BAR_H + 4;
        int tab2Y = tab1Y + 46;
        boolean hovTab1 = mouseX >= stripX && mouseX <= x + TOOL_STRIP_W && mouseY >= tab1Y && mouseY < tab1Y + 44;
        boolean hovTab2 = mouseX >= stripX && mouseX <= x + TOOL_STRIP_W && mouseY >= tab2Y && mouseY < tab2Y + 44;
        gui.fill(stripX + 1, tab1Y, x + TOOL_STRIP_W, tab1Y + 44, !projectTreeMode ? 0xFF5A3E28 : (hovTab1 ? 0xFF422F20 : 0xFF2E2219));
        if (!projectTreeMode) gui.fill(stripX + 1, tab1Y, stripX + 3, tab1Y + 44, COL_BRASS_ACCENT);
        gui.drawString(this.font, "节", stripX + 4, tab1Y + 10, !projectTreeMode ? 0xFFF2D272 : 0xFFAFA89C, false);
        gui.drawString(this.font, "点", stripX + 4, tab1Y + 24, !projectTreeMode ? 0xFFF2D272 : 0xFFAFA89C, false);

        gui.fill(stripX + 1, tab2Y, x + TOOL_STRIP_W, tab2Y + 44, projectTreeMode ? 0xFF5A3E28 : (hovTab2 ? 0xFF422F20 : 0xFF2E2219));
        if (projectTreeMode) gui.fill(stripX + 1, tab2Y, stripX + 3, tab2Y + 44, COL_BRASS_ACCENT);
        gui.drawString(this.font, "结", stripX + 4, tab2Y + 10, projectTreeMode ? 0xFFF2D272 : 0xFFAFA89C, false);
        gui.drawString(this.font, "构", stripX + 4, tab2Y + 24, projectTreeMode ? 0xFFF2D272 : 0xFFAFA89C, false);

        // 3b. 左侧侧边栏（节点元件栏 或 项目结构树，支持点击当前标签或右键折叠隐藏）
        if (!sidebarHidden) {
        int sideLeft = x + TOOL_STRIP_W + 2;
        int sideRight = x + TOOL_STRIP_W + PALETTE_W - 1;
        gui.fill(sideLeft, y + TOP_BAR_H + 2, sideRight, y + imageHeight - 3, COL_WOOD_OUTER);
        gui.fill(sideLeft + 1, y + TOP_BAR_H + 3, sideRight - 1, y + imageHeight - 4, COL_WOOD_WELL);
        // 右侧展开分类栏已移至 Z=300 浮层中绘制，防止被画布节点遮挡

        if (projectTreeMode) {
            projectTreePanel.render(gui, mouseX, mouseY, partialTick);
        } else {
            int divY = paletteDividerY();
            gui.fill(sideLeft + 2, divY, sideRight - 2, divY + 1, COL_WOOD_OUTER);
            gui.fill(sideLeft + 4, divY + 1, sideRight - 4, divY + 2, COL_BRASS_ACCENT);
            gui.fill(sideLeft + 2, divY + 2, sideRight - 2, divY + 3, COL_WOOD_LIGHT);

            int plLeft = paletteListLeft();
            int plTop = paletteListTop();
            int plRight = paletteListRight();
            int plBottom = paletteListBottom();
            gui.fill(plLeft, plTop, plRight, plBottom, 0xFF3A271D);
            gui.enableScissor(plLeft, plTop, plRight, plBottom);
            boolean mouseInPalette = !isAnyModalOpen() && !contextMenuOverlay.isOpen() && insidePaletteList(mouseX, mouseY);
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
        }
        } // end if (!sidebarHidden)

        // 4. 右侧点阵工作区
        int cl = canvasLeft();
        int ct = canvasTop();
        int cr = canvasRight();
        int cb = canvasBottom();
        gui.fill(cl - 1, ct - 1, cr + 1, cb + 1, routingMode ? COL_BRASS_ACCENT : COL_WOOD_OUTER);
        gui.fill(cl - 1, cb + 2, cr + 1, this.topPos + this.imageHeight - 3, 0xFF2B2018);

        gui.enableScissor(cl, ct, cr, cb);
        int bgCol = editingModule != null ? 0xFF2B2D32 : COL_CANVAS_BG;
        int dotCol = COL_CANVAS_DOT;
        gui.fill(cl, ct, cr, cb, bgCol);

        double step = 16.0 * zoom;
        while (step < 10.0) {
            step *= 2.0;
        }
        double startX = cl + ((panX % step) + step) % step;
        double startY = ct + ((panY % step) + step) % step;
        for (double gx = startX; gx < cr; gx += step) {
            for (double gy = startY; gy < cb; gy += step) {
                gui.fill((int) gx, (int) gy, (int) gx + 1, (int) gy + 1, dotCol);
            }
        }

        gui.pose().pushPose();
        float tx = Math.abs(zoom - 1.0F) < 0.02F ? Math.round(cl + panX) : (float) (cl + panX);
        float ty = Math.abs(zoom - 1.0F) < 0.02F ? Math.round(ct + panY) : (float) (ct + panY);
        gui.pose().translate(tx, ty, 0.0F);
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
        Map<Integer, double[]> liveMulti = (editingModule == null && be != null) ? be.getLiveMultiOutputs() : Map.of();
        boolean timingUnlocked = be != null && be.getSnapshot().timingUnlocked;
        double wxMouse = screenToWorldX(mouseX);
        double wyMouse = screenToWorldY(mouseY);
        NodeGraph target = activeGraph();

        // 视口裁剪边界（世界坐标）
        double viewMinX = screenToWorldX(cl) - 16.0;
        double viewMinY = screenToWorldY(ct) - 16.0;
        double viewMaxX = screenToWorldX(cr) + 16.0;
        double viewMaxY = screenToWorldY(cb) + 16.0;

        // 绘制标签框（底层半透明分组背景 + 左上角支持 § 格式的标题）
        renderLabelBoxes(gui, target, viewMinX, viewMinY, viewMaxX, viewMaxY);
        // 绘制便签纸（位于标签框之上、节点之下，支持多行自动换行与 § 颜色）
        renderStickyNotes(gui, target, viewMinX, viewMinY, viewMaxX, viewMaxY);

        // 计算当前选中节点的上下游关联集合
        recomputeUpstreamDownstream(target);

        // 缓存连线折线与重叠分色（仅节点/连线布局变更时重算，消除每帧 O(W^2) 卡顿）
        boolean autoColor = isOverlapWireColorEnabled();
        ensureWireCache(target, autoColor);
        long nowMs = System.currentTimeMillis();

        for (CachedWire cw : cachedWires) {
            if (cw.maxX < viewMinX || cw.minX > viewMaxX || cw.maxY < viewMinY || cw.minY > viewMaxY) {
                continue;
            }
            GraphWire wire = cw.wire;
            List<int[]> poly = cw.poly;
            double[] fromMulti = liveMulti.get(wire.fromNodeId);
            double val = (fromMulti != null && wire.fromPin >= 0 && wire.fromPin < fromMulti.length)
                    ? fromMulti[wire.fromPin]
                    : live.getOrDefault(wire.fromNodeId, 0.0);
            boolean activeWire = Math.abs(val) > 1e-4;
            boolean isUpWire = isRelationHighlightEnabled() && !selectedNodeIds.isEmpty()
                    && (upstreamHighlightIds.contains(wire.fromNodeId) || selectedNodeIds.contains(wire.fromNodeId))
                    && (upstreamHighlightIds.contains(wire.toNodeId) || selectedNodeIds.contains(wire.toNodeId))
                    && upstreamHighlightIds.contains(wire.fromNodeId);
            boolean isDownWire = isRelationHighlightEnabled() && !selectedNodeIds.isEmpty()
                    && (downstreamHighlightIds.contains(wire.fromNodeId) || selectedNodeIds.contains(wire.fromNodeId))
                    && (downstreamHighlightIds.contains(wire.toNodeId) || selectedNodeIds.contains(wire.toNodeId))
                    && downstreamHighlightIds.contains(wire.toNodeId);
            if (wire == zDraggingWire) {
                continue;
            }
            int wireColor;
            if (wire.disconnected) {
                wireColor = 0xFF7D828A; // 未连接灰线（无小方块）
            } else if (isUpWire) {
                wireColor = 0xFF4CC9F0; // 上游青色高亮
            } else if (isDownWire) {
                wireColor = 0xFFFF9F1C; // 下游橙色高亮
            } else if (cw.overlapColor != 0) {
                wireColor = cw.overlapColor;
            } else {
                wireColor = activeWire ? 0xFF56C97E : COL_BRASS_ACCENT;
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

            // 沿有效连线从输出端向输入端移动的信号小方块（可在设置/右键菜单关闭）
            if (!wire.disconnected && isSignalPulsesEnabled() && (activeWire || isUpWire || isDownWire) && poly.size() >= 2) {
                drawSignalPulsesAlongPolyline(gui, poly, nowMs, wireColor);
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
        if (zDraggingWire != null) {
            if (zOrigDisconnectedFrom) {
                GraphNode to = target.getNode(zDraggingWire.toNodeId);
                if (to != null) {
                    drawSteppedWire(gui,
                            (int) Math.round(wxMouse), (int) Math.round(wyMouse),
                            inputPinWorldX(to), inputPinWorldY(to, zDraggingWire.toPin),
                            0xFF66E0FF);
                }
            } else {
                GraphNode from = target.getNode(zDraggingWire.fromNodeId);
                if (from != null) {
                    drawSteppedWire(gui,
                            outputPinWorldX(from), outputPinWorldY(from, zDraggingWire.fromPin),
                            (int) Math.round(wxMouse), (int) Math.round(wyMouse),
                            0xFF66E0FF);
                }
            }
        }

        // 先刷新连线层，再按“未选中 -> 选中”分层并逐节点递增 Z 深度绘制 + flush，彻底杜绝下层节点文字穿透上层节点
        gui.flush();
        float nodeZ = 0.0F;
        for (int pass = 0; pass < 2; pass++) {
            boolean renderSelectedPass = (pass == 1);
            for (GraphNode node : target.getNodes()) {
                if (selectedNodeIds.contains(node.id) != renderSelectedPass) {
                    continue;
                }
                int nh = getNodeHeight(node);
                if (node.x + NODE_W < viewMinX || node.x > viewMaxX || node.y + nh < viewMinY || node.y > viewMaxY) {
                    continue;
                }
                nodeZ += 1.0F;
                double nodeLiveVal = live.getOrDefault(node.id, 0.0);
                if (node.type == NodeType.OUTPUT_DISPLAY && Math.abs(nodeLiveVal) < 1e-6) {
                    for (GraphWire w : target.getWires()) {
                        if (w.toNodeId == node.id && w.toPin == 0) {
                            double[] srcMulti = liveMulti.get(w.fromNodeId);
                            double srcVal = (srcMulti != null && w.fromPin >= 0 && w.fromPin < srcMulti.length)
                                    ? srcMulti[w.fromPin]
                                    : live.getOrDefault(w.fromNodeId, 0.0);
                            if (Math.abs(srcVal) < 1e-6) {
                                GraphNode srcNode = target.getNode(w.fromNodeId);
                                if (srcNode != null && srcNode.type == NodeType.CONSTANT) {
                                    srcVal = srcNode.paramA;
                                }
                            }
                            nodeLiveVal = srcVal;
                            break;
                        }
                    }
                }
                boolean logicMathWarn = shouldShowLogicMathWarning(target, node, live, liveMulti);
                gui.pose().pushPose();
                gui.pose().translate(0.0F, 0.0F, Math.min(nodeZ, 180.0F));
                renderNode(gui, node, nodeLiveVal, liveMulti.get(node.id),
                        timingUnlocked, logicMathWarn, wxMouse, wyMouse);
                gui.flush();
                gui.pose().popPose();
            }
        }

        // 绘制类画图软件 8 控制点调整框（置顶显示，避免被节点遮挡）
        if (adjustingLabelBox != null || adjustingStickyNote != null) {
            gui.pose().pushPose();
            gui.pose().translate(0.0F, 0.0F, 190.0F);
            renderAdjustOverlay(gui, wxMouse, wyMouse);
            gui.flush();
            gui.pose().popPose();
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

    private void ensureWireCache(NodeGraph target, boolean autoColor) {
        long sig = autoColor ? 31L : 17L;
        for (GraphNode n : target.getNodes()) {
            sig = sig * 31L + n.id;
            sig = sig * 31L + n.x;
            sig = sig * 31L + n.y;
            sig = sig * 31L + n.getInputCount();
            sig = sig * 31L + n.getOutputCount();
        }
        List<GraphWire> wires = target.getWires();
        sig = sig * 31L + wires.size();
        for (GraphWire w : wires) {
            sig = sig * 31L + w.fromNodeId;
            sig = sig * 31L + w.fromPin;
            sig = sig * 31L + w.toNodeId;
            sig = sig * 31L + w.toPin;
            sig = sig * 31L + (w.disconnected ? 1 : 0);
            sig = sig * 31L + (w.disconnectedFrom ? 1 : 0);
            sig = sig * 31L + w.freeX;
            sig = sig * 31L + w.freeY;
            for (int[] wp : w.waypoints) {
                sig = sig * 31L + wp[0];
                sig = sig * 31L + wp[1];
            }
        }
        if (sig == lastWireCacheSig) {
            return;
        }
        lastWireCacheSig = sig;
        cachedWires.clear();

        List<List<int[]>> polys = new ArrayList<>(wires.size());
        for (GraphWire w : wires) {
            polys.add(buildWirePolyline(w, target));
        }
        int overlapCounter = 0;
        for (int wi = 0; wi < wires.size(); wi++) {
            GraphWire w = wires.get(wi);
            List<int[]> poly = polys.get(wi);
            if (poly.size() < 2) continue;
            int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE;
            int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE;
            for (int[] pt : poly) {
                if (pt[0] < minX) minX = pt[0];
                if (pt[1] < minY) minY = pt[1];
                if (pt[0] > maxX) maxX = pt[0];
                if (pt[1] > maxY) maxY = pt[1];
            }
            boolean overlapsEarlier = false;
            if (autoColor) {
                for (int prev = 0; prev < wi && !overlapsEarlier; prev++) {
                    if (polylinesOverlap(poly, polys.get(prev))) {
                        overlapsEarlier = true;
                    }
                }
            }
            int overlapCol = overlapsEarlier
                    ? OVERLAP_WIRE_PALETTE[(overlapCounter++) % OVERLAP_WIRE_PALETTE.length]
                    : 0;
            cachedWires.add(new CachedWire(w, poly, overlapCol, minX - 4, minY - 4, maxX + 4, maxY + 4));
        }
    }

    private static boolean polylinesOverlap(List<int[]> p1, List<int[]> p2) { return TerminalWireGeometry.polylinesOverlap(p1, p2); }

    private boolean shouldShowLogicMathWarning(NodeGraph target, GraphNode node,
                                               Map<Integer, Double> live, Map<Integer, double[]> liveMulti) {
        int mode = Config.SPEC.isLoaded() ? Config.EDITOR_LOGIC_MATH_MODE.get() : 0;
        if (mode == 1) {
            return false; // 静默转换模式不显示黄框
        }
        boolean isBoolLogic = switch (node.type) {
            case AND, OR, XOR, NOT, SWITCH -> true;
            default -> false;
        };
        if (!isBoolLogic) {
            return false;
        }
        for (GraphWire w : target.getWires()) {
            if (w.toNodeId != node.id) continue;
            if (node.type == NodeType.SWITCH && w.toPin != 0) continue;
            GraphNode src = target.getNode(w.fromNodeId);
            if (src == null) continue;
            if (src.type.getCategory() == NodeType.Category.MATH) {
                return true;
            }
            double[] m = liveMulti.get(src.id);
            double v = (m != null && w.fromPin >= 0 && w.fromPin < m.length)
                    ? m[w.fromPin]
                    : (src.type == NodeType.CONSTANT ? src.paramA : live.getOrDefault(src.id, 0.0));
            if (Math.abs(v) > 1e-4 && Math.abs(v - 1.0) > 1e-4) {
                return true;
            }
        }
        return false;
    }

    /**
     * 缩放友好的节点文字绘制：在缩小视图（zoom < 0.85）时启用阴影并适当补偿字号，
     * 同时按像素宽度精确裁剪，避免中文笔画在低缩放下缺笔断字或溢出。
     */
    private void drawNodeText(GuiGraphics gui, String text, int x, int y, int maxWorldW, int color, boolean rightAlign) { nodeRenderer.drawNodeText(gui, text, x, y, maxWorldW, color, rightAlign); }

    private void renderNode(GuiGraphics gui, GraphNode node, double liveValue, double[] multiVals, boolean timingUnlocked, boolean logicMathWarn, double wxMouse, double wyMouse) { nodeRenderer.renderNode(gui, node, liveValue, multiVals, timingUnlocked, logicMathWarn, wxMouse, wyMouse); }

    private String shortItemLabel(String itemId) {
        return com.minecart.create_electronic_revolution.computer.graph.CreateFilterHelper.shortLabel(itemId);
    }

    public record ItemDropTarget(net.minecraft.client.renderer.Rect2i area, java.util.function.Consumer<ItemStack> onDrop) {}

    public List<ItemDropTarget> collectItemDropTargets() {
        List<ItemDropTarget> out = new ArrayList<>();
        if (itemPickerOverlay.isOpen()) {
            out.add(new ItemDropTarget(itemPickerOverlay.getPanelArea(), stack -> itemPickerOverlay.applyDroppedStack(stack)));
            return out;
        }
        if (isAnyModalOpen()) {
            return out;
        }
        NodeGraph target = activeGraph();
        int cl = canvasLeft();
        int ct = canvasTop();
        int cr = canvasRight();
        int cb = canvasBottom();
        for (GraphNode node : target.getNodes()) {
            boolean acceptsItem = switch (node.type) {
                case ITEM_PARAM, ITEM_TAG_PARAM, STOCK_READ, STOCK_REQUEST, STOCK_ITEM_COUNT, CREATE_LINK_IN, CREATE_LINK_OUT -> true;
                default -> false;
            };
            if (!acceptsItem) continue;
            int nh = getNodeHeight(node);
            int sx = (int) Math.round(cl + panX + node.x * zoom);
            int sy = (int) Math.round(ct + panY + node.y * zoom);
            int sw = (int) Math.max(12, Math.round(NODE_W * zoom));
            int sh = (int) Math.max(12, Math.round(nh * zoom));
            if (sx + sw < cl || sx > cr || sy + sh < ct || sy > cb) continue;

            if (node.type == NodeType.CREATE_LINK_IN || node.type == NodeType.CREATE_LINK_OUT) {
                int halfW = Math.max(6, sw / 2);
                out.add(new ItemDropTarget(new net.minecraft.client.renderer.Rect2i(sx, sy, halfW, sh), stack -> {
                    node.itemParamA = com.minecart.create_electronic_revolution.computer.graph.CreateFilterHelper.encodeParam(stack);
                    if (editingModule == null) syncGraphToServer();
                    showToast("已拖入频率 #1: " + shortItemLabel(node.itemParamA));
                }));
                out.add(new ItemDropTarget(new net.minecraft.client.renderer.Rect2i(sx + halfW, sy, sw - halfW, sh), stack -> {
                    node.itemParamB = com.minecart.create_electronic_revolution.computer.graph.CreateFilterHelper.encodeParam(stack);
                    if (editingModule == null) syncGraphToServer();
                    showToast("已拖入频率 #2: " + shortItemLabel(node.itemParamB));
                }));
            } else {
                out.add(new ItemDropTarget(new net.minecraft.client.renderer.Rect2i(sx, sy, sw, sh), stack -> {
                    String encoded = com.minecart.create_electronic_revolution.computer.graph.CreateFilterHelper.encodeParam(stack);
                    node.itemParamA = com.minecart.create_electronic_revolution.computer.graph.CreateFilterHelper.appendMulti(node.itemParamA, encoded);
                    if (editingModule == null) syncGraphToServer();
                    showToast("已添加: " + shortItemLabel(encoded));
                }));
            }
        }
        return out;
    }

    private void drawSteppedWire(GuiGraphics gui, int x1, int y1, int x2, int y2, int color) { TerminalWireGeometry.drawSteppedWire(gui, x1, y1, x2, y2, color); }

    private void drawHLine(GuiGraphics gui, int x1, int x2, int y, int color) { TerminalWireGeometry.drawHLine(gui, x1, x2, y, color); }

    private void drawVLine(GuiGraphics gui, int x, int y1, int y2, int color) { TerminalWireGeometry.drawVLine(gui, x, y1, y2, color); }

    static String formatValue(double v) { return TerminalWireGeometry.formatValue(v); }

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
                int usedStorage = localGraph.computeStorageUsage();
                int maxStorage = Math.max(1, snap.maxStorage);
                int maxLabelRight = (powerButton != null ? (powerButton.getX() - this.leftPos - 6) : 230);
                // 左列：模式状态 / 频率与电量
                String col1Top = String.format("[%s] %s", modeTag, stateText.getString());
                String col1Bot = String.format("%.1fHz | %dFE", snap.getClockHz(), snap.totalEnergyStored);
                gui.drawString(this.font, col1Top, 8, 5, 0xFF3A2618, false);
                gui.drawString(this.font, col1Bot, 8, 18, 0xFF5D4635, false);

                // 中列：储存值（上）与计算值（下）垂直对齐，右侧各带图标
                int col2X = 8 + Math.max(this.font.width(col1Top), this.font.width(col1Bot)) + 8;
                String storageStr = String.format("储存 %d/%d", usedStorage, maxStorage);
                String computeStr = String.format("计算 %d", snap.maxCompute);
                int storageColor = usedStorage > maxStorage ? 0xFFB82626 : 0xFF3A2618;
                if (col2X + this.font.width(storageStr) + 14 <= maxLabelRight) {
                    gui.drawString(this.font, storageStr, col2X, 5, storageColor, false);
                    int diskIconX = col2X + this.font.width(storageStr) + 2;
                    gui.pose().pushPose();
                    gui.pose().translate(diskIconX, 2.5F, 0.0F);
                    gui.pose().scale(0.65F, 0.65F, 1.0F);
                    gui.renderFakeItem(new ItemStack(ModItems.STORAGE_DRIVE.get()), 0, 0);
                    gui.pose().popPose();

                    gui.drawString(this.font, computeStr, col2X, 18, 0xFF3A2618, false);
                    int tubeIconX = col2X + this.font.width(computeStr) + 2;
                    gui.pose().pushPose();
                    gui.pose().translate(tubeIconX, 15.5F, 0.0F);
                    gui.pose().scale(0.65F, 0.65F, 1.0F);
                    gui.renderFakeItem(AllItems.ELECTRON_TUBE.asStack(), 0, 0);
                    gui.pose().popPose();
                }

                // 右列：通道 / 功耗与时序（仅在空间足够、绝不碰触启动按钮时显示）
                int col2W = Math.max(this.font.width(storageStr), this.font.width(computeStr)) + 16;
                int col3X = col2X + col2W + 6;
                String col3Top = String.format("通道%d | 时序:%s", snap.maxChannels, snap.timingUnlocked ? "开" : "锁");
                String col3Bot = String.format("%dFE/t", snap.energyPerTick);
                int col3W = Math.max(this.font.width(col3Top), this.font.width(col3Bot));
                if (col3X + col3W <= maxLabelRight) {
                    gui.drawString(this.font, col3Top, col3X, 5, 0xFF5D4635, false);
                    gui.drawString(this.font, col3Bot, col3X, 18, 0xFF5D4635, false);
                }
            }
        }

        String zoomStr = Math.round(zoom * 100) + "%";
        gui.drawString(this.font, zoomStr, fullW() - this.font.width(zoomStr) - 8, fullH() - 13,
                0xFFD9CCB2, false);

        int statusX = TOOL_STRIP_W + PALETTE_W + 6;
        if (statusToastTicks > 0 && !statusToast.isEmpty()) {
            gui.drawString(this.font, statusToast, statusX, imageHeight - 13, 0xFFF2D272, false);
        } else if (editingTextNode == null && !editingModuleTitle && !editingLabelBoxTitle && !editingStickyNoteText) {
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
            gui.drawString(this.font, hint, statusX, imageHeight - 13, 0xFFAFA89C, false);
        }
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        syncJeiBounds();
        this.renderBackground(gui);
        super.render(gui, mouseX, mouseY, partialTick);
        // 强制提交底层控件与侧边栏的文字批次，防止文字穿透覆盖在上方弹窗与右键菜单上
        gui.flush();
        gui.pose().pushPose();
        gui.pose().translate(0.0F, 0.0F, 300.0F);
        if (globalSearchOpen && !globalSearchHits.isEmpty()) {
            int dx = globalDropX();
            int dy = globalDropY();
            int dw = globalDropW();
            int dh = globalSearchHits.size() * 15 + 4;
            gui.fill(dx - 1, dy - 1, dx + dw + 1, dy + dh + 1, COL_WOOD_OUTER);
            gui.fill(dx, dy, dx + dw, dy + dh, COL_WOOD_WELL);
            for (int i = 0; i < globalSearchHits.size(); i++) {
                SearchHit hit = globalSearchHits.get(i);
                int ry = dy + 2 + i * 15;
                boolean hov = mouseX >= dx && mouseX <= dx + dw && mouseY >= ry && mouseY < ry + 15;
                if (hov) {
                    gui.fill(dx + 1, ry, dx + dw - 1, ry + 14, COL_BRASS_ACCENT);
                }
                gui.fill(dx + 3, ry + 2, dx + 27, ry + 12, hit.badgeColor());
                gui.drawString(this.font, hit.badge(), dx + 5, ry + 3, 0xFFFFFFFF, false);
                String lbl = this.font.plainSubstrByWidth(hit.label(), dw - 34);
                gui.drawString(this.font, lbl, dx + 30, ry + 3, hov ? 0xFF2B1C14 : 0xFFF2E6D0, false);
            }
            gui.flush();
        }
        if (categoryBarExpanded && !projectTreeMode && !sidebarHidden && categoryOrder.size() > 4 && !isAnyModalOpen()) {
            int extraCols = (categoryOrder.size() - 4 + 2) / 3;
            int fx1 = this.leftPos + TOOL_STRIP_W + PALETTE_W + 1;
            int fy1 = this.topPos + TOP_BAR_H + 2;
            int fx2 = fx1 + extraCols * 53 + 4;
            int fy2 = fy1 + 3 * 15 + 6;
            gui.fill(fx1, fy1, fx2, fy2, COL_WOOD_OUTER);
            gui.fill(fx1 + 1, fy1 + 1, fx2 - 1, fy2 - 1, COL_WOOD_WELL);
            for (int ci = 4; ci < categoryButtons.size(); ci++) {
                CreateStyleButton cb = categoryButtons.get(ci);
                if (cb.visible) {
                    cb.render(gui, mouseX, mouseY, partialTick);
                }
            }
            gui.flush();
        }
        contextMenuOverlay.render(gui, this.font, mouseX, mouseY);
        gui.flush();
        // 左侧栏右边缘折叠/展开标签按钮
        if (!isAnyModalOpen()) {
            int stx = sidebarToggleX();
            int sty = sidebarToggleY();
            boolean hovToggle = mouseX >= stx && mouseX <= stx + SIDEBAR_TOGGLE_W && mouseY >= sty && mouseY <= sty + SIDEBAR_TOGGLE_H;
            gui.fill(stx, sty, stx + SIDEBAR_TOGGLE_W, sty + SIDEBAR_TOGGLE_H, COL_WOOD_OUTER);
            gui.fill(stx, sty + 1, stx + SIDEBAR_TOGGLE_W - 1, sty + SIDEBAR_TOGGLE_H - 1, hovToggle ? 0xFF6B4C35 : 0xFF473324);
            gui.fill(stx + SIDEBAR_TOGGLE_W - 2, sty + 2, stx + SIDEBAR_TOGGLE_W - 1, sty + SIDEBAR_TOGGLE_H - 2, hovToggle ? COL_BRASS_ACCENT : COL_WOOD_LIGHT);
            gui.drawString(this.font, sidebarHidden ? "▶" : "◀", stx + 3, sty + 7, hovToggle ? 0xFFF2D272 : 0xFFD8C8AE, false);
        }
        settingsOverlay.render(gui, this.font, mouseX, mouseY, partialTick);
        nodeHelpOverlay.render(gui, this.font, mouseX, mouseY, partialTick);
        gui.flush();
        groupManagerOverlay.render(gui, this.font, mouseX, mouseY, partialTick);
        gui.flush();
        itemPickerOverlay.render(gui, this.font, this.minecraft, mouseX, mouseY, partialTick);
        gui.flush();
        scopeConfirmOverlay.render(gui, this.font, mouseX, mouseY, partialTick);
        gui.flush();
        if (textEditBox != null && textEditBox.isVisible()) {
            gui.pose().translate(0.0F, 0.0F, 20.0F);
            int bx = textEditBox.getX() - 4;
            int by = textEditBox.getY() - 4;
            int br = (textApplyBtn != null && textApplyBtn.visible ? textApplyBtn.getX() + textApplyBtn.getWidth() : textEditBox.getX() + textEditBox.getWidth()) + 4;
            int bb = textEditBox.getY() + textEditBox.getHeight() + 4;
            gui.fill(bx - 1, by - 1, br + 1, bb + 1, COL_BRASS_ACCENT);
            gui.fill(bx, by, br, bb, COL_WOOD_WELL);
            textEditBox.render(gui, mouseX, mouseY, partialTick);
            if (textApplyBtn != null && textApplyBtn.visible) {
                textApplyBtn.render(gui, mouseX, mouseY, partialTick);
            }
            gui.flush();
        }
        // 左下角类 IDEA 错误栏图标与弹出面板
        ControlTerminalBlockEntity probBe = menu.getBlockEntity();
        problemsOverlay.analyze(activeGraph(), probBe != null ? probBe.getSnapshot() : null);
        int probBtnX = this.leftPos + 2;
        int probBtnY = this.topPos + this.imageHeight - 20;
        int probPanelX = this.leftPos + TOOL_STRIP_W + 2;
        int probPanelW = Math.min(340, this.imageWidth - TOOL_STRIP_W - 10);
        problemsOverlay.renderIconButton(gui, this.font, probBtnX, probBtnY, mouseX, mouseY);
        problemsOverlay.renderPanel(gui, this.font, probPanelX, probBtnY + 16, probPanelW, mouseX, mouseY);

        // 设备详情弹窗（点击左侧设备栏 [?] 弹出）
        if (inspectingDevice != null) {
            WirelessNetworkManager.NetworkDeviceInfo dev = inspectingDevice;
            gui.pose().pushPose();
            gui.pose().translate(0.0F, 0.0F, 45.0F);
            int pw = 252, ph = 148;
            int px = (this.width - pw) / 2;
            int py = (this.height - ph) / 2;
            gui.fill(0, 0, this.width, this.height, 0x88000000);
            gui.fill(px - 2, py - 2, px + pw + 2, py + ph + 2, COL_BRASS_ACCENT);
            gui.fill(px, py, px + pw, py + ph, 0xFF2B1C14);
            gui.fill(px + 1, py + 1, px + pw - 1, py + 20, 0xFF3E2A1E);
            String titleName = dev.displayName();
            gui.drawString(this.font, "设备详情: " + this.font.plainSubstrByWidth(titleName, pw - 62), px + 8, py + 6, 0xFFFFE082, false);
            int y = py + 27;
            String grpStr = (dev.autoGroupName() != null && !dev.autoGroupName().isBlank()) ? dev.autoGroupName() : "未分组";
            java.util.UUID customGid = localGraph.getNetworkGroups().findGroupOfItem(dev.deviceKey());
            if (customGid != null) {
                com.minecart.create_electronic_revolution.computer.graph.GroupTreeData.GroupNode g = localGraph.getNetworkGroups().findGroup(customGid);
                if (g != null && g.name != null && !g.name.isBlank()) grpStr = g.name;
            }
            gui.drawString(this.font, "所属分组: " + this.font.plainSubstrByWidth(grpStr, pw - 68), px + 10, y, 0xFFE6C88A, false); y += 14;
            String coordStr = String.format("世界坐标: X=%d, Y=%d, Z=%d", dev.pos().getX(), dev.pos().getY(), dev.pos().getZ());
            gui.drawString(this.font, coordStr, px + 10, y, 0xFF7FD6FF, false); y += 14;
            String statusStr = dev.online() ? "在线" : "离线";
            String roleStr = dev.actuator() ? "执行器" : "传感器/输入";
            gui.drawString(this.font, "状态: " + statusStr + "   类型: " + roleStr + "   跳数: " + dev.hops(), px + 10, y, dev.online() ? 0xFF7AE898 : 0xFFFF8880, false); y += 14;
            gui.drawString(this.font, String.format("当前实时数值: %.2f", dev.liveValue()), px + 10, y, 0xFFF2E6D0, false);

            int by = py + ph - 24;
            int b1x = px + 10, b1w = 88;
            int b2x = b1x + b1w + 6, b2w = 78;
            int b3x = b2x + b2w + 6, b3w = 54;
            boolean h1 = mouseX >= b1x && mouseX <= b1x + b1w && mouseY >= by && mouseY <= by + 18;
            boolean h2 = mouseX >= b2x && mouseX <= b2x + b2w && mouseY >= by && mouseY <= by + 18;
            boolean h3 = mouseX >= b3x && mouseX <= b3x + b3w && mouseY >= by && mouseY <= by + 18;
            gui.fill(b1x, by, b1x + b1w, by + 18, h1 ? 0xFF4288AA : 0xFF2B627D);
            gui.drawCenteredString(this.font, "世界定位高亮", b1x + b1w / 2, by + 5, 0xFFFFFFFF);
            gui.fill(b2x, by, b2x + b2w, by + 18, h2 ? COL_BRASS_ACCENT : 0xFF8C6B32);
            gui.drawCenteredString(this.font, "添加到画布", b2x + b2w / 2, by + 5, h2 ? 0xFF2B1C14 : 0xFFFFF5E0);
            gui.fill(b3x, by, b3x + b3w, by + 18, h3 ? 0xFF6E4C36 : 0xFF4B3324);
            gui.drawCenteredString(this.font, "关闭", b3x + b3w / 2, by + 5, 0xFFE8DAC0);
            gui.flush();
            gui.pose().popPose();
        }

        // 储存值超限弹窗警告
        if (storageWarningOpen) {
            gui.pose().pushPose();
            gui.pose().translate(0.0F, 0.0F, 50.0F);
            int pw = 246, ph = 96;
            int px = (this.width - pw) / 2;
            int py = (this.height - ph) / 2;
            gui.fill(0, 0, this.width, this.height, 0x88000000);
            gui.fill(px - 2, py - 2, px + pw + 2, py + ph + 2, COL_BRASS_ACCENT);
            gui.fill(px, py, px + pw, py + ph, 0xFF2B1C14);
            gui.fill(px + 1, py + 1, px + pw - 1, py + 20, 0xFF7A2222);
            gui.drawCenteredString(this.font, "储存值不足，无法加载磁盘！", px + pw / 2, py + 6, 0xFFFFE082);
            gui.drawCenteredString(this.font,
                    "磁盘需要储存值: " + storageWarnNeeded + "  /  当前可用: " + storageWarnAvail,
                    px + pw / 2, py + 32, 0xFFFFB0B0);
            gui.drawCenteredString(this.font,
                    "请在储存器架中增加储存盘（每盘 +16 储存值）",
                    px + pw / 2, py + 48, 0xFFD9CCB2);
            int bx = px + (pw - 76) / 2;
            int by = py + ph - 24;
            boolean hovOk = mouseX >= bx && mouseX <= bx + 76 && mouseY >= by && mouseY <= by + 18;
            gui.fill(bx, by, bx + 76, by + 18, COL_BRASS_ACCENT);
            gui.fill(bx + 1, by + 1, bx + 75, by + 17, hovOk ? 0xFF8C6B38 : 0xFF5D4635);
            gui.drawCenteredString(this.font, "确定", bx + 38, by + 5, 0xFFFFF4D6);
            gui.pose().popPose();
        }

        gui.pose().popPose();
        this.renderTooltip(gui, mouseX, mouseY);
        // 画布节点仅在悬停右上角 ? 帮助图标时弹出详细描述（避免遮挡操作）
        if (!isAnyModalOpen() && !globalSearchOpen && !contextMenuOverlay.isOpen() && insideCanvas(mouseX, mouseY)) {
            double wx = screenToWorldX(mouseX);
            double wy = screenToWorldY(mouseY);
            NodeGraph target = activeGraph();
            List<GraphNode> allNodes = target.getNodes();
            for (int i = allNodes.size() - 1; i >= 0; i--) {
                GraphNode hn = allNodes.get(i);
                if (hn.type != NodeType.OUTPUT_DISPLAY
                        && wx >= hn.x + NODE_W - 24 && wx < hn.x + NODE_W - 14
                        && wy >= hn.y && wy <= hn.y + HEADER_H) {
                    List<Component> tip = new ArrayList<>();
                    tip.add(Component.translatable(hn.type.getTranslationKey()).withStyle(net.minecraft.ChatFormatting.GOLD));
                    String desc = hn.type.getDescription();
                    if (desc != null && !desc.isEmpty()) {
                        tip.add(Component.literal(desc).withStyle(net.minecraft.ChatFormatting.GRAY));
                    }
                    tip.add(Component.literal("点击打开图文详细介绍").withStyle(net.minecraft.ChatFormatting.AQUA));
                    gui.renderComponentTooltip(this.font, tip, mouseX, mouseY);
                    break;
                }
                int slotIdx = findInlineItemSlotAt(hn, wx, wy);
                if (slotIdx >= 0) {
                    java.util.List<String> items = com.minecart.create_electronic_revolution.computer.graph.CreateFilterHelper.splitMulti(hn.itemParamA);
                    if (slotIdx < items.size()) {
                        String raw = items.get(slotIdx);
                        ItemStack stack = com.minecart.create_electronic_revolution.computer.graph.CreateFilterHelper.decodeDisplayStack(raw);
                        String label = !stack.isEmpty() ? stack.getHoverName().getString() : shortItemLabel(raw);
                        if (com.minecart.create_electronic_revolution.computer.graph.CreateFilterHelper.isFilterParam(raw)) {
                            label = "[过滤器] " + label;
                        }
                        List<Component> tip = new ArrayList<>();
                        tip.add(Component.literal(label).withStyle(net.minecraft.ChatFormatting.GOLD));
                        tip.add(Component.literal("右键移除").withStyle(net.minecraft.ChatFormatting.GRAY));
                        gui.renderComponentTooltip(this.font, tip, mouseX, mouseY);
                        break;
                    }
                }
            }
        }
        // 左侧节点选择栏：悬停超过 850ms 后才弹出描述提示
        if (!isAnyModalOpen() && !globalSearchOpen && !contextMenuOverlay.isOpen() && !projectTreeMode && insidePaletteList(mouseX, mouseY)) {
            String hoveredKey = null;
            NodeType hoveredType = null;
            for (PaletteRow row : paletteRows) {
                if (row.primary.isMouseOver(mouseX, mouseY)) {
                    String btnTxt = row.primary.getMessage().getString();
                    for (NodeType nt : NodeType.values()) {
                        if (Component.translatable(nt.getTranslationKey()).getString().equals(btnTxt)) {
                            hoveredType = nt;
                            hoveredKey = nt.name();
                            break;
                        }
                    }
                    break;
                }
            }
            long now = System.currentTimeMillis();
            if (hoveredKey == null) {
                lastHoveredPaletteKey = null;
            } else if (!hoveredKey.equals(lastHoveredPaletteKey)) {
                lastHoveredPaletteKey = hoveredKey;
                paletteHoverStartMs = now;
            } else if (hoveredType != null && now - paletteHoverStartMs >= 850L) {
                List<Component> tip = new ArrayList<>();
                tip.add(Component.translatable(hoveredType.getTranslationKey()).withStyle(net.minecraft.ChatFormatting.GOLD));
                String desc = hoveredType.getDescription();
                if (desc != null && !desc.isEmpty()) {
                    tip.add(Component.literal(desc).withStyle(net.minecraft.ChatFormatting.GRAY));
                }
                gui.renderComponentTooltip(this.font, tip, mouseX, mouseY);
            }
        } else {
            lastHoveredPaletteKey = null;
        }
    }

    private void renderLabelBoxes(GuiGraphics gui, NodeGraph target,
                                  double viewMinX, double viewMinY, double viewMaxX, double viewMaxY) {
        TerminalCanvasOverlayRenderer.renderLabelBoxes(gui, this.font, target,
                viewMinX, viewMinY, viewMaxX, viewMaxY,
                draggingNewLabelBox, newLabelStartWX, newLabelStartWY, newLabelCurWX, newLabelCurWY);
    }

    private NodeGraph.LabelBox findLabelBoxAt(NodeGraph target, double wx, double wy) {
        return TerminalCanvasOverlayRenderer.findLabelBoxAt(target, wx, wy);
    }

    private NodeGraph.LabelBox findLabelBoxById(NodeGraph target, int id) {
        return TerminalCanvasOverlayRenderer.findLabelBoxById(target, id);
    }

    private NodeGraph.StickyNote findStickyNoteAt(NodeGraph target, double wx, double wy) {
        return TerminalCanvasOverlayRenderer.findStickyNoteAt(target, wx, wy);
    }

    private NodeGraph.StickyNote findStickyNoteById(NodeGraph target, int id) {
        return TerminalCanvasOverlayRenderer.findStickyNoteById(target, id);
    }

    private void renderStickyNotes(GuiGraphics gui, NodeGraph target,
                                   double viewMinX, double viewMinY, double viewMaxX, double viewMaxY) {
        TerminalCanvasOverlayRenderer.renderStickyNotes(gui, this.font, target,
                viewMinX, viewMinY, viewMaxX, viewMaxY);
    }

    private int[][] getAdjustHandleCenters(int bx, int by, int bw, int bh) { return TerminalWireGeometry.getAdjustHandleCenters(bx, by, bw, bh); }

    private int hitTestAdjustHandle(int bx, int by, int bw, int bh, double wx, double wy) { return TerminalWireGeometry.hitTestAdjustHandle(bx, by, bw, bh, wx, wy, zoom); }

    private void renderAdjustOverlay(GuiGraphics gui, double wxMouse, double wyMouse) { nodeRenderer.renderAdjustOverlay(gui, wxMouse, wyMouse); }

    private void focusOnNode(GraphNode node) {
        if (node == null) return;
        int cw = Math.max(1, canvasRight() - canvasLeft());
        int ch = Math.max(1, canvasBottom() - canvasTop());
        int nh = getNodeHeight(node);
        panX = cw * 0.5 - (node.x + NODE_W * 0.5) * zoom;
        panY = ch * 0.5 - (node.y + nh * 0.5) * zoom;
        selectedNodeIds.clear();
        selectedNodeIds.add(node.id);
        showToast("已定位节点: " + Component.translatable(node.type.getTranslationKey()).getString());
    }

    private void recomputeUpstreamDownstream(NodeGraph target) { graphActions.recomputeUpstreamDownstream(target); }

    private void drawSignalPulsesAlongPolyline(GuiGraphics gui, List<int[]> poly, long nowMs, int color) { TerminalWireGeometry.drawSignalPulsesAlongPolyline(gui, poly, nowMs, color); }

    private GraphWire findInputTipOrDanglingWire(NodeGraph graph, double wx, double wy) {
        double hitR = (PIN_HIT_RADIUS + 4) / zoom;
        for (GraphWire w : graph.getWires()) {
            if (w.disconnected) {
                if (Math.hypot(wx - w.freeX, wy - w.freeY) <= hitR) {
                    return w;
                }
            } else {
                GraphNode to = graph.getNode(w.toNodeId);
                if (to != null) {
                    int px = inputPinWorldX(to);
                    int py = inputPinWorldY(to, w.toPin);
                    if (Math.hypot(wx - px, wy - py) <= hitR) {
                        return w;
                    }
                }
            }
        }
        return null;
    }

    private GraphWire findConnectedWireAtInputOrBody(NodeGraph graph, double wx, double wy) {
        double hitR = (PIN_HIT_RADIUS + 4) / zoom;
        for (GraphWire w : graph.getWires()) {
            if (w.disconnected) continue;
            GraphNode to = graph.getNode(w.toNodeId);
            if (to != null) {
                int px = inputPinWorldX(to);
                int py = inputPinWorldY(to, w.toPin);
                if (Math.hypot(wx - px, wy - py) <= hitR) {
                    return w;
                }
            }
        }
        for (CachedWire cw : cachedWires) {
            if (cw.wire.disconnected) continue;
            List<int[]> poly = cw.poly;
            for (int i = 0; i + 1 < poly.size(); i++) {
                int[] a = poly.get(i);
                int[] b = poly.get(i + 1);
                if (TerminalWireGeometry.distToSegment(wx, wy, a[0], a[1], b[0], b[1]) <= 7.0 / zoom) {
                    return cw.wire;
                }
            }
        }
        return null;
    }

    private void clearPendingReplaceConfirm() {
        pendingReplaceSourceId = -1;
        pendingReplaceTargetId = -1;
        pendingReplaceDelete = false;
        pendingReplaceExpireMs = 0L;
    }

    /**
     * 高兼容节点替换（支持不同类型、不同接口数）：
     * - 连线按被替换节点的已连接引脚顺序自动匹配到替换节点，多余空引脚留空；
     * - 当替换节点输入/输出口少于被替换节点已连接的输入/输出数时，根据设置中的 3 种模式处理：
     *   0 = 二次确认（再次点击目标节点确认，多余线变为未连接灰线）
     *   1 = 强制替换并提醒（多余线变为未连接灰线）
     *   2 = 只提醒（不执行替换）
     */
    private void handleNodeReplace(NodeGraph target, GraphNode source, GraphNode replaced, boolean deleteReplaced) {
        int idA = source.id;
        int idB = replaced.id;

        List<GraphWire> bInWires = new ArrayList<>();
        List<GraphWire> bOutWires = new ArrayList<>();
        List<GraphWire> aInWires = new ArrayList<>();
        List<GraphWire> aOutWires = new ArrayList<>();
        List<GraphWire> directWires = new ArrayList<>();

        for (GraphWire w : target.getWires()) {
            if (w.disconnected) continue;
            boolean ab = (w.fromNodeId == idA && w.toNodeId == idB);
            boolean ba = (w.fromNodeId == idB && w.toNodeId == idA);
            if (ab || ba) {
                directWires.add(w);
                continue;
            }
            if (w.toNodeId == idB) bInWires.add(w);
            if (w.fromNodeId == idB) bOutWires.add(w);
            if (w.toNodeId == idA) aInWires.add(w);
            if (w.fromNodeId == idA) aOutWires.add(w);
        }

        bInWires.sort(Comparator.comparingInt(w -> w.toPin));
        bOutWires.sort(Comparator.comparingInt(w -> w.fromPin));
        aInWires.sort(Comparator.comparingInt(w -> w.toPin));
        aOutWires.sort(Comparator.comparingInt(w -> w.fromPin));

        List<Integer> bOutPins = collectDistinctPins(bOutWires);
        List<Integer> aOutPins = collectDistinctPins(aOutWires);

        int bInConnected = bInWires.size();
        int bOutConnected = bOutPins.size();
        int aInCap = source.getInputCount();
        int aOutCap = source.getOutputCount();
        int bInCap = replaced.getInputCount();
        int bOutCap = replaced.getOutputCount();

        boolean bInShort = bInConnected > aInCap;
        boolean bOutShort = bOutConnected > aOutCap;
        boolean aInShort = !deleteReplaced && aInWires.size() > bInCap;
        boolean aOutShort = !deleteReplaced && aOutPins.size() > bOutCap;
        boolean hasShortage = bInShort || bOutShort || aInShort || aOutShort;

        String detail = buildReplaceShortageDetail(
                bInShort, bInConnected, aInCap,
                bOutShort, bOutConnected, aOutCap,
                aInShort || aOutShort);

        if (hasShortage) {
            int mode = Config.SPEC.isLoaded() ? Config.EDITOR_REPLACE_MISMATCH_MODE.get() : 0;
            if (mode == 2) {
                clearPendingReplaceConfirm();
                if (deleteReplaced) xReplaceFirstNodeId = -1;
                else zSwapFirstNodeId = -1;
                showToast("替换提醒：" + detail + "（当前为仅提醒模式，未替换）");
                return;
            }
            if (mode == 0) {
                long now = System.currentTimeMillis();
                boolean confirmed = (pendingReplaceSourceId == idA
                        && pendingReplaceTargetId == idB
                        && pendingReplaceDelete == deleteReplaced
                        && now <= pendingReplaceExpireMs);
                if (!confirmed) {
                    pendingReplaceSourceId = idA;
                    pendingReplaceTargetId = idB;
                    pendingReplaceDelete = deleteReplaced;
                    pendingReplaceExpireMs = now + 6000L;
                    // 保留已选替换源，方便玩家直接再次点击目标节点完成二次确认
                    showToast("替换提醒：" + detail + "，再次点击目标节点 #" + idB + " 确认替换（多余线将变为未连接线）");
                    return;
                }
            }
        }

        clearPendingReplaceConfirm();
        if (deleteReplaced) xReplaceFirstNodeId = -1;
        else zSwapFirstNodeId = -1;

        pushUndoSnapshot();
        if (deleteReplaced) {
            source.x = replaced.x;
            source.y = replaced.y;
            // 删除源节点原有连接与两节点之间的直连，将被替换节点的连线迁移过来
            target.getWires().removeIf(w -> !w.disconnected && (w.fromNodeId == idA || w.toNodeId == idA));
            target.getWires().removeAll(directWires);
        } else {
            int tx = source.x, ty = source.y;
            source.x = replaced.x;
            source.y = replaced.y;
            replaced.x = tx;
            replaced.y = ty;
        }

        int detachedCount = 0;
        detachedCount += remapInputWiresToNode(bInWires, source);
        detachedCount += remapOutputWiresToNode(bOutWires, bOutPins, source);

        if (!deleteReplaced) {
            detachedCount += remapInputWiresToNode(aInWires, replaced);
            detachedCount += remapOutputWiresToNode(aOutWires, aOutPins, replaced);
            for (GraphWire w : directWires) {
                w.disconnected = true;
                w.disconnectedFrom = false;
                w.toNodeId = -1;
                w.toPin = 0;
                GraphNode anchor = target.getNode(w.fromNodeId);
                w.freeX = anchor != null ? outputPinWorldX(anchor) + 18 : source.x - 16;
                w.freeY = anchor != null ? outputPinWorldY(anchor, 0) : source.y;
                detachedCount++;
            }
        } else {
            target.removeNode(idB);
        }

        // 若替换后意外成环，自动将替换节点新增连线中导致闭环的输入线转为未连接线
        if (target.compileTopologicalOrder() == null) {
            for (GraphWire w : bInWires) {
                if (!w.disconnected && w.toNodeId == idA) {
                    w.disconnected = true;
                    w.disconnectedFrom = false;
                    w.toNodeId = -1;
                    w.toPin = 0;
                    w.freeX = inputPinWorldX(source) - 16;
                    w.freeY = inputPinWorldY(source, 0) + (detachedCount + 1) * 14;
                    detachedCount++;
                    if (target.compileTopologicalOrder() != null) break;
                }
            }
        }

        selectedNodeIds.clear();
        selectedNodeIds.add(idA);
        lastWireCacheSig = Long.MIN_VALUE;
        if (editingModule == null) syncGraphToServer();

        if (detachedCount > 0) {
            String action = deleteReplaced ? ("替换并删除 #" + idB) : ("替换节点 #" + idB);
            String reason = detail.isEmpty() ? "" : (detail + "，");
            showToast("已用 #" + idA + " " + action + "（" + reason + detachedCount + " 条多余连线已变为未连接线）");
        } else if (deleteReplaced) {
            showToast("已用节点 #" + idA + " 替换并删除节点 #" + idB);
        } else {
            showToast("已用节点 #" + idA + " 替换节点 #" + idB);
        }
    }

    private List<Integer> collectDistinctPins(List<GraphWire> outWires) {
        List<Integer> pins = new ArrayList<>();
        for (GraphWire w : outWires) {
            if (!pins.contains(w.fromPin)) {
                pins.add(w.fromPin);
            }
        }
        pins.sort(Integer::compareTo);
        return pins;
    }

    private String buildReplaceShortageDetail(boolean bInShort, int bInConn, int aInCap,
                                              boolean bOutShort, int bOutConn, int aOutCap,
                                              boolean swapBackShort) {
        List<String> parts = new ArrayList<>();
        if (bInShort) parts.add("输入接口不足(" + bInConn + "->" + aInCap + ")");
        if (bOutShort) parts.add("输出接口不足(" + bOutConn + "->" + aOutCap + ")");
        if (swapBackShort) parts.add("互换回原节点接口不足");
        return String.join("，", parts);
    }

    private int remapInputWiresToNode(List<GraphWire> inWires, GraphNode destNode) {
        int cap = destNode.getInputCount();
        boolean preserveExact = !inWires.isEmpty() && inWires.get(inWires.size() - 1).toPin < cap;
        int detached = 0;
        for (int i = 0; i < inWires.size(); i++) {
            GraphWire w = inWires.get(i);
            if (i < cap) {
                w.toNodeId = destNode.id;
                w.toPin = preserveExact ? w.toPin : i;
                w.disconnected = false;
                w.disconnectedFrom = false;
            } else {
                w.disconnected = true;
                w.disconnectedFrom = false;
                w.toNodeId = -1;
                w.toPin = 0;
                w.freeX = inputPinWorldX(destNode) - 16;
                w.freeY = inputPinWorldY(destNode, Math.max(0, cap - 1)) + (detached + 1) * 14;
                detached++;
            }
        }
        return detached;
    }

    private int remapOutputWiresToNode(List<GraphWire> outWires, List<Integer> distinctPins, GraphNode destNode) {
        int cap = destNode.getOutputCount();
        boolean preserveExact = !distinctPins.isEmpty() && distinctPins.get(distinctPins.size() - 1) < cap;
        Map<Integer, Integer> pinMap = new HashMap<>();
        for (int i = 0; i < distinctPins.size() && i < cap; i++) {
            int oldPin = distinctPins.get(i);
            pinMap.put(oldPin, preserveExact ? oldPin : i);
        }
        int detached = 0;
        for (GraphWire w : outWires) {
            Integer mapped = pinMap.get(w.fromPin);
            if (mapped != null) {
                w.fromNodeId = destNode.id;
                w.fromPin = mapped;
                w.disconnected = false;
                w.disconnectedFrom = false;
            } else {
                w.disconnected = true;
                w.disconnectedFrom = true;
                w.fromNodeId = -1;
                w.fromPin = 0;
                w.freeX = outputPinWorldX(destNode) + 16;
                w.freeY = outputPinWorldY(destNode, Math.max(0, cap - 1)) + (detached + 1) * 14;
                detached++;
            }
        }
        return detached;
    }

    private GraphNode findNodeAtWorld(NodeGraph graph, double wx, double wy) {
        List<GraphNode> nodes = graph.getNodes();
        for (int i = nodes.size() - 1; i >= 0; i--) {
            GraphNode n = nodes.get(i);
            int nh = getNodeHeight(n);
            if (wx >= n.x && wx <= n.x + NODE_W && wy >= n.y && wy <= n.y + nh) {
                return n;
            }
        }
        return null;
    }
}
