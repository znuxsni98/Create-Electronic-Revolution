package com.minecart.create_electronic_revolution.init.blockentity.wireless;

import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.minecart.create_electronic_revolution.wireless.ICableEndpoint;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 节点线缆接线柱方块实体：保存最长 16 格的悬空线缆连接端点。
 */
public class NodeCablePostBlockEntity extends BlockEntity implements ICableEndpoint {

    private final Set<BlockPos> wireLinks = new LinkedHashSet<>();

    public NodeCablePostBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.NODE_CABLE_POST.get(), pos, state);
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
            syncToClients();
            return true;
        }
        return false;
    }

    @Override
    public boolean removeWireLink(BlockPos target) {
        if (wireLinks.remove(target)) {
            setChanged();
            syncToClients();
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

    private void syncToClients() {
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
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

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
