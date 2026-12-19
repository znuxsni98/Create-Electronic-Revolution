package com.minecart.create_electronic_revolution.init.blockentity.rack;

import com.minecart.create_electronic_revolution.computer.RackClusterHelper;
import com.minecart.create_electronic_revolution.init.block.custom.base.IRackInventoryDropper;

import com.minecart.create_electronic_revolution.computer.graph.NodeGraph;
import com.minecart.create_electronic_revolution.computer.graph.PresetProgramManager;
import com.minecart.create_electronic_revolution.init.item.custom.OldHardDriveItem;
import com.minecart.create_electronic_revolution.init.item.custom.ProgramDiskItem;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.minecart.create_electronic_revolution.init.item.ModItems;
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
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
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

import java.util.List;

/**
 * 磁盘写入器方块实体：无容器 GUI，支持 3D 磁盘实体渲染、终端读写节点图及工程师护目镜提示。
 */
public class DiskWriterBlockEntity extends BlockEntity implements IRackInventoryDropper, IHaveGoggleInformation {

    private final ItemStackHandler inventory = new ItemStackHandler(1) {
        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return stack.is(ModItems.PROGRAM_DISK.get()) || stack.is(ModItems.OLD_HARD_DRIVE.get());
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            syncToTrackingClients();
        }
    };

    private LazyOptional<IItemHandler> itemCap = LazyOptional.of(() -> inventory);

    public DiskWriterBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.DISK_WRITER.get(), pos, state);
    }

    private void syncToTrackingClients() {
        if (level instanceof ServerLevel serverLevel) {
            RackClusterHelper.notifyClusterDirty(serverLevel, worldPosition);
            Packet<ClientGamePacketListener> packet = getUpdatePacket();
            if (packet != null) {
                serverLevel.getChunkSource().chunkMap
                        .getPlayers(new ChunkPos(worldPosition), false)
                        .forEach(player -> player.connection.send(packet));
            }
        }
    }

    public ItemStackHandler getInventory() {
        return inventory;
    }

    public ItemStack getDisk() {
        return inventory.getStackInSlot(0);
    }

    public boolean hasDisk() {
        ItemStack disk = getDisk();
        return !disk.isEmpty() && (disk.is(ModItems.PROGRAM_DISK.get()) || disk.is(ModItems.OLD_HARD_DRIVE.get()));
    }

    public boolean isOldHardDrive() {
        ItemStack disk = getDisk();
        return !disk.isEmpty() && disk.is(ModItems.OLD_HARD_DRIVE.get());
    }

    public boolean hasBootableDisk() {
        ItemStack disk = getDisk();
        if (disk.isEmpty()) return false;
        if (disk.is(ModItems.OLD_HARD_DRIVE.get())) {
            return PresetProgramManager.getPreset(OldHardDriveItem.getProgramId(disk)) != null;
        }
        return disk.is(ModItems.PROGRAM_DISK.get()) && ProgramDiskItem.isBootable(disk);
    }

    public String getBootDiskName() {
        ItemStack disk = getDisk();
        if (disk.isEmpty()) {
            return "";
        }
        if (disk.is(ModItems.OLD_HARD_DRIVE.get())) {
            return OldHardDriveItem.getDisplayTitle(disk);
        }
        if (!disk.is(ModItems.PROGRAM_DISK.get())) {
            return "";
        }
        String name = ProgramDiskItem.getProgramName(disk);
        if (name.isEmpty() && disk.hasCustomHoverName()) {
            name = disk.getHoverName().getString();
        }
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
        syncToTrackingClients();
    }

    public boolean writeGraphToDisk(CompoundTag graphNbt, String defaultName) {
        ItemStack disk = getDisk();
        if (disk.isEmpty() || !disk.is(ModItems.PROGRAM_DISK.get())) {
            return false;
        }
        ProgramDiskItem.setGraphData(disk, graphNbt);
        if (ProgramDiskItem.getProgramName(disk).isEmpty()) {
            ProgramDiskItem.setProgramName(disk, defaultName);
        }
        setChanged();
        syncToTrackingClients();
        return true;
    }

    @Nullable
    public CompoundTag readGraphFromDisk() {
        ItemStack disk = getDisk();
        if (disk.isEmpty()) {
            return null;
        }
        if (disk.is(ModItems.OLD_HARD_DRIVE.get())) {
            NodeGraph preset = PresetProgramManager.loadGraphCopy(OldHardDriveItem.getProgramId(disk));
            return preset != null ? preset.toNbt() : null;
        }
        if (!disk.is(ModItems.PROGRAM_DISK.get()) || !ProgramDiskItem.hasGraphData(disk)) {
            return null;
        }
        return ProgramDiskItem.getGraphData(disk);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(
                Component.translatable("block.create_electronic_revolution.disk_writer")
                        .withStyle(ChatFormatting.GOLD)));
        if (!hasDisk()) {
            tooltip.add(Component.literal("    ").append(
                    Component.translatable("tooltip.create_electronic_revolution.program_disk.empty")
                            .withStyle(ChatFormatting.DARK_GRAY)));
        } else {
            tooltip.add(Component.literal("    ").append(
                    Component.translatable("tooltip.create_electronic_revolution.program_disk.name", getBootDiskName())
                            .withStyle(ChatFormatting.AQUA)));
            if (hasBootableDisk()) {
                tooltip.add(Component.literal("    ").append(
                        Component.translatable("tooltip.create_electronic_revolution.program_disk.bootable")
                                .withStyle(ChatFormatting.GREEN)));
            }
            if (isOldHardDrive()) {
                tooltip.add(Component.literal("    [只读预制代码 · 不可覆写]").withStyle(ChatFormatting.YELLOW));
            } else if (ProgramDiskItem.hasGraphData(getDisk())) {
                tooltip.add(Component.literal("    ").append(
                        Component.translatable("tooltip.create_electronic_revolution.program_disk.has_data")
                                .withStyle(ChatFormatting.GRAY)));
            }
        }
        return true;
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
}
