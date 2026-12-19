package com.minecart.create_electronic_revolution.init.item.custom;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 程序磁盘：保存节点图数据（供后续 M3 写入）与大型机引导标记，可用于结构预设和跨基地复用。
 */
public class ProgramDiskItem extends Item {

    public static final String TAG_PROGRAM_NAME = "ProgramName";
    public static final String TAG_BOOTABLE = "Bootable";
    public static final String TAG_GRAPH_DATA = "GraphData";

    public ProgramDiskItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static String getProgramName(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag != null && tag.contains(TAG_PROGRAM_NAME)) {
            return tag.getString(TAG_PROGRAM_NAME);
        }
        return "";
    }

    public static void setProgramName(ItemStack stack, String name) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.length() > 32) {
            trimmed = trimmed.substring(0, 32);
        }
        stack.getOrCreateTag().putString(TAG_PROGRAM_NAME, trimmed);
    }

    public static boolean isBootable(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag != null && tag.getBoolean(TAG_BOOTABLE);
    }

    public static void setBootable(ItemStack stack, boolean bootable) {
        stack.getOrCreateTag().putBoolean(TAG_BOOTABLE, bootable);
    }

    public static boolean hasGraphData(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag != null && tag.contains(TAG_GRAPH_DATA, CompoundTag.TAG_COMPOUND)
                && !tag.getCompound(TAG_GRAPH_DATA).isEmpty();
    }

    public static CompoundTag getGraphData(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag != null && tag.contains(TAG_GRAPH_DATA, CompoundTag.TAG_COMPOUND)) {
            return tag.getCompound(TAG_GRAPH_DATA).copy();
        }
        return new CompoundTag();
    }

    public static void setGraphData(ItemStack stack, CompoundTag graphData) {
        stack.getOrCreateTag().put(TAG_GRAPH_DATA, graphData == null ? new CompoundTag() : graphData.copy());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        String programName = getProgramName(stack);
        if (programName.isEmpty()) {
            tooltip.add(Component.translatable("tooltip.create_electronic_revolution.program_disk.empty")
                    .withStyle(ChatFormatting.DARK_GRAY));
        } else {
            tooltip.add(Component.translatable("tooltip.create_electronic_revolution.program_disk.name", programName)
                    .withStyle(ChatFormatting.AQUA));
        }
        if (isBootable(stack)) {
            tooltip.add(Component.translatable("tooltip.create_electronic_revolution.program_disk.bootable")
                    .withStyle(ChatFormatting.GREEN));
        }
        if (hasGraphData(stack)) {
            tooltip.add(Component.translatable("tooltip.create_electronic_revolution.program_disk.has_data")
                    .withStyle(ChatFormatting.GRAY));
        }
    }
}
