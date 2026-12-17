package com.minecart.create_electronic_revolution.content.rack.menu;

import com.minecart.create_electronic_revolution.content.rack.DiskWriterBlockEntity;
import com.minecart.create_electronic_revolution.init.ModMenuTypes;
import com.minecart.create_electronic_revolution.init.block.ModBlocks;
import com.minecart.create_electronic_revolution.init.item.ModItems;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.items.SlotItemHandler;

/**
 * 磁盘写入器容器菜单：单格程序磁盘槽 + 下方玩家背包。
 */
public class DiskWriterMenu extends AbstractContainerMenu {

    private final DiskWriterBlockEntity blockEntity;

    public DiskWriterMenu(int containerId, Inventory playerInventory, FriendlyByteBuf extraData) {
        this(containerId, playerInventory, getBlockEntity(playerInventory, extraData));
    }

    public DiskWriterMenu(int containerId, Inventory playerInventory, DiskWriterBlockEntity blockEntity) {
        super(ModMenuTypes.DISK_WRITER_MENU.get(), containerId);
        this.blockEntity = blockEntity;

        // 磁盘槽位
        this.addSlot(new SlotItemHandler(blockEntity.getInventory(), 0, 18, 28));

        // 玩家背包 (3x9)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
            }
        }
        // 玩家快捷栏 (1x9)
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, 8 + col * 18, 142));
        }
    }

    private static DiskWriterBlockEntity getBlockEntity(Inventory playerInventory, FriendlyByteBuf extraData) {
        BlockEntity be = playerInventory.player.level().getBlockEntity(extraData.readBlockPos());
        if (be instanceof DiskWriterBlockEntity writer) {
            return writer;
        }
        throw new IllegalStateException("Expected DiskWriterBlockEntity at target position");
    }

    public DiskWriterBlockEntity getBlockEntity() {
        return blockEntity;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            result = stack.copy();
            if (index == 0) {
                if (!this.moveItemStackTo(stack, 1, this.slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else {
                if (!stack.is(ModItems.PROGRAM_DISK.get()) || !this.moveItemStackTo(stack, 0, 1, false)) {
                    return ItemStack.EMPTY;
                }
            }
            if (stack.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
        }
        return result;
    }

    @Override
    public boolean stillValid(Player player) {
        if (blockEntity.getLevel() == null) {
            return false;
        }
        return stillValid(ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos()),
                player, ModBlocks.DISK_WRITER.get());
    }
}
