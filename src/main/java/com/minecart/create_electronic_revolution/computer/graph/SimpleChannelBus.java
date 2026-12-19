package com.minecart.create_electronic_revolution.computer.graph;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 轻量级内存字符串信道总线（支持标量数值信道与机械动力仓储物品库存快照）。
 */
public final class SimpleChannelBus {

    private static final Map<ResourceKey<Level>, Map<String, Double>> BUS = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Map<String, Map<String, Double>>> STOCK_SNAPSHOTS = new ConcurrentHashMap<>();

    private SimpleChannelBus() {
    }

    public static boolean hasValue(Level level, String channelName) {
        if (level == null || channelName == null || channelName.isBlank()) {
            return false;
        }
        Map<String, Double> dimMap = BUS.get(level.dimension());
        return dimMap != null && dimMap.containsKey(channelName.trim());
    }

    public static double read(Level level, String channelName) {
        if (level == null || channelName == null || channelName.isBlank()) {
            return 0.0;
        }
        Map<String, Double> dimMap = BUS.get(level.dimension());
        if (dimMap == null) {
            return 0.0;
        }
        return dimMap.getOrDefault(channelName.trim(), 0.0);
    }

    public static void write(Level level, String channelName, double value) {
        if (level == null || channelName == null || channelName.isBlank()) {
            return;
        }
        BUS.computeIfAbsent(level.dimension(), k -> new ConcurrentHashMap<>())
                .put(channelName.trim(), Double.isFinite(value) ? value : 0.0);
    }

    /**
     * 写入指定信道对应的机械动力仓储物品库存快照（itemId -> count）。
     */
    public static void writeStockSnapshot(Level level, String channelName, Map<String, Double> itemCounts) {
        if (level == null || channelName == null || channelName.isBlank() || itemCounts == null) {
            return;
        }
        Map<String, Double> copy = new ConcurrentHashMap<>(itemCounts);
        STOCK_SNAPSHOTS.computeIfAbsent(level.dimension(), k -> new ConcurrentHashMap<>())
                .put(channelName.trim(), copy);
    }

    /**
     * 按物品 ID（如 minecraft:iron_ingot）或物品标签/类型（如 #forge:ingots/iron）读取仓储库存数量。
     * 若未指定筛选参数，则回退为该信道标量数值（通常为总库存）。
     */
    public static double readStockItem(Level level, String channelName, String itemOrTagFilter) {
        if (level == null || channelName == null || channelName.isBlank()) {
            return 0.0;
        }
        if (itemOrTagFilter == null || itemOrTagFilter.isBlank()) {
            return read(level, channelName);
        }
        Map<String, Map<String, Double>> dimStocks = STOCK_SNAPSHOTS.get(level.dimension());
        if (dimStocks == null) {
            return 0.0;
        }
        Map<String, Double> snap = dimStocks.get(channelName.trim());
        if (snap == null || snap.isEmpty()) {
            return 0.0;
        }
        String f = itemOrTagFilter.trim();
        if (f.startsWith("#")) {
            ResourceLocation tagId = ResourceLocation.tryParse(f.substring(1));
            if (tagId == null) {
                return 0.0;
            }
            TagKey<Item> tagKey = TagKey.create(Registries.ITEM, tagId);
            double sum = 0.0;
            for (Map.Entry<String, Double> e : snap.entrySet()) {
                ResourceLocation itemId = ResourceLocation.tryParse(e.getKey());
                if (itemId == null) continue;
                Item item = ForgeRegistries.ITEMS.getValue(itemId);
                if (item != null && item.builtInRegistryHolder().is(tagKey)) {
                    sum += e.getValue();
                }
            }
            return sum;
        }
        // 精确物品 ID 匹配；若未带命名空间，默认补全 minecraft:
        Double exact = snap.get(f);
        if (exact != null) {
            return exact;
        }
        if (!f.contains(":")) {
            exact = snap.get("minecraft:" + f);
            if (exact != null) {
                return exact;
            }
        }
        return 0.0;
    }

    public static void clearAll() {
        BUS.clear();
        STOCK_SNAPSHOTS.clear();
    }
}
