package com.minecart.create_electronic_revolution.content.rack;

import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 储存器架方块实体：持久化保存大型机的变量存储区（供后续 M2/M3 读写，并随结构 NBT 完整保存）。
 */
public class StorageRackBlockEntity extends BlockEntity {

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
