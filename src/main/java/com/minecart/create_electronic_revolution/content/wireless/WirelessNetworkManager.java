package com.minecart.create_electronic_revolution.content.wireless;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.content.rack.ComputerState;
import com.minecart.create_electronic_revolution.content.rack.ControlTerminalBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 无线网络中继拓扑与在线设备注册表：
 * <ul>
 *   <li>跟踪各维度内已加载的 {@link WirelessRelayBlockEntity} 中继站；</li>
 *   <li>基于 BFS 多跳计算目标设备是否在绑定控制终端的有效信号覆盖范围内；</li>
 *   <li>维护绑定到各控制终端的在线设备快照（网络连接器、中继站、无线终端、高级无线终端），供终端 GUI「网络」分类实时浏览与分类分组。</li>
 * </ul>
 */
public final class WirelessNetworkManager {

    public record LinkStatus(boolean terminalOnline, boolean inRange, int hops, double directDistance) {
        public static final LinkStatus UNBOUND = new LinkStatus(false, false, -1, 0.0);
    }

    public record NetworkDeviceInfo(
            BlockPos pos,
            String deviceType,
            String label,
            String frequency,
            boolean actuator,
            boolean online,
            int hops,
            double liveValue
    ) {
        public String deviceKey() {
            return pos.getX() + "," + pos.getY() + "," + pos.getZ();
        }

        public CompoundTag toNbt() {
            CompoundTag tag = new CompoundTag();
            tag.putLong("Pos", pos.asLong());
            tag.putString("Type", deviceType == null ? "connector" : deviceType);
            tag.putString("Label", label == null ? "" : label);
            tag.putString("Freq", frequency == null ? "" : frequency);
            tag.putBoolean("Actuator", actuator);
            tag.putBoolean("Online", online);
            tag.putInt("Hops", hops);
            tag.putDouble("Val", liveValue);
            return tag;
        }

        public static NetworkDeviceInfo fromNbt(CompoundTag tag) {
            return new NetworkDeviceInfo(
                    BlockPos.of(tag.getLong("Pos")),
                    tag.getString("Type"),
                    tag.getString("Label"),
                    tag.getString("Freq"),
                    tag.getBoolean("Actuator"),
                    tag.getBoolean("Online"),
                    tag.getInt("Hops"),
                    tag.getDouble("Val")
            );
        }
    }

    private static final Map<ResourceKey<Level>, Map<BlockPos, Set<BlockPos>>> RELAYS_BY_TERMINAL = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Map<BlockPos, Map<BlockPos, NetworkDeviceInfo>>> DEVICES_BY_TERMINAL = new ConcurrentHashMap<>();

    private WirelessNetworkManager() {
    }

    private static BlockPos resolveAnchor(Level level, BlockPos terminalPos) {
        if (level != null && terminalPos != null && level.isLoaded(terminalPos)) {
            BlockEntity be = level.getBlockEntity(terminalPos);
            if (be instanceof ControlTerminalBlockEntity terminal) {
                return terminal.resolvePrimaryTerminal().getBlockPos().immutable();
            }
        }
        return terminalPos.immutable();
    }

    public static void registerRelay(Level level, BlockPos terminalPos, BlockPos relayPos) {
        if (level == null || level.isClientSide || terminalPos == null || relayPos == null) {
            return;
        }
        BlockPos anchor = resolveAnchor(level, terminalPos);
        RELAYS_BY_TERMINAL
                .computeIfAbsent(level.dimension(), k -> new ConcurrentHashMap<>())
                .computeIfAbsent(anchor, k -> ConcurrentHashMap.newKeySet())
                .add(relayPos.immutable());
    }

    public static void unregisterRelay(Level level, BlockPos terminalPos, BlockPos relayPos) {
        if (level == null || level.isClientSide || terminalPos == null || relayPos == null) {
            return;
        }
        Map<BlockPos, Set<BlockPos>> dimMap = RELAYS_BY_TERMINAL.get(level.dimension());
        if (dimMap == null) {
            return;
        }
        BlockPos anchor = resolveAnchor(level, terminalPos);
        for (BlockPos key : List.of(anchor, terminalPos)) {
            Set<BlockPos> relays = dimMap.get(key);
            if (relays != null) {
                relays.remove(relayPos);
                if (relays.isEmpty()) {
                    dimMap.remove(key);
                }
            }
        }
    }

    public static void registerDevice(Level level, BlockPos terminalPos, NetworkDeviceInfo info) {
        if (level == null || level.isClientSide || terminalPos == null || info == null) {
            return;
        }
        BlockPos anchor = resolveAnchor(level, terminalPos);
        DEVICES_BY_TERMINAL
                .computeIfAbsent(level.dimension(), k -> new ConcurrentHashMap<>())
                .computeIfAbsent(anchor, k -> new ConcurrentHashMap<>())
                .put(info.pos().immutable(), info);
    }

    public static void unregisterDevice(Level level, BlockPos terminalPos, BlockPos devicePos) {
        if (level == null || level.isClientSide || terminalPos == null || devicePos == null) {
            return;
        }
        Map<BlockPos, Map<BlockPos, NetworkDeviceInfo>> dimMap = DEVICES_BY_TERMINAL.get(level.dimension());
        if (dimMap == null) {
            return;
        }
        BlockPos anchor = resolveAnchor(level, terminalPos);
        for (BlockPos key : List.of(anchor, terminalPos)) {
            Map<BlockPos, NetworkDeviceInfo> devMap = dimMap.get(key);
            if (devMap != null) {
                devMap.remove(devicePos);
                if (devMap.isEmpty()) {
                    dimMap.remove(key);
                }
            }
        }
    }

    public static List<NetworkDeviceInfo> getDevicesForTerminal(Level level, BlockPos terminalPos) {
        if (level == null || terminalPos == null) {
            return List.of();
        }
        Map<BlockPos, Map<BlockPos, NetworkDeviceInfo>> dimMap = DEVICES_BY_TERMINAL.get(level.dimension());
        if (dimMap == null) {
            return List.of();
        }
        BlockPos anchor = resolveAnchor(level, terminalPos);
        Map<BlockPos, NetworkDeviceInfo> devMap = dimMap.get(anchor);
        if (devMap == null || devMap.isEmpty()) {
            return List.of();
        }
        List<NetworkDeviceInfo> list = new ArrayList<>(devMap.values());
        list.sort(Comparator.comparing(NetworkDeviceInfo::deviceType).thenComparing(NetworkDeviceInfo::deviceKey));
        return list;
    }

    public static CompoundTag serializeDeviceList(List<NetworkDeviceInfo> devices) {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        if (devices != null) {
            for (NetworkDeviceInfo d : devices) {
                list.add(d.toNbt());
            }
        }
        tag.put("Devices", list);
        return tag;
    }

    public static List<NetworkDeviceInfo> deserializeDeviceList(CompoundTag tag) {
        List<NetworkDeviceInfo> out = new ArrayList<>();
        if (tag == null) return out;
        ListTag list = tag.getList("Devices", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            out.add(NetworkDeviceInfo.fromNbt(list.getCompound(i)));
        }
        return out;
    }

    public static LinkStatus checkLink(Level level, BlockPos terminalPos, BlockPos targetPos, int deviceRange) {
        if (level == null || terminalPos == null || targetPos == null) {
            return LinkStatus.UNBOUND;
        }
        double directDist = Math.sqrt(terminalPos.distSqr(targetPos));
        if (!level.isLoaded(terminalPos)) {
            return new LinkStatus(false, false, -1, directDist);
        }
        BlockEntity be = level.getBlockEntity(terminalPos);
        if (!(be instanceof ControlTerminalBlockEntity terminal)) {
            return new LinkStatus(false, false, -1, directDist);
        }
        ControlTerminalBlockEntity primary = terminal.resolvePrimaryTerminal();
        boolean online = primary.getComputerState() == ComputerState.RUNNING;
        if (!online) {
            return new LinkStatus(false, false, -1, directDist);
        }

        double directSq = (double) deviceRange * deviceRange;
        if (terminalPos.distSqr(targetPos) <= directSq) {
            return new LinkStatus(true, true, 0, directDist);
        }

        // BFS 经过已加载的中继站进行多跳接力
        int relayRange = Config.SPEC.isLoaded() ? Config.WIRELESS_RELAY_RANGE.get() : 64;
        double relaySq = (double) relayRange * relayRange;
        double finalHopRange = Math.max(deviceRange, relayRange);
        double finalHopSq = finalHopRange * finalHopRange;

        BlockPos anchor = primary.getBlockPos().immutable();
        Map<BlockPos, Set<BlockPos>> dimMap = RELAYS_BY_TERMINAL.get(level.dimension());
        Set<BlockPos> relays = dimMap != null ? dimMap.getOrDefault(anchor, Collections.emptySet()) : Collections.emptySet();
        if (relays.isEmpty()) {
            return new LinkStatus(true, false, -1, directDist);
        }

        record HopNode(BlockPos pos, int hops) {}
        Queue<HopNode> queue = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();
        queue.add(new HopNode(terminalPos, 0));
        visited.add(terminalPos);

        while (!queue.isEmpty()) {
            HopNode cur = queue.poll();
            if (cur.hops > 0 && cur.pos.distSqr(targetPos) <= finalHopSq) {
                return new LinkStatus(true, true, cur.hops, directDist);
            }
            if (cur.hops >= 16) {
                continue;
            }
            for (BlockPos rPos : relays) {
                if (visited.contains(rPos) || rPos.equals(targetPos)) {
                    continue;
                }
                if (!level.isLoaded(rPos)) {
                    continue;
                }
                if (cur.pos.distSqr(rPos) <= relaySq) {
                    visited.add(rPos);
                    queue.add(new HopNode(rPos, cur.hops + 1));
                }
            }
        }
        return new LinkStatus(true, false, -1, directDist);
    }

    public static void clearAll() {
        RELAYS_BY_TERMINAL.clear();
        DEVICES_BY_TERMINAL.clear();
    }
}
