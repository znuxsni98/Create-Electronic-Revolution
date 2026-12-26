package com.minecart.create_electronic_revolution.computer.graph;

import net.minecraft.nbt.CompoundTag;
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
    private static final Map<ResourceKey<Level>, Map<String, String>> DISPLAY_TITLES = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Map<String, Integer>> DISPLAY_THEMES = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Map<String, Boolean>> DISPLAY_CLEARS = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Map<String, CompoundTag>> DISPLAY_CONFIGS = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Map<String, Float>> SPEAKER_VOLUMES = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Map<String, Integer>> SPEAKER_TRACKS = new ConcurrentHashMap<>();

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

    public static void writeDisplayTitle(Level level, String channelName, String title) {
        if (level == null || channelName == null || channelName.isBlank()) return;
        DISPLAY_TITLES.computeIfAbsent(level.dimension(), k -> new ConcurrentHashMap<>())
                .put(channelName.trim(), title == null ? "" : title);
    }

    public static String readDisplayTitle(Level level, String channelName) {
        if (level == null || channelName == null || channelName.isBlank()) return null;
        Map<String, String> dimMap = DISPLAY_TITLES.get(level.dimension());
        return dimMap == null ? null : dimMap.get(channelName.trim());
    }

    public static void writeDisplayClear(Level level, String channelName, boolean cleared) {
        if (level == null || channelName == null || channelName.isBlank()) return;
        DISPLAY_CLEARS.computeIfAbsent(level.dimension(), k -> new ConcurrentHashMap<>())
                .put(channelName.trim(), cleared);
    }

    public static boolean isDisplayCleared(Level level, String channelName) {
        if (level == null || channelName == null || channelName.isBlank()) return false;
        Map<String, Boolean> dimMap = DISPLAY_CLEARS.get(level.dimension());
        return dimMap != null && Boolean.TRUE.equals(dimMap.get(channelName.trim()));
    }

    public static void writeDisplayConfig(Level level, String channelName, CompoundTag cfg) {
        if (level == null || channelName == null || channelName.isBlank() || cfg == null) return;
        DISPLAY_CONFIGS.computeIfAbsent(level.dimension(), k -> new ConcurrentHashMap<>())
                .put(channelName.trim(), cfg.copy());
    }

    public static CompoundTag readDisplayConfig(Level level, String channelName) {
        if (level == null || channelName == null || channelName.isBlank()) return null;
        Map<String, CompoundTag> dimMap = DISPLAY_CONFIGS.get(level.dimension());
        return dimMap == null ? null : dimMap.get(channelName.trim());
    }

    public static void writeSpeakerVolume(Level level, String channelName, float vol) {
        if (level == null || channelName == null || channelName.isBlank()) return;
        SPEAKER_VOLUMES.computeIfAbsent(level.dimension(), k -> new ConcurrentHashMap<>())
                .put(channelName.trim(), Math.max(0.0F, Math.min(2.0F, vol)));
    }

    public static Float readSpeakerVolume(Level level, String channelName) {
        if (level == null || channelName == null || channelName.isBlank()) return null;
        Map<String, Float> dimMap = SPEAKER_VOLUMES.get(level.dimension());
        return dimMap == null ? null : dimMap.get(channelName.trim());
    }

    public static void writeSpeakerTrack(Level level, String channelName, int trackIndex) {
        if (level == null || channelName == null || channelName.isBlank()) return;
        SPEAKER_TRACKS.computeIfAbsent(level.dimension(), k -> new ConcurrentHashMap<>())
                .put(channelName.trim(), Math.max(0, trackIndex));
    }

    public static Integer readSpeakerTrack(Level level, String channelName) {
        if (level == null || channelName == null || channelName.isBlank()) return null;
        Map<String, Integer> dimMap = SPEAKER_TRACKS.get(level.dimension());
        return dimMap == null ? null : dimMap.get(channelName.trim());
    }


    /** CC 风格基础自由图形绘制指令（坐标系 0..100 映射至显示屏 W×H 屏幕区域） */
    public record GfxDrawCmd(int kind, float x, float y, float x2, float y2, int color, String text, long tick) {
        public static final int KIND_PIXEL = 0;
        public static final int KIND_RECT = 1;
        public static final int KIND_LINE = 2;
        public static final int KIND_TEXT = 3;
        public static final int KIND_IMAGE = 4;

        public CompoundTag toNbt() {
            CompoundTag t = new CompoundTag();
            t.putInt("K", kind);
            t.putFloat("X", x);
            t.putFloat("Y", y);
            t.putFloat("X2", x2);
            t.putFloat("Y2", y2);
            t.putInt("C", color);
            t.putString("T", text == null ? "" : text);
            return t;
        }

        public static GfxDrawCmd fromNbt(CompoundTag t) {
            return new GfxDrawCmd(t.getInt("K"), t.getFloat("X"), t.getFloat("Y"),
                    t.getFloat("X2"), t.getFloat("Y2"), t.getInt("C"), t.getString("T"), 0L);
        }
    }

    private static final Map<ResourceKey<Level>, Map<String, Map<String, GfxDrawCmd>>> GFX_LAYERS = new ConcurrentHashMap<>();

    public static void writeGfxCmd(Level level, String channelName, String slotKey, GfxDrawCmd cmd) {
        if (level == null || channelName == null || channelName.isBlank() || cmd == null) return;
        GFX_LAYERS.computeIfAbsent(level.dimension(), k -> new ConcurrentHashMap<>())
                .computeIfAbsent(channelName.trim(), k -> new ConcurrentHashMap<>())
                .put(slotKey, cmd);
    }

    public static java.util.List<GfxDrawCmd> readGfxCmds(Level level, String channelName) {
        if (level == null || channelName == null || channelName.isBlank()) return java.util.List.of();
        Map<String, Map<String, GfxDrawCmd>> dimMap = GFX_LAYERS.get(level.dimension());
        if (dimMap == null) return java.util.List.of();
        Map<String, GfxDrawCmd> chMap = dimMap.get(channelName.trim());
        if (chMap == null || chMap.isEmpty()) return java.util.List.of();
        long now = level.getGameTime();
        java.util.List<GfxDrawCmd> out = new java.util.ArrayList<>();
        chMap.entrySet().removeIf(e -> now - e.getValue().tick() > 40L);
        out.addAll(chMap.values());
        return out;
    }

    public static void removeGfxCmd(Level level, String channelName, String slotKey) {
        if (level == null || channelName == null || channelName.isBlank() || slotKey == null) return;
        Map<String, Map<String, GfxDrawCmd>> dimMap = GFX_LAYERS.get(level.dimension());
        if (dimMap == null) return;
        Map<String, GfxDrawCmd> chMap = dimMap.get(channelName.trim());
        if (chMap != null) chMap.remove(slotKey);
    }

    public static void clearGfxChannel(Level level, String channelName) {
        if (level == null || channelName == null || channelName.isBlank()) return;
        Map<String, Map<String, GfxDrawCmd>> dimMap = GFX_LAYERS.get(level.dimension());
        if (dimMap != null) dimMap.remove(channelName.trim());
    }

    public static void clearAll() {
        BUS.clear();
        STOCK_SNAPSHOTS.clear();
        SPEAKER_ANNOUNCEMENTS.clear();
        DISPLAY_TEXTS.clear();
        DISPLAY_TITLES.clear();
        DISPLAY_THEMES.clear();
        DISPLAY_CLEARS.clear();
        DISPLAY_CONFIGS.clear();
        SPEAKER_VOLUMES.clear();
        SPEAKER_TRACKS.clear();
        GFX_LAYERS.clear();
    }

    public static void writeText(Level level, String channelName, String text) {
        writeDisplayText(level, channelName, text);
    }

    public static String readText(Level level, String channelName) {
        return readDisplayText(level, channelName);
    }
}
