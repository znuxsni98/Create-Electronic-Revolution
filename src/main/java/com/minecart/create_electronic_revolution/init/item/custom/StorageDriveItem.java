package com.minecart.create_electronic_revolution.init.item.custom;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 储存盘（磁鼓储存模块）：直接插入储存器架正面 4 层槽位，
 * 扩展大型机集群的常驻程序槽、无线频段上限与持久变量容量。
 */
public class StorageDriveItem extends Item {

    public static final int BONUS_PROGRAMS = 1;
    public static final int BONUS_FREQUENCIES = 4;
    public static final int BONUS_MEMORY_SLOTS = 8;

    public StorageDriveItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.create_electronic_revolution.storage_drive.line1",
                BONUS_PROGRAMS, BONUS_FREQUENCIES, BONUS_MEMORY_SLOTS).withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.create_electronic_revolution.storage_drive.line2")
                .withStyle(ChatFormatting.GRAY));
    }
}
