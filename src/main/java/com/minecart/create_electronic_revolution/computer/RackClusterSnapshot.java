package com.minecart.create_electronic_revolution.computer;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;

/**
 * 机柜集群硬件与算力快照，用于服务端逻辑计算与客户端终端界面同步。
 */
public class RackClusterSnapshot {

    public boolean mainframeMode;
    public int totalBlocks = 1;
    public int processorRackCount;
    public int storageRackCount;
    public int powerSupplyCount;
    public int diskWriterCount;
    public int electronTubeCount;
    public int amethystTransistorCount;

    public int maxNodes;
    public int maxStorage = 16;
    public int maxCompute = 8;
    public int installedDrives;
    public int maxChannels;
    public int maxPrograms;
    public int memorySlots;
    public int tickInterval = 10;
    public boolean timingUnlocked;

    public boolean hasBootDisk;
    public String bootDiskName = "";

    public int energyPerTick;
    public int totalEnergyStored;
    public int totalEnergyCapacity;

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("MainframeMode", mainframeMode);
        tag.putInt("TotalBlocks", totalBlocks);
        tag.putInt("ProcessorRacks", processorRackCount);
        tag.putInt("StorageRacks", storageRackCount);
        tag.putInt("PowerSupplies", powerSupplyCount);
        tag.putInt("DiskWriters", diskWriterCount);
        tag.putInt("ElectronTubes", electronTubeCount);
        tag.putInt("AmethystTransistors", amethystTransistorCount);
        tag.putInt("MaxNodes", maxNodes);
        tag.putInt("MaxStorage", maxStorage);
        tag.putInt("MaxCompute", maxCompute);
        tag.putInt("InstalledDrives", installedDrives);
        tag.putInt("MaxChannels", maxChannels);
        tag.putInt("MaxPrograms", maxPrograms);
        tag.putInt("MemorySlots", memorySlots);
        tag.putInt("TickInterval", tickInterval);
        tag.putBoolean("TimingUnlocked", timingUnlocked);
        tag.putBoolean("HasBootDisk", hasBootDisk);
        tag.putString("BootDiskName", bootDiskName == null ? "" : bootDiskName);
        tag.putInt("EnergyPerTick", energyPerTick);
        tag.putInt("TotalEnergyStored", totalEnergyStored);
        tag.putInt("TotalEnergyCapacity", totalEnergyCapacity);
        return tag;
    }

    public static RackClusterSnapshot fromNbt(CompoundTag tag) {
        RackClusterSnapshot s = new RackClusterSnapshot();
        s.mainframeMode = tag.getBoolean("MainframeMode");
        s.totalBlocks = Math.max(1, tag.getInt("TotalBlocks"));
        s.processorRackCount = tag.getInt("ProcessorRacks");
        s.storageRackCount = tag.getInt("StorageRacks");
        s.powerSupplyCount = tag.getInt("PowerSupplies");
        s.diskWriterCount = tag.getInt("DiskWriters");
        s.electronTubeCount = tag.getInt("ElectronTubes");
        s.amethystTransistorCount = tag.getInt("AmethystTransistors");
        s.maxNodes = tag.getInt("MaxNodes");
        s.maxStorage = tag.contains("MaxStorage") ? tag.getInt("MaxStorage") : Math.max(1, s.maxNodes);
        s.maxCompute = tag.contains("MaxCompute") ? tag.getInt("MaxCompute") : Math.max(1, s.maxNodes);
        s.installedDrives = tag.getInt("InstalledDrives");
        s.maxChannels = tag.getInt("MaxChannels");
        s.maxPrograms = tag.getInt("MaxPrograms");
        s.memorySlots = tag.getInt("MemorySlots");
        s.tickInterval = Math.max(1, tag.getInt("TickInterval"));
        s.timingUnlocked = tag.getBoolean("TimingUnlocked");
        s.hasBootDisk = tag.getBoolean("HasBootDisk");
        s.bootDiskName = tag.getString("BootDiskName");
        s.energyPerTick = tag.getInt("EnergyPerTick");
        s.totalEnergyStored = tag.getInt("TotalEnergyStored");
        s.totalEnergyCapacity = tag.getInt("TotalEnergyCapacity");
        return s;
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeNbt(toNbt());
    }

    public static RackClusterSnapshot fromBytes(FriendlyByteBuf buf) {
        CompoundTag tag = buf.readNbt();
        return tag == null ? new RackClusterSnapshot() : fromNbt(tag);
    }

    public float getClockHz() {
        return 20.0f / Math.max(1, tickInterval);
    }
}
