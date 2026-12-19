package com.minecart.create_electronic_revolution.computer.graph;

import com.simibubi.create.content.logistics.filter.FilterItem;
import com.simibubi.create.content.logistics.filter.FilterItemStack;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;

/**
 * 物品参数、物品标签（#tag）与机械动力过滤器（List/Attribute/Package Filter）统一编解码与匹配工具。
 */
public final class CreateFilterHelper {

    public static final String FILTER_PREFIX = "filter:";

    private CreateFilterHelper() {
    }

    public static boolean isFilterParam(@Nullable String param) {
        return param != null && param.startsWith(FILTER_PREFIX);
    }

    public static boolean isTagParam(@Nullable String param) {
        return param != null && param.trim().startsWith("#");
    }

    public static boolean isFilterItem(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getItem() instanceof FilterItem;
    }

    /**
     * 将物品栈编码为可存入 GraphNode.itemParamA/B 的字符串：
     * - 机械动力过滤器保存完整 FilterItemStack NBT（prefix "filter:"）
     * - 普通物品保存注册表 ID
     */
    public static String encodeParam(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return "";
        }
        try {
            if (isFilterItem(stack)) {
                FilterItemStack filter = FilterItemStack.of(stack.copy());
                CompoundTag tag = filter.serializeNBT();
                if (tag != null && !tag.isEmpty()) {
                    return FILTER_PREFIX + tag.toString();
                }
            }
        } catch (Throwable ignored) {
        }
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return key == null ? "" : key.toString();
    }

    @Nullable
    public static FilterItemStack decodeFilter(@Nullable String param) {
        if (!isFilterParam(param)) {
            return null;
        }
        try {
            String snbt = param.substring(FILTER_PREFIX.length());
            CompoundTag tag = TagParser.parseTag(snbt);
            FilterItemStack filter = FilterItemStack.of(tag);
            return (filter == null || filter.isEmpty()) ? null : filter;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /**
     * 判断候选物品是否匹配参数（支持 filter:<SNBT>、#namespace:tag 和普通物品 ID）。
     */
    public static boolean matches(@Nullable Level level, @Nullable String param, ItemStack candidate) {
        if (candidate == null || candidate.isEmpty()) {
            return false;
        }
        if (param == null || param.isBlank()) {
            return true;
        }
        String f = param.trim();
        if (f.startsWith(FILTER_PREFIX)) {
            FilterItemStack filter = decodeFilter(f);
            if (filter == null) {
                return false;
            }
            try {
                return filter.test(level, candidate);
            } catch (Throwable ignored) {
                return false;
            }
        }
        if (f.startsWith("#")) {
            ResourceLocation tagId = ResourceLocation.tryParse(f.substring(1));
            if (tagId == null) {
                return false;
            }
            TagKey<Item> tagKey = TagKey.create(Registries.ITEM, tagId);
            return candidate.is(tagKey);
        }
        ResourceLocation targetId = ResourceLocation.tryParse(f.contains(":") ? f : "minecraft:" + f);
        ResourceLocation candId = ForgeRegistries.ITEMS.getKey(candidate.getItem());
        return targetId != null && targetId.equals(candId);
    }

    public static String shortLabel(@Nullable String param) {
        if (param == null || param.isBlank()) {
            return "(空)";
        }
        String trimmed = param.trim();
        if (trimmed.startsWith(FILTER_PREFIX)) {
            FilterItemStack filter = decodeFilter(trimmed);
            if (filter != null && !filter.item().isEmpty()) {
                String n = filter.item().getHoverName().getString();
                if (n.length() > 4) n = n.substring(0, 4) + "..";
                return "[滤]" + n;
            }
            return "[过滤器]";
        }
        if (trimmed.startsWith("#")) {
            String raw = trimmed.substring(1);
            int idx = raw.indexOf(':');
            if (idx >= 0) raw = raw.substring(idx + 1);
            if (raw.length() > 6) raw = raw.substring(0, 6) + "..";
            return "#" + raw;
        }
        ResourceLocation rl = ResourceLocation.tryParse(trimmed.contains(":") ? trimmed : "minecraft:" + trimmed);
        if (rl != null && ForgeRegistries.ITEMS.containsKey(rl)) {
            Item item = ForgeRegistries.ITEMS.getValue(rl);
            if (item != null && item != Items.AIR) {
                String n = new ItemStack(item).getHoverName().getString();
                return n.length() > 4 ? n.substring(0, 4) + ".." : n;
            }
        }
        String raw = trimmed.contains(":") ? trimmed.substring(trimmed.indexOf(':') + 1) : trimmed;
        return raw.length() > 5 ? raw.substring(0, 5) + ".." : raw;
    }

    public static java.util.List<String> splitMulti(@Nullable String param) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (param == null || param.isBlank()) {
            return out;
        }
        for (String part : param.split("\n")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                out.add(trimmed);
            }
        }
        return out;
    }

    public static String joinMulti(java.util.List<String> entries) {
        if (entries == null || entries.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (String e : entries) {
            if (e == null || e.isBlank()) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append(e.trim());
        }
        return sb.toString();
    }

    public static String appendMulti(@Nullable String current, String newEntry) {
        if (newEntry == null || newEntry.isBlank()) {
            return current == null ? "" : current;
        }
        java.util.List<String> list = splitMulti(current);
        String t = newEntry.trim();
        if (!list.contains(t)) {
            list.add(t);
        }
        return joinMulti(list);
    }

    public static ItemStack decodeDisplayStack(@Nullable String singleEntry) {
        if (singleEntry == null || singleEntry.isBlank()) {
            return ItemStack.EMPTY;
        }
        String trimmed = singleEntry.trim();
        if (trimmed.startsWith(FILTER_PREFIX)) {
            FilterItemStack filter = decodeFilter(trimmed);
            return (filter != null && !filter.item().isEmpty()) ? filter.item() : ItemStack.EMPTY;
        }
        if (trimmed.startsWith("#")) {
            return new ItemStack(Items.NAME_TAG);
        }
        ResourceLocation rl = ResourceLocation.tryParse(trimmed.contains(":") ? trimmed : "minecraft:" + trimmed);
        if (rl != null && ForgeRegistries.ITEMS.containsKey(rl)) {
            Item item = ForgeRegistries.ITEMS.getValue(rl);
            if (item != null && item != Items.AIR) {
                return new ItemStack(item);
            }
        }
        return ItemStack.EMPTY;
    }

    public static boolean matchesAny(@Nullable Level level, @Nullable String multiParam, ItemStack candidate) {
        java.util.List<String> list = splitMulti(multiParam);
        if (list.isEmpty()) {
            return true;
        }
        for (String entry : list) {
            if (matches(level, entry, candidate)) {
                return true;
            }
        }
        return false;
    }
}
