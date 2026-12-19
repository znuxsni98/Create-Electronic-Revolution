package com.minecart.create_electronic_revolution.init.blockentity.rack;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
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

import java.util.List;

/**
 * 机柜供电器方块实体：通过 ForgeCapabilities.ENERGY 接收外部 FE（同时支持被动推入与主动从相邻电源拉取，
 * 兼容 CC&A 发电机、创造电源、导线、蓄电池等各类 FE 供能方块），为所属大型机集群供电，
 * 并通过定向数据包向客户端同步电量以支持机械动力工程师护目镜显示。
 */
public class PowerSupplyBlockEntity extends BlockEntity implements IHaveGoggleInformation {

    private final ClusterEnergyStorage energyStorage;
    private LazyOptional<IEnergyStorage> energyCap;
    private int lastSyncedEnergy = -1;
    private int syncCooldown = 0;

    public PowerSupplyBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.POWER_SUPPLY.get(), pos, state);
        this.energyStorage = new ClusterEnergyStorage(
                Config.SPEC.isLoaded() ? Config.POWER_SUPPLY_CAPACITY.get() : 100000,
                Config.SPEC.isLoaded() ? Config.POWER_SUPPLY_MAX_RECEIVE.get() : 4000
        );
        this.energyCap = LazyOptional.of(() -> this.energyStorage);
    }

    public void serverTick(Level level, BlockPos pos, BlockState state) {
        if (level.isClientSide) {
            return;
        }

        // 主动从相邻 6 个方向的 FE 供能方块（如创造电源、蓄电池等仅支持拉取的电源）抽取电力
        int remainingCapacity = energyStorage.getMaxEnergyStored() - energyStorage.getEnergyStored();
        int maxPullThisTick = Math.min(energyStorage.getMaxReceive(), remainingCapacity);
        if (maxPullThisTick > 0) {
            for (Direction dir : Direction.values()) {
                if (maxPullThisTick <= 0) {
                    break;
                }
                BlockEntity neighbor = level.getBlockEntity(pos.relative(dir));
                if (neighbor == null || neighbor instanceof PowerSupplyBlockEntity || neighbor instanceof ControlTerminalBlockEntity) {
                    continue;
                }
                IEnergyStorage source = neighbor.getCapability(ForgeCapabilities.ENERGY, dir.getOpposite()).orElse(null);
                if (source == null) {
                    source = neighbor.getCapability(ForgeCapabilities.ENERGY, null).orElse(null);
                }
                if (source == null || !source.canExtract()) {
                    continue;
                }
                int available = source.extractEnergy(maxPullThisTick, true);
                if (available <= 0) {
                    continue;
                }
                int accepted = energyStorage.receiveEnergy(available, false);
                if (accepted > 0) {
                    source.extractEnergy(accepted, false);
                    maxPullThisTick -= accepted;
                }
            }
        }

        // 电量变化时通过定向数据包同步给追踪区块的客户端（避免 sendBlockUpdated 打断方块破坏）
        if (syncCooldown > 0) {
            syncCooldown--;
        }
        int currentEnergy = energyStorage.getEnergyStored();
        if (currentEnergy != lastSyncedEnergy && (syncCooldown == 0 || currentEnergy == 0 || currentEnergy == energyStorage.getMaxEnergyStored())) {
            lastSyncedEnergy = currentEnergy;
            syncCooldown = 10;
            syncToTrackingClients();
        }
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

    public int getEnergyStored() {
        return energyStorage.getEnergyStored();
    }

    public int getMaxEnergyStored() {
        return energyStorage.getMaxEnergyStored();
    }

    public int consumeForCluster(int amount, boolean simulate) {
        if (amount <= 0) {
            return 0;
        }
        int extracted = energyStorage.internalExtract(amount, simulate);
        if (!simulate && extracted > 0) {
            setChanged();
        }
        return extracted;
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(
                Component.translatable("block.create_electronic_revolution.power_supply")
                        .withStyle(ChatFormatting.GOLD)));
        tooltip.add(Component.literal("    ").append(
                Component.translatable("message.create_electronic_revolution.power_supply.status",
                        getEnergyStored(), getMaxEnergyStored()).withStyle(ChatFormatting.AQUA)));
        return true;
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
        energyCap = LazyOptional.of(() -> this.energyStorage);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt("Energy", energyStorage.getEnergyStored());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        energyStorage.setEnergy(tag.getInt("Energy"));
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

    private class ClusterEnergyStorage extends EnergyStorage {
        ClusterEnergyStorage(int capacity, int maxReceive) {
            super(capacity, maxReceive, 0);
        }

        int getMaxReceive() {
            return this.maxReceive;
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
