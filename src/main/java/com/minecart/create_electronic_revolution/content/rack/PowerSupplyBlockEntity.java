package com.minecart.create_electronic_revolution.content.rack;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.energy.IEnergyStorage;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 机柜供电器方块实体：通过 ForgeCapabilities.ENERGY 接收外部 FE（CC&A 等模组），
 * 为所属大型机集群供电。
 */
public class PowerSupplyBlockEntity extends BlockEntity {

    private final ClusterEnergyStorage energyStorage;
    private LazyOptional<IEnergyStorage> energyCap;

    public PowerSupplyBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.POWER_SUPPLY.get(), pos, state);
        this.energyStorage = new ClusterEnergyStorage(
                Config.SPEC.isLoaded() ? Config.POWER_SUPPLY_CAPACITY.get() : 100000,
                Config.SPEC.isLoaded() ? Config.POWER_SUPPLY_MAX_RECEIVE.get() : 4000
        );
        this.energyCap = LazyOptional.of(() -> this.energyStorage);
    }

    public int getEnergyStored() {
        return energyStorage.getEnergyStored();
    }

    public int getMaxEnergyStored() {
        return energyStorage.getMaxEnergyStored();
    }

    /**
     * 供大型机主控终端内部扣电使用（外部导线无法反向抽走电力）。
     */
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
