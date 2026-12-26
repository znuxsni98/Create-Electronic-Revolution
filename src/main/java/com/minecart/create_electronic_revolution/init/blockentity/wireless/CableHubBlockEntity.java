package com.minecart.create_electronic_revolution.init.blockentity.wireless;

import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.minecart.create_electronic_revolution.wireless.CableNetworkManager;
import com.minecart.create_electronic_revolution.wireless.ICableEndpoint;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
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
 * 方块集线器实体：桥接计算机控制终端与有线线缆网络（实体线缆 + 悬空节点线缆混用）。
 */
public class CableHubBlockEntity extends BlockEntity implements ICableEndpoint, IHaveGoggleInformation {

    private final Set<BlockPos> wireLinks = new LinkedHashSet<>();
    @Nullable
    private BlockPos linkedTerminal = null;
    private int connectedPanelCount = 0;
    private int scanTicker = 0;

    public CableHubBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CABLE_HUB.get(), pos, state);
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

    public void serverTick() {
        if (level == null || level.isClientSide) return;
        if (++scanTicker < 20) return;
        scanTicker = 0;
        forceScanNow();
    }

    public int forceScanNow() {
        if (level == null || level.isClientSide) return connectedPanelCount;
        BlockPos term = CableNetworkManager.findAdjacentTerminal(level, worldPosition);
        int count = term != null ? CableNetworkManager.scanAndBindFromHub(level, worldPosition, term) : 0;
        if (!java.util.Objects.equals(term, linkedTerminal) || count != connectedPanelCount) {
            linkedTerminal = term;
            connectedPanelCount = count;
            setChanged();
            syncToClients();
        }
        return connectedPanelCount;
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
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(
                Component.translatable("block.create_electronic_revolution.cable_hub").withStyle(ChatFormatting.GOLD)));
        if (linkedTerminal != null) {
            tooltip.add(Component.literal("    已直连计算机 (" + linkedTerminal.getX() + "," + linkedTerminal.getY() + "," + linkedTerminal.getZ() + ")")
                    .withStyle(ChatFormatting.GREEN));
            tooltip.add(Component.literal("    有线在线连接面板: " + connectedPanelCount + " 个").withStyle(ChatFormatting.AQUA));
        } else {
            tooltip.add(Component.literal("    未检测到相邻控制终端（请紧贴机柜终端放置）").withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(Component.literal("    悬空线缆连接数: " + wireLinks.size()).withStyle(ChatFormatting.YELLOW));
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        ListTag list = new ListTag();
        for (BlockPos p : wireLinks) list.add(LongTag.valueOf(p.asLong()));
        tag.put("WireLinks", list);
        if (linkedTerminal != null) tag.putLong("LinkedTerminal", linkedTerminal.asLong());
        tag.putInt("PanelCount", connectedPanelCount);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        wireLinks.clear();
        ListTag list = tag.getList("WireLinks", Tag.TAG_LONG);
        for (int i = 0; i < list.size(); i++) {
            wireLinks.add(BlockPos.of(((LongTag) list.get(i)).getAsLong()));
        }
        linkedTerminal = tag.contains("LinkedTerminal") ? BlockPos.of(tag.getLong("LinkedTerminal")) : null;
        connectedPanelCount = tag.getInt("PanelCount");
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
