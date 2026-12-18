package com.minecart.create_electronic_revolution.content.rack;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.content.graph.GraphEvaluator;
import com.minecart.create_electronic_revolution.content.graph.NodeGraph;
import com.minecart.create_electronic_revolution.content.rack.menu.ControlTerminalMenu;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.energy.IEnergyStorage;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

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
        if (newGraph.getNodeCount() > Math.max(1, snapshot.maxNodes)) {
            return;
        }
        NodeGraph previous = this.nodeGraph;
        this.nodeGraph = newGraph.copy();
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
        if (level == null || level.isClientSide) {
            return false;
        }
        ControlTerminalBlockEntity primary = resolvePrimaryTerminal();
        if (primary != this) {
            return primary.loadGraphFromConnectedDisk();
        }
        for (BlockPos dwPos : diskWriterPositions) {
            if (level.isLoaded(dwPos) && level.getBlockEntity(dwPos) instanceof DiskWriterBlockEntity writer) {
                CompoundTag data = writer.readGraphFromDisk();
                if (data != null) {
                    NodeGraph loaded = NodeGraph.fromNbt(data);
                    if (loaded.compileTopologicalOrder() != null) {
                        this.nodeGraph = loaded;
                        this.evaluator.recompile(this.nodeGraph);
                        setChanged();
                        syncToClients();
                        return true;
                    }
                }
            }
        }
        return false;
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
            setComputerState(ComputerState.FAULT_NO_CPU);
            return;
        }
        if (!hasEnoughEnergy(snapshot.energyPerTick)) {
            setComputerState(ComputerState.FAULT_NO_POWER);
            return;
        }
        // 若主机图为空且插有带数据的引导盘，开机时自动从引导盘载入
        if (this.nodeGraph.isEmpty()) {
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
        if (risingEdge && resolvePrimaryTerminal().getComputerState() == ComputerState.OFFLINE) {
            requestBoot();
        }
    }

    public void serverTick(Level level, BlockPos pos, BlockState state) {
        if (dirtyTopology) {
            forceRescanNow();
        }
        if (!isPrimaryTerminal()) {
            return;
        }

        refreshEnergySnapshot();

        if ((autoBoot || desiredRunning)
                && (computerState == ComputerState.OFFLINE || computerState == ComputerState.FAULT_NO_POWER || computerState == ComputerState.FAULT_NO_CPU)) {
            int resumeThreshold = Math.max(snapshot.energyPerTick, snapshot.energyPerTick * 5);
            if (hasValidCpu() && hasEnoughEnergy(resumeThreshold)) {
                this.bootTicksRemaining = getBootDurationTicks();
                setComputerState(ComputerState.BOOTING);
            }
        }

        switch (computerState) {
            case BOOTING -> {
                if (!hasValidCpu()) {
                    bootTicksRemaining = 0;
                    setComputerState(ComputerState.FAULT_NO_CPU);
                } else if (!consumeClusterEnergy(snapshot.energyPerTick)) {
                    bootTicksRemaining = 0;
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
                    updateRedstoneOutput(0);
                    setComputerState(ComputerState.FAULT_NO_CPU);
                } else if (!consumeClusterEnergy(snapshot.energyPerTick)) {
                    evaluator.resetRuntime();
                    updateRedstoneOutput(0);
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
        if (syncTickCounter >= 5) {
            syncTickCounter = 0;
            syncToClients();
        }
    }

    protected void onComputerCycle() {
        if (level == null || level.isClientSide) {
            return;
        }
        int incoming = getIncomingRedstoneExcludingSelf();
        evaluator.evaluate(level, nodeGraph, incoming, snapshot.timingUnlocked);
        updateRedstoneOutput(evaluator.getLastRedstoneOutput());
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
        if (level == null || !level.isLoaded(pos)) {
            return;
        }
        BlockState st = level.getBlockState(pos);
        if (st.getBlock() instanceof AbstractRackBlock && st.getValue(AbstractRackBlock.ACTIVE) != active) {
            level.setBlock(pos, st.setValue(AbstractRackBlock.ACTIVE, active), 3);
        }
    }

    private void syncToClients() {
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    public void writeSyncData(FriendlyByteBuf buf) {
        buf.writeVarInt(computerState.getId());
        buf.writeBoolean(autoBoot);
        buf.writeVarInt(bootTicksRemaining);
        snapshot.toBytes(buf);
        buf.writeNbt(nodeGraph.toNbt());
        buf.writeNbt(evaluator.serializeLiveValues());
    }

    public void readSyncData(FriendlyByteBuf buf) {
        this.computerState = ComputerState.byId(buf.readVarInt());
        this.autoBoot = buf.readBoolean();
        this.bootTicksRemaining = buf.readVarInt();
        this.snapshot = RackClusterSnapshot.fromBytes(buf);
        this.nodeGraph = NodeGraph.fromNbt(buf.readNbt());
        this.clientLiveValues = GraphEvaluator.deserializeLiveValues(buf.readNbt());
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
        tag.put("NodeGraph", nodeGraph.toNbt());
        tag.put("LiveValues", evaluator.serializeLiveValues());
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
        if (tag.contains("NodeGraph", CompoundTag.TAG_COMPOUND)) {
            this.nodeGraph = NodeGraph.fromNbt(tag.getCompound("NodeGraph"));
            this.evaluator.recompile(this.nodeGraph);
        }
        if (tag.contains("LiveValues", CompoundTag.TAG_COMPOUND)) {
            this.clientLiveValues = GraphEvaluator.deserializeLiveValues(tag.getCompound("LiveValues"));
        }
        this.dirtyTopology = true;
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
