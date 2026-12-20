package com.minecart.create_electronic_revolution.computer.graph;

import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 轻量级内存字符串信道总线（支持标量数值信道、机械动力仓储物品库存快照与音响广播通知内容）。
 */
public final class SimpleChannelBus {

    public static final int FLAG_CHAT = 1;
    public static final int FLAG_TITLE = 2;
    public static final int FLAG_SUBTITLE = 4;
    public static final int FLAG_TOP_BAR = 8;

    public static final class SpeakerAnnouncement {
        public final int flags;
        public final String chatText;
        public final String titleText;
        public final String subtitleText;
        public final String topBarText;
        public final long gameTime;

        public SpeakerAnnouncement(int flags, String chatText, String titleText,
                                   String subtitleText, String topBarText, long gameTime) {
            this.flags = flags;
            this.chatText = chatText == null ? "" : chatText;
            this.titleText = titleText == null ? "" : titleText;
            this.subtitleText = subtitleText == null ? "" : subtitleText;
            this.topBarText = topBarText == null ? "" : topBarText;
            this.gameTime = gameTime;
        }
    }

    private static final Map<ResourceKey<Level>, Map<String, Double>> BUS = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Map<String, Map<String, Double>>> STOCK_SNAPSHOTS = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Map<String, SpeakerAnnouncement>> SPEAKER_ANNOUNCEMENTS = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Map<String, String>> DISPLAY_TEXTS = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Map<String, Integer>> DISPLAY_THEMES = new ConcurrentHashMap<>();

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

    public static void writeSpeakerAnnouncement(Level level, String channelName, SpeakerAnnouncement ann) {
        if (level == null || channelName == null || channelName.isBlank() || ann == null) {
            return;
        }
        SPEAKER_ANNOUNCEMENTS.computeIfAbsent(level.dimension(), k -> new ConcurrentHashMap<>())
                .put(channelName.trim(), ann);
    }

    public static SpeakerAnnouncement readSpeakerAnnouncement(Level level, String channelName) {
        if (level == null || channelName == null || channelName.isBlank()) {
            return null;
        }
        Map<String, SpeakerAnnouncement> dimMap = SPEAKER_ANNOUNCEMENTS.get(level.dimension());
        return dimMap == null ? null : dimMap.get(channelName.trim());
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
        if (CreateFilterHelper.isFilterParam(f) || CreateFilterHelper.isTagParam(f) || f.contains("\n")) {
            double sum = 0.0;
            for (Map.Entry<String, Double> e : snap.entrySet()) {
                ResourceLocation itemId = ResourceLocation.tryParse(e.getKey());
                if (itemId == null) continue;
                Item item = ForgeRegistries.ITEMS.getValue(itemId);
                if (item == null) continue;
                if (CreateFilterHelper.matchesAny(level, f, new net.minecraft.world.item.ItemStack(item))) {
                    sum += e.getValue();
                }
            }
            return sum;
        }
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

    public static void writeDisplayText(Level level, String channelName, String text) {
        if (level == null || channelName == null || channelName.isBlank()) {
            return;
        }
        DISPLAY_TEXTS.computeIfAbsent(level.dimension(), k -> new ConcurrentHashMap<>())
                .put(channelName.trim(), text == null ? "" : text);
    }

    public static String readDisplayText(Level level, String channelName) {
        if (level == null || channelName == null || channelName.isBlank()) {
            return null;
        }
        Map<String, String> dimMap = DISPLAY_TEXTS.get(level.dimension());
        return dimMap == null ? null : dimMap.get(channelName.trim());
    }

    public static void writeDisplayTheme(Level level, String channelName, int themeIndex) {
        if (level == null || channelName == null || channelName.isBlank()) {
            return;
        }
        DISPLAY_THEMES.computeIfAbsent(level.dimension(), k -> new ConcurrentHashMap<>())
                .put(channelName.trim(), themeIndex);
    }

    public static Integer readDisplayTheme(Level level, String channelName) {
        if (level == null || channelName == null || channelName.isBlank()) {
            return null;
        }
        Map<String, Integer> dimMap = DISPLAY_THEMES.get(level.dimension());
        return dimMap == null ? null : dimMap.get(channelName.trim());
    }

    public static void clearAll() {
        BUS.clear();
        STOCK_SNAPSHOTS.clear();
        SPEAKER_ANNOUNCEMENTS.clear();
        DISPLAY_TEXTS.clear();
        DISPLAY_THEMES.clear();
    }
}
