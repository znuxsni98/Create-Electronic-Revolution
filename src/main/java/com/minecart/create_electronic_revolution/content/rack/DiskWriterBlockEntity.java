package com.minecart.create_electronic_revolution.content.rack;

import com.minecart.create_electronic_revolution.content.item.ProgramDiskItem;
import com.minecart.create_electronic_revolution.content.rack.menu.DiskWriterMenu;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.minecart.create_electronic_revolution.init.item.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 磁盘写入器方块实体：管理单槽位 {@link ProgramDiskItem}，支持元数据编辑与集群引导盘读取。
 */
public class DiskWriterBlockEntity extends BlockEntity implements MenuProvider, IRackInventoryDropper {

    private final ItemStackHandler inventory = new ItemStackHandler(1) {
        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return stack.is(ModItems.PROGRAM_DISK.get());
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            if (level != null && !level.isClientSide) {
                RackClusterHelper.notifyClusterDirty(level, worldPosition);
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
            }
        }
    };

    private LazyOptional<IItemHandler> itemCap = LazyOptional.of(() -> inventory);

    public DiskWriterBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.DISK_WRITER.get(), pos, state);
    }

    public ItemStackHandler getInventory() {
        return inventory;
    }

    public ItemStack getDisk() {
        return inventory.getStackInSlot(0);
    }

    public boolean hasBootableDisk() {
        ItemStack disk = getDisk();
        return !disk.isEmpty() && disk.is(ModItems.PROGRAM_DISK.get()) && ProgramDiskItem.isBootable(disk);
    }

    public String getBootDiskName() {
        ItemStack disk = getDisk();
        if (disk.isEmpty() || !disk.is(ModItems.PROGRAM_DISK.get())) {
            return "";
        }
        String name = ProgramDiskItem.getProgramName(disk);
        return name.isEmpty() ? "BOOT_DISK" : name;
    }

    public void updateDiskMetadata(String programName, boolean bootable) {
        ItemStack disk = getDisk();
        if (disk.isEmpty() || !disk.is(ModItems.PROGRAM_DISK.get())) {
            return;
        }
        ProgramDiskItem.setProgramName(disk, programName);
        ProgramDiskItem.setBootable(disk, bootable);
        setChanged();
        if (level != null && !level.isClientSide) {
            RackClusterHelper.notifyClusterDirty(level, worldPosition);
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    public void dropContents(Level level, BlockPos pos) {
        SimpleContainer container = new SimpleContainer(1);
        container.setItem(0, inventory.getStackInSlot(0));
        Containers.dropContents(level, pos, container);
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ITEM_HANDLER) {
            return itemCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        itemCap.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        itemCap = LazyOptional.of(() -> inventory);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put("Inventory", inventory.serializeNBT());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("Inventory")) {
            inventory.deserializeNBT(tag.getCompound("Inventory"));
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
        return Component.translatable("block.create_electronic_revolution.disk_writer");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new DiskWriterMenu(containerId, playerInventory, this);
    }
}
