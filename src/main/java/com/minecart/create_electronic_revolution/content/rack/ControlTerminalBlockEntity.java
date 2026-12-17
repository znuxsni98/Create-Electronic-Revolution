package com.minecart.create_electronic_revolution.content.rack;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.content.rack.menu.ControlTerminalMenu;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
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
import java.util.List;

/**
 * 控制终端方块实体：负责「以小启大」的开机引导状态机、机柜集群能耗管理与周期调度。
 *
 * <p>针对结构/基地防御系统场景：
 * <ul>
 *   <li>加载区块或通过结构生成后会自动重扫相邻机柜并恢复集群拓扑；</li>
 *   <li>支持 {@code autoBoot}（断电自启），适合预建防御基地在恢复供电后自动拉起主机；</li>
 *   <li>支持红石上升沿开机与比较器状态输出（运行=15，启动中=7，停机/故障=0）。</li>
 * </ul></p>
 */
public class ControlTerminalBlockEntity extends BlockEntity implements MenuProvider {

    private ComputerState computerState = ComputerState.OFFLINE;
    private boolean autoBoot = false;
    private boolean desiredRunning = false;
    private int bootTicksRemaining = 0;
    private int runTickCounter = 0;
    private int syncTickCounter = 0;
    private boolean lastRedstonePowered = false;

    private boolean dirtyTopology = true;
    private BlockPos primaryTerminalPos;
    private List<BlockPos> allRackPositions = Collections.emptyList();
    private List<BlockPos> powerSupplyPositions = Collections.emptyList();
    private RackClusterSnapshot snapshot = new RackClusterSnapshot();

    private final MiniEnergyStorage miniEnergy;
    private LazyOptional<IEnergyStorage> energyCap;

    public ControlTerminalBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CONTROL_TERMINAL.get(), pos, state);
        this.primaryTerminalPos = pos;
        this.miniEnergy = new MiniEnergyStorage(Config.SPEC.isLoaded() ? Config.MINI_ENERGY_CAPACITY.get() : 8000, 1000);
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
        this.snapshot = result.snapshot;
        this.dirtyTopology = false;

        // 如果当前终端降级为从属终端，关闭自身独立运行态，交由主控端统一调度
        if (!isPrimaryTerminal() && this.computerState != ComputerState.OFFLINE) {
            this.computerState = ComputerState.OFFLINE;
            this.bootTicksRemaining = 0;
        }
        syncToClients();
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

        // 断电自启或结构加载后自动恢复运行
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
                        setComputerState(ComputerState.RUNNING);
                    }
                }
            }
            case RUNNING -> {
                if (!hasValidCpu()) {
                    setComputerState(ComputerState.FAULT_NO_CPU);
                } else if (!consumeClusterEnergy(snapshot.energyPerTick)) {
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
                // OFFLINE / FAULT 不扣电
            }
        }

        // 定期向客户端同步状态（每 10 tick 一次，保证终端界面电量与开机进度条平滑刷新）
        syncTickCounter++;
        if (syncTickCounter >= 10) {
            syncTickCounter = 0;
            syncToClients();
        }
    }

    /**
     * 主机计算周期钩子：供后续 M2/M3 接入信道轮询与节点图求值引擎。
     */
    protected void onComputerCycle() {
        // M1 阶段占位：机柜处于 RUNNING 状态并按 tickInterval 稳定心跳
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
    }

    public void readSyncData(FriendlyByteBuf buf) {
        this.computerState = ComputerState.byId(buf.readVarInt());
        this.autoBoot = buf.readBoolean();
        this.bootTicksRemaining = buf.readVarInt();
        this.snapshot = RackClusterSnapshot.fromBytes(buf);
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
        tag.put("Snapshot", snapshot.toNbt());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        this.computerState = ComputerState.byId(tag.getInt("State"));
        this.autoBoot = tag.getBoolean("AutoBoot");
        this.desiredRunning = tag.getBoolean("DesiredRunning");
        this.bootTicksRemaining = tag.getInt("BootTicksRemaining");
        this.miniEnergy.setEnergy(tag.getInt("MiniEnergy"));
        if (tag.contains("Snapshot", CompoundTag.TAG_COMPOUND)) {
            this.snapshot = RackClusterSnapshot.fromNbt(tag.getCompound("Snapshot"));
        }
        // 加载存档或结构生成后强制重扫一次拓扑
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
