package com.minecart.create_electronic_revolution.init.blockentity.rack;

import com.minecart.create_electronic_revolution.computer.RackClusterHelper;
import com.minecart.create_electronic_revolution.init.block.custom.base.IRackInventoryDropper;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.init.item.custom.StorageDriveItem;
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
 * 储存器架方块实体：无容器界面，正面 4 层水平槽位支持直接插拔 {@link StorageDriveItem}（储存盘），
 * 并按已安装储存盘数量动态叠加程序槽、无线频段与变量存储容量。
 */
public class StorageRackBlockEntity extends BlockEntity implements IRackInventoryDropper, IHaveGoggleInformation {

    public static final int SLOT_COUNT = 4;

    private final ItemStackHandler inventory = new ItemStackHandler(SLOT_COUNT) {
        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return isValidDrive(stack);
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            if (level instanceof ServerLevel serverLevel) {
                RackClusterHelper.notifyClusterDirty(serverLevel, worldPosition);
                // 仅向追踪该区块的客户端发送方块实体数据包，避免 sendBlockUpdated(..., 3) 触发多余的方块状态重发与二次破坏
                Packet<ClientGamePacketListener> packet = getUpdatePacket();
                if (packet != null) {
                    serverLevel.getChunkSource().chunkMap
                            .getPlayers(new ChunkPos(worldPosition), false)
                            .forEach(player -> player.connection.send(packet));
                }
            }
        }
    };

    private LazyOptional<IItemHandler> itemCap = LazyOptional.of(() -> inventory);
    private CompoundTag memoryStore = new CompoundTag();

    public StorageRackBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.STORAGE_RACK.get(), pos, state);
    }

    public static boolean isValidDrive(ItemStack stack) {
        return !stack.isEmpty() && stack.is(ModItems.STORAGE_DRIVE.get());
    }

    public ItemStackHandler getInventory() {
        return inventory;
    }

    public int countInstalledDrives() {
        int count = 0;
        for (int i = 0; i < inventory.getSlots(); i++) {
            if (isValidDrive(inventory.getStackInSlot(i))) {
                count++;
            }
        }
        return count;
    }

    public CompoundTag getMemoryStore() {
        return memoryStore;
    }

    public void setMemoryStore(CompoundTag tag) {
        this.memoryStore = tag == null ? new CompoundTag() : tag.copy();
        setChanged();
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        int drives = countInstalledDrives();
        int programs = Config.PROGRAMS_PER_STORAGE_RACK.get() + drives * StorageDriveItem.BONUS_PROGRAMS;
        int freqs = Config.CHANNELS_PER_STORAGE_RACK.get() + drives * StorageDriveItem.BONUS_FREQUENCIES;
        int mem = Config.MEMORY_SLOTS_PER_STORAGE_RACK.get() + drives * StorageDriveItem.BONUS_MEMORY_SLOTS;

        tooltip.add(Component.literal("    ").append(
                Component.translatable("block.create_electronic_revolution.storage_rack")
                        .withStyle(ChatFormatting.GOLD)));
        tooltip.add(Component.literal("    ").append(
                Component.translatable("gui.create_electronic_revolution.label.drives", drives, SLOT_COUNT)
                        .withStyle(ChatFormatting.AQUA)));
        tooltip.add(Component.literal("    ").append(
                Component.translatable("message.create_electronic_revolution.storage_rack.status",
                        programs, freqs, mem).withStyle(ChatFormatting.GRAY)));
        return true;
    }

    @Override
    public void dropContents(Level level, BlockPos pos) {
        SimpleContainer container = new SimpleContainer(SLOT_COUNT);
        for (int i = 0; i < SLOT_COUNT; i++) {
            container.setItem(i, inventory.getStackInSlot(i));
        }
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
        tag.put("MemoryStore", memoryStore);
        tag.put("Inventory", inventory.serializeNBT());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("MemoryStore", CompoundTag.TAG_COMPOUND)) {
            this.memoryStore = tag.getCompound("MemoryStore").copy();
        } else {
            this.memoryStore = new CompoundTag();
        }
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
