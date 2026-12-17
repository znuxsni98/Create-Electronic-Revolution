package com.minecart.create_electronic_revolution.content.rack;

import com.minecart.create_electronic_revolution.Config;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;

/**
 * 机柜多方块集群的邻接发现与拓扑汇总工具。
 *
 * <p>相邻 6 方向紧贴的 {@link AbstractRackBlock} 自动组成一台大型机集群。
 * 当集群内存在多个控制终端时，按坐标字典序最小的终端作为主控端，
 * 其余终端作为从属访问端，避免重复扣电或重复求值。</p>
 */
public final class RackClusterHelper {

    private RackClusterHelper() {
    }

    public static final class ClusterScanResult {
        public final BlockPos primaryTerminalPos;
        public final List<BlockPos> allRackPositions;
        public final List<BlockPos> powerSupplyPositions;
        public final List<BlockPos> storageRackPositions;
        public final List<BlockPos> diskWriterPositions;
        public final RackClusterSnapshot snapshot;

        public ClusterScanResult(BlockPos primaryTerminalPos,
                                 List<BlockPos> allRackPositions,
                                 List<BlockPos> powerSupplyPositions,
                                 List<BlockPos> storageRackPositions,
                                 List<BlockPos> diskWriterPositions,
                                 RackClusterSnapshot snapshot) {
            this.primaryTerminalPos = primaryTerminalPos;
            this.allRackPositions = allRackPositions;
            this.powerSupplyPositions = powerSupplyPositions;
            this.storageRackPositions = storageRackPositions;
            this.diskWriterPositions = diskWriterPositions;
            this.snapshot = snapshot;
        }
    }

    /**
     * 当某个机柜方块被放置、破坏或内部元件变化时调用，通知周边连通集群内的所有控制终端重扫。
     */
    public static void notifyClusterDirty(Level level, BlockPos origin) {
        if (level.isClientSide) {
            return;
        }
        int maxBlocks = Config.MAX_CLUSTER_BLOCKS.get();
        Set<BlockPos> visited = new HashSet<>();
        Queue<BlockPos> queue = new ArrayDeque<>();

        visited.add(origin);
        if (level.isLoaded(origin) && level.getBlockState(origin).getBlock() instanceof AbstractRackBlock) {
            queue.add(origin);
        }
        for (Direction dir : Direction.values()) {
            BlockPos neighbor = origin.relative(dir);
            if (visited.add(neighbor) && level.isLoaded(neighbor)
                    && level.getBlockState(neighbor).getBlock() instanceof AbstractRackBlock) {
                queue.add(neighbor);
            }
        }

        int scanned = 0;
        while (!queue.isEmpty() && scanned < maxBlocks) {
            BlockPos current = queue.poll();
            scanned++;

            BlockEntity be = level.getBlockEntity(current);
            if (be instanceof ControlTerminalBlockEntity terminal) {
                terminal.markTopologyDirty();
            }

            for (Direction dir : Direction.values()) {
                BlockPos next = current.relative(dir);
                if (visited.add(next) && level.isLoaded(next)
                        && level.getBlockState(next).getBlock() instanceof AbstractRackBlock) {
                    queue.add(next);
                }
            }
        }
    }

    /**
     * 从控制终端出发，扫描完整机柜集群并计算算力、容量、时钟频率与功耗。
     */
    public static ClusterScanResult scanCluster(Level level, BlockPos startPos) {
        int maxBlocks = Config.MAX_CLUSTER_BLOCKS.get();
        Set<BlockPos> visited = new HashSet<>();
        Queue<BlockPos> queue = new ArrayDeque<>();

        List<BlockPos> allRackPositions = new ArrayList<>();
        List<BlockPos> powerSupplyPositions = new ArrayList<>();
        List<BlockPos> storageRackPositions = new ArrayList<>();
        List<BlockPos> diskWriterPositions = new ArrayList<>();

        RackClusterSnapshot snap = new RackClusterSnapshot();
        BlockPos primaryTerminal = startPos;

        visited.add(startPos);
        queue.add(startPos);

        while (!queue.isEmpty() && allRackPositions.size() < maxBlocks) {
            BlockPos current = queue.poll();
            if (!level.isLoaded(current)) {
                continue;
            }
            BlockState state = level.getBlockState(current);
            if (!(state.getBlock() instanceof AbstractRackBlock)) {
                continue;
            }
            allRackPositions.add(current);

            BlockEntity be = level.getBlockEntity(current);
            if (be instanceof ControlTerminalBlockEntity) {
                if (current.compareTo(primaryTerminal) < 0) {
                    primaryTerminal = current;
                }
            } else if (be instanceof PowerSupplyBlockEntity powerSupply) {
                snap.powerSupplyCount++;
                powerSupplyPositions.add(current);
                snap.totalEnergyStored += powerSupply.getEnergyStored();
                snap.totalEnergyCapacity += powerSupply.getMaxEnergyStored();
            } else if (be instanceof ProcessorRackBlockEntity processorRack) {
                snap.processorRackCount++;
                snap.electronTubeCount += processorRack.countElectronTubes();
                snap.amethystTransistorCount += processorRack.countAmethystTransistors();
            } else if (be instanceof StorageRackBlockEntity) {
                snap.storageRackCount++;
                storageRackPositions.add(current);
            } else if (be instanceof DiskWriterBlockEntity diskWriter) {
                snap.diskWriterCount++;
                diskWriterPositions.add(current);
                if (!snap.hasBootDisk && diskWriter.hasBootableDisk()) {
                    snap.hasBootDisk = true;
                    snap.bootDiskName = diskWriter.getBootDiskName();
                }
            }

            for (Direction dir : Direction.values()) {
                BlockPos next = current.relative(dir);
                if (visited.add(next) && level.isLoaded(next)
                        && level.getBlockState(next).getBlock() instanceof AbstractRackBlock) {
                    queue.add(next);
                }
            }
        }

        snap.totalBlocks = Math.max(1, allRackPositions.size());
        // 只要连接了任意非终端机柜模块，即视为大型机模式
        snap.mainframeMode = (snap.powerSupplyCount + snap.processorRackCount
                + snap.storageRackCount + snap.diskWriterCount) > 0;

        if (!snap.mainframeMode) {
            // 迷你核心计算机模式（单机控制终端）
            snap.maxNodes = Config.MINI_MAX_NODES.get();
            snap.maxChannels = Config.MINI_MAX_CHANNELS.get();
            snap.maxPrograms = 1;
            snap.memorySlots = 4;
            snap.tickInterval = Config.MINI_TICK_INTERVAL.get();
            snap.timingUnlocked = false;
            snap.energyPerTick = Config.MINI_ENERGY_PER_TICK.get();

            BlockEntity selfBe = level.getBlockEntity(primaryTerminal);
            if (selfBe instanceof ControlTerminalBlockEntity terminal) {
                snap.totalEnergyStored = terminal.getMiniEnergyStored();
                snap.totalEnergyCapacity = terminal.getMiniEnergyCapacity();
            }
        } else {
            // 大型机集群模式：由机柜模块决定全部算力、容量与功耗
            snap.maxNodes = snap.electronTubeCount * Config.NODES_PER_ELECTRON_TUBE.get()
                    + snap.amethystTransistorCount * Config.NODES_PER_AMETHYST_TRANSISTOR.get();
            snap.maxChannels = Config.MINI_MAX_CHANNELS.get()
                    + snap.storageRackCount * Config.CHANNELS_PER_STORAGE_RACK.get();
            snap.maxPrograms = 1 + snap.storageRackCount * Config.PROGRAMS_PER_STORAGE_RACK.get();
            snap.memorySlots = 4 + snap.storageRackCount * Config.MEMORY_SLOTS_PER_STORAGE_RACK.get();
            snap.timingUnlocked = snap.amethystTransistorCount > 0;

            int baseInterval = Config.BASE_MAINFRAME_TICK_INTERVAL.get();
            snap.tickInterval = Math.max(1, baseInterval - snap.amethystTransistorCount);

            snap.energyPerTick = Config.RACK_BASE_ENERGY_PER_TICK.get()
                    + snap.electronTubeCount * Config.ENERGY_PER_ELECTRON_TUBE.get()
                    + snap.amethystTransistorCount * Config.ENERGY_PER_AMETHYST_TRANSISTOR.get();
        }

        return new ClusterScanResult(
                primaryTerminal,
                allRackPositions,
                powerSupplyPositions,
                storageRackPositions,
                diskWriterPositions,
                snap
        );
    }
}
