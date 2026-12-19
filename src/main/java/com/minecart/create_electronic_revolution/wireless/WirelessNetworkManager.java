package com.minecart.create_electronic_revolution.wireless;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.computer.ComputerState;
import com.minecart.create_electronic_revolution.init.blockentity.rack.ControlTerminalBlockEntity;
import com.minecart.create_electronic_revolution.init.item.custom.NetworkConnectorItem;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 无线网络中继拓扑、电波中枢扫描与在线设备注册表：
 * <ul>
 *   <li>跟踪各维度内已加载的 {@link com.minecart.create_electronic_revolution.init.blockentity.wireless.WirelessRelayBlockEntity} 中继站与电波中枢；</li>
 *   <li>基于 BFS 多跳计算目标设备是否在控制终端或其电波中枢的有效信号覆盖范围内；</li>
 *   <li>维护绑定设备与电波中枢扫描发现的范围内未绑定设备，供终端 GUI「网络」分类实时浏览、分组与一键接入。</li>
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
            double liveValue,
            boolean bound
    ) {
        public NetworkDeviceInfo(
                BlockPos pos,
                String deviceType,
                String label,
                String frequency,
                boolean actuator,
                boolean online,
                int hops,
                double liveValue
        ) {
            this(pos, deviceType, label, frequency, actuator, online, hops, liveValue, true);
        }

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
            tag.putBoolean("Bound", bound);
            return tag;
        }

        public static NetworkDeviceInfo fromNbt(CompoundTag tag) {
            boolean bound = !tag.contains("Bound") || tag.getBoolean("Bound");
            return new NetworkDeviceInfo(
                    BlockPos.of(tag.getLong("Pos")),
                    tag.getString("Type"),
                    tag.getString("Label"),
                    tag.getString("Freq"),
                    tag.getBoolean("Actuator"),
                    tag.getBoolean("Online"),
                    tag.getInt("Hops"),
                    tag.getDouble("Val"),
                    bound
            );
        }
    }

    private static final Map<ResourceKey<Level>, Map<BlockPos, Set<BlockPos>>> RELAYS_BY_TERMINAL = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Map<BlockPos, Set<BlockPos>>> HUBS_BY_TERMINAL = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Map<BlockPos, Map<BlockPos, NetworkDeviceInfo>>> DEVICES_BY_TERMINAL = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Map<BlockPos, NetworkDeviceInfo>> LOADED_DEVICES = new ConcurrentHashMap<>();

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

    // ==================== 电波中枢注册 ====================

    public static void registerHub(Level level, BlockPos terminalPos, BlockPos hubPos) {
        if (level == null || level.isClientSide || terminalPos == null || hubPos == null) {
            return;
        }
        BlockPos anchor = resolveAnchor(level, terminalPos);
        HUBS_BY_TERMINAL
                .computeIfAbsent(level.dimension(), k -> new ConcurrentHashMap<>())
                .computeIfAbsent(anchor, k -> ConcurrentHashMap.newKeySet())
                .add(hubPos.immutable());
    }

    public static void unregisterHub(Level level, BlockPos terminalPos, BlockPos hubPos) {
        if (level == null || level.isClientSide || terminalPos == null || hubPos == null) {
            return;
        }
        Map<BlockPos, Set<BlockPos>> dimMap = HUBS_BY_TERMINAL.get(level.dimension());
        if (dimMap == null) {
            return;
        }
        BlockPos anchor = resolveAnchor(level, terminalPos);
        for (BlockPos key : List.of(anchor, terminalPos)) {
            Set<BlockPos> hubs = dimMap.get(key);
            if (hubs != null) {
                hubs.remove(hubPos);
                if (hubs.isEmpty()) {
                    dimMap.remove(key);
                }
            }
        }
    }

    public static int getHubCount(Level level, BlockPos terminalPos) {
        if (level == null || terminalPos == null) {
            return 0;
        }
        Map<BlockPos, Set<BlockPos>> dimMap = HUBS_BY_TERMINAL.get(level.dimension());
        if (dimMap == null) {
            return 0;
        }
        Set<BlockPos> hubs = dimMap.get(resolveAnchor(level, terminalPos));
        if (hubs == null) {
            return 0;
        }
        int count = 0;
        for (BlockPos hp : hubs) {
            if (level.isLoaded(hp)) {
                count++;
            }
        }
        return count;
    }

    // ==================== 全局已加载无线设备注册（供中枢扫描） ====================

    public static void registerLoadedDevice(Level level, NetworkDeviceInfo info) {
        if (level == null || level.isClientSide || info == null) {
            return;
        }
        LOADED_DEVICES
                .computeIfAbsent(level.dimension(), k -> new ConcurrentHashMap<>())
                .put(info.pos().immutable(), info);
    }

    public static void unregisterLoadedDevice(Level level, BlockPos devicePos) {
        if (level == null || level.isClientSide || devicePos == null) {
            return;
        }
        Map<BlockPos, NetworkDeviceInfo> dimMap = LOADED_DEVICES.get(level.dimension());
        if (dimMap != null) {
            dimMap.remove(devicePos);
        }
    }

    // ==================== 中继站与绑定设备注册 ====================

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

    /**
     * 一键将电波中枢扫描到的设备接入（绑定到）指定控制终端的主机。
     */
    public static boolean bindScannedDevice(Level level, BlockPos terminalPos, BlockPos devicePos) {
        if (level == null || level.isClientSide || terminalPos == null || devicePos == null) {
            return false;
        }
        if (!level.isLoaded(devicePos)) {
            return false;
        }
        BlockPos anchor = resolveAnchor(level, terminalPos);
        BlockEntity targetBe = level.getBlockEntity(devicePos);
        if (targetBe instanceof NetworkConnectorItem.IWirelessBindable bindable) {
            bindable.bindToTerminal(anchor);
            return true;
        }
        return false;
    }

    /**
     * 返回指定控制终端的全部网络设备：
     * 已绑定设备 + 该主机名下电波中枢在扫描覆盖范围内（含中继接力）发现的未绑定设备。
     */
    public static List<NetworkDeviceInfo> getDevicesForTerminal(Level level, BlockPos terminalPos) {
        if (level == null || terminalPos == null) {
            return List.of();
        }
        BlockPos anchor = resolveAnchor(level, terminalPos);
        Map<BlockPos, NetworkDeviceInfo> merged = new LinkedHashMap<>();

        Map<BlockPos, Map<BlockPos, NetworkDeviceInfo>> dimMap = DEVICES_BY_TERMINAL.get(level.dimension());
        if (dimMap != null) {
            Map<BlockPos, NetworkDeviceInfo> boundMap = dimMap.get(anchor);
            if (boundMap != null) {
                merged.putAll(boundMap);
            }
        }

        // 若该主机已连接电波中枢，则扫描覆盖范围内的全部已加载无线设备
        Map<BlockPos, Set<BlockPos>> hubDim = HUBS_BY_TERMINAL.get(level.dimension());
        Set<BlockPos> hubs = hubDim != null ? hubDim.get(anchor) : null;
        if (hubs != null && !hubs.isEmpty()) {
            int hubRange = Config.SPEC.isLoaded() ? Config.RADIO_HUB_RANGE.get() : 96;
            Map<BlockPos, NetworkDeviceInfo> allLoaded = LOADED_DEVICES.get(level.dimension());
            if (allLoaded != null && !allLoaded.isEmpty()) {
                for (Map.Entry<BlockPos, NetworkDeviceInfo> entry : allLoaded.entrySet()) {
                    BlockPos dPos = entry.getKey();
                    if (merged.containsKey(dPos) || !level.isLoaded(dPos)) {
                        continue;
                    }
                    LinkStatus scanLink = checkReachableFromAnchors(level, anchor, hubs, dPos, hubRange);
                    if (scanLink.inRange()) {
                        NetworkDeviceInfo raw = entry.getValue();
                        merged.put(dPos, new NetworkDeviceInfo(
                                raw.pos(),
                                raw.deviceType(),
                                raw.label(),
                                raw.frequency(),
                                raw.actuator(),
                                true,
                                scanLink.hops(),
                                raw.liveValue(),
                                false
                        ));
                    }
                }
            }
        }

        if (merged.isEmpty()) {
            return List.of();
        }
        List<NetworkDeviceInfo> list = new ArrayList<>(merged.values());
        list.sort(Comparator.comparing(NetworkDeviceInfo::bound).reversed()
                .thenComparing(NetworkDeviceInfo::deviceType)
                .thenComparing(NetworkDeviceInfo::deviceKey));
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

        BlockPos anchor = primary.getBlockPos().immutable();
        Map<BlockPos, Set<BlockPos>> hubDim = HUBS_BY_TERMINAL.get(level.dimension());
        Set<BlockPos> hubs = hubDim != null ? hubDim.getOrDefault(anchor, Collections.emptySet()) : Collections.emptySet();
        int hubRange = Config.SPEC.isLoaded() ? Config.RADIO_HUB_RANGE.get() : 96;
        int effectiveRange = hubs.isEmpty() ? deviceRange : Math.max(deviceRange, hubRange);

        LinkStatus reach = checkReachableFromAnchors(level, anchor, hubs, targetPos, effectiveRange);
        return new LinkStatus(true, reach.inRange(), reach.hops(), directDist);
    }

    private static LinkStatus checkReachableFromAnchors(Level level, BlockPos primaryAnchor,
                                                        Set<BlockPos> hubs, BlockPos targetPos, int baseRange) {
        double baseSq = (double) baseRange * baseRange;
        double minDist = Math.sqrt(primaryAnchor.distSqr(targetPos));

        // 1. 直接命中控制终端或任一已加载电波中枢
        if (primaryAnchor.distSqr(targetPos) <= baseSq) {
            return new LinkStatus(true, true, 0, minDist);
        }
        for (BlockPos hPos : hubs) {
            if (!level.isLoaded(hPos)) continue;
            double dSq = hPos.distSqr(targetPos);
            if (dSq <= baseSq) {
                return new LinkStatus(true, true, 0, Math.sqrt(dSq));
            }
        }

        // 2. BFS 经过已加载的中继站进行多跳接力
        int relayRange = Config.SPEC.isLoaded() ? Config.WIRELESS_RELAY_RANGE.get() : 64;
        double relaySq = (double) relayRange * relayRange;
        double finalHopRange = Math.max(baseRange, relayRange);
        double finalHopSq = finalHopRange * finalHopRange;

        Map<BlockPos, Set<BlockPos>> dimMap = RELAYS_BY_TERMINAL.get(level.dimension());
        Set<BlockPos> relays = dimMap != null ? dimMap.getOrDefault(primaryAnchor, Collections.emptySet()) : Collections.emptySet();
        if (relays.isEmpty()) {
            return new LinkStatus(true, false, -1, minDist);
        }

        record HopNode(BlockPos pos, int hops) {}
        Queue<HopNode> queue = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();
        queue.add(new HopNode(primaryAnchor, 0));
        visited.add(primaryAnchor);
        for (BlockPos hPos : hubs) {
            if (level.isLoaded(hPos) && visited.add(hPos)) {
                queue.add(new HopNode(hPos, 0));
            }
        }

        while (!queue.isEmpty()) {
            HopNode cur = queue.poll();
            if (cur.hops > 0 && cur.pos.distSqr(targetPos) <= finalHopSq) {
                return new LinkStatus(true, true, cur.hops, minDist);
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
        return new LinkStatus(true, false, -1, minDist);
    }

    public static void clearAll() {
        RELAYS_BY_TERMINAL.clear();
        HUBS_BY_TERMINAL.clear();
        DEVICES_BY_TERMINAL.clear();
        LOADED_DEVICES.clear();
    }
}
