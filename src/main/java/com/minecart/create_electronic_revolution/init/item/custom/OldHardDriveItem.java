package com.minecart.create_electronic_revolution.init.item.custom;

import com.minecart.create_electronic_revolution.computer.graph.PresetProgramManager;
import com.minecart.create_electronic_revolution.init.item.ModItems;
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
 * 老旧硬盘（战利品预制代码载体）：
 * 物品 NBT 仅存储轻量代码 ID 指针（{@code ProgramId}），不直接储存电路结构，
 * 插入磁盘写入器读取时会按指针从外部配置目录或数据包文件夹动态加载对应预制代码（只读）。
 */
public class OldHardDriveItem extends Item {

    public static final String TAG_PROGRAM_ID = "ProgramId";

    public OldHardDriveItem(Properties properties) {
        super(properties);
    }

    public static ItemStack createWithPreset(String programId) {
        ItemStack stack = new ItemStack(ModItems.OLD_HARD_DRIVE.get());
        setProgramId(stack, programId);
        return stack;
    }

    public static void setProgramId(ItemStack stack, String programId) {
        if (stack.isEmpty()) return;
        stack.getOrCreateTag().putString(TAG_PROGRAM_ID, PresetProgramManager.normalizeId(programId));
    }

    public static String getProgramId(ItemStack stack) {
        if (stack.isEmpty() || !stack.hasTag()) {
            return PresetProgramManager.BUILTIN_IDS.get(0);
        }
        CompoundTag tag = stack.getTag();
        String id = tag != null ? tag.getString(TAG_PROGRAM_ID) : "";
        return PresetProgramManager.normalizeId(id);
    }

    public static String getDisplayTitle(ItemStack stack) {
        String id = getProgramId(stack);
        PresetProgramManager.PresetDefinition def = PresetProgramManager.getPreset(id);
        return def != null ? def.title() : id;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        String id = getProgramId(stack);
        PresetProgramManager.PresetDefinition def = PresetProgramManager.getPreset(id);
        if (def != null) {
            tooltip.add(Component.literal("预制程序: " + def.title()).withStyle(ChatFormatting.GOLD));
            if (!def.description().isEmpty()) {
                tooltip.add(Component.literal(def.description()).withStyle(ChatFormatting.GRAY));
            }
        } else {
            tooltip.add(Component.literal("未找到预制代码文件").withStyle(ChatFormatting.RED));
        }
        tooltip.add(Component.literal("代码索引: " + id).withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.literal("[只读战利品 · 插入磁盘写入器载入]").withStyle(ChatFormatting.AQUA));
    }
}
