package com.minecart.create_electronic_revolution.gui.container.menu;

import com.minecart.create_electronic_revolution.init.blockentity.rack.ControlTerminalBlockEntity;
import com.minecart.create_electronic_revolution.init.ModMenuTypes;
import com.minecart.create_electronic_revolution.init.block.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 控制终端容器菜单（纯状态监控与控制面板，无物品槽位）。
 */
public class ControlTerminalMenu extends AbstractContainerMenu {

    private final ControlTerminalBlockEntity blockEntity;
    private final BlockPos blockPos;

    public ControlTerminalMenu(int containerId, Inventory playerInventory, FriendlyByteBuf extraData) {
        super(ModMenuTypes.CONTROL_TERMINAL_MENU.get(), containerId);
        this.blockPos = extraData.readBlockPos();
        BlockEntity be = playerInventory.player.level().getBlockEntity(this.blockPos);
        if (be instanceof ControlTerminalBlockEntity terminal) {
            terminal.readSyncData(extraData);
            this.blockEntity = terminal;
        } else {
            this.blockEntity = null;
        }
    }

    public ControlTerminalMenu(int containerId, Inventory playerInventory, ControlTerminalBlockEntity blockEntity) {
        super(ModMenuTypes.CONTROL_TERMINAL_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.blockPos = blockEntity.getBlockPos();
    }

    public ControlTerminalBlockEntity getBlockEntity() {
        return blockEntity;
    }

    public BlockPos getBlockPos() {
        return blockPos;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        if (blockEntity == null || blockEntity.getLevel() == null) {
            return false;
        }
        return stillValid(ContainerLevelAccess.create(blockEntity.getLevel(), blockPos),
                player, ModBlocks.CONTROL_TERMINAL.get());
    }
}
