package com.minecart.create_electronic_revolution.content.rack.menu;

import com.minecart.create_electronic_revolution.content.rack.ProcessorRackBlockEntity;
import com.minecart.create_electronic_revolution.init.ModMenuTypes;
import com.minecart.create_electronic_revolution.init.block.ModBlocks;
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
 * 处理器架容器菜单：上方 6 格电子管/紫水晶晶体管插槽 + 下方玩家背包。
 */
public class ProcessorRackMenu extends AbstractContainerMenu {

    private final ProcessorRackBlockEntity blockEntity;

    public ProcessorRackMenu(int containerId, Inventory playerInventory, FriendlyByteBuf extraData) {
        this(containerId, playerInventory, getBlockEntity(playerInventory, extraData));
    }

    public ProcessorRackMenu(int containerId, Inventory playerInventory, ProcessorRackBlockEntity blockEntity) {
        super(ModMenuTypes.PROCESSOR_RACK_MENU.get(), containerId);
        this.blockEntity = blockEntity;

        // 6 个电子管插槽横向排布
        int startX = 35;
        int slotY = 34;
        for (int i = 0; i < ProcessorRackBlockEntity.SLOT_COUNT; i++) {
            this.addSlot(new SlotItemHandler(blockEntity.getInventory(), i, startX + i * 18, slotY));
        }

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

    private static ProcessorRackBlockEntity getBlockEntity(Inventory playerInventory, FriendlyByteBuf extraData) {
        BlockEntity be = playerInventory.player.level().getBlockEntity(extraData.readBlockPos());
        if (be instanceof ProcessorRackBlockEntity rack) {
            return rack;
        }
        throw new IllegalStateException("Expected ProcessorRackBlockEntity at target position");
    }

    public ProcessorRackBlockEntity getBlockEntity() {
        return blockEntity;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            result = stack.copy();
            int rackSlots = ProcessorRackBlockEntity.SLOT_COUNT;
            if (index < rackSlots) {
                if (!this.moveItemStackTo(stack, rackSlots, this.slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else {
                if (!ProcessorRackBlockEntity.isValidTube(stack)
                        || !this.moveItemStackTo(stack, 0, rackSlots, false)) {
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
                player, ModBlocks.PROCESSOR_RACK.get());
    }
}
