package com.minecart.create_electronic_revolution.init.blockentity.frontend;

import com.minecart.create_electronic_revolution.computer.graph.SimpleChannelBus;
import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.init.item.custom.NetworkConnectorItem;
import com.minecart.create_electronic_revolution.wireless.CableNetworkManager;
import com.minecart.create_electronic_revolution.wireless.WirelessNetworkManager;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.minecart.create_electronic_revolution.init.block.custom.frontend.ControlConsoleBlock;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;

/**
 * 模块化控制台方块实体：
 * - 支持同朝向相邻控制台无缝合并为 W×D 矩形大面板（每格 32×32 精细网格，最大 4×4 方块）。
 * - 支持 8 种可自由摆放与缩放（受尺寸限制）的 3D 控件：按钮、拉杆、二态开关、滑杆、旋钮、机械表盘、指示灯、微型屏。
 * - 支持为按钮/开关/灯等自定义颜色，为滑杆与机械表盘设置低/中/高三段刻度颜色。
 */
public class ControlConsoleBlockEntity extends BlockEntity implements NetworkConnectorItem.IWirelessBindable, IHaveGoggleInformation {

    public static final int GRID_PER_BLOCK = 32;
    public static final int MAX_MERGE_SPAN = 4;
    /** 控制台外框（后挡板、左右阶梯侧翼、前沿黄铜压条）占用的网格禁放边距 */
    public static final int MARGIN_SIDE = 3;
    public static final int MARGIN_BACK = 5;
    public static final int MARGIN_FRONT = 2;

    public static final int TYPE_NONE = 0;
    public static final int TYPE_BUTTON = 1;
    public static final int TYPE_LEVER = 2;
    public static final int TYPE_SWITCH = 3;
    public static final int TYPE_SLIDER = 4;
    public static final int TYPE_DIAL = 5;
    public static final int TYPE_GAUGE = 6;
    public static final int TYPE_LAMP = 7;
    public static final int TYPE_MINI_DISPLAY = 8;
    public static final int TYPE_KEYPAD = 9;

    public static final String[] TYPE_NAMES = {
            "空位", "按钮", "拉杆", "开关", "滑杆", "旋钮", "机械表盘", "指示灯", "微型屏", "数字输入盘"
    };

    public static final int[] WIDGET_COLORS = {
            0xFF47C96B, // 翠绿
            0xFFE05252, // 警报红
            0xFFF2C94C, // 琥珀黄
            0xFF4EA8DE, // 冰蓝
            0xFFF28C38, // 工业橙
            0xFFE8E6DF, // 象牙白
            0xFFA86BF2, // 紫晶
            0xFF39D2C0, // 青绿
            0xFFF06292, // 玫红
            0xFF90A4AE  // 钢灰
    };

    public static final String[] COLOR_NAMES = {
            "翠绿", "警报红", "琥珀黄", "冰蓝", "工业橙", "象牙白", "紫晶", "青绿", "玫红", "钢灰"
    };

    /** 返回各控件类型的 {defaultW, defaultH, minW, minH, maxW, maxH}（单位：32×32 网格） */
    public static int[] getSizeBounds(int type) {
        return switch (type) {
            case TYPE_BUTTON ->       new int[]{6, 6, 4, 4, 16, 16};
            case TYPE_LEVER ->        new int[]{6, 8, 4, 6, 14, 18};
            case TYPE_SWITCH ->       new int[]{6, 6, 4, 4, 14, 14};
            case TYPE_SLIDER ->       new int[]{16, 6, 6, 6, 32, 24};
            case TYPE_DIAL ->         new int[]{8, 8, 6, 6, 18, 18};
            case TYPE_GAUGE ->        new int[]{12, 12, 8, 8, 28, 28};
            case TYPE_LAMP ->         new int[]{5, 5, 4, 4, 14, 14};
            case TYPE_MINI_DISPLAY -> new int[]{14, 8, 8, 6, 32, 24};
            case TYPE_KEYPAD ->       new int[]{12, 16, 10, 12, 22, 26};
            default ->                new int[]{6, 6, 4, 4, 16, 16};
        };
    }

    public static class ConsoleWidget {
        public int id;
        public int type;
        public int gx, gy, gw, gh; // 32×32 网格坐标与宽高
        public String label;
        public String channel;
        public int colorIndex;     // 主色（按钮/开关/拉杆/旋钮/灯/微屏）
        public int lowColorIndex;  // 滑杆/表盘 低刻度颜色
        public int midColorIndex;  // 滑杆/表盘 中刻度颜色
        public int highColorIndex; // 滑杆/表盘 高刻度颜色
        public float lowSplit;     // 低段与中段的分界比例 (0.05..0.90)
        public float highSplit;    // 中段与高段的分界比例 (0.10..0.95)
        public double minValue;
        public double maxValue;
        public double step;
        public double currentValue;
        public int pulseTicks;
        public String inputBuffer = "";
        public int dialSegments = 100; // 2..8: 小灯分段显示; >8(最高100=1%): 弧形刻度表

        public ConsoleWidget() {
            this(1, TYPE_BUTTON, MARGIN_SIDE, MARGIN_BACK);
        }

        public ConsoleWidget(int id, int type, int gx, int gy) {
            this.id = id;
            this.type = Math.max(1, Math.min(TYPE_KEYPAD, type));
            int[] b = getSizeBounds(this.type);
            this.gx = gx;
            this.gy = gy;
            this.gw = b[0];
            this.gh = b[1];
            this.label = TYPE_NAMES[this.type];
            this.channel = "";
            this.colorIndex = 0;
            this.lowColorIndex = 0;  // 绿
            this.midColorIndex = 2;  // 黄
            this.highColorIndex = 1; // 红
            this.lowSplit = 0.50F;
            this.highSplit = 0.80F;
            this.minValue = 0.0;
            this.maxValue = (this.type == TYPE_SLIDER || this.type == TYPE_DIAL || this.type == TYPE_GAUGE) ? 100.0 : 1.0;
            this.step = (this.type == TYPE_SLIDER) ? 10.0 : 1.0;
            this.currentValue = 0.0;
            this.pulseTicks = 0;
        }

        public ConsoleWidget copy() {
            ConsoleWidget w = new ConsoleWidget(id, type, gx, gy);
            w.gw = this.gw;
            w.gh = this.gh;
            w.label = this.label;
            w.channel = this.channel;
            w.colorIndex = this.colorIndex;
            w.lowColorIndex = this.lowColorIndex;
            w.midColorIndex = this.midColorIndex;
            w.highColorIndex = this.highColorIndex;
            w.lowSplit = this.lowSplit;
            w.highSplit = this.highSplit;
            w.minValue = this.minValue;
            w.maxValue = this.maxValue;
            w.step = this.step;
            w.currentValue = this.currentValue;
            w.pulseTicks = this.pulseTicks;
            w.dialSegments = Math.max(2, Math.min(100, this.dialSegments));
            return w;
        }

        public void clampSplits() {
            lowSplit = Math.max(0.05F, Math.min(0.90F, lowSplit));
            highSplit = Math.max(lowSplit + 0.05F, Math.min(0.95F, highSplit));
        }

        public int getScaleColorForFraction(float f) {
            return f < lowSplit ? getLowColorRgb() : (f < highSplit ? getMidColorRgb() : getHighColorRgb());
        }

        public void clampSize() {
            int[] b = getSizeBounds(type);
            gw = Math.max(b[2], Math.min(b[4], gw));
            gh = Math.max(b[3], Math.min(b[5], gh));
        }

        public int getColorRgb() {
            return WIDGET_COLORS[Math.floorMod(colorIndex, WIDGET_COLORS.length)];
        }

        public int getLowColorRgb() {
            return WIDGET_COLORS[Math.floorMod(lowColorIndex, WIDGET_COLORS.length)];
        }

        public int getMidColorRgb() {
            return WIDGET_COLORS[Math.floorMod(midColorIndex, WIDGET_COLORS.length)];
        }

        public int getHighColorRgb() {
            return WIDGET_COLORS[Math.floorMod(highColorIndex, WIDGET_COLORS.length)];
        }

        public CompoundTag toNbt() {
            CompoundTag t = new CompoundTag();
            t.putInt("Id", id);
            t.putInt("Type", type);
            t.putInt("GX", gx);
            t.putInt("GY", gy);
            t.putInt("GW", gw);
            t.putInt("GH", gh);
            t.putString("Label", label == null ? "" : label);
            t.putString("Channel", channel == null ? "" : channel);
            t.putInt("Color", colorIndex);
            t.putInt("LowCol", lowColorIndex);
            t.putInt("MidCol", midColorIndex);
            t.putInt("HighCol", highColorIndex);
            t.putFloat("LowSplit", lowSplit);
            t.putFloat("HighSplit", highSplit);
            t.putDouble("MinVal", minValue);
            t.putDouble("MaxVal", maxValue);
            t.putDouble("Step", step);
            t.putDouble("CurVal", currentValue);
            t.putInt("Pulse", pulseTicks);
            t.putInt("DialSeg", Math.max(2, Math.min(100, dialSegments)));
            if (inputBuffer != null && !inputBuffer.isEmpty()) t.putString("InputBuf", inputBuffer);
            return t;
        }

        public static ConsoleWidget fromNbt(CompoundTag t) {
            int type = Math.max(1, Math.min(TYPE_KEYPAD, t.getInt("Type")));
            ConsoleWidget w = new ConsoleWidget(Math.max(1, t.getInt("Id")), type, t.getInt("GX"), t.getInt("GY"));
            w.gw = t.contains("GW") ? t.getInt("GW") : w.gw;
            w.gh = t.contains("GH") ? t.getInt("GH") : w.gh;
            w.clampSize();
            w.label = t.getString("Label");
            w.channel = t.getString("Channel");
            w.colorIndex = Math.floorMod(t.getInt("Color"), WIDGET_COLORS.length);
            w.lowColorIndex = t.contains("LowCol") ? Math.floorMod(t.getInt("LowCol"), WIDGET_COLORS.length) : 0;
            w.midColorIndex = t.contains("MidCol") ? Math.floorMod(t.getInt("MidCol"), WIDGET_COLORS.length) : 2;
            w.highColorIndex = t.contains("HighCol") ? Math.floorMod(t.getInt("HighCol"), WIDGET_COLORS.length) : 1;
            w.lowSplit = t.contains("LowSplit") ? t.getFloat("LowSplit") : 0.50F;
            w.highSplit = t.contains("HighSplit") ? t.getFloat("HighSplit") : 0.80F;
            w.clampSplits();
            w.minValue = t.getDouble("MinVal");
            w.maxValue = t.contains("MaxVal") ? t.getDouble("MaxVal") : 1.0;
            w.step = t.contains("Step") && t.getDouble("Step") > 0 ? t.getDouble("Step") : 1.0;
            w.currentValue = t.getDouble("CurVal");
            w.pulseTicks = t.getInt("Pulse");
            w.dialSegments = t.contains("DialSeg") ? Math.max(2, Math.min(100, t.getInt("DialSeg"))) : 100;
            w.inputBuffer = t.getString("InputBuf");
            return w;
        }
    }

    private String consoleTitle = "自定义控制台";
    private BlockPos controllerPos;
    private int spanW = 1; // 沿玩家左右方向（+U）的方块数
    private int spanD = 1; // 沿玩家远近方向（+V）的方块数
    private final List<ConsoleWidget> widgets = new ArrayList<>();
    private int nextWidgetId = 1;
    private int tickCounter = 0;
    private boolean waxed = false;
    private boolean autoGroupEnabled = true;
    /** 动力合成器式共享边断开掩码（按 6 向 Direction.get3DDataValue() 位标记） */
    private int crafterSeveredMask = 0;
    private int netSyncTicker = 0;
    private @Nullable BlockPos boundTerminal = null;
    private long wiredRefreshTick = -1000L;
    private boolean signalOnline = false;
    private int lastHops = -1;

    @Override
    public void bindToTerminal(BlockPos terminalPos) {
        ControlConsoleBlockEntity ctrl = resolveController();
        if (terminalPos == null) return;
        ctrl.boundTerminal = terminalPos.immutable();
        ctrl.netSyncTicker = 20;
        if (ctrl.level != null && !ctrl.level.isClientSide) {
            ctrl.syncConsoleNetworkNow(ctrl.level, ctrl.worldPosition);
        }
        ctrl.setChanged();
        ctrl.syncToTrackingClients();
    }

    public @Nullable BlockPos getBoundTerminal() {
        return resolveController().boundTerminal;
    }

    public void setWiredTerminal(BlockPos terminalPos) {
        ControlConsoleBlockEntity ctrl = resolveController();
        if (terminalPos == null) return;
        boolean changed = !terminalPos.equals(ctrl.boundTerminal);
        ctrl.boundTerminal = terminalPos.immutable();
        if (ctrl.level != null) {
            ctrl.wiredRefreshTick = ctrl.level.getGameTime();
            if (!ctrl.level.isClientSide && changed) {
                ctrl.syncConsoleNetworkNow(ctrl.level, ctrl.worldPosition);
            }
        }
        if (changed) {
            ctrl.netSyncTicker = 20;
            ctrl.setChanged();
            ctrl.syncToTrackingClients();
        }
    }

    public void refreshExternalNetworkLink(@Nullable BlockPos terminalPos, boolean wired) {
        ControlConsoleBlockEntity ctrl = resolveController();
        if (terminalPos != null && ctrl.boundTerminal == null) {
            ctrl.boundTerminal = terminalPos.immutable();
            ctrl.setChanged();
        }
        if (wired && ctrl.level != null) {
            ctrl.wiredRefreshTick = ctrl.level.getGameTime();
        }
    }

    public boolean isWiredLinked() {
        ControlConsoleBlockEntity ctrl = resolveController();
        return ctrl.level != null && (ctrl.level.getGameTime() - ctrl.wiredRefreshTick) <= 80L;
    }

    public double readWidgetChannel(String channelName) {
        ControlConsoleBlockEntity ctrl = resolveController();
        if (channelName != null && !channelName.isBlank()) {
            for (ConsoleWidget w : ctrl.widgets) {
                if (w != null && (channelName.equals(ctrl.resolvedBusChannel(w)) || channelName.equals(w.channel))) {
                    return w.currentValue;
                }
            }
        }
        for (ConsoleWidget w : ctrl.widgets) {
            if (w != null && (w.type == TYPE_BUTTON || w.type == TYPE_LEVER || w.type == TYPE_SWITCH
                    || w.type == TYPE_SLIDER || w.type == TYPE_DIAL || w.type == TYPE_KEYPAD)) {
                return w.currentValue;
            }
        }
        return 0.0;
    }

    public boolean writeWidgetChannel(String channelName, double value) {
        ControlConsoleBlockEntity ctrl = resolveController();
        boolean updated = false;
        for (ConsoleWidget w : ctrl.widgets) {
            if (w == null) continue;
            boolean isInputWidget = (w.type == TYPE_LAMP || w.type == TYPE_MINI_DISPLAY || w.type == TYPE_GAUGE);
            if (!isInputWidget) continue;
            if ((channelName == null || channelName.isBlank() || channelName.equals(ctrl.resolvedBusChannel(w)) || channelName.equals(w.channel))
                    && Math.abs(w.currentValue - value) > 1e-4) {
                w.currentValue = value;
                updated = true;
            }
        }
        if (updated) {
            ctrl.setChanged();
            ctrl.syncToTrackingClients();
        }
        return updated;
    }

    public boolean isAutoGroupEnabled() { return resolveController().autoGroupEnabled; }
    public void setAutoGroupEnabled(boolean enabled) {
        ControlConsoleBlockEntity ctrl = resolveController();
        ctrl.autoGroupEnabled = enabled;
        ctrl.setChanged();
        ctrl.syncToTrackingClients();
    }
    public boolean isEdgeSevered(Direction dir) {
        return dir != null && (crafterSeveredMask & (1 << dir.get3DDataValue())) != 0;
    }
    public void setEdgeSevered(Direction dir, boolean severed) {
        if (dir == null) return;
        int bit = 1 << dir.get3DDataValue();
        if (severed) crafterSeveredMask |= bit; else crafterSeveredMask &= ~bit;
        setChanged();
        syncToTrackingClients();
    }
    public static boolean toggleCrafterConnection(Level level, BlockPos pos, Direction edgeDir, Player player) {
        if (level == null || level.isClientSide || edgeDir == null) return false;
        BlockState st = level.getBlockState(pos);
        if (!(st.getBlock() instanceof ControlConsoleBlock cb)) return false;
        Direction facing = st.getValue(ControlConsoleBlock.FACING);
        boolean vertical = cb.isVertical();
        BlockPos nbPos = pos.relative(edgeDir);
        if (!isMatchingConsole(level, nbPos, facing, vertical)) return false;
        if (!(level.getBlockEntity(pos) instanceof ControlConsoleBlockEntity beA)
                || !(level.getBlockEntity(nbPos) instanceof ControlConsoleBlockEntity beB)) return false;
        if (beA.resolveController().isWaxed() || beB.resolveController().isWaxed()) {
            if (player != null) {
                player.displayClientMessage(Component.literal("控制台已涂蜡锁定，请先用斧头除蜡后再拆分/合并")
                        .withStyle(ChatFormatting.RED), true);
            }
            return false;
        }
        boolean nextSevered = !beA.isEdgeSevered(edgeDir);
        beA.setEdgeSevered(edgeDir, nextSevered);
        beB.setEdgeSevered(edgeDir.getOpposite(), nextSevered);
        rebuildMultiblockAround(level, pos, facing, vertical);
        rebuildMultiblockAround(level, nbPos, facing, vertical);
        level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.7F, nextSevered ? 0.85F : 1.25F);
        if (player != null) {
            player.displayClientMessage(Component.literal(nextSevered ? "已断开控制台共享边（独立面板）" : "已重新连接控制台共享边")
                    .withStyle(nextSevered ? ChatFormatting.YELLOW : ChatFormatting.GREEN), true);
        }
        return true;
    }

    public ControlConsoleBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CONTROL_CONSOLE.get(), pos, state);
        this.controllerPos = pos;
    }

    public boolean isVertical() {
        return getBlockState().getBlock() instanceof ControlConsoleBlock cb && cb.isVertical();
    }

    public int getMarginSide() {
        return isVertical() ? 1 : 2;
    }

    public int getMarginBack() {
        return isVertical() ? 1 : 2;
    }

    public int getMarginFront() {
        return 1;
    }

    public boolean isWaxed() {
        return resolveController().waxed;
    }

    public void setWaxed(boolean waxed) {
        ControlConsoleBlockEntity ctrl = resolveController();
        ctrl.waxed = waxed;
        ctrl.setChanged();
        ctrl.syncToTrackingClients();
    }

    public boolean isController() {
        return controllerPos == null || controllerPos.equals(worldPosition);
    }

    public BlockPos getControllerPos() {
        return controllerPos == null ? worldPosition : controllerPos;
    }

    public ControlConsoleBlockEntity resolveController() {
        if (isController() || level == null) {
            return this;
        }
        if (level.getBlockEntity(controllerPos) instanceof ControlConsoleBlockEntity ctrl) {
            return ctrl;
        }
        return this;
    }

    public int getSpanW() {
        return Math.max(1, spanW);
    }

    public int getSpanD() {
        return Math.max(1, spanD);
    }

    public int getTotalGridW() {
        return getSpanW() * GRID_PER_BLOCK;
    }

    public int getTotalGridH() {
        return getSpanD() * GRID_PER_BLOCK;
    }

    public String getConsoleTitle() {
        return consoleTitle;
    }

    /** 由计算机网络设备分组改名时同步更新控制台方块标题 */
    public void setConsoleTitleFromNetwork(String newTitle) {
        if (newTitle == null || newTitle.isBlank()) return;
        ControlConsoleBlockEntity ctrl = resolveController();
        String cleaned = newTitle.trim();
        if (cleaned.startsWith("控制台:")) {
            cleaned = cleaned.substring(4).trim();
        } else if (cleaned.startsWith("控制台：")) {
            cleaned = cleaned.substring(4).trim();
        }
        if (cleaned.isEmpty()) return;
        ctrl.consoleTitle = cleaned;
        if (ctrl.level != null && !ctrl.level.isClientSide) {
            ctrl.syncConsoleNetworkNow(ctrl.level, ctrl.worldPosition);
        }
        ctrl.setChanged();
        ctrl.syncToTrackingClients();
    }

    public List<ConsoleWidget> getWidgets() {
        return widgets;
    }

    public List<ConsoleWidget> copyWidgets() {
        List<ConsoleWidget> out = new ArrayList<>(widgets.size());
        for (ConsoleWidget w : widgets) {
            out.add(w.copy());
        }
        return out;
    }

    public int allocateWidgetId() {
        return nextWidgetId++;
    }

    @Nullable
    public ConsoleWidget findWidgetAt(double gx, double gy) {
        for (int i = widgets.size() - 1; i >= 0; i--) {
            ConsoleWidget w = widgets.get(i);
            if (gx >= w.gx && gx <= w.gx + w.gw && gy >= w.gy && gy <= w.gy + w.gh) {
                return w;
            }
        }
        return null;
    }

    /**
     * 沿本地 UV 坐标轴将同朝向相邻控制台无缝合并为矩形多方块面板（最大 4×4）。
     */
    public static void rebuildMultiblockAround(Level level, BlockPos origin, Direction facing) {
        rebuildMultiblockAround(level, origin, facing, false);
    }

    public static void rebuildMultiblockAround(Level level, BlockPos origin, Direction facing, boolean vertical) {
        if (level == null || level.isClientSide) {
            return;
        }
        // BFS 收集所有同朝向同高度的连通控制台
        Set<BlockPos> visited = new HashSet<>();
        Queue<BlockPos> queue = new ArrayDeque<>();
        BlockPos seed = null;
        Direction rightDir = rightDirection(facing);
        Direction[] searchDirs = vertical
                ? new Direction[]{rightDir, rightDir.getOpposite(), Direction.UP, Direction.DOWN}
                : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
        if (isMatchingConsole(level, origin, facing, vertical)) {
            seed = origin;
        } else {
            for (Direction d : searchDirs) {
                BlockPos nb = origin.relative(d);
                if (isMatchingConsole(level, nb, facing, vertical)) {
                    seed = nb;
                    break;
                }
            }
        }
        if (seed == null) return;

        queue.add(seed);
        visited.add(seed);
        while (!queue.isEmpty() && visited.size() < 64) {
            BlockPos cur = queue.poll();
            ControlConsoleBlockEntity curBe = level.getBlockEntity(cur) instanceof ControlConsoleBlockEntity cbe ? cbe : null;
            for (Direction d : searchDirs) {
                if (curBe != null && curBe.isEdgeSevered(d)) continue;
                BlockPos nb = cur.relative(d);
                if (!visited.contains(nb) && isMatchingConsole(level, nb, facing, vertical)) {
                    if (level.getBlockEntity(nb) instanceof ControlConsoleBlockEntity nbBe && nbBe.isEdgeSevered(d.getOpposite())) {
                        continue;
                    }
                    visited.add(nb);
                    queue.add(nb);
                }
            }
        }

        // 先将所有成员重置为独立 1×1，同时汇总已有控件
        List<ConsoleWidget> collected = new ArrayList<>();
        String preservedTitle = "自定义控制台";
        for (BlockPos p : visited) {
            if (level.getBlockEntity(p) instanceof ControlConsoleBlockEntity be) {
                if (!be.widgets.isEmpty()) {
                    for (ConsoleWidget w : be.widgets) {
                        collected.add(w.copy());
                    }
                    if (!be.consoleTitle.isBlank()) {
                        preservedTitle = be.consoleTitle;
                    }
                }
            }
        }

        // 计算在玩家视角本地 (U, V) 坐标系下的最小/最大坐标
        Direction nearDir = vertical ? Direction.UP : nearDirection(facing);
        boolean preservedWaxed = false;
        BlockPos preservedBound = null;
        for (BlockPos p : visited) {
            if (level.getBlockEntity(p) instanceof ControlConsoleBlockEntity be) {
                if (be.waxed) preservedWaxed = true;
                if (preservedBound == null && be.boundTerminal != null) preservedBound = be.boundTerminal;
            }
        }

        int minU = Integer.MAX_VALUE, maxU = Integer.MIN_VALUE;
        int minV = Integer.MAX_VALUE, maxV = Integer.MIN_VALUE;
        for (BlockPos p : visited) {
            int dx = p.getX() - seed.getX();
            int dy = p.getY() - seed.getY();
            int dz = p.getZ() - seed.getZ();
            int u = dx * rightDir.getStepX() + dz * rightDir.getStepZ();
            int v = vertical ? dy : (dx * nearDir.getStepX() + dz * nearDir.getStepZ());
            minU = Math.min(minU, u);
            maxU = Math.max(maxU, u);
            minV = Math.min(minV, v);
            maxV = Math.max(maxV, v);
        }

        int rectW = maxU - minU + 1;
        int rectD = maxV - minV + 1;
        boolean isFullRect = rectW <= MAX_MERGE_SPAN && rectD <= MAX_MERGE_SPAN && visited.size() == rectW * rectD;

        if (isFullRect) {
            BlockPos ctrlPos = seed.relative(rightDir, minU).relative(nearDir, minV);
            for (BlockPos p : visited) {
                if (level.getBlockEntity(p) instanceof ControlConsoleBlockEntity be) {
                    be.controllerPos = ctrlPos;
                    be.spanW = rectW;
                    be.spanD = rectD;
                    if (p.equals(ctrlPos)) {
                        be.consoleTitle = preservedTitle;
                        be.waxed = preservedWaxed;
                        be.boundTerminal = preservedBound;
                        be.widgets.clear();
                        int maxW = rectW * GRID_PER_BLOCK;
                        int maxH = rectD * GRID_PER_BLOCK;
                        int nextId = 1;
                        for (ConsoleWidget w : collected) {
                            w.id = nextId++;
                            w.clampSize();
                            w.gx = Math.max(0, Math.min(maxW - w.gw, w.gx));
                            w.gy = Math.max(0, Math.min(maxH - w.gh, w.gy));
                            be.widgets.add(w);
                        }
                        be.nextWidgetId = nextId;
                    } else {
                        be.widgets.clear();
                    }
                    be.setChanged();
                    be.syncToTrackingClients();
                }
            }
        } else {
            // 非完整矩形或超过 4×4 时各自保持 1×1 独立工作
            for (BlockPos p : visited) {
                if (level.getBlockEntity(p) instanceof ControlConsoleBlockEntity be) {
                    be.controllerPos = p;
                    be.spanW = 1;
                    be.spanD = 1;
                    be.widgets.removeIf(w -> w.gx + w.gw > GRID_PER_BLOCK || w.gy + w.gh > GRID_PER_BLOCK);
                    be.setChanged();
                    be.syncToTrackingClients();
                }
            }
        }
    }

    private static boolean isMatchingConsole(Level level, BlockPos pos, Direction facing, boolean vertical) {
        BlockState st = level.getBlockState(pos);
        return st.getBlock() instanceof ControlConsoleBlock cb
                && cb.isVertical() == vertical
                && st.getValue(ControlConsoleBlock.FACING) == facing;
    }

    public static Direction rightDirection(Direction facing) {
        return switch (facing) {
            case NORTH -> Direction.WEST;
            case SOUTH -> Direction.EAST;
            case EAST -> Direction.NORTH;
            case WEST -> Direction.SOUTH;
            default -> Direction.EAST;
        };
    }

    public static Direction nearDirection(Direction facing) {
        return facing;
    }

    /** 返回在生存模式下添加该控制台组件所需消耗的对应物品（1 个）。 */
    @Nullable
    public static Item getWidgetCostItem(int type) {
        return switch (type) {
            case TYPE_BUTTON -> Items.STONE_BUTTON;
            case TYPE_LEVER -> Items.LEVER;
            case TYPE_SWITCH -> Items.REPEATER;
            case TYPE_SLIDER -> Items.COMPARATOR;
            case TYPE_DIAL -> Items.COPPER_INGOT;
            case TYPE_GAUGE -> Items.COMPASS;
            case TYPE_LAMP -> Items.REDSTONE_LAMP;
            case TYPE_MINI_DISPLAY -> Items.GLASS_PANE;
            default -> null;
        };
    }

    public static int countItemInInventory(Player player, Item item) {
        if (player == null || item == null) return 0;
        int total = 0;
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (!st.isEmpty() && st.is(item)) {
                total += st.getCount();
            }
        }
        return total;
    }

    public static void consumeItemFromInventory(Player player, Item item, int count) {
        if (player == null || item == null || count <= 0) return;
        int left = count;
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize() && left > 0; i++) {
            ItemStack st = inv.getItem(i);
            if (!st.isEmpty() && st.is(item)) {
                int take = Math.min(left, st.getCount());
                st.shrink(take);
                left -= take;
            }
        }
        inv.setChanged();
    }

    /**
     * 服务端带玩家物品校验的配置保存：
     * 生存模式下按各组件净增减数量自动扣除新增组件物品、返还移除组件物品；创造模式免消耗。
     */
    public void applyConfigWithPlayer(@Nullable ServerPlayer player, String title, List<ConsoleWidget> updated) {
        applyConfigWithPlayer(player, title, updated, resolveController().autoGroupEnabled);
    }

    public void applyConfigWithPlayer(@Nullable ServerPlayer player, String title, List<ConsoleWidget> updated, boolean autoGroup) {
        resolveController().autoGroupEnabled = autoGroup;
        ControlConsoleBlockEntity ctrl = resolveController();
        if (ctrl.isWaxed()) {
            if (player != null) {
                player.displayClientMessage(Component.literal("控制台已涂蜡锁定，请先使用斧头除蜡")
                        .withStyle(ChatFormatting.RED), true);
            }
            return;
        }
        if (player != null && !player.isCreative()) {
            int[] oldCounts = new int[TYPE_KEYPAD + 1];
            int[] newCounts = new int[TYPE_KEYPAD + 1];
            for (ConsoleWidget w : ctrl.widgets) {
                if (w != null && w.type > TYPE_NONE && w.type <= TYPE_KEYPAD) {
                    oldCounts[w.type]++;
                }
            }
            if (updated != null) {
                for (ConsoleWidget w : updated) {
                    if (w != null && w.type > TYPE_NONE && w.type <= TYPE_KEYPAD) {
                        newCounts[w.type]++;
                    }
                }
            }
            // 先校验所有净增加的组件物品是否足够
            for (int t = TYPE_BUTTON; t <= TYPE_KEYPAD; t++) {
                int delta = newCounts[t] - oldCounts[t];
                if (delta > 0) {
                    Item cost = getWidgetCostItem(t);
                    if (cost != null && countItemInInventory(player, cost) < delta) {
                        player.displayClientMessage(
                                Component.literal("控制台添加「" + TYPE_NAMES[t] + "」需要 " + delta + "×"
                                        + cost.getDescription().getString() + "（背包物品不足）")
                                        .withStyle(ChatFormatting.RED),
                                true);
                        ctrl.syncToTrackingClients();
                        return;
                    }
                }
            }
            // 执行扣除与返还
            for (int t = TYPE_BUTTON; t <= TYPE_KEYPAD; t++) {
                int delta = newCounts[t] - oldCounts[t];
                Item cost = getWidgetCostItem(t);
                if (cost == null || delta == 0) continue;
                if (delta > 0) {
                    consumeItemFromInventory(player, cost, delta);
                } else {
                    player.getInventory().placeItemBackInInventory(new ItemStack(cost, -delta));
                }
            }
        }
        ctrl.applyConfig(title, updated);
    }

    /** 当整个控制台被彻底拆除（无剩余合并方块）时，掉落已安装组件对应的物品。 */
    public void dropAllWidgetItems(Level level, BlockPos dropPos) {
        if (level == null || level.isClientSide) return;
        for (ConsoleWidget w : widgets) {
            Item cost = getWidgetCostItem(w.type);
            if (cost != null) {
                Containers.dropItemStack(level, dropPos.getX() + 0.5, dropPos.getY() + 0.5, dropPos.getZ() + 0.5, new ItemStack(cost, 1));
            }
        }
        widgets.clear();
    }

    public void applyConfig(String title, List<ConsoleWidget> updated) {
        ControlConsoleBlockEntity ctrl = resolveController();
        java.util.Map<Integer, String> oldChById = new java.util.HashMap<>();
        for (ConsoleWidget ow : ctrl.widgets) {
            if (ow != null) {
                String effOld = ctrl.resolvedBusChannel(ow);
                if (!effOld.isEmpty()) {
                    oldChById.put(ow.id, effOld);
                }
            }
        }
        ctrl.consoleTitle = (title == null || title.isBlank()) ? "自定义控制台" : title.trim();
        ctrl.widgets.clear();
        int maxW = ctrl.getTotalGridW();
        int maxH = ctrl.getTotalGridH();
        int minX = ctrl.getMarginSide();
        int maxX = Math.max(minX + 4, maxW - ctrl.getMarginSide());
        int minY = ctrl.getMarginBack();
        int maxY = Math.max(minY + 4, maxH - ctrl.getMarginFront());
        int usableW = maxX - minX;
        int usableH = maxY - minY;
        int maxId = 0;
        if (updated != null) {
            for (ConsoleWidget raw : updated) {
                if (raw == null || raw.type <= TYPE_NONE || raw.type > TYPE_KEYPAD) continue;
                ConsoleWidget w = raw.copy();
                w.clampSize();
                w.gw = Math.min(w.gw, usableW);
                w.gh = Math.min(w.gh, usableH);
                w.gx = Math.max(minX, Math.min(maxX - w.gw, w.gx));
                w.gy = Math.max(minY, Math.min(maxY - w.gh, w.gy));
                if (w.id <= 0) w.id = maxId + 1;
                if (w.channel == null || w.channel.isBlank()) {
                    w.channel = TYPE_NAMES[Math.max(0, Math.min(TYPE_KEYPAD, w.type))] + "-" + w.id;
                }
                w.dialSegments = Math.max(2, Math.min(100, w.dialSegments));
                maxId = Math.max(maxId, w.id);
                ctrl.widgets.add(w);
            }
        }
        ctrl.nextWidgetId = Math.max(ctrl.nextWidgetId, maxId + 1);
        if (ctrl.level != null && !ctrl.level.isClientSide) {
            for (ConsoleWidget nw : ctrl.widgets) {
                String oldCh = oldChById.get(nw.id);
                String newCh = ctrl.resolvedBusChannel(nw);
                if (oldCh != null && !newCh.isEmpty()) {
                    String lbl = (nw.label == null || nw.label.isBlank())
                            ? (TYPE_NAMES[Math.max(0, Math.min(TYPE_KEYPAD, nw.type))] + "-" + nw.id)
                            : nw.label.trim();
                    WirelessNetworkManager.notifyDeviceRenamed(ctrl.level, ctrl.boundTerminal, oldCh, newCh, lbl);
                }
            }
            ctrl.netSyncTicker = 20;
            ctrl.pushOutputChannels(ctrl.level);
            ctrl.pollInputChannels(ctrl.level);
            ctrl.syncConsoleNetworkNow(ctrl.level, ctrl.worldPosition);
        }
        ctrl.setChanged();
        ctrl.syncToTrackingClients();
    }

    public boolean interactAtGrid(double gx, double gy, Player player, boolean reverse) {
        ControlConsoleBlockEntity ctrl = resolveController();
        if (ctrl.level == null || ctrl.level.isClientSide) {
            return false;
        }
        ConsoleWidget w = ctrl.findWidgetAt(gx, gy);
        if (w == null) {
            return false;
        }
        boolean handled = false;
        if (w.type == TYPE_BUTTON) {
            w.currentValue = w.maxValue;
            w.pulseTicks = 10;
            String _ch = ctrl.resolvedBusChannel(w); if (!_ch.isEmpty()) SimpleChannelBus.write(ctrl.level, _ch, w.currentValue);
            ctrl.level.playSound(null, ctrl.worldPosition, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.7F, 1.1F);
            handled = true;
        } else if (w.type == TYPE_LEVER) {
            boolean isOn = Math.abs(w.currentValue - w.maxValue) < 1e-4;
            w.currentValue = isOn ? w.minValue : w.maxValue;
            String _ch = ctrl.resolvedBusChannel(w); if (!_ch.isEmpty()) SimpleChannelBus.write(ctrl.level, _ch, w.currentValue);
            ctrl.level.playSound(null, ctrl.worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.7F, isOn ? 0.75F : 1.15F);
            handled = true;
        } else if (w.type == TYPE_SWITCH) {
            // 严格二态开关：仅 0 或 1
            boolean isOn = w.currentValue > 0.5;
            w.currentValue = isOn ? 0.0 : 1.0;
            String _ch = ctrl.resolvedBusChannel(w); if (!_ch.isEmpty()) SimpleChannelBus.write(ctrl.level, _ch, w.currentValue);
            ctrl.level.playSound(null, ctrl.worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.65F, isOn ? 0.85F : 1.3F);
            handled = true;
        } else if (w.type == TYPE_SLIDER) {
            double lo = Math.min(w.minValue, w.maxValue);
            double hi = Math.max(w.minValue, w.maxValue);
            double frac;
            if (w.gw >= w.gh) {
                frac = Math.max(0.0, Math.min(1.0, (gx - w.gx - 1.0) / Math.max(1.0, w.gw - 2.0)));
            } else {
                frac = Math.max(0.0, Math.min(1.0, 1.0 - (gy - w.gy - 1.0) / Math.max(1.0, w.gh - 2.0)));
            }
            double rawVal = lo + frac * (hi - lo);
            if (w.step > 0.01) {
                rawVal = lo + Math.round((rawVal - lo) / w.step) * w.step;
            }
            w.currentValue = Math.max(lo, Math.min(hi, rawVal));
            String _ch = ctrl.resolvedBusChannel(w); if (!_ch.isEmpty()) SimpleChannelBus.write(ctrl.level, _ch, w.currentValue);
            ctrl.level.playSound(null, ctrl.worldPosition, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.45F, 1.0F + (float) frac * 0.4F);
            if (player != null) {
                String name = w.label.isBlank() ? "滑杆" : w.label;
                player.displayClientMessage(Component.literal(name + ": " + DisplayMonitorBlockEntity.formatNum(w.currentValue)), true);
            }
            handled = true;
        } else if (w.type == TYPE_DIAL) {
            double lo = Math.min(w.minValue, w.maxValue);
            double hi = Math.max(w.minValue, w.maxValue);
            double range = Math.max(1e-6, hi - lo);
            int segs = Math.max(2, Math.min(100, w.dialSegments));
            int intervals = (segs <= 8) ? (segs - 1) : segs;
            double centerX = w.gx + w.gw * 0.5;
            double centerY = w.gy + w.gh * 0.5;
            double dx = gx - centerX;
            double dy = gy - centerY;
            double dist = Math.hypot(dx, dy);
            double frac;
            if (dist < 0.35) {
                double curFrac = Math.max(0.0, Math.min(1.0, (w.currentValue - lo) / range));
                int idx = (int) Math.round(curFrac * intervals) + (reverse ? -1 : 1);
                if (idx > intervals) idx = 0;
                if (idx < 0) idx = intervals;
                frac = (double) idx / intervals;
            } else {
                // 按点击点相对旋钮中心的顺时针角度 (-135°~+135°) 精确定位并吸附到当前段数精度
                double deg = Math.toDegrees(Math.atan2(dx, -dy));
                double rawFrac = (deg < -135.0) ? 0.0 : ((deg > 135.0) ? 1.0 : (deg + 135.0) / 270.0);
                int idx = (int) Math.round(rawFrac * intervals);
                frac = Math.max(0.0, Math.min(1.0, (double) idx / intervals));
            }
            w.currentValue = Math.max(lo, Math.min(hi, Math.round((lo + frac * range) * 100.0) / 100.0));
            String _ch = ctrl.resolvedBusChannel(w); if (!_ch.isEmpty()) SimpleChannelBus.write(ctrl.level, _ch, w.currentValue);
            ctrl.level.playSound(null, ctrl.worldPosition, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.45F, 0.85F + (float) frac * 0.55F);
            if (player != null) {
                String name = w.label.isBlank() ? "旋钮" : w.label;
                int pct = (int) Math.round(frac * 100.0);
                String extra = (segs <= 8)
                        ? (" [" + ((int) Math.round(frac * intervals) + 1) + "/" + segs + "段]")
                        : (" (" + pct + "%)");
                player.displayClientMessage(Component.literal(name + ": " + DisplayMonitorBlockEntity.formatNum(w.currentValue) + extra), true);
            }
            handled = true;
        } else if (w.type == TYPE_KEYPAD) {
            double relX = Math.max(0.0, Math.min(0.999, (gx - w.gx) / Math.max(1.0, w.gw)));
            double relY = Math.max(0.0, Math.min(0.999, (gy - w.gy) / Math.max(1.0, w.gh)));
            if (relY >= 0.24) {
                int col = Math.min(2, (int) (relX * 3.0));
                int row = Math.min(3, (int) (((relY - 0.24) / 0.76) * 4.0));
                int keyIdx = row * 3 + col; // 0..8 -> 1..9, 9 -> DEL, 10 -> 0, 11 -> OK
                if (w.inputBuffer == null) w.inputBuffer = "";
                if (keyIdx <= 8) {
                    if (w.inputBuffer.length() < 6) {
                        w.inputBuffer = w.inputBuffer + (keyIdx + 1);
                    }
                    ctrl.level.playSound(null, ctrl.worldPosition, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.55F, 1.15F + keyIdx * 0.03F);
                } else if (keyIdx == 10) {
                    if (w.inputBuffer.length() < 6) {
                        w.inputBuffer = w.inputBuffer + "0";
                    }
                    ctrl.level.playSound(null, ctrl.worldPosition, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.55F, 1.05F);
                } else if (keyIdx == 9) {
                    // 删除键
                    if (!w.inputBuffer.isEmpty()) {
                        w.inputBuffer = w.inputBuffer.substring(0, w.inputBuffer.length() - 1);
                    }
                    ctrl.level.playSound(null, ctrl.worldPosition, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.55F, 0.75F);
                } else if (keyIdx == 11) {
                    // 确认键：提交当前 6 位数字到目标频道
                    if (!w.inputBuffer.isEmpty()) {
                        try {
                            double parsed = Double.parseDouble(w.inputBuffer);
                            w.currentValue = parsed;
                            String _ch = ctrl.resolvedBusChannel(w); if (!_ch.isEmpty()) SimpleChannelBus.write(ctrl.level, _ch, w.currentValue);
                            if (player != null) {
                                String name = w.label.isBlank() ? "数字输入盘" : w.label;
                                player.displayClientMessage(Component.literal(name + " 已确认输入: " + w.inputBuffer)
                                        .withStyle(ChatFormatting.GREEN), true);
                            }
                        } catch (NumberFormatException ignored) {}
                        w.inputBuffer = "";
                    }
                    ctrl.level.playSound(null, ctrl.worldPosition, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.5F, 1.35F);
                }
                handled = true;
            }
        }
        if (handled) {
            ctrl.setChanged();
            ctrl.syncToTrackingClients();
        }
        return handled;
    }

    /**
     * 世界内瞄准旋钮/滑杆滚动鼠标滚轮时的精细步进调节（旋钮最高细分至 1%）。
     */
    public boolean scrollAtGrid(double gx, double gy, @Nullable Player player, int stepDir) {
        ControlConsoleBlockEntity ctrl = resolveController();
        if (ctrl.level == null || ctrl.level.isClientSide) {
            return false;
        }
        ConsoleWidget w = ctrl.findWidgetAt(gx, gy);
        if (w == null) {
            return false;
        }
        int dir = stepDir >= 0 ? 1 : -1;
        double lo = Math.min(w.minValue, w.maxValue);
        double hi = Math.max(w.minValue, w.maxValue);
        double range = Math.max(1e-6, hi - lo);
        if (w.type == TYPE_DIAL) {
            int segs = Math.max(2, Math.min(100, w.dialSegments));
            int intervals = (segs <= 8) ? (segs - 1) : segs;
            double curFrac = Math.max(0.0, Math.min(1.0, (w.currentValue - lo) / range));
            int nextIdx = Math.max(0, Math.min(intervals, (int) Math.round(curFrac * intervals) + dir));
            double frac = (double) nextIdx / intervals;
            w.currentValue = Math.max(lo, Math.min(hi, Math.round((lo + frac * range) * 100.0) / 100.0));
            String _ch = ctrl.resolvedBusChannel(w); if (!_ch.isEmpty()) SimpleChannelBus.write(ctrl.level, _ch, w.currentValue);
            ctrl.level.playSound(null, ctrl.worldPosition, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.35F, 0.90F + (float) frac * 0.50F);
            if (player != null) {
                String name = w.label.isBlank() ? "旋钮" : w.label;
                int pct = (int) Math.round(frac * 100.0);
                String extra = (segs <= 8)
                        ? (" [" + (nextIdx + 1) + "/" + segs + "段]")
                        : (" (" + pct + "%)");
                player.displayClientMessage(Component.literal(name + ": " + DisplayMonitorBlockEntity.formatNum(w.currentValue) + extra), true);
            }
            ctrl.setChanged();
            ctrl.syncToTrackingClients();
            return true;
        } else if (w.type == TYPE_SLIDER) {
            double stepVal = (w.step > 0.0) ? Math.min(w.step, range) : (range / 100.0);
            double next = Math.max(lo, Math.min(hi, w.currentValue + dir * stepVal));
            w.currentValue = Math.round(next * 100.0) / 100.0;
            double frac = Math.max(0.0, Math.min(1.0, (w.currentValue - lo) / range));
            String _ch = ctrl.resolvedBusChannel(w); if (!_ch.isEmpty()) SimpleChannelBus.write(ctrl.level, _ch, w.currentValue);
            ctrl.level.playSound(null, ctrl.worldPosition, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.35F, 1.0F + (float) frac * 0.4F);
            if (player != null) {
                String name = w.label.isBlank() ? "滑杆" : w.label;
                int pct = (int) Math.round(frac * 100.0);
                player.displayClientMessage(Component.literal(name + ": " + DisplayMonitorBlockEntity.formatNum(w.currentValue) + " (" + pct + "%)"), true);
            }
            ctrl.setChanged();
            ctrl.syncToTrackingClients();
            return true;
        }
        return false;
    }

    @Override
    public void setRemoved() {
        if (level != null && !level.isClientSide) {
            WirelessNetworkManager.unregisterLoadedConsoleWidgets(level, worldPosition);
        }
        super.setRemoved();
    }

    public void serverTick(Level level, BlockPos pos, BlockState state) {
        if (!level.isClientSide) {
            if (!isController()) {
                WirelessNetworkManager.unregisterLoadedConsoleWidgets(level, worldPosition);
            } else if (++netSyncTicker >= 20) {
                netSyncTicker = 0;
                syncConsoleNetworkNow(level, pos);
            }
        }
        if (level.isClientSide || !isController()) {
            return;
        }
        tickCounter++;
        boolean dirty = false;

        for (ConsoleWidget w : widgets) {
            if (w.type == TYPE_BUTTON && w.pulseTicks > 0) {
                w.pulseTicks--;
                if (w.pulseTicks == 0) {
                    w.currentValue = w.minValue;
                    String _ch = resolvedBusChannel(w); if (!_ch.isEmpty()) SimpleChannelBus.write(level, _ch, w.currentValue);
                    level.playSound(null, worldPosition, SoundEvents.STONE_BUTTON_CLICK_OFF, SoundSource.BLOCKS, 0.5F, 0.9F);
                    dirty = true;
                }
            }
        }

        if (tickCounter % 5 == 0) {
            pushOutputChannels(level);
            if (pollInputChannels(level)) {
                dirty = true;
            }
        }

        if (dirty) {
            setChanged();
            syncToTrackingClients();
        }
    }

    /**
     * 立即扫描紧邻计算机/有线线缆并将控制台组件注册为终端可见节点（空频道自动补全默认名，无组件时仍显示控制台节点）。
     */
    public void syncConsoleNetworkNow(Level level, BlockPos pos) {
        if (level == null || level.isClientSide || !isController()) return;
        // 自动发现紧邻计算机或通过实体线缆/集线器/连接面板接入的主机终端
        if (boundTerminal == null || !isWiredLinked()) {
            BlockState st = getBlockState();
            Direction facing = st.hasProperty(ControlConsoleBlock.FACING) ? st.getValue(ControlConsoleBlock.FACING) : Direction.NORTH;
            Direction rightDir = rightDirection(facing);
            Direction nearDir = isVertical() ? Direction.UP : nearDirection(facing);
            BlockPos found = null;
            outer:
            for (int u = 0; u < getSpanW(); u++) {
                for (int v = 0; v < getSpanD(); v++) {
                    BlockPos memberPos = pos.relative(rightDir, u).relative(nearDir, v);
                    found = CableNetworkManager.findTerminalViaCableOrNeighbor(level, memberPos);
                    if (found != null) break outer;
                }
            }
            if (found != null) {
                this.boundTerminal = found.immutable();
                this.wiredRefreshTick = level.getGameTime();
                setChanged();
            }
        }

        boolean wired = isWiredLinked();
        boolean online = true;
        int hops = 0;
        if (boundTerminal != null && !wired) {
            int range = Config.SPEC.isLoaded() ? Config.WIRELESS_TERMINAL_RANGE.get() : 64;
            WirelessNetworkManager.LinkStatus st = WirelessNetworkManager.checkLink(level, boundTerminal, pos, range);
            online = st.terminalOnline() && st.inRange();
            hops = st.hops();
        }
        this.signalOnline = online || wired;
        this.lastHops = wired ? 0 : hops;

        List<WirelessNetworkManager.NetworkDeviceInfo> entries = new ArrayList<>();
        String title = (consoleTitle == null || consoleTitle.isBlank()) ? "自定义控制台" : consoleTitle;
        String grpName = autoGroupEnabled ? ("控制台: " + title) : "";
        for (ConsoleWidget w : widgets) {
            if (w == null) continue;
            String effCh = resolvedBusChannel(w);
            boolean isActuator = (w.type == TYPE_GAUGE || w.type == TYPE_LAMP || w.type == TYPE_MINI_DISPLAY);
            String baseLbl = (w.label == null || w.label.isBlank())
                    ? (TYPE_NAMES[Math.max(0, Math.min(TYPE_KEYPAD, w.type))] + "-" + w.id)
                    : w.label.trim();
            String key = "console:" + pos.getX() + "," + pos.getY() + "," + pos.getZ() + ":" + w.id;
            entries.add(new WirelessNetworkManager.NetworkDeviceInfo(
                    pos, "console_widget", baseLbl, effCh, isActuator, this.signalOnline, this.lastHops, w.currentValue, true, grpName, key));
        }
        if (entries.isEmpty() && boundTerminal != null) {
            String key = "console:" + pos.getX() + "," + pos.getY() + "," + pos.getZ() + ":ready";
            entries.add(new WirelessNetworkManager.NetworkDeviceInfo(
                    pos, "console_widget", title + " (待添加组件)", title, false, this.signalOnline, this.lastHops, 0.0, true, grpName, key));
        }
        WirelessNetworkManager.registerLoadedConsoleWidgets(level, pos, entries, boundTerminal);
    }

    public static String effectiveChannel(ConsoleWidget w) {
        if (w == null) return "";
        if (w.channel != null && !w.channel.isBlank()) {
            return w.channel.trim();
        }
        return TYPE_NAMES[Math.max(0, Math.min(TYPE_KEYPAD, w.type))] + "-" + w.id;
    }

    /** 将控制台唯一坐标+组件ID与显示名彻底分离：未手填自定义频道（或仍为默认“类型-编号”）时分配全局唯一控制台通道 ID，杜绝多控制台串号。 */
    public String resolvedBusChannel(ConsoleWidget w) {
        if (w == null) return "";
        String defaultName = TYPE_NAMES[Math.max(0, Math.min(TYPE_KEYPAD, w.type))] + "-" + w.id;
        String raw = (w.channel == null) ? "" : w.channel.trim();
        if (raw.isEmpty() || raw.equals(defaultName)) {
            BlockPos p = resolveController().worldPosition;
            return "console:" + p.getX() + "," + p.getY() + "," + p.getZ() + ":" + w.id;
        }
        return raw;
    }

    private void pushOutputChannels(Level level) {
        for (ConsoleWidget w : widgets) {
            if (w == null) continue;
            String ch = resolvedBusChannel(w);
            if (ch.isEmpty()) continue;
            boolean isOutput = w.type == TYPE_LEVER || w.type == TYPE_SWITCH || w.type == TYPE_SLIDER
                    || w.type == TYPE_DIAL || w.type == TYPE_KEYPAD || w.type == TYPE_BUTTON;
            if (isOutput) {
                double outVal = (w.type == TYPE_BUTTON) ? (w.pulseTicks > 0 ? 1.0 : 0.0) : w.currentValue;
                SimpleChannelBus.write(level, ch, outVal);
            }
        }
    }

    private boolean pollInputChannels(Level level) {
        boolean changed = false;
        for (ConsoleWidget w : widgets) {
            if (w == null) continue;
            String ch = resolvedBusChannel(w);
            if (ch.isEmpty()) continue;
            boolean isInput = w.type == TYPE_LAMP || w.type == TYPE_MINI_DISPLAY || w.type == TYPE_GAUGE;
            if (isInput) {
                double next = SimpleChannelBus.read(level, ch);
                if (Math.abs(next - w.currentValue) > 1e-4) {
                    w.currentValue = next;
                    changed = true;
                }
            }
        }
        return changed;
    }

    private void syncToTrackingClients() {
        if (level instanceof ServerLevel serverLevel) {
            Packet<ClientGamePacketListener> packet = getUpdatePacket();
            if (packet != null) {
                serverLevel.getChunkSource().chunkMap
                        .getPlayers(new ChunkPos(worldPosition), false)
                        .forEach(player -> player.connection.send(packet));
            }
        }
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(MAX_MERGE_SPAN + 1);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        ControlConsoleBlockEntity ctrl = resolveController();
        tooltip.add(Component.literal("    ").append(
                Component.literal(ctrl.consoleTitle + " (" + ctrl.getSpanW() + "×" + ctrl.getSpanD() + ")")
                        .withStyle(ChatFormatting.GOLD)));
        if (ctrl.boundTerminal != null) {
            String linkTag = ctrl.isWiredLinked() ? "有线直连"
                    : (ctrl.signalOnline ? ("无线在线(" + Math.max(0, ctrl.lastHops) + "跳)") : "无线离线");
            tooltip.add(Component.literal("    网络: " + linkTag + " → " + ctrl.boundTerminal.toShortString())
                    .withStyle(ctrl.signalOnline || ctrl.isWiredLinked() ? ChatFormatting.GREEN : ChatFormatting.RED));
        }
        int shown = 0;
        for (ConsoleWidget w : ctrl.widgets) {
            shown++;
            if (shown <= 5) {
                String name = w.label.isBlank() ? TYPE_NAMES[w.type] : w.label;
                tooltip.add(Component.literal("    [" + TYPE_NAMES[w.type] + "] " + name + " = "
                        + DisplayMonitorBlockEntity.formatNum(w.currentValue))
                        .withStyle(ChatFormatting.AQUA));
            }
        }
        if (shown == 0) {
            tooltip.add(Component.literal(ctrl.waxed ? "    已涂蜡锁定（斧头右键除蜡）" : "    空白面板（潜行右键自定义组件）").withStyle(ctrl.waxed ? ChatFormatting.GOLD : ChatFormatting.GRAY));
        } else if (shown > 5) {
            tooltip.add(Component.literal("    ... 共 " + shown + " 个面板组件").withStyle(ChatFormatting.GRAY));
        }
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putString("Title", consoleTitle);
        tag.putLong("CtrlPos", getControllerPos().asLong());
        tag.putInt("SpanW", getSpanW());
        tag.putInt("SpanD", getSpanD());
        tag.putInt("NextId", nextWidgetId);
        tag.putBoolean("Waxed", waxed);
        tag.putBoolean("AutoGroup", autoGroupEnabled);
        tag.putInt("SeveredMask", crafterSeveredMask);
        if (boundTerminal != null) {
            tag.putLong("BoundTerminal", boundTerminal.asLong());
        }
        tag.putBoolean("SigOnline", signalOnline);
        tag.putInt("LastHops", lastHops);
        ListTag list = new ListTag();
        for (ConsoleWidget w : widgets) {
            list.add(w.toNbt());
        }
        tag.put("Widgets", list);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("Title")) {
            this.consoleTitle = tag.getString("Title");
        }
        this.controllerPos = tag.contains("CtrlPos") ? BlockPos.of(tag.getLong("CtrlPos")) : worldPosition;
        this.spanW = Math.max(1, Math.min(MAX_MERGE_SPAN, tag.contains("SpanW") ? tag.getInt("SpanW") : 1));
        this.spanD = Math.max(1, Math.min(MAX_MERGE_SPAN, tag.contains("SpanD") ? tag.getInt("SpanD") : 1));
        this.nextWidgetId = Math.max(1, tag.getInt("NextId"));
        this.waxed = tag.getBoolean("Waxed");
        this.autoGroupEnabled = !tag.contains("AutoGroup") || tag.getBoolean("AutoGroup");
        this.crafterSeveredMask = tag.getInt("SeveredMask");
        this.boundTerminal = tag.contains("BoundTerminal") ? BlockPos.of(tag.getLong("BoundTerminal")) : null;
        this.signalOnline = tag.getBoolean("SigOnline");
        this.lastHops = tag.contains("LastHops") ? tag.getInt("LastHops") : -1;
        this.widgets.clear();
        if (tag.contains("Widgets", Tag.TAG_LIST)) {
            ListTag list = tag.getList("Widgets", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag wt = list.getCompound(i);
                if (wt.getInt("Type") > TYPE_NONE) {
                    this.widgets.add(ConsoleWidget.fromNbt(wt));
                }
            }
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
