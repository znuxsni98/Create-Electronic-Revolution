package com.minecart.create_electronic_revolution.gui.container.menu;

import com.minecart.create_electronic_revolution.init.ModMenuTypes;
import com.minecart.create_electronic_revolution.init.blockentity.rack.CodeLibraryTableBlockEntity;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.items.SlotItemHandler;

/**
 * 代码库工作台容器菜单：精确对齐机械动力蓝图桌（SCHEMATIC_TABLE + PLAYER_INVENTORY）原生槽位坐标。
 */
public class CodeLibraryTableMenu extends AbstractContainerMenu {

    public final CodeLibraryTableBlockEntity blockEntity;
    private final ContainerData data;

    public CodeLibraryTableMenu(int cid, Inventory inv, FriendlyByteBuf extra) {
        this(cid, inv, inv.player.level().getBlockEntity(extra.readBlockPos()), new SimpleContainerData(3));
    }

    public CodeLibraryTableMenu(int cid, Inventory inv, BlockEntity be, ContainerData data) {
        super(ModMenuTypes.CODE_LIBRARY_TABLE_MENU.get(), cid);
        this.blockEntity = (CodeLibraryTableBlockEntity) be;
        this.data = data;
        this.addDataSlots(data);

        // 左槽（放入程序盘用于下载烧录或上传导出）& 右槽（下载完成输出槽），1:1 对齐机械动力蓝图桌
        this.addSlot(new SlotItemHandler(this.blockEntity.getInventory(), 0, 21, 59));
        this.addSlot(new SlotItemHandler(this.blockEntity.getInventory(), 1, 166, 59));

        // 玩家背包与快捷栏，1:1 对齐机械动力 PLAYER_INVENTORY（绘制于 x+30, y+93）
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                this.addSlot(new Slot(inv, c + r * 9 + 9, 38 + c * 18, 107 + r * 18));
            }
        }
        for (int c = 0; c < 9; c++) {
            this.addSlot(new Slot(inv, c, 38 + c * 18, 165));
        }
    }

    public int getActiveTask() { return data.get(0); }
    public int getProgress() { return data.get(1); }
    public int getMaxProgress() { return Math.max(1, data.get(2)); }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index < 2) {
            if (!this.moveItemStackTo(stack, 2, this.slots.size(), true)) return ItemStack.EMPTY;
        } else {
            if (!this.moveItemStackTo(stack, 0, 1, false)) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY); else slot.setChanged();
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return blockEntity != null && !blockEntity.isRemoved()
                && player.distanceToSqr(blockEntity.getBlockPos().getX() + 0.5,
                blockEntity.getBlockPos().getY() + 0.5, blockEntity.getBlockPos().getZ() + 0.5) <= 64.0;
    }
}
