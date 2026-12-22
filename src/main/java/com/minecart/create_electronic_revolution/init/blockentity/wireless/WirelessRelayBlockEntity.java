package com.minecart.create_electronic_revolution.init.blockentity.wireless;

import com.minecart.create_electronic_revolution.init.block.custom.wireless.WirelessRelayBlock;
import com.minecart.create_electronic_revolution.init.item.custom.NetworkConnectorItem;
import com.minecart.create_electronic_revolution.wireless.WirelessNetworkManager;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 中继站方块实体：向 {@link WirelessNetworkManager} 注册自身位置，并在绑定主机在线且信号可达时点亮。
 */
public class WirelessRelayBlockEntity extends BlockEntity implements NetworkConnectorItem.IWirelessBindable, IHaveGoggleInformation {

    @Nullable
    private BlockPos boundTerminal = null;
    private boolean signalOnline = false;
    private int linkHops = -1;
    private int tickCounter = 0;
    private int blinkTicks = 0;
    private int pulseCycle = 0;
    private boolean autoGroupEnabled = true;

    public boolean isAutoGroupEnabled() { return autoGroupEnabled; }
    public void setAutoGroupEnabled(boolean enabled) { this.autoGroupEnabled = enabled; setChanged(); syncToClients(); }
    public boolean toggleAutoGroup() { this.autoGroupEnabled = !this.autoGroupEnabled; setChanged(); syncToClients(); return this.autoGroupEnabled; }

    public WirelessRelayBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.WIRELESS_RELAY.get(), pos, state);
    }

    @Override
    public void bindToTerminal(BlockPos terminalPos) {
        if (level != null && !level.isClientSide && this.boundTerminal != null) {
            WirelessNetworkManager.unregisterRelay(level, this.boundTerminal, worldPosition);
            WirelessNetworkManager.unregisterDevice(level, this.boundTerminal, worldPosition);
        }
        this.boundTerminal = terminalPos.immutable();
        if (level != null && !level.isClientSide) {
            WirelessNetworkManager.registerRelay(level, this.boundTerminal, worldPosition);
        }
        setChanged();
        syncToClients();
    }

    public void serverTick() {
        if (isRemoved() || level == null || level.isClientSide) {
            return;
        }
        if (boundTerminal != null) {
            WirelessNetworkManager.registerRelay(level, boundTerminal, worldPosition);
        }
        tickCounter++;
        if (tickCounter < 5) {
            return;
        }
        tickCounter = 0;

        int range = Config.SPEC.isLoaded() ? Config.WIRELESS_RELAY_RANGE.get() : 64;
        WirelessNetworkManager.LinkStatus status = boundTerminal != null
                ? WirelessNetworkManager.checkLink(level, boundTerminal, worldPosition, range)
                : WirelessNetworkManager.LinkStatus.UNBOUND;

        boolean nextOnline = status.terminalOnline() && status.inRange();
        int nextHops = status.hops();
        boolean changed = (nextOnline != signalOnline) || (nextHops != linkHops);
        this.signalOnline = nextOnline;
        this.linkHops = nextHops;

        BlockState state = level.getBlockState(worldPosition);
        boolean lit = nextOnline;
        if (state.is(getBlockState().getBlock()) && state.hasProperty(WirelessRelayBlock.ACTIVE)
                && state.getValue(WirelessRelayBlock.ACTIVE) != lit) {
            level.setBlock(worldPosition, state.setValue(WirelessRelayBlock.ACTIVE, lit), Block.UPDATE_CLIENTS);
        }
        WirelessNetworkManager.NetworkDeviceInfo _devInfo = new WirelessNetworkManager.NetworkDeviceInfo(
                            worldPosition, "relay", "中继站", "", false, nextOnline, status.hops(), nextOnline ? 1.0 : 0.0);
        WirelessNetworkManager.registerLoadedDevice(level, _devInfo);
        if (boundTerminal != null) {
            WirelessNetworkManager.registerDevice(level, boundTerminal, _devInfo);
        }

        if (changed) {
            setChanged();
            syncToClients();
        }
    }

    @Override
    public void setRemoved() {
        if (level != null && !level.isClientSide && boundTerminal != null) {
            WirelessNetworkManager.unregisterRelay(level, boundTerminal, worldPosition);
            WirelessNetworkManager.unregisterDevice(level, boundTerminal, worldPosition);
        }
        if (level != null && !level.isClientSide) {
            WirelessNetworkManager.unregisterLoadedDevice(level, worldPosition);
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
        int range = Config.SPEC.isLoaded() ? Config.WIRELESS_RELAY_RANGE.get() : 64;
        tooltip.add(Component.literal("    ").append(
                Component.translatable("block.create_electronic_revolution.wireless_relay")
                        .withStyle(ChatFormatting.GOLD)));
        if (boundTerminal == null) {
            tooltip.add(Component.literal("    ").append(
                    Component.translatable("gui.create_electronic_revolution.wireless.unbound")
                            .withStyle(ChatFormatting.RED)));
        } else {
            tooltip.add(Component.literal("    ").append(
                    Component.translatable("gui.create_electronic_revolution.wireless.bound_pos",
                            boundTerminal.getX(), boundTerminal.getY(), boundTerminal.getZ())
                            .withStyle(ChatFormatting.GRAY)));
            tooltip.add(Component.literal("    ").append(
                    Component.translatable(signalOnline
                                    ? "gui.create_electronic_revolution.wireless.status_online"
                                    : "gui.create_electronic_revolution.wireless.status_out_of_range",
                            Math.max(0, linkHops))
                            .withStyle(signalOnline ? ChatFormatting.GREEN : ChatFormatting.RED)));
        }
        tooltip.add(Component.literal("    ").append(
                Component.translatable("gui.create_electronic_revolution.wireless.range", range)
                        .withStyle(ChatFormatting.AQUA)));
        tooltip.add(Component.literal("    自动分组: " + (autoGroupEnabled ? "开启" : "关闭") + "（潜行空手右键切换）")
                .withStyle(autoGroupEnabled ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY));
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (boundTerminal != null) {
            tag.putLong("BoundTerminal", boundTerminal.asLong());
        }
        tag.putBoolean("Online", signalOnline);
        tag.putBoolean("AutoGroup", autoGroupEnabled);
        tag.putInt("Hops", linkHops);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        this.boundTerminal = tag.contains("BoundTerminal") ? BlockPos.of(tag.getLong("BoundTerminal")) : null;
        this.signalOnline = tag.getBoolean("Online");
        this.autoGroupEnabled = !tag.contains("AutoGroup") || tag.getBoolean("AutoGroup");
        this.linkHops = tag.getInt("Hops");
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
