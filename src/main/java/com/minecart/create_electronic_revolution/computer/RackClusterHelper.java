package com.minecart.create_electronic_revolution.computer;

import com.minecart.create_electronic_revolution.init.block.custom.base.AbstractRackBlock;
import com.minecart.create_electronic_revolution.init.blockentity.rack.ControlTerminalBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.rack.DiskWriterBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.rack.PowerSupplyBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.rack.ProcessorRackBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.rack.StorageRackBlockEntity;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.init.item.custom.StorageDriveItem;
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
 * 储存器架内插入的 {@link StorageDriveItem}（储存盘）会动态叠加程序、频段与变量容量。</p>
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

    public static ClusterScanResult scanCluster(Level level, BlockPos startPos) {
        int maxBlocks = Config.MAX_CLUSTER_BLOCKS.get();
        Set<BlockPos> visited = new HashSet<>();
        Queue<BlockPos> queue = new ArrayDeque<>();

        List<BlockPos> allRackPositions = new ArrayList<>();
        List<BlockPos> powerSupplyPositions = new ArrayList<>();
        List<BlockPos> storageRackPositions = new ArrayList<>();
        List<BlockPos> diskWriterPositions = new ArrayList<>();

        RackClusterSnapshot snap = new RackClusterSnapshot();
        BlockPos primaryTerminal = null;
        int installedDrives = 0;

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
                if (primaryTerminal == null || current.compareTo(primaryTerminal) < 0) {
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
            } else if (be instanceof StorageRackBlockEntity storageRack) {
                snap.storageRackCount++;
                installedDrives += storageRack.countInstalledDrives();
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
        snap.mainframeMode = (snap.powerSupplyCount + snap.processorRackCount
                + snap.storageRackCount + snap.diskWriterCount) > 0;

        snap.installedDrives = installedDrives;
        if (!snap.mainframeMode) {
            snap.maxStorage = Config.MINI_MAX_NODES.get();
            snap.maxCompute = Config.MINI_MAX_NODES.get();
            snap.maxNodes = snap.maxStorage;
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
            snap.maxStorage = Config.MINI_MAX_NODES.get() + installedDrives * 16;
            snap.maxCompute = snap.electronTubeCount * Config.NODES_PER_ELECTRON_TUBE.get()
                    + snap.amethystTransistorCount * Config.NODES_PER_AMETHYST_TRANSISTOR.get();
            snap.maxNodes = snap.maxStorage;
            snap.maxChannels = Config.MINI_MAX_CHANNELS.get()
                    + snap.storageRackCount * Config.CHANNELS_PER_STORAGE_RACK.get()
                    + installedDrives * StorageDriveItem.BONUS_FREQUENCIES;
            snap.maxPrograms = 1
                    + snap.storageRackCount * Config.PROGRAMS_PER_STORAGE_RACK.get()
                    + installedDrives * StorageDriveItem.BONUS_PROGRAMS;
            snap.memorySlots = 4
                    + snap.storageRackCount * Config.MEMORY_SLOTS_PER_STORAGE_RACK.get()
                    + installedDrives * StorageDriveItem.BONUS_MEMORY_SLOTS;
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
