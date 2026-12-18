package com.minecart.create_electronic_revolution.content.wireless;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.content.rack.ComputerState;
import com.minecart.create_electronic_revolution.content.rack.ControlTerminalBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 无线网络中继拓扑管理器：
 * <ul>
 *   <li>跟踪各维度内已加载的 {@link WirelessRelayBlockEntity} 中继站；</li>
 *   <li>基于 BFS 多跳计算目标终端或中继站是否在绑定控制终端的有效信号覆盖范围内。</li>
 * </ul>
 */
public final class WirelessNetworkManager {

    public record LinkStatus(boolean terminalOnline, boolean inRange, int hops, double directDistance) {
        public static final LinkStatus UNBOUND = new LinkStatus(false, false, -1, 0.0);
    }

    private static final Map<ResourceKey<Level>, Map<BlockPos, Set<BlockPos>>> RELAYS_BY_TERMINAL = new ConcurrentHashMap<>();

    private WirelessNetworkManager() {
    }

    public static void registerRelay(Level level, BlockPos terminalPos, BlockPos relayPos) {
        if (level == null || level.isClientSide || terminalPos == null || relayPos == null) {
            return;
        }
        RELAYS_BY_TERMINAL
                .computeIfAbsent(level.dimension(), k -> new ConcurrentHashMap<>())
                .computeIfAbsent(terminalPos.immutable(), k -> ConcurrentHashMap.newKeySet())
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
        Set<BlockPos> relays = dimMap.get(terminalPos);
        if (relays != null) {
            relays.remove(relayPos);
            if (relays.isEmpty()) {
                dimMap.remove(terminalPos);
            }
        }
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

        Map<BlockPos, Set<BlockPos>> dimMap = RELAYS_BY_TERMINAL.get(level.dimension());
        Set<BlockPos> relays = dimMap != null ? dimMap.getOrDefault(terminalPos, Collections.emptySet()) : Collections.emptySet();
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
    }
}
