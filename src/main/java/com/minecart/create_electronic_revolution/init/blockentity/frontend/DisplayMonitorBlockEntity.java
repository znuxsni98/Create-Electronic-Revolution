package com.minecart.create_electronic_revolution.init.blockentity.frontend;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.computer.graph.SimpleChannelBus;
import com.minecart.create_electronic_revolution.init.item.custom.NetworkConnectorItem;
import com.minecart.create_electronic_revolution.wireless.CableNetworkManager;
import com.minecart.create_electronic_revolution.wireless.WirelessNetworkManager;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.minecart.create_electronic_revolution.init.block.custom.frontend.DisplayMonitorBlock;
import com.minecart.create_electronic_revolution.init.block.custom.frontend.ThinDisplayMonitorBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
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
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.energy.IEnergyStorage;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Queue;
import java.util.Set;

/**
 * 工业显示器方块实体：
 * - 支持同朝向相邻显示器全六面无缝连接合并为 W×H 矩形大屏（最大 4×4），
 *   并支持像机械动力动力合成器一样通过 {@code blockedEdges} 逐边断开/重连。
 * - 需通入 FE 电力（每格 4 FE/t，合并大屏共享控制器供电），无电或收到息屏信号时自动熄灭。
 * - 由计算机「显示屏配置」及「显示/音频」类节点集中驱动标题、主题色、监控行与动态文本。
 */
public class DisplayMonitorBlockEntity extends BlockEntity implements IHaveGoggleInformation, NetworkConnectorItem.IWirelessBindable {

    public static final int MAX_ROWS = 12;
    public static final int MAX_MERGE_SPAN = 4;
    public static final int MODE_VALUE = 0;
    public static final int MODE_BAR = 1;
    public static final int MODE_STATUS = 2;
    public static final int MODE_TEXT = 3;

    /** 返回给定 6 向朝向下，屏幕局部“向右(+X)”对应的世界方向。 */
    public static Direction getRightDir(Direction facing) {
        return switch (facing) {
            case UP, DOWN -> Direction.EAST;
            default -> facing.getCounterClockWise();
        };
    }

    /** 返回给定 6 向朝向下，屏幕局部“向上(+Y)”对应的世界方向。 */
    public static Direction getUpDir(Direction facing) {
        return switch (facing) {
            case UP -> Direction.NORTH;
            case DOWN -> Direction.SOUTH;
            default -> Direction.UP;
        };
    }

    public static final int ENERGY_CAPACITY = 10000;
    public static final int FE_PER_TILE_TICK = 4;

    public static final int[] THEME_COLORS = {
            0xFF55FF99, // 磷光绿
            0xFFFFC857, // 琥珀黄
            0xFF66D9FF, // 冰蓝
            0xFFFF6B6B  // 警报红
    };

    public static final String[] THEME_NAMES = {"磷光绿", "琥珀黄", "冰蓝", "警报红"};
    public static final String[] MODE_NAMES = {"数值", "进度条", "状态灯", "文本"};

    public static class MonitorRow {
        public String label;
        public String channel;
        public int mode;
        public String unit;
        public double maxValue;
        public double liveValue;
        public String liveText = "";

        public MonitorRow(String label, String channel, int mode, String unit, double maxValue) {
            this.label = label == null ? "" : label;
            this.channel = channel == null ? "" : channel;
            this.mode = Math.max(0, Math.min(3, mode));
            this.unit = unit == null ? "" : unit;
            this.maxValue = maxValue <= 0.0 ? 100.0 : maxValue;
            this.liveValue = 0.0;
        }

        public MonitorRow copy() {
            MonitorRow r = new MonitorRow(label, channel, mode, unit, maxValue);
            r.liveValue = this.liveValue;
            r.liveText = this.liveText;
            return r;
        }

        public CompoundTag toNbt() {
            CompoundTag t = new CompoundTag();
            t.putString("Label", label);
            t.putString("Channel", channel);
            t.putInt("Mode", mode);
            t.putString("Unit", unit);
            t.putDouble("MaxValue", maxValue);
            t.putDouble("LiveValue", liveValue);
            if (liveText != null && !liveText.isEmpty()) {
                t.putString("LiveText", liveText);
            }
            return t;
        }

        public static MonitorRow fromNbt(CompoundTag t) {
            MonitorRow r = new MonitorRow(
                    t.getString("Label"),
                    t.getString("Channel"),
                    t.getInt("Mode"),
                    t.getString("Unit"),
                    t.contains("MaxValue") ? t.getDouble("MaxValue") : 100.0
            );
            r.liveValue = t.getDouble("LiveValue");
            r.liveText = t.getString("LiveText");
            return r;
        }
    }

    private String monitorChannel = "main";
    private String title = "系统监控";
    private String dynamicTitleOverride = "";
    private int themeIndex = 0;
    private int dynamicThemeOverride = -1;
    private boolean displayCleared = false;
    private boolean powered = false;
    private final List<MonitorRow> rows = new ArrayList<>();
    private int tickCounter = 0;

    // 电力存储（控制器汇总全屏供电）
    private final EnergyStorage energyStorage = new EnergyStorage(ENERGY_CAPACITY, 500, 0) {
        @Override
        public int receiveEnergy(int maxReceive, boolean simulate) {
            int got = super.receiveEnergy(maxReceive, simulate);
            if (got > 0 && !simulate) {
                setChanged();
            }
            return got;
        }
    };
    private LazyOptional<IEnergyStorage> energyCap = LazyOptional.of(() -> new IEnergyStorage() {
        @Override
        public int receiveEnergy(int maxReceive, boolean simulate) {
            return resolveController().energyStorage.receiveEnergy(maxReceive, simulate);
        }
        @Override
        public int extractEnergy(int maxExtract, boolean simulate) { return 0; }
        @Override
        public int getEnergyStored() { return resolveController().energyStorage.getEnergyStored(); }
        @Override
        public int getMaxEnergyStored() { return ENERGY_CAPACITY; }
        @Override
        public boolean canExtract() { return false; }
        @Override
        public boolean canReceive() { return true; }
    });

    // 多方块无缝合并字段
    @Nullable
    private BlockPos controllerPos = null;
    private int spanW = 1;
    private int spanH = 1;
    /** 仿动力合成器的 6 向边断开掩码（按 Direction.get3DDataValue() 按位记录与相邻同向显示器的断开关系） */
    private int crafterSeveredMask = 0;

    @Nullable
    private BlockPos boundTerminal = null;
    private long wiredRefreshTick = -1000L;
    private boolean signalOnline = true;
    private int lastHops = 0;
    private long connectorLinkedTick = -1000L;
    private final List<SimpleChannelBus.GfxDrawCmd> gfxCmds = new ArrayList<>();

    public void markConnectorLinked(long gameTime, @Nullable String channel) {
        DisplayMonitorBlockEntity ctrl = resolveController();
        ctrl.connectorLinkedTick = gameTime;
        if (channel != null && !channel.isBlank() && !channel.trim().equals(ctrl.monitorChannel)) {
            ctrl.monitorChannel = channel.trim();
            ctrl.setChanged();
        }
    }

    public boolean isConnectorLinked() {
        DisplayMonitorBlockEntity ctrl = resolveController();
        return ctrl.level != null && (ctrl.level.getGameTime() - ctrl.connectorLinkedTick) <= 60L;
    }

    public List<SimpleChannelBus.GfxDrawCmd> getGfxCmds() {
        return resolveController().gfxCmds;
    }

    public boolean isEdgeSevered(Direction dir) {
        return (crafterSeveredMask & (1 << dir.get3DDataValue())) != 0;
    }

    @Override
    public void bindToTerminal(BlockPos terminalPos) {
        DisplayMonitorBlockEntity ctrl = resolveController();
        ctrl.boundTerminal = terminalPos != null ? terminalPos.immutable() : null;
        ctrl.setChanged();
        if (ctrl.level != null && !ctrl.level.isClientSide) {
            ctrl.syncMonitorNetworkNow(ctrl.level, ctrl.worldPosition);
            ctrl.syncToTrackingClients();
        }
    }

    @Nullable
    public BlockPos getBoundTerminal() {
        return resolveController().boundTerminal;
    }

    public void setWiredTerminal(BlockPos terminalPos) {
        DisplayMonitorBlockEntity ctrl = resolveController();
        if (terminalPos == null) return;
        boolean changed = !terminalPos.equals(ctrl.boundTerminal);
        ctrl.boundTerminal = terminalPos.immutable();
        if (ctrl.level != null) {
            ctrl.wiredRefreshTick = ctrl.level.getGameTime();
            if (!ctrl.level.isClientSide) {
                ctrl.syncMonitorNetworkNow(ctrl.level, ctrl.worldPosition);
            }
        }
        if (changed) {
            ctrl.setChanged();
            ctrl.syncToTrackingClients();
        }
    }

    public boolean isWiredLinked() {
        return level != null && boundTerminal != null && (level.getGameTime() - wiredRefreshTick) <= 45L;
    }

    public void syncMonitorNetworkNow(Level level, BlockPos pos) {
        if (level == null || level.isClientSide) return;
        if (!isController()) {
            WirelessNetworkManager.unregisterLoadedConsoleWidgets(level, pos);
            return;
        }
        if (boundTerminal == null || !isWiredLinked()) {
            BlockState st = getBlockState();
            Direction facing = st.hasProperty(DisplayMonitorBlock.FACING) ? st.getValue(DisplayMonitorBlock.FACING) : Direction.NORTH;
            Direction rightDir = getRightDir(facing);
            Direction upDir = getUpDir(facing);
            BlockPos found = null;
            outer:
            for (int u = 0; u < getSpanW(); u++) {
                for (int v = 0; v < getSpanH(); v++) {
                    BlockPos memberPos = pos.relative(rightDir, u).relative(upDir, v);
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

        String ch = (monitorChannel == null || monitorChannel.isBlank()) ? "main" : monitorChannel.trim();
        String lbl = "工业显示器 [" + ch + "] " + getSpanW() + "×" + getSpanH();
        String key = "monitor:" + pos.getX() + "," + pos.getY() + "," + pos.getZ();
        WirelessNetworkManager.NetworkDeviceInfo info = new WirelessNetworkManager.NetworkDeviceInfo(
                pos, "display_monitor", lbl, ch, true, this.signalOnline && this.powered, this.lastHops,
                this.powered ? 1.0 : 0.0, true, "", key);
        WirelessNetworkManager.registerLoadedConsoleWidgets(level, pos, List.of(info), boundTerminal);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && !level.isClientSide) {
            WirelessNetworkManager.unregisterLoadedConsoleWidgets(level, worldPosition);
        }
    }

    public DisplayMonitorBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlockEntities.DISPLAY_MONITOR.get(), pos, state);
    }

    protected DisplayMonitorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        // 默认空白屏幕，仅在接入网络连接器并由计算机节点驱动后显示内容
    }

    public boolean isController() { return controllerPos == null || controllerPos.equals(this.worldPosition); }
    public int getSpanW() { return Math.max(1, Math.min(MAX_MERGE_SPAN, spanW)); }
    public int getSpanH() { return Math.max(1, Math.min(MAX_MERGE_SPAN, spanH)); }
    public boolean isPowered() { return resolveController().powered; }
    public boolean isDisplayCleared() { return resolveController().displayCleared; }
    public int getEnergyStored() { return resolveController().energyStorage.getEnergyStored(); }
    public int getMaxEnergyStored() { return ENERGY_CAPACITY; }
    public String getMonitorChannel() { return resolveController().monitorChannel; }

    public void setMonitorChannel(String ch) {
        DisplayMonitorBlockEntity ctrl = resolveController();
        ctrl.monitorChannel = (ch == null || ch.isBlank()) ? "main" : ch.trim();
        ctrl.setChanged();
        ctrl.syncToTrackingClients();
    }

    public DisplayMonitorBlockEntity resolveController() {
        if (controllerPos != null && !controllerPos.equals(this.worldPosition) && level != null) {
            if (level.getBlockEntity(controllerPos) instanceof DisplayMonitorBlockEntity ctrl && ctrl.isController()) {
                return ctrl;
            }
        }
        return this;
    }

    public String getTitle() {
        DisplayMonitorBlockEntity ctrl = resolveController();
        if (ctrl.dynamicTitleOverride != null && !ctrl.dynamicTitleOverride.isEmpty()) {
            return ctrl.dynamicTitleOverride;
        }
        return ctrl.title;
    }

    public int getThemeIndex() { return resolveController().themeIndex; }

    public int getEffectiveThemeIndex() {
        DisplayMonitorBlockEntity ctrl = resolveController();
        if (ctrl.dynamicThemeOverride >= 0) {
            return Math.floorMod(ctrl.dynamicThemeOverride, THEME_COLORS.length);
        }
        return Math.floorMod(ctrl.themeIndex, THEME_COLORS.length);
    }

    public int getThemeColor() { return THEME_COLORS[getEffectiveThemeIndex()]; }
    public List<MonitorRow> getRows() { return resolveController().rows; }

    /**
     * 仿机械动力动力合成器：切换当前显示器与指定共面相邻显示器的连接/断开状态。
     * 若指定方向没有同朝向显示器则返回 {@code null}。
     */
    @Nullable
    public Boolean toggleCrafterConnection(Direction neighborDir, Direction facing) {
        if (level == null || level.isClientSide) return null;
        BlockPos neighborPos = worldPosition.relative(neighborDir);
        if (!isSameFacingMonitor(level, neighborPos, facing)
                || !(level.getBlockEntity(neighborPos) instanceof DisplayMonitorBlockEntity nb)) {
            return null;
        }
        int selfBit = 1 << neighborDir.get3DDataValue();
        int oppBit = 1 << neighborDir.getOpposite().get3DDataValue();
        boolean wasSevered = (this.crafterSeveredMask & selfBit) != 0 || (nb.crafterSeveredMask & oppBit) != 0;
        if (wasSevered) {
            this.crafterSeveredMask &= ~selfBit;
            nb.crafterSeveredMask &= ~oppBit;
        } else {
            this.crafterSeveredMask |= selfBit;
            nb.crafterSeveredMask |= oppBit;
        }
        this.setChanged();
        nb.setChanged();
        rebuildMultiblockAround(level, worldPosition, facing);
        return wasSevered;
    }

    private static boolean canConnectBetween(Level level, BlockPos a, BlockPos b, Direction dirAtoB) {
        if (!isCompatiblePair(level, a, b)) return false;
        int bitA = 1 << dirAtoB.get3DDataValue();
        int bitB = 1 << dirAtoB.getOpposite().get3DDataValue();
        if (level.getBlockEntity(a) instanceof DisplayMonitorBlockEntity beA && (beA.crafterSeveredMask & bitA) != 0) {
            return false;
        }
        if (level.getBlockEntity(b) instanceof DisplayMonitorBlockEntity beB && (beB.crafterSeveredMask & bitB) != 0) {
            return false;
        }
        return true;
    }

    public void applyConfig(String newTitle, int newTheme, List<MonitorRow> newRows) {
        DisplayMonitorBlockEntity ctrl = resolveController();
        ctrl.title = (newTitle == null || newTitle.isBlank()) ? "系统监控" : newTitle.trim();
        ctrl.themeIndex = Math.floorMod(newTheme, THEME_COLORS.length);
        ctrl.rows.clear();
        if (newRows != null) {
            int limit = Math.min(MAX_ROWS, newRows.size());
            for (int i = 0; i < limit; i++) {
                ctrl.rows.add(newRows.get(i).copy());
            }
        }
        if (ctrl.level != null && !ctrl.level.isClientSide) {
            ctrl.refreshLiveValues(ctrl.level);
        }
        ctrl.setChanged();
        ctrl.syncToTrackingClients();
    }

    public static void rebuildMultiblockAround(Level level, BlockPos origin, Direction facing) {
        if (level.isClientSide) return;
        Direction rightDir = getRightDir(facing);
        Direction leftDir = rightDir.getOpposite();
        Direction upDir = getUpDir(facing);
        Direction downDir = upDir.getOpposite();

        Set<BlockPos> cluster = new HashSet<>();
        Queue<BlockPos> queue = new ArrayDeque<>();
        for (BlockPos seed : List.of(origin, origin.relative(leftDir), origin.relative(rightDir),
                origin.relative(upDir), origin.relative(downDir))) {
            if (isSameFacingMonitor(level, seed, facing) && cluster.add(seed.immutable())) {
                queue.add(seed.immutable());
            }
        }
        while (!queue.isEmpty() && cluster.size() < 64) {
            BlockPos cur = queue.poll();
            for (BlockPos nxt : List.of(cur.relative(leftDir), cur.relative(rightDir),
                    cur.relative(upDir), cur.relative(downDir))) {
                if (isSameFacingMonitor(level, nxt, facing) && cluster.add(nxt.immutable())) {
                    queue.add(nxt.immutable());
                }
            }
        }
        if (cluster.isEmpty()) return;

        // 汇总区域内现有电量与默认配置
        int totalEnergy = 0;
        DisplayMonitorBlockEntity donor = null;
        for (BlockPos p : cluster) {
            if (level.getBlockEntity(p) instanceof DisplayMonitorBlockEntity be) {
                totalEnergy += be.energyStorage.getEnergyStored();
                if (be.isController() && (donor == null || be.rows.size() > donor.rows.size())) {
                    donor = be;
                }
            }
        }
        String savedChannel = donor != null ? donor.monitorChannel : "main";
        String savedTitle = donor != null ? donor.title : "系统监控";
        int savedTheme = donor != null ? donor.themeIndex : 0;
        List<MonitorRow> savedRows = new ArrayList<>();
        if (donor != null) {
            for (MonitorRow r : donor.rows) savedRows.add(r.copy());
        }

        for (BlockPos p : cluster) {
            if (level.getBlockEntity(p) instanceof DisplayMonitorBlockEntity be) {
                be.controllerPos = null;
                be.spanW = 1;
                be.spanH = 1;
            }
        }

        List<BlockPos> sorted = new ArrayList<>(cluster);
        sorted.sort((a, b) -> {
            int upA = a.getX() * upDir.getStepX() + a.getY() * upDir.getStepY() + a.getZ() * upDir.getStepZ();
            int upB = b.getX() * upDir.getStepX() + b.getY() * upDir.getStepY() + b.getZ() * upDir.getStepZ();
            if (upA != upB) return Integer.compare(upA, upB);
            int rightA = a.getX() * rightDir.getStepX() + a.getY() * rightDir.getStepY() + a.getZ() * rightDir.getStepZ();
            int rightB = b.getX() * rightDir.getStepX() + b.getY() * rightDir.getStepY() + b.getZ() * rightDir.getStepZ();
            return Integer.compare(rightA, rightB);
        });

        Set<BlockPos> assigned = new HashSet<>();
        boolean donated = false;
        for (BlockPos start : sorted) {
            if (assigned.contains(start)) continue;
            int bestW = 1;
            int bestH = 1;
            int bestArea = 1;
            for (int w = 1; w <= MAX_MERGE_SPAN; w++) {
                for (int h = 1; h <= MAX_MERGE_SPAN; h++) {
                    if (w * h <= bestArea) continue;
                    if (rectAvailableAndConnected(level, start, rightDir, upDir, w, h, cluster, assigned)) {
                        bestW = w;
                        bestH = h;
                        bestArea = w * h;
                    }
                }
            }
            if (level.getBlockEntity(start) instanceof DisplayMonitorBlockEntity ctrl) {
                ctrl.controllerPos = null;
                ctrl.spanW = bestW;
                ctrl.spanH = bestH;
                if (!donated) {
                    ctrl.monitorChannel = savedChannel;
                    ctrl.title = savedTitle;
                    ctrl.themeIndex = savedTheme;
                    if (!savedRows.isEmpty()) {
                        ctrl.rows.clear();
                        for (MonitorRow r : savedRows) ctrl.rows.add(r.copy());
                    }
                    ctrl.energyStorage.receiveEnergy(Math.min(ENERGY_CAPACITY, totalEnergy), false);
                    donated = true;
                }
                ctrl.setChanged();
                ctrl.syncToTrackingClients();
            }
            for (int u = 0; u < bestW; u++) {
                for (int v = 0; v < bestH; v++) {
                    BlockPos memberPos = start.relative(rightDir, u).relative(upDir, v).immutable();
                    assigned.add(memberPos);
                    if (!memberPos.equals(start) && level.getBlockEntity(memberPos) instanceof DisplayMonitorBlockEntity member) {
                        member.controllerPos = start.immutable();
                        member.spanW = 1;
                        member.spanH = 1;
                        member.setChanged();
                        member.syncToTrackingClients();
                    }
                }
            }
        }
    }

    private static boolean rectAvailableAndConnected(Level level, BlockPos start, Direction rightDir, Direction upDir,
                                                     int w, int h, Set<BlockPos> cluster, Set<BlockPos> assigned) {
        for (int u = 0; u < w; u++) {
            for (int v = 0; v < h; v++) {
                BlockPos p = start.relative(rightDir, u).relative(upDir, v);
                if (!cluster.contains(p) || assigned.contains(p)) {
                    return false;
                }
                // 校验内部所有相邻边均未被动力合成器式连接断开
                if (u + 1 < w && !canConnectBetween(level, p, p.relative(rightDir), rightDir)) {
                    return false;
                }
                if (v + 1 < h && !canConnectBetween(level, p, p.relative(upDir), upDir)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean isSameFacingMonitor(Level level, BlockPos pos, Direction facing) {
        BlockState st = level.getBlockState(pos);
        return st.getBlock() instanceof DisplayMonitorBlock && st.getValue(DisplayMonitorBlock.FACING) == facing;
    }

    private static boolean isCompatiblePair(Level level, BlockPos a, BlockPos b) {
        BlockState sa = level.getBlockState(a);
        BlockState sb = level.getBlockState(b);
        if (sa.getBlock() != sb.getBlock()) return false;
        if (sa.getBlock() instanceof ThinDisplayMonitorBlock) {
            return sa.getValue(ThinDisplayMonitorBlock.THICKNESS).equals(sb.getValue(ThinDisplayMonitorBlock.THICKNESS));
        }
        return true;
    }

    public void serverTick(Level level, BlockPos pos, BlockState state) {
        if (level.isClientSide) {
            return;
        }
        if (!isController()) {
            if (level.getGameTime() % 40 == 0) {
                WirelessNetworkManager.unregisterLoadedConsoleWidgets(level, pos);
            }
            return;
        }
        boolean linked = isConnectorLinked();
        int cost = FE_PER_TILE_TICK * getSpanW() * getSpanH();
        boolean hasFe = energyStorage.getEnergyStored() >= cost;
        if (hasFe) {
            int remaining = energyStorage.getEnergyStored() - cost;
            energyStorage.deserializeNBT(net.minecraft.nbt.IntTag.valueOf(Math.max(0, remaining)));
        }
        // 支持外接 FE 供电、网络连接器接入或线缆直连任意一种方式点亮并接收数据
        boolean nowPowered = hasFe || linked || isWiredLinked();
        boolean powerChanged = (nowPowered != this.powered);
        this.powered = nowPowered;

        tickCounter++;
        if (tickCounter % 20 == 0) {
            syncMonitorNetworkNow(level, pos);
        }
        if (powerChanged) {
            if (!nowPowered) {
                this.gfxCmds.clear();
            }
            setChanged();
            syncToTrackingClients();
        }
        int refreshDiv = !this.gfxCmds.isEmpty() ? 2 : 5;
        if (tickCounter % refreshDiv != 0) {
            return;
        }
        if (nowPowered && refreshLiveValues(level)) {
            syncToTrackingClients();
        }
    }

    private boolean refreshLiveValues(Level level) {
        boolean changed = false;

        // 1. 拉取来自计算机 DISPLAY_CONFIG 节点的集中配置
        CompoundTag remoteCfg = SimpleChannelBus.readDisplayConfig(level, monitorChannel);
        if (remoteCfg != null) {
            String rt = remoteCfg.getString("Title");
            if (!rt.isEmpty() && !rt.equals(this.title)) {
                this.title = rt;
                changed = true;
            }
            int rTheme = Math.floorMod(remoteCfg.getInt("Theme"), THEME_COLORS.length);
            if (rTheme != this.themeIndex) {
                this.themeIndex = rTheme;
                changed = true;
            }
            if (remoteCfg.contains("Rows", Tag.TAG_LIST)) {
                ListTag list = remoteCfg.getList("Rows", Tag.TAG_COMPOUND);
                int limit = Math.min(MAX_ROWS, list.size());
                if (limit != this.rows.size()) {
                    this.rows.clear();
                    for (int i = 0; i < limit; i++) {
                        this.rows.add(MonitorRow.fromNbt(list.getCompound(i)));
                    }
                    changed = true;
                } else {
                    for (int i = 0; i < limit; i++) {
                        MonitorRow nr = MonitorRow.fromNbt(list.getCompound(i));
                        MonitorRow cur = this.rows.get(i);
                        if (!nr.label.equals(cur.label) || !nr.channel.equals(cur.channel)
                                || nr.mode != cur.mode || !nr.unit.equals(cur.unit)
                                || Math.abs(nr.maxValue - cur.maxValue) > 1e-4) {
                            cur.label = nr.label;
                            cur.channel = nr.channel;
                            cur.mode = nr.mode;
                            cur.unit = nr.unit;
                            cur.maxValue = nr.maxValue;
                            changed = true;
                        }
                    }
                }
            }
        }

        // 2. 检查息屏信号（DISPLAY_CLEAR）
        boolean nextCleared = SimpleChannelBus.isDisplayCleared(level, monitorChannel);
        if (nextCleared != this.displayCleared) {
            this.displayCleared = nextCleared;
            changed = true;
        }

        // 3. 检查动态标题（DISPLAY_TITLE）
        String dynTitle = SimpleChannelBus.readDisplayTitle(level, monitorChannel);
        String nextDynTitle = dynTitle == null ? "" : dynTitle;
        if (!nextDynTitle.equals(this.dynamicTitleOverride)) {
            this.dynamicTitleOverride = nextDynTitle;
            changed = true;
        }

        // 4. 检查动态主题（DISPLAY_THEME）
        Integer dynTheme = SimpleChannelBus.readDisplayTheme(level, monitorChannel);
        if (dynTheme == null) dynTheme = SimpleChannelBus.readDisplayTheme(level, "theme");
        int nextDyn = dynTheme == null ? -1 : Math.floorMod(dynTheme, THEME_COLORS.length);
        if (nextDyn != dynamicThemeOverride) {
            dynamicThemeOverride = nextDyn;
            changed = true;
        }

        // 5. 拉取每一行的实时数值/文本
        for (MonitorRow row : rows) {
            if (row.channel == null || row.channel.isBlank()) {
                continue;
            }
            if (row.mode == MODE_TEXT) {
                String txt = SimpleChannelBus.readDisplayText(level, row.channel);
                String nextTxt = txt == null ? "" : txt;
                if (!nextTxt.equals(row.liveText)) {
                    row.liveText = nextTxt;
                    changed = true;
                }
                continue;
            }
            double next = SimpleChannelBus.read(level, row.channel);
            if (Math.abs(next - row.liveValue) > 1e-4) {
                row.liveValue = next;
                changed = true;
            }
        }
        // 拉取 CC 风格自由图形指令（画点/矩形/线段/定位文本/图片）
        List<SimpleChannelBus.GfxDrawCmd> freshGfx = SimpleChannelBus.readGfxCmds(level, monitorChannel);
        if (freshGfx.size() != this.gfxCmds.size() || !freshGfx.isEmpty()) {
            this.gfxCmds.clear();
            this.gfxCmds.addAll(freshGfx);
            changed = true;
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
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ENERGY) {
            return energyCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        energyCap.invalidate();
    }

    @Override
    public AABB getRenderBoundingBox() {
        if (isController() && (spanW > 1 || spanH > 1)) {
            return new AABB(worldPosition).inflate(MAX_MERGE_SPAN + 1);
        }
        return super.getRenderBoundingBox();
    }

    public static String formatNum(double v) {
        if (!Double.isFinite(v)) return "0";
        if (Math.abs(v - Math.rint(v)) < 1e-3) {
            return Long.toString(Math.round(v));
        }
        return String.format(Locale.ROOT, "%.1f", v);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        DisplayMonitorBlockEntity ctrl = resolveController();
        String sizeTag = " (" + ctrl.spanW + "×" + ctrl.spanH + ")";
        tooltip.add(Component.literal("    ").append(
                Component.literal(ctrl.getTitle() + sizeTag + " [" + ctrl.monitorChannel + "]").withStyle(ChatFormatting.GOLD)));
        int cost = FE_PER_TILE_TICK * ctrl.getSpanW() * ctrl.getSpanH();
        tooltip.add(Component.literal("    供电: " + ctrl.getEnergyStored() + " / " + ENERGY_CAPACITY
                + " FE (" + cost + " FE/t)")
                .withStyle(ctrl.powered ? ChatFormatting.AQUA : ChatFormatting.RED));
        if (!ctrl.powered) {
            tooltip.add(Component.literal("    未通电（屏幕已熄灭）").withStyle(ChatFormatting.DARK_RED));
            return true;
        }
        for (MonitorRow row : ctrl.rows) {
            if (row.mode == MODE_TEXT) {
                String shown = (row.liveText != null && !row.liveText.isEmpty()) ? row.liveText : row.label;
                tooltip.add(Component.literal("    " + shown).withStyle(ChatFormatting.GRAY));
            } else if (row.mode == MODE_STATUS) {
                boolean on = row.liveValue > 0.5;
                tooltip.add(Component.literal("    " + row.label + ": ")
                        .withStyle(ChatFormatting.GRAY)
                        .append(Component.literal(on ? "ON" : "OFF")
                                .withStyle(on ? ChatFormatting.GREEN : ChatFormatting.RED)));
            } else {
                tooltip.add(Component.literal("    " + row.label + ": ")
                        .withStyle(ChatFormatting.GRAY)
                        .append(Component.literal(formatNum(row.liveValue) + (row.unit.isEmpty() ? "" : " " + row.unit))
                                .withStyle(ChatFormatting.AQUA)));
            }
        }
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putString("MonCh", monitorChannel);
        tag.putString("Title", title);
        tag.putString("DynTitle", dynamicTitleOverride);
        tag.putInt("Theme", themeIndex);
        tag.putInt("DynTheme", dynamicThemeOverride);
        tag.putBoolean("Cleared", displayCleared);
        tag.putBoolean("Powered", powered);
        tag.putInt("Energy", energyStorage.getEnergyStored());
        tag.putInt("SpanW", spanW);
        tag.putInt("SpanH", spanH);
        tag.putInt("CrafterSevered", crafterSeveredMask);
        if (boundTerminal != null) {
            tag.putInt("BoundTermX", boundTerminal.getX());
            tag.putInt("BoundTermY", boundTerminal.getY());
            tag.putInt("BoundTermZ", boundTerminal.getZ());
        }
        if (controllerPos != null) {
            tag.putInt("CtrlX", controllerPos.getX());
            tag.putInt("CtrlY", controllerPos.getY());
            tag.putInt("CtrlZ", controllerPos.getZ());
        }
        ListTag list = new ListTag();
        for (MonitorRow row : rows) {
            list.add(row.toNbt());
        }
        tag.put("Rows", list);
        ListTag gfxList = new ListTag();
        for (SimpleChannelBus.GfxDrawCmd cmd : gfxCmds) gfxList.add(cmd.toNbt());
        tag.put("GfxCmds", gfxList);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("MonCh")) this.monitorChannel = tag.getString("MonCh");
        if (tag.contains("Title")) this.title = tag.getString("Title");
        this.dynamicTitleOverride = tag.getString("DynTitle");
        this.themeIndex = Math.floorMod(tag.getInt("Theme"), THEME_COLORS.length);
        this.dynamicThemeOverride = tag.contains("DynTheme") ? tag.getInt("DynTheme") : -1;
        this.displayCleared = tag.getBoolean("Cleared");
        this.powered = tag.getBoolean("Powered");
        if (tag.contains("Energy")) {
            energyStorage.deserializeNBT(net.minecraft.nbt.IntTag.valueOf(Math.max(0, Math.min(ENERGY_CAPACITY, tag.getInt("Energy")))));
        }
        this.spanW = tag.contains("SpanW") ? Math.max(1, Math.min(MAX_MERGE_SPAN, tag.getInt("SpanW"))) : 1;
        this.spanH = tag.contains("SpanH") ? Math.max(1, Math.min(MAX_MERGE_SPAN, tag.getInt("SpanH"))) : 1;
        this.crafterSeveredMask = tag.getInt("CrafterSevered");
        if (tag.contains("BoundTermX")) {
            this.boundTerminal = new BlockPos(tag.getInt("BoundTermX"), tag.getInt("BoundTermY"), tag.getInt("BoundTermZ"));
        } else {
            this.boundTerminal = null;
        }
        if (tag.contains("CtrlX")) {
            this.controllerPos = new BlockPos(tag.getInt("CtrlX"), tag.getInt("CtrlY"), tag.getInt("CtrlZ"));
        } else {
            this.controllerPos = null;
        }
        this.gfxCmds.clear();
        if (tag.contains("GfxCmds", Tag.TAG_LIST)) {
            ListTag gl = tag.getList("GfxCmds", Tag.TAG_COMPOUND);
            int gfxLimit = Math.min(256, gl.size());
            for (int i = 0; i < gfxLimit; i++) this.gfxCmds.add(SimpleChannelBus.GfxDrawCmd.fromNbt(gl.getCompound(i)));
        }
        if (tag.contains("Rows", Tag.TAG_LIST)) {
            this.rows.clear();
            ListTag list = tag.getList("Rows", Tag.TAG_COMPOUND);
            int limit = Math.min(MAX_ROWS, list.size());
            for (int i = 0; i < limit; i++) {
                this.rows.add(MonitorRow.fromNbt(list.getCompound(i)));
            }
        }
    }

    @Override
    public CompoundTag getUpdateTag() { return saveWithoutMetadata(); }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
