package com.minecart.create_electronic_revolution.init.blockentity.wireless;

import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.minecart.create_electronic_revolution.wireless.ICableEndpoint;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 有线连接面板方块实体：继承 NetworkConnectorBlockEntity 全部 26 种读写与执行模式（含创意传动兼容），
 * 同时作为 ICableEndpoint 支持通过实体线缆/悬空节点线缆与集线器有线直连。
 */
public class ConnectionPanelBlockEntity extends NetworkConnectorBlockEntity implements ICableEndpoint {

    private final Set<BlockPos> wireLinks = new LinkedHashSet<>();

    public ConnectionPanelBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CONNECTION_PANEL.get(), pos, state);
    }

    public void setWiredTerminal(BlockPos terminalPos) {
        if (terminalPos != null && !terminalPos.equals(getBoundTerminal())) {
            bindToTerminal(terminalPos);
        }
    }

    @Override
    public Set<BlockPos> getWireLinks() {
        return Collections.unmodifiableSet(wireLinks);
    }

    @Override
    public boolean addWireLink(BlockPos target) {
        if (target == null || target.equals(worldPosition)) return false;
        if (wireLinks.add(target.immutable())) {
            setChanged();
            if (level != null && !level.isClientSide) {
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean removeWireLink(BlockPos target) {
        if (wireLinks.remove(target)) {
            setChanged();
            if (level != null && !level.isClientSide) {
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            }
            return true;
        }
        return false;
    }

    @Override
    public void setRemoved() {
        if (level != null && !level.isClientSide) {
            for (BlockPos other : List.copyOf(wireLinks)) {
                if (level.isLoaded(other) && level.getBlockEntity(other) instanceof ICableEndpoint ep) {
                    ep.removeWireLink(worldPosition);
                }
            }
        }
        super.setRemoved();
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        ListTag list = new ListTag();
        for (BlockPos p : wireLinks) list.add(LongTag.valueOf(p.asLong()));
        tag.put("WireLinks", list);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        wireLinks.clear();
        ListTag list = tag.getList("WireLinks", Tag.TAG_LONG);
        for (int i = 0; i < list.size(); i++) {
            wireLinks.add(BlockPos.of(((LongTag) list.get(i)).getAsLong()));
        }
    }
}
