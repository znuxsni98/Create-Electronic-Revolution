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
 * 紫水晶晶体管：插入处理器架后解锁时序/时间相关能力，并缩短大型机求值周期。
 */
public class AmethystTransistorItem extends Item {

    public AmethystTransistorItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.create_electronic_revolution.amethyst_transistor.line1")
                .withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.translatable("tooltip.create_electronic_revolution.amethyst_transistor.line2")
                .withStyle(ChatFormatting.GRAY));
    }
}
