package com.minecart.create_electronic_revolution.wireless;

import com.minecart.create_electronic_revolution.init.block.custom.wireless.CableHubBlock;
import com.minecart.create_electronic_revolution.init.block.custom.wireless.SolidCableBlock;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.ControlConsoleBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.DisplayMonitorBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.rack.ControlTerminalBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.wireless.ConnectionPanelBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Queue;
import java.util.Set;

/**
 * 有线线缆网络拓扑管理器：
 * 同时支持「实体线缆（CC 风格方块线）」与「节点悬空线缆（CC&A 风格，单段最长 16 格）」混用，
 * 沿混合图 BFS 自动发现与计算机相连的集线器、连接面板与自定义控制台。
 */
public final class CableNetworkManager {

    private static final int MAX_BFS_NODES = 512;

    private CableNetworkManager() {}

    /**
     * 从指定方块集线器出发，沿实体线缆 + 悬空节点线缆混用图扫描所有可达的连接面板与控制台并自动绑定到主机终端。
     */
    public static int scanAndBindFromHub(Level level, BlockPos hubPos, @Nullable BlockPos terminalPos) {
        if (level == null || level.isClientSide || terminalPos == null) return 0;
        Set<BlockPos> visited = new HashSet<>();
        Queue<BlockPos> queue = new ArrayDeque<>();
        visited.add(hubPos.immutable());
        queue.add(hubPos.immutable());

        int boundPanels = 0;
        while (!queue.isEmpty() && visited.size() < MAX_BFS_NODES) {
            BlockPos cur = queue.poll();
            BlockEntity be = level.isLoaded(cur) ? level.getBlockEntity(cur) : null;

            if (be instanceof ConnectionPanelBlockEntity panel) {
                panel.setWiredTerminal(terminalPos);
                boundPanels++;
            } else if (be instanceof ControlConsoleBlockEntity consoleBe) {
                consoleBe.setWiredTerminal(terminalPos);
            } else if (be instanceof DisplayMonitorBlockEntity monBe) {
                monBe.setWiredTerminal(terminalPos);
            }

            // 1. 悬空节点线缆邻居（ICableEndpoint，最长 16 格）
            if (be instanceof ICableEndpoint ep) {
                for (BlockPos linked : ep.getWireLinks()) {
                    if (!visited.contains(linked) && level.isLoaded(linked)
                            && cur.distSqr(linked) <= (double) ICableEndpoint.MAX_WIRE_SPAN * ICableEndpoint.MAX_WIRE_SPAN) {
                        visited.add(linked.immutable());
                        queue.add(linked.immutable());
                    }
                }
            }

            // 2. 实体线缆与紧邻集线器/接线柱/连接面板（6 向相邻），并自动桥接相邻自定义控制台
            for (Direction dir : Direction.values()) {
                BlockPos nb = cur.relative(dir);
                if (!level.isLoaded(nb)) continue;
                BlockEntity nbBe = level.getBlockEntity(nb);
                if (nbBe instanceof ControlConsoleBlockEntity consoleBe) {
                    consoleBe.setWiredTerminal(terminalPos);
                } else if (nbBe instanceof DisplayMonitorBlockEntity monBe) {
                    monBe.setWiredTerminal(terminalPos);
                }
                if (visited.contains(nb)) continue;
                BlockState ns = level.getBlockState(nb);
                if (ns.getBlock() instanceof SolidCableBlock
                        || ns.getBlock() instanceof CableHubBlock
                        || nbBe instanceof ICableEndpoint) {
                    visited.add(nb.immutable());
                    queue.add(nb.immutable());
                }
            }
        }
        return boundPanels;
    }

    /**
     * 从指定起点（如自定义控制台任意格）出发，沿紧邻计算机或有线线缆网络 BFS 查找最近的控制终端主机位置。
     * 支持：控制台直接贴靠计算机、经实体线缆直连、经连接面板/集线器/接线柱接入。
     */
    @Nullable
    public static BlockPos findTerminalViaCableOrNeighbor(Level level, BlockPos startPos) {
        if (level == null || level.isClientSide || startPos == null || !level.isLoaded(startPos)) {
            return null;
        }
        Set<BlockPos> visited = new HashSet<>();
        Queue<BlockPos> queue = new ArrayDeque<>();
        visited.add(startPos.immutable());

        for (Direction d : Direction.values()) {
            BlockPos nb = startPos.relative(d);
            if (!level.isLoaded(nb)) continue;
            BlockEntity nbBe = level.getBlockEntity(nb);
            if (nbBe instanceof ControlTerminalBlockEntity term) {
                return term.resolvePrimaryTerminal().getBlockPos().immutable();
            }
            if (nbBe instanceof ConnectionPanelBlockEntity panel && panel.getBoundTerminal() != null) {
                return panel.getBoundTerminal().immutable();
            }
            BlockState ns = level.getBlockState(nb);
            if (ns.getBlock() instanceof SolidCableBlock
                    || ns.getBlock() instanceof CableHubBlock
                    || nbBe instanceof ICableEndpoint) {
                visited.add(nb.immutable());
                queue.add(nb.immutable());
            }
        }

        while (!queue.isEmpty() && visited.size() < MAX_BFS_NODES) {
            BlockPos cur = queue.poll();
            BlockEntity be = level.isLoaded(cur) ? level.getBlockEntity(cur) : null;
            if (be instanceof ControlTerminalBlockEntity term) {
                return term.resolvePrimaryTerminal().getBlockPos().immutable();
            }
            if (be instanceof ConnectionPanelBlockEntity panel && panel.getBoundTerminal() != null) {
                return panel.getBoundTerminal().immutable();
            }
            if (be instanceof ICableEndpoint ep) {
                for (BlockPos linked : ep.getWireLinks()) {
                    if (!visited.contains(linked) && level.isLoaded(linked)
                            && cur.distSqr(linked) <= (double) ICableEndpoint.MAX_WIRE_SPAN * ICableEndpoint.MAX_WIRE_SPAN) {
                        visited.add(linked.immutable());
                        queue.add(linked.immutable());
                    }
                }
            }
            for (Direction dir : Direction.values()) {
                BlockPos nb = cur.relative(dir);
                if (!level.isLoaded(nb)) continue;
                BlockEntity nbBe = level.getBlockEntity(nb);
                if (nbBe instanceof ControlTerminalBlockEntity term) {
                    return term.resolvePrimaryTerminal().getBlockPos().immutable();
                }
                if (visited.contains(nb)) continue;
                BlockState ns = level.getBlockState(nb);
                if (ns.getBlock() instanceof SolidCableBlock
                        || ns.getBlock() instanceof CableHubBlock
                        || nbBe instanceof ICableEndpoint) {
                    visited.add(nb.immutable());
                    queue.add(nb.immutable());
                }
            }
        }
        return null;
    }

    /**
     * 查找紧邻给定集线器（或经同机柜集群）的控制终端主机位置。
     */
    @Nullable
    public static BlockPos findAdjacentTerminal(Level level, BlockPos hubPos) {
        if (level == null) return null;
        for (Direction d : Direction.values()) {
            BlockPos nb = hubPos.relative(d);
            if (!level.isLoaded(nb)) continue;
            BlockEntity be = level.getBlockEntity(nb);
            if (be instanceof ControlTerminalBlockEntity term) {
                return term.resolvePrimaryTerminal().getBlockPos().immutable();
            }
        }
        return null;
    }
}
