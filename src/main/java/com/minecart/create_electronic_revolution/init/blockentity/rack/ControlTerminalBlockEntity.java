package com.minecart.create_electronic_revolution.init.blockentity.rack;

import com.minecart.create_electronic_revolution.computer.ComputerState;
import com.minecart.create_electronic_revolution.computer.RackClusterHelper;
import com.minecart.create_electronic_revolution.computer.RackClusterSnapshot;
import com.minecart.create_electronic_revolution.init.block.custom.base.AbstractRackBlock;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.minecart.create_electronic_revolution.computer.graph.GraphEvaluator;
import com.minecart.create_electronic_revolution.computer.graph.NodeGraph;
import com.minecart.create_electronic_revolution.gui.container.menu.ControlTerminalMenu;
import com.minecart.create_electronic_revolution.wireless.WirelessNetworkManager;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.simibubi.create.Create;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.redstone.link.IRedstoneLinkable;
import com.simibubi.create.content.redstone.link.RedstoneLinkNetworkHandler;
import net.createmod.catnip.data.Couple;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.Iterator;
import java.util.Objects;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.energy.IEnergyStorage;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 控制终端方块实体：负责「以小启大」的开机引导状态机、机柜集群能耗管理、
 * M3 节点图求值引擎运行、磁盘读写与机械动力工程师护目镜状态展示。
 */
public class ControlTerminalBlockEntity extends BlockEntity implements MenuProvider, IHaveGoggleInformation {

    private ComputerState computerState = ComputerState.OFFLINE;
    private boolean autoBoot = false;
    private boolean desiredRunning = false;
    private int bootTicksRemaining = 0;
    private int runTickCounter = 0;
    private int syncTickCounter = 0;
    private double lastLoggedTargetRpm = Double.NaN;
    private double lastLoggedCooldown = Double.NaN;
    private long debugCycleCount = 0L;
    private int faultRetryCooldown = 0;
    private boolean lastRedstonePowered = false;
    private int redstoneOutputSignal = 0;

    private boolean dirtyTopology = true;
    private BlockPos primaryTerminalPos;
    private List<BlockPos> allRackPositions = Collections.emptyList();
    private List<BlockPos> powerSupplyPositions = Collections.emptyList();
    private List<BlockPos> diskWriterPositions = Collections.emptyList();
    private RackClusterSnapshot snapshot = new RackClusterSnapshot();

    // M3 节点图与运行态
    private NodeGraph nodeGraph = new NodeGraph();
    private final GraphEvaluator evaluator = new GraphEvaluator();
    private Map<Integer, Double> clientLiveValues = new HashMap<>();
    private Map<Integer, double[]> clientLiveMultiOutputs = new HashMap<>();
    private Map<String, Double> clientLiveVariables = new HashMap<>();
    private List<WirelessNetworkManager.NetworkDeviceInfo> clientNetworkDevices = new ArrayList<>();
    private int graphRevision = 0;
    private int lastSyncedSignature = Integer.MIN_VALUE;
    private final Map<Integer, CreateLinkTransmitter> createLinkTransmitters = new HashMap<>();

    private final MiniEnergyStorage miniEnergy;
    private LazyOptional<IEnergyStorage> energyCap;

    public ControlTerminalBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CONTROL_TERMINAL.get(), pos, state);
        this.primaryTerminalPos = pos;
        this.miniEnergy = new MiniEnergyStorage(
                Config.SPEC.isLoaded() ? Config.MINI_ENERGY_CAPACITY.get() : 8000, 1000);
        this.energyCap = LazyOptional.of(() -> this.miniEnergy);
    }

    public void markTopologyDirty() {
        this.dirtyTopology = true;
    }

    public ComputerState getComputerState() {
        return computerState;
    }

    public boolean isAutoBoot() {
        return autoBoot;
    }

    public int getBootTicksRemaining() {
        return bootTicksRemaining;
    }

    public int getBootDurationTicks() {
        return Math.max(1, Config.BOOT_DURATION_TICKS.get());
    }

    public RackClusterSnapshot getSnapshot() {
        return snapshot;
    }

    public NodeGraph getNodeGraph() {
        return nodeGraph;
    }

    public Map<Integer, Double> getLiveValues() {
        return (level != null && level.isClientSide) ? clientLiveValues : evaluator.getLastOutputs();
    }

    public Map<Integer, double[]> getLiveMultiOutputs() {
        return (level != null && level.isClientSide) ? clientLiveMultiOutputs : evaluator.getLastMultiOutputs();
    }

    public Map<String, Double> getLiveVariables() {
        return (level != null && level.isClientSide) ? clientLiveVariables : evaluator.getVariables();
    }

    public List<WirelessNetworkManager.NetworkDeviceInfo> getNetworkDevices() {
        if (level != null && !level.isClientSide) {
            return WirelessNetworkManager.getDevicesForTerminal(level, resolvePrimaryTerminalPure().getBlockPos());
        }
        return clientNetworkDevices;
    }

    public int getRedstoneOutputSignal() {
        return redstoneOutputSignal;
    }

    public int getMiniEnergyStored() {
        return miniEnergy.getEnergyStored();
    }

    public int getMiniEnergyCapacity() {
        return miniEnergy.getMaxEnergyStored();
    }

    public boolean isPrimaryTerminal() {
        return primaryTerminalPos == null || primaryTerminalPos.equals(this.worldPosition);
    }

    public ControlTerminalBlockEntity resolvePrimaryTerminal() {
        if (level != null && !level.isClientSide) {
            if (dirtyTopology) {
                forceRescanNow();
            }
            if (primaryTerminalPos != null && !primaryTerminalPos.equals(this.worldPosition)
                    && level.isLoaded(primaryTerminalPos)
                    && level.getBlockEntity(primaryTerminalPos) instanceof ControlTerminalBlockEntity primary) {
                return primary;
            }
        }
        return this;
    }

    /**
     * 纯查询版本：只在既有拓扑上做一次方块实体查找，绝不触发重扫、发包或邻块更新。
     * <p>比较器取值、{@code neighborChanged} 与同步封包都会在方块更新传播过程中被调用，
     * 在这些只读路径上调用 {@link #resolvePrimaryTerminal()} 会引发
     * {@code forceRescanNow() -> updateNeighborsAt()} 的递归重入，是幽灵方块的成因之一。
     */
    public ControlTerminalBlockEntity resolvePrimaryTerminalPure() {
        if (level != null && !level.isClientSide && primaryTerminalPos != null
                && !primaryTerminalPos.equals(this.worldPosition)
                && level.isLoaded(primaryTerminalPos)
                && level.getBlockEntity(primaryTerminalPos) instanceof ControlTerminalBlockEntity primary) {
            return primary;
        }
        return this;
    }

    /**
     * 比较器输出（只读，不产生任何副作用）。
     */
    public int getComparatorSignal() {
        return switch (resolvePrimaryTerminalPure().computerState) {
            case RUNNING -> 15;
            case BOOTING -> 7;
            default -> 0;
        };
    }

    public void forceRescanNow() {
        if (level == null || level.isClientSide) {
            return;
        }
        RackClusterHelper.ClusterScanResult result = RackClusterHelper.scanCluster(level, this.worldPosition);
        this.primaryTerminalPos = result.primaryTerminalPos;
        this.allRackPositions = result.allRackPositions;
        this.powerSupplyPositions = result.powerSupplyPositions;
        this.diskWriterPositions = result.diskWriterPositions;
        this.snapshot = result.snapshot;
        this.dirtyTopology = false;

        if (!isPrimaryTerminal() && this.computerState != ComputerState.OFFLINE) {
            this.computerState = ComputerState.OFFLINE;
            this.bootTicksRemaining = 0;
            updateRedstoneOutput(0);
        }
        syncToClients();
    }

    public void updateGraph(NodeGraph newGraph) {
        if (level == null || level.isClientSide) {
            return;
        }
        ControlTerminalBlockEntity primary = resolvePrimaryTerminal();
        if (primary != this) {
            primary.updateGraph(newGraph);
            return;
        }
        if (newGraph == null || newGraph.compileTopologicalOrder() == null) {
            return;
        }
        // 截断超过算力上限的节点（保底校验）
        if (newGraph.computeStorageUsage() > Math.max(1, snapshot.maxStorage)) {
            return;
        }
        NodeGraph previous = this.nodeGraph;
        this.nodeGraph = newGraph.copy();
        this.graphRevision++;
        this.evaluator.updateGraphIncremental(previous, this.nodeGraph);
        if (this.computerState == ComputerState.RUNNING) {
            onComputerCycle();
        }
        setChanged();
        syncToClients();
    }

    public boolean burnGraphToConnectedDisk() {
        if (level == null || level.isClientSide) {
            return false;
        }
        ControlTerminalBlockEntity primary = resolvePrimaryTerminal();
        if (primary != this) {
            return primary.burnGraphToConnectedDisk();
        }
        for (BlockPos dwPos : diskWriterPositions) {
            if (level.isLoaded(dwPos) && level.getBlockEntity(dwPos) instanceof DiskWriterBlockEntity writer && writer.hasDisk()) {
                return writer.writeGraphToDisk(nodeGraph.toNbt(), "DEFENSE_PROG");
            }
        }
        return false;
    }

    public boolean loadGraphFromConnectedDisk() {
        return loadGraphFromConnectedDisk(null) == 1;
    }

    /**
     * 从连接的磁盘读写器加载程序图。
     * 返回值：1=加载成功，0=无有效磁盘，-1=磁盘所需储存值超过当前可用储存值（已拒绝加载并弹窗警告）。
     */
    public int loadGraphFromConnectedDisk(@Nullable net.minecraft.server.level.ServerPlayer requester) {
        if (level == null || level.isClientSide) {
            return 0;
        }
        ControlTerminalBlockEntity primary = resolvePrimaryTerminal();
        if (primary != this) {
            return primary.loadGraphFromConnectedDisk(requester);
        }
        forceRescanNow();
        for (BlockPos dwPos : diskWriterPositions) {
            if (level.isLoaded(dwPos) && level.getBlockEntity(dwPos) instanceof DiskWriterBlockEntity writer) {
                CompoundTag data = writer.readGraphFromDisk();
                if (data != null) {
                    NodeGraph loaded = NodeGraph.fromNbt(data);
                    int needed = loaded.computeStorageUsage();
                    int available = Math.max(1, snapshot.maxStorage);
                    if (needed > available) {
                        if (requester != null) {
                            com.minecart.create_electronic_revolution.network.ModMessages.sendToPlayer(
                                    new com.minecart.create_electronic_revolution.network.packet.DiskLoadWarningPacket(needed, available),
                                    requester);
                        }
                        return -1;
                    }
                    if (loaded.compileTopologicalOrder() != null) {
                        this.nodeGraph = loaded;
                        this.graphRevision++;
                        this.evaluator.recompile(this.nodeGraph);
                        setChanged();
                        syncToClients();
                        return 1;
                    }
                }
            }
        }
        return 0;
    }

    public void requestBoot() {
        if (level == null || level.isClientSide) {
            return;
        }
        ControlTerminalBlockEntity primary = resolvePrimaryTerminal();
        if (primary != this) {
            primary.requestBoot();
            return;
        }
        forceRescanNow();
        this.desiredRunning = true;

        if (!hasValidCpu()) {
            faultRetryCooldown = 40;
                    setComputerState(ComputerState.FAULT_NO_CPU);
            return;
        }
        if (!hasEnoughEnergy(snapshot.energyPerTick)) {
            faultRetryCooldown = 40;
                    setComputerState(ComputerState.FAULT_NO_POWER);
            return;
        }
        // 若主机图为空且插有带数据的引导盘，开机时自动从引导盘载入
        if (!this.nodeGraph.hasAnyData()) {
            loadGraphFromConnectedDisk();
        }
        if (this.computerState != ComputerState.RUNNING && this.computerState != ComputerState.BOOTING) {
            this.bootTicksRemaining = getBootDurationTicks();
            setComputerState(ComputerState.BOOTING);
        }
    }

    public void requestShutdown() {
        if (level == null || level.isClientSide) {
            return;
        }
        ControlTerminalBlockEntity primary = resolvePrimaryTerminal();
        if (primary != this) {
            primary.requestShutdown();
            return;
        }
        this.desiredRunning = false;
        this.bootTicksRemaining = 0;
        this.evaluator.resetRuntime();
        clearCreateLinkTransmitters();
        updateRedstoneOutput(0);
        setComputerState(ComputerState.OFFLINE);
    }

    public void setAutoBoot(boolean enabled) {
        if (level == null || level.isClientSide) {
            return;
        }
        ControlTerminalBlockEntity primary = resolvePrimaryTerminal();
        if (primary != this) {
            primary.setAutoBoot(enabled);
            return;
        }
        this.autoBoot = enabled;
        setChanged();
        syncToClients();
    }

    public void onRedstoneSignalChanged(boolean powered) {
        boolean risingEdge = powered && !lastRedstonePowered;
        lastRedstonePowered = powered;
        // 本方法由 neighborChanged 在方块更新传播中调用，只能用纯查询解析主终端，
        // 否则 forceRescanNow() 会在更新传播过程中再次写入方块状态并递归触发邻居更新。
        if (risingEdge && resolvePrimaryTerminalPure().getComputerState() == ComputerState.OFFLINE) {
            requestBoot();
        }
    }

    public void serverTick(Level level, BlockPos pos, BlockState state) {
        if (isRemoved() || level == null || level.isClientSide) {
            return;
        }
        if (dirtyTopology) {
            forceRescanNow();
        }
        if (!isPrimaryTerminal()) {
            return;
        }

        refreshEnergySnapshot();

        if (faultRetryCooldown > 0) {
            faultRetryCooldown--;
        }
        if ((autoBoot || desiredRunning) && faultRetryCooldown == 0
                && (computerState == ComputerState.OFFLINE || computerState == ComputerState.FAULT_NO_POWER || computerState == ComputerState.FAULT_NO_CPU)) {
            int resumeThreshold = Math.max(snapshot.energyPerTick, snapshot.energyPerTick * 10);
            if (hasValidCpu() && hasEnoughEnergy(resumeThreshold)) {
                this.bootTicksRemaining = getBootDurationTicks();
                setComputerState(ComputerState.BOOTING);
            }
        }

        switch (computerState) {
            case BOOTING -> {
                if (!hasValidCpu()) {
                    bootTicksRemaining = 0;
                    faultRetryCooldown = 40;
                    setComputerState(ComputerState.FAULT_NO_CPU);
                } else if (!consumeClusterEnergy(snapshot.energyPerTick)) {
                    bootTicksRemaining = 0;
                    faultRetryCooldown = 40;
                    setComputerState(ComputerState.FAULT_NO_POWER);
                } else {
                    bootTicksRemaining--;
                    if (bootTicksRemaining <= 0) {
                        bootTicksRemaining = 0;
                        runTickCounter = 0;
                        evaluator.recompile(nodeGraph);
                        setComputerState(ComputerState.RUNNING);
                    }
                }
            }
            case RUNNING -> {
                if (!hasValidCpu()) {
                    evaluator.resetRuntime();
                    clearCreateLinkTransmitters();
                    updateRedstoneOutput(0);
                    faultRetryCooldown = 40;
                    setComputerState(ComputerState.FAULT_NO_CPU);
                } else if (!consumeClusterEnergy(snapshot.energyPerTick)) {
                    evaluator.resetRuntime();
                    clearCreateLinkTransmitters();
                    updateRedstoneOutput(0);
                    faultRetryCooldown = 40;
                    setComputerState(ComputerState.FAULT_NO_POWER);
                } else {
                    runTickCounter++;
                    int interval = Math.max(1, snapshot.tickInterval);
                    if (runTickCounter >= interval) {
                        runTickCounter = 0;
                        onComputerCycle();
                    }
                }
            }
            default -> {
                if (redstoneOutputSignal != 0) {
                    updateRedstoneOutput(0);
                }
            }
        }

        syncTickCounter++;
        if (syncTickCounter >= 10) {
            syncTickCounter = 0;
            int sig = computeSyncSignature();
            if (sig != lastSyncedSignature) {
                lastSyncedSignature = sig;
                syncToClients();
            }
        }
    }

    protected void onComputerCycle() {
        if (level == null || level.isClientSide) {
            return;
        }
        int incoming = getIncomingRedstoneExcludingSelf();
        evaluator.evaluate(level, nodeGraph, incoming, snapshot.timingUnlocked);
        debugCycleCount++;
        logStressDebugIfChanged();
        updateRedstoneOutput(evaluator.getLastRedstoneOutput());
        syncCreateLinkTransmitters();
    }

    private void logStressDebugIfChanged() {
        Map<String, Double> vars = evaluator.getVariables();
        if (!vars.containsKey("目标转速")) {
            return;
        }
        double curRpm = vars.getOrDefault("目标转速", Double.NaN);
        double curCd = vars.getOrDefault("停机冷却", Double.NaN);
        boolean rpmChanged = Double.isNaN(lastLoggedTargetRpm) || Math.abs(curRpm - lastLoggedTargetRpm) > 1e-4;
        boolean cdChanged = Double.isNaN(lastLoggedCooldown) || Math.abs(curCd - lastLoggedCooldown) > 1e-4;
        if (!rpmChanged && !cdChanged) {
            return;
        }
        StringBuilder reads = new StringBuilder();
        double risingOut = Double.NaN;
        double clockOut = Double.NaN;
        for (com.minecart.create_electronic_revolution.computer.graph.GraphNode n : nodeGraph.getNodes()) {
            double v = evaluator.getLastOutputs().getOrDefault(n.id, Double.NaN);
            if (n.type == com.minecart.create_electronic_revolution.computer.graph.NodeType.NET_DEVICE_READ) {
                if (reads.length() > 0) reads.append(", ");
                reads.append(n.textParam).append("=").append(String.format(java.util.Locale.ROOT, "%.2f", v));
            } else if (n.type == com.minecart.create_electronic_revolution.computer.graph.NodeType.CLOCK) {
                clockOut = v;
            } else if (n.type == com.minecart.create_electronic_revolution.computer.graph.NodeType.RISING_EDGE) {
                risingOut = v;
            }
        }
        CreateElectronicRevolution.LOGGER.info(
                "[CER-StressDebug] pos={} cycle={} tickInt={} timing={} | reads=[{}] | clock={} rising={} | 目标转速: {} -> {} | 停机冷却: {} -> {}",
                worldPosition.toShortString(), debugCycleCount, snapshot.tickInterval, snapshot.timingUnlocked,
                reads, clockOut, risingOut, lastLoggedTargetRpm, curRpm, lastLoggedCooldown, curCd);
        lastLoggedTargetRpm = curRpm;
        lastLoggedCooldown = curCd;
    }

    private int getIncomingRedstoneExcludingSelf() {
        if (level == null) {
            return 0;
        }
        int maxSignal = 0;
        for (Direction dir : Direction.values()) {
            BlockPos neighbor = worldPosition.relative(dir);
            if (level.isLoaded(neighbor)) {
                int sig = level.getSignal(neighbor, dir);
                if (sig > maxSignal) {
                    maxSignal = sig;
                }
            }
        }
        return maxSignal;
    }

    private void updateRedstoneOutput(int nextSignal) {
        int clamped = Math.max(0, Math.min(15, nextSignal));
        if (this.redstoneOutputSignal != clamped) {
            this.redstoneOutputSignal = clamped;
            if (level != null && !level.isClientSide) {
                level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
            }
        }
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(
                Component.translatable("block.create_electronic_revolution.control_terminal")
                        .withStyle(ChatFormatting.GOLD)));
        tooltip.add(Component.literal("    ").append(
                Component.translatable(snapshot.mainframeMode
                        ? "gui.create_electronic_revolution.mode.mainframe"
                        : "gui.create_electronic_revolution.mode.mini").withStyle(ChatFormatting.AQUA)));
        tooltip.add(Component.literal("    ").append(
                Component.translatable("gui.create_electronic_revolution.label.state")
                        .append(": ")
                        .append(Component.translatable(computerState.getTranslationKey()))
                        .withStyle(computerState.isActive() ? ChatFormatting.GREEN : ChatFormatting.RED)));
        tooltip.add(Component.literal("    ").append(
                Component.translatable("gui.create_electronic_revolution.label.capacity",
                        nodeGraph.getNodeCount() + "/" + snapshot.maxNodes,
                        snapshot.maxChannels,
                        snapshot.maxPrograms).withStyle(ChatFormatting.GRAY)));
        tooltip.add(Component.literal("    ").append(
                Component.translatable("gui.create_electronic_revolution.label.energy",
                        snapshot.totalEnergyStored, snapshot.totalEnergyCapacity, snapshot.energyPerTick)
                        .withStyle(ChatFormatting.YELLOW)));
        return true;
    }

    private boolean hasValidCpu() {
        if (!snapshot.mainframeMode) {
            return true;
        }
        return (snapshot.electronTubeCount + snapshot.amethystTransistorCount) > 0;
    }

    private void refreshEnergySnapshot() {
        if (!snapshot.mainframeMode) {
            snapshot.totalEnergyStored = miniEnergy.getEnergyStored();
            snapshot.totalEnergyCapacity = miniEnergy.getMaxEnergyStored();
            return;
        }
        int stored = 0;
        int capacity = 0;
        for (BlockPos psPos : powerSupplyPositions) {
            if (level != null && level.isLoaded(psPos)
                    && level.getBlockEntity(psPos) instanceof PowerSupplyBlockEntity ps) {
                stored += ps.getEnergyStored();
                capacity += ps.getMaxEnergyStored();
            }
        }
        snapshot.totalEnergyStored = stored;
        snapshot.totalEnergyCapacity = capacity;
    }

    private boolean hasEnoughEnergy(int required) {
        if (required <= 0) {
            return true;
        }
        refreshEnergySnapshot();
        return snapshot.totalEnergyStored >= required;
    }

    private boolean consumeClusterEnergy(int amount) {
        if (amount <= 0) {
            return true;
        }
        if (!snapshot.mainframeMode) {
            if (miniEnergy.getEnergyStored() < amount) {
                return false;
            }
            miniEnergy.internalExtract(amount, false);
            setChanged();
            return true;
        }
        if (!hasEnoughEnergy(amount)) {
            return false;
        }
        int remaining = amount;
        for (BlockPos psPos : powerSupplyPositions) {
            if (remaining <= 0) {
                break;
            }
            if (level != null && level.isLoaded(psPos)
                    && level.getBlockEntity(psPos) instanceof PowerSupplyBlockEntity ps) {
                remaining -= ps.consumeForCluster(remaining, false);
            }
        }
        return remaining <= 0;
    }

    private void setComputerState(ComputerState next) {
        if (this.computerState == next) {
            return;
        }
        this.computerState = next;
        updateClusterActiveVisuals(next.isActive());
        setChanged();
        if (level != null) {
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
        syncToClients();
    }

    private void updateClusterActiveVisuals(boolean active) {
        if (level == null || level.isClientSide) {
            return;
        }
        if (allRackPositions.isEmpty()) {
            setActiveIfRack(worldPosition, active);
            return;
        }
        for (BlockPos rackPos : allRackPositions) {
            setActiveIfRack(rackPos, active);
        }
    }

    private void setActiveIfRack(BlockPos pos, boolean active) {
        if (isRemoved() || level == null || !level.isLoaded(pos)) {
            return;
        }
        BlockState st = level.getBlockState(pos);
        if (st.getBlock() instanceof AbstractRackBlock && st.getValue(AbstractRackBlock.ACTIVE) != active) {
            // 光照与客户端外观由 UPDATE_CLIENTS(2) 刷新，比较器已在 setComputerState 中单独通知；
            // 避免对整套机柜集群广播 UPDATE_NEIGHBORS，防止插拔电子管开机瞬间级联触发邻居更新并打断破坏进度。
            level.setBlock(pos, st.setValue(AbstractRackBlock.ACTIVE, active), Block.UPDATE_CLIENTS);
        }
    }

    private int computeSyncSignature() {
        int h = Objects.hash(computerState, autoBoot, bootTicksRemaining,
                snapshot.totalEnergyStored, snapshot.totalBlocks, snapshot.maxNodes,
                graphRevision, redstoneOutputSignal);
        for (Map.Entry<Integer, Double> e : evaluator.getLastOutputs().entrySet()) {
            h = 31 * h + e.getKey();
            h = 31 * h + (int) Math.round(e.getValue() * 100.0);
        }
        for (Map.Entry<Integer, double[]> e : evaluator.getLastMultiOutputs().entrySet()) {
            double[] arr = e.getValue();
            if (arr != null && arr.length > 1) {
                h = 31 * h + e.getKey();
                for (double v : arr) h = 31 * h + (int) Math.round(v * 100.0);
            }
        }
        for (Map.Entry<String, Double> e : evaluator.getVariables().entrySet()) {
            h = 31 * h + e.getKey().hashCode();
            h = 31 * h + (int) Math.round(e.getValue() * 100.0);
        }
        List<WirelessNetworkManager.NetworkDeviceInfo> devs = getNetworkDevices();
        h = 31 * h + devs.size();
        for (WirelessNetworkManager.NetworkDeviceInfo d : devs) {
            h = 31 * h + Objects.hash(d.pos(), d.online(), d.hops(), (int) Math.round(d.liveValue() * 10.0), d.frequency(), d.label());
        }
        return h;
    }

    /**
     * 当绑定的网络设备/控制台组件重命名或修改频段后，同步更新主图、全部项目文件与封装子图中的对应节点。
     */
    public void syncDeviceRename(String oldFreq, String newFreq, String newLabel) {
        if (level == null || level.isClientSide || oldFreq == null || oldFreq.isBlank()) return;
        String effectiveFreq = (newFreq == null || newFreq.isBlank()) ? oldFreq : newFreq.trim();
        String effectiveLabel = newLabel == null ? "" : newLabel.trim();
        boolean changed = false;
        changed |= renameNodesInGraph(this.nodeGraph, oldFreq, effectiveFreq, effectiveLabel);
        String activeId = this.nodeGraph.getProjectTree().getActiveFileId();
        for (com.minecart.create_electronic_revolution.computer.graph.ProjectFileTree.Entry entry
                : this.nodeGraph.getProjectTree().getEntries()) {
            if (entry == null || entry.folder || entry.id.equals(activeId)) continue;
            if (entry.graphNbt != null && !entry.graphNbt.isEmpty()) {
                NodeGraph fileGraph = NodeGraph.fromNbt(entry.graphNbt);
                if (renameNodesInGraph(fileGraph, oldFreq, effectiveFreq, effectiveLabel)) {
                    entry.graphNbt = fileGraph.toNbt();
                    changed = true;
                }
            }
        }
        for (com.minecart.create_electronic_revolution.computer.graph.GraphNode mod
                : this.nodeGraph.getModuleLibrary()) {
            if (mod != null && mod.subGraph != null) {
                changed |= renameNodesInGraph(mod.subGraph, oldFreq, effectiveFreq, effectiveLabel);
            }
        }
        if (changed) {
            this.nodeGraph.getProjectTree().snapshotActiveFrom(this.nodeGraph);
            setChanged();
            syncToClients();
        }
    }

    private static boolean renameNodesInGraph(NodeGraph g, String oldFreq, String newFreq, String newLabel) {
        if (g == null) return false;
        boolean changed = false;
        for (com.minecart.create_electronic_revolution.computer.graph.GraphNode n : g.getNodes()) {
            if (n == null) continue;
            if (n.subGraph != null) {
                changed |= renameNodesInGraph(n.subGraph, oldFreq, newFreq, newLabel);
            }
            if (n.textParam == null) continue;
            if (!oldFreq.equals(n.textParam.trim())) continue;
            switch (n.type) {
                case NET_DEVICE_READ, NET_DEVICE_ACTUATE, STOCK_READ, STOCK_REQUEST, TRAIN_STATUS -> {
                    if (!newFreq.equals(n.textParam)) {
                        n.textParam = newFreq;
                        changed = true;
                    }
                    if (!newLabel.isEmpty() && !newLabel.equals(n.itemParamA)) {
                        n.itemParamA = newLabel;
                        changed = true;
                    }
                }
                case CHANNEL_IN, CHANNEL_OUT, DISPLAY_WRITE, DISPLAY_BAR, DISPLAY_STATUS,
                     DISPLAY_TITLE, DISPLAY_THEME, DISPLAY_CLEAR -> {
                    if (!newFreq.equals(n.textParam)) {
                        n.textParam = newFreq;
                        changed = true;
                    }
                }
                default -> {}
            }
        }
        return changed;
    }

    private void syncToClients() {
        if (level instanceof ServerLevel serverLevel) {
            lastSyncedSignature = computeSyncSignature();
            Packet<ClientGamePacketListener> packet = getUpdatePacket();
            if (packet != null) {
                serverLevel.getChunkSource().chunkMap
                        .getPlayers(new ChunkPos(worldPosition), false)
                        .forEach(player -> player.connection.send(packet));
            }
        }
    }

    public void writeSyncData(FriendlyByteBuf buf) {
        buf.writeVarInt(computerState.getId());
        buf.writeBoolean(autoBoot);
        buf.writeVarInt(bootTicksRemaining);
        snapshot.toBytes(buf);
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            NbtIo.writeCompressed(nodeGraph.toNbt(), baos);
            buf.writeByteArray(baos.toByteArray());
        } catch (Exception e) {
            buf.writeByteArray(new byte[0]);
        }
        buf.writeNbt(evaluator.serializeLiveValues());
        buf.writeNbt(evaluator.serializeLiveMultiOutputs());
        buf.writeNbt(evaluator.serializeLiveVariables());
        buf.writeNbt(WirelessNetworkManager.serializeDeviceList(getNetworkDevices()));
    }

    public void readSyncData(FriendlyByteBuf buf) {
        this.computerState = ComputerState.byId(buf.readVarInt());
        this.autoBoot = buf.readBoolean();
        this.bootTicksRemaining = buf.readVarInt();
        this.snapshot = RackClusterSnapshot.fromBytes(buf);
        byte[] compressedGraph = buf.readByteArray();
        if (compressedGraph.length > 0) {
            try {
                CompoundTag gTag = NbtIo.readCompressed(new ByteArrayInputStream(compressedGraph));
                this.nodeGraph = NodeGraph.fromNbt(gTag);
            } catch (Exception e) {
                this.nodeGraph = new NodeGraph();
            }
        } else {
            this.nodeGraph = new NodeGraph();
        }
        this.clientLiveValues = GraphEvaluator.deserializeLiveValues(buf.readNbt());
        this.clientLiveMultiOutputs = GraphEvaluator.deserializeLiveMultiOutputs(buf.readNbt());
        this.clientLiveVariables = GraphEvaluator.deserializeLiveVariables(buf.readNbt());
        this.clientNetworkDevices = WirelessNetworkManager.deserializeDeviceList(buf.readNbt());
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
    public void reviveCaps() {
        super.reviveCaps();
        energyCap = LazyOptional.of(() -> this.miniEnergy);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt("State", computerState.getId());
        tag.putBoolean("AutoBoot", autoBoot);
        tag.putBoolean("DesiredRunning", desiredRunning);
        tag.putInt("BootTicksRemaining", bootTicksRemaining);
        tag.putInt("MiniEnergy", miniEnergy.getEnergyStored());
        tag.putInt("RedstoneOut", redstoneOutputSignal);
        tag.put("Snapshot", snapshot.toNbt());
        tag.putInt("GraphRev", graphRevision);
        tag.put("NodeGraph", nodeGraph.toNbt());
        tag.put("LiveValues", evaluator.serializeLiveValues());
        tag.put("LiveMultiOutputs", evaluator.serializeLiveMultiOutputs());
        tag.put("LiveVariables", evaluator.serializeLiveVariables());
        if (level != null && !level.isClientSide) {
            tag.put("NetDevices", WirelessNetworkManager.serializeDeviceList(getNetworkDevices()));
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        this.computerState = ComputerState.byId(tag.getInt("State"));
        this.autoBoot = tag.getBoolean("AutoBoot");
        this.desiredRunning = tag.getBoolean("DesiredRunning");
        this.bootTicksRemaining = tag.getInt("BootTicksRemaining");
        this.miniEnergy.setEnergy(tag.getInt("MiniEnergy"));
        this.redstoneOutputSignal = tag.getInt("RedstoneOut");
        if (tag.contains("Snapshot", CompoundTag.TAG_COMPOUND)) {
            this.snapshot = RackClusterSnapshot.fromNbt(tag.getCompound("Snapshot"));
        }
        boolean isClient = (level != null && level.isClientSide);
        int incomingRev = tag.contains("GraphRev") ? tag.getInt("GraphRev") : -1;
        if (tag.contains("NodeGraph", CompoundTag.TAG_COMPOUND)) {
            if (!isClient || incomingRev < 0 || incomingRev != this.graphRevision || !this.nodeGraph.hasAnyData()) {
                this.nodeGraph = NodeGraph.fromNbt(tag.getCompound("NodeGraph"));
                if (!isClient) {
                    this.evaluator.recompile(this.nodeGraph);
                }
            }
        }
        if (incomingRev >= 0) {
            this.graphRevision = incomingRev;
        }
        if (tag.contains("LiveValues", CompoundTag.TAG_COMPOUND)) {
            this.clientLiveValues = GraphEvaluator.deserializeLiveValues(tag.getCompound("LiveValues"));
        }
        if (tag.contains("LiveMultiOutputs", CompoundTag.TAG_COMPOUND)) {
            this.clientLiveMultiOutputs = GraphEvaluator.deserializeLiveMultiOutputs(tag.getCompound("LiveMultiOutputs"));
        }
        if (tag.contains("LiveVariables", CompoundTag.TAG_COMPOUND)) {
            this.clientLiveVariables = GraphEvaluator.deserializeLiveVariables(tag.getCompound("LiveVariables"));
        }
        if (tag.contains("NetDevices", CompoundTag.TAG_COMPOUND)) {
            this.clientNetworkDevices = WirelessNetworkManager.deserializeDeviceList(tag.getCompound("NetDevices"));
        }
        if (!isClient) {
            this.dirtyTopology = true;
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

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.create_electronic_revolution.control_terminal");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new ControlTerminalMenu(containerId, playerInventory, this);
    }

    @Override
    public void setRemoved() {
        clearCreateLinkTransmitters();
        super.setRemoved();
    }

    private void syncCreateLinkTransmitters() {
        if (level == null || level.isClientSide) {
            return;
        }
        Map<Integer, GraphEvaluator.CreateLinkSignal> active = evaluator.getActiveCreateLinks();
        Iterator<Map.Entry<Integer, CreateLinkTransmitter>> it = createLinkTransmitters.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, CreateLinkTransmitter> entry = it.next();
            if (!active.containsKey(entry.getKey())) {
                CreateLinkTransmitter tx = entry.getValue();
                tx.strength = 0;
                tx.alive = false;
                Create.REDSTONE_LINK_NETWORK_HANDLER.updateNetworkOf(level, tx);
                Create.REDSTONE_LINK_NETWORK_HANDLER.removeFromNetwork(level, tx);
                it.remove();
            }
        }
        for (Map.Entry<Integer, GraphEvaluator.CreateLinkSignal> entry : active.entrySet()) {
            int nodeId = entry.getKey();
            GraphEvaluator.CreateLinkSignal sig = entry.getValue();
            CreateLinkTransmitter existing = createLinkTransmitters.get(nodeId);
            if (existing != null && (!Objects.equals(existing.itemA, sig.itemA()) || !Objects.equals(existing.itemB, sig.itemB()))) {
                existing.strength = 0;
                existing.alive = false;
                Create.REDSTONE_LINK_NETWORK_HANDLER.updateNetworkOf(level, existing);
                Create.REDSTONE_LINK_NETWORK_HANDLER.removeFromNetwork(level, existing);
                existing = null;
            }
            if (existing == null) {
                CreateLinkTransmitter tx = new CreateLinkTransmitter(worldPosition, sig.itemA(), sig.itemB(), sig.strength());
                createLinkTransmitters.put(nodeId, tx);
                Create.REDSTONE_LINK_NETWORK_HANDLER.addToNetwork(level, tx);
                Create.REDSTONE_LINK_NETWORK_HANDLER.updateNetworkOf(level, tx);
            } else if (existing.strength != sig.strength()) {
                existing.strength = sig.strength();
                Create.REDSTONE_LINK_NETWORK_HANDLER.updateNetworkOf(level, existing);
            }
        }
    }

    private void clearCreateLinkTransmitters() {
        if (level != null && !level.isClientSide) {
            for (CreateLinkTransmitter tx : createLinkTransmitters.values()) {
                tx.strength = 0;
                tx.alive = false;
                Create.REDSTONE_LINK_NETWORK_HANDLER.updateNetworkOf(level, tx);
                Create.REDSTONE_LINK_NETWORK_HANDLER.removeFromNetwork(level, tx);
            }
        }
        createLinkTransmitters.clear();
    }

    private static RedstoneLinkNetworkHandler.Frequency resolveCreateFrequency(String itemId) {
        if (itemId == null || itemId.isBlank()) {
            return RedstoneLinkNetworkHandler.Frequency.EMPTY;
        }
        ResourceLocation rl = ResourceLocation.tryParse(itemId.trim());
        if (rl == null) {
            return RedstoneLinkNetworkHandler.Frequency.EMPTY;
        }
        Item item = ForgeRegistries.ITEMS.getValue(rl);
        if (item == null || item == Items.AIR) {
            return RedstoneLinkNetworkHandler.Frequency.EMPTY;
        }
        return RedstoneLinkNetworkHandler.Frequency.of(new ItemStack(item));
    }

    private static final class CreateLinkTransmitter implements IRedstoneLinkable {
        private final BlockPos pos;
        private final String itemA;
        private final String itemB;
        private final Couple<RedstoneLinkNetworkHandler.Frequency> key;
        private int strength;
        private boolean alive = true;

        CreateLinkTransmitter(BlockPos pos, String itemA, String itemB, int strength) {
            this.pos = pos.immutable();
            this.itemA = itemA == null ? "" : itemA;
            this.itemB = itemB == null ? "" : itemB;
            this.key = Couple.create(resolveCreateFrequency(this.itemA), resolveCreateFrequency(this.itemB));
            this.strength = strength;
        }

        @Override
        public int getTransmittedStrength() {
            return strength;
        }

        @Override
        public void setReceivedStrength(int power) {
        }

        @Override
        public boolean isListening() {
            return false;
        }

        @Override
        public boolean isAlive() {
            return alive;
        }

        @Override
        public Couple<RedstoneLinkNetworkHandler.Frequency> getNetworkKey() {
            return key;
        }

        @Override
        public BlockPos getLocation() {
            return pos;
        }
    }

    private class MiniEnergyStorage extends EnergyStorage {
        MiniEnergyStorage(int capacity, int maxReceive) {
            super(capacity, maxReceive, 0);
        }

        @Override
        public int receiveEnergy(int maxReceive, boolean simulate) {
            int received = super.receiveEnergy(maxReceive, simulate);
            if (!simulate && received > 0) {
                setChanged();
            }
            return received;
        }

        int internalExtract(int amount, boolean simulate) {
            int extracted = Math.min(this.energy, amount);
            if (!simulate) {
                this.energy -= extracted;
            }
            return extracted;
        }

        void setEnergy(int value) {
            this.energy = Math.max(0, Math.min(this.capacity, value));
        }
    }
}
