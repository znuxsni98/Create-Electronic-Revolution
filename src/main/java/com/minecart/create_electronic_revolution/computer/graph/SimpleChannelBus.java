package com.minecart.create_electronic_revolution.computer.graph;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 轻量级内存字符串信道总线（供 M3 阶段跨主机通信测试，后续 M2 信道体系可直接替换底层实现）。
 */
public final class SimpleChannelBus {

    private static final Map<ResourceKey<Level>, Map<String, Double>> BUS = new ConcurrentHashMap<>();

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

    public static void clearAll() {
        BUS.clear();
    }
}
