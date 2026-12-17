package com.minecart.create_electronic_revolution.content.rack;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * 储存器架方块实体：持久化保存大型机的变量存储区，并支持工程师护目镜提示。
 */
public class StorageRackBlockEntity extends BlockEntity implements IHaveGoggleInformation {

    private CompoundTag memoryStore = new CompoundTag();

    public StorageRackBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.STORAGE_RACK.get(), pos, state);
    }

    public CompoundTag getMemoryStore() {
        return memoryStore;
    }

    public void setMemoryStore(CompoundTag tag) {
        this.memoryStore = tag == null ? new CompoundTag() : tag.copy();
        setChanged();
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(
                Component.translatable("block.create_electronic_revolution.storage_rack")
                        .withStyle(ChatFormatting.GOLD)));
        tooltip.add(Component.literal("    ").append(
                Component.translatable("message.create_electronic_revolution.storage_rack.status",
                        Config.PROGRAMS_PER_STORAGE_RACK.get(),
                        Config.CHANNELS_PER_STORAGE_RACK.get(),
                        Config.MEMORY_SLOTS_PER_STORAGE_RACK.get()).withStyle(ChatFormatting.GRAY)));
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put("MemoryStore", memoryStore);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("MemoryStore", CompoundTag.TAG_COMPOUND)) {
            this.memoryStore = tag.getCompound("MemoryStore").copy();
        } else {
            this.memoryStore = new CompoundTag();
        }
    }
}
