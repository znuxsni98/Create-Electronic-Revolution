package com.minecart.create_electronic_revolution.init.blockentity.wireless;

import com.minecart.create_electronic_revolution.init.block.custom.wireless.WirelessTerminalBlock;
import com.minecart.create_electronic_revolution.init.item.custom.NetworkConnectorItem;
import com.minecart.create_electronic_revolution.wireless.WirelessNetworkManager;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.computer.graph.SimpleChannelBus;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 无线网络终端方块实体：受通信范围与中继站约束，仅将频段信号映射输出为 1~15 的红石信号（为 0 或断连时输出 0）。
 */
public class WirelessTerminalBlockEntity extends BlockEntity implements NetworkConnectorItem.IWirelessBindable, IHaveGoggleInformation {

    private static final String[] PRESETS = {"基地.警报", "防线.开关", "产线.启停", "电力.调度"};

    @Nullable
    private BlockPos boundTerminal = null;
    private String frequency = PRESETS[0];
    private int redstoneOutput = 0;
    private boolean signalOnline = false;
    private int linkHops = -1;
    private int tickCounter = 0;
    private int blinkTicks = 0;
    private int heartbeatCounter = 0;

    public WirelessTerminalBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.WIRELESS_TERMINAL.get(), pos, state);
    }

    @Override
    public void bindToTerminal(BlockPos terminalPos) {
        if (level != null && !level.isClientSide && this.boundTerminal != null) {
            WirelessNetworkManager.unregisterDevice(level, this.boundTerminal, worldPosition);
        }
        this.boundTerminal = terminalPos.immutable();
        setChanged();
        syncToClients();
    }

    @Override
    public void setRemoved() {
        if (level != null && !level.isClientSide && boundTerminal != null) {
            WirelessNetworkManager.unregisterDevice(level, boundTerminal, worldPosition);
        }
        if (level != null && !level.isClientSide) {
            WirelessNetworkManager.unregisterLoadedDevice(level, worldPosition);
        }
        super.setRemoved();
    }

    public void setFrequency(String freq, @Nullable Player player) {
        if (freq == null || freq.isBlank()) {
            return;
        }
        this.frequency = freq.trim();
        setChanged();
        syncToClients();
        if (player != null) {
            player.displayClientMessage(Component.translatable(
                    "gui.create_electronic_revolution.wireless.freq_set", this.frequency)
                    .withStyle(ChatFormatting.GOLD), true);
        }
    }

    public void cyclePresetFrequency(@Nullable Player player) {
        int nextIdx = 0;
        for (int i = 0; i < PRESETS.length; i++) {
            if (PRESETS[i].equals(this.frequency)) {
                nextIdx = (i + 1) % PRESETS.length;
                break;
            }
        }
        setFrequency(PRESETS[nextIdx], player);
    }

    public int getRedstoneOutput() {
        return redstoneOutput;
    }

    public String getFrequency() {
        return frequency;
    }

    @Nullable
    public BlockPos getBoundTerminal() {
        return boundTerminal;
    }

    public boolean isSignalOnline() {
        return signalOnline;
    }

    public int getLinkHops() {
        return linkHops;
    }

    public void serverTick() {
        if (isRemoved() || level == null || level.isClientSide) {
            return;
        }
        if (blinkTicks > 0) {
            blinkTicks--;
            if (blinkTicks == 0) {
                BlockState curSt = level.getBlockState(worldPosition);
                if (curSt.is(getBlockState().getBlock()) && curSt.hasProperty(WirelessTerminalBlock.ACTIVE)
                        && curSt.getValue(WirelessTerminalBlock.ACTIVE)) {
                    level.setBlock(worldPosition, curSt.setValue(WirelessTerminalBlock.ACTIVE, false), Block.UPDATE_CLIENTS);
                }
            }
        }
        tickCounter++;
        if (tickCounter < 2) {
            return;
        }
        tickCounter = 0;

        int range = Config.SPEC.isLoaded() ? Config.WIRELESS_TERMINAL_RANGE.get() : 64;
        WirelessNetworkManager.LinkStatus status = boundTerminal != null
                ? WirelessNetworkManager.checkLink(level, boundTerminal, worldPosition, range)
                : WirelessNetworkManager.LinkStatus.UNBOUND;

        boolean online = status.terminalOnline() && status.inRange();
        int nextSignal = 0;
        if (online) {
            double val = SimpleChannelBus.read(level, frequency);
            if (Math.abs(val) > 1e-4) {
                // 无线网络终端只能输出 1~15 的红石信号
                nextSignal = val > 1.0 ? Math.min(15, (int) Math.round(val)) : 1;
            }
        }

        boolean changed = (online != this.signalOnline) || (status.hops() != this.linkHops) || (nextSignal != this.redstoneOutput);
        this.signalOnline = online;
        this.linkHops = status.hops();
        if (nextSignal != this.redstoneOutput) {
            this.redstoneOutput = nextSignal;
            level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        }

        heartbeatCounter++;
        if (online && ((this.redstoneOutput > 0 && heartbeatCounter % 5 == 0) || heartbeatCounter >= 15)) {
            if (heartbeatCounter >= 15) heartbeatCounter = 0;
            blinkTicks = 4;
        }
        BlockState state = level.getBlockState(worldPosition);
        boolean lit = blinkTicks > 0;
        if (state.is(getBlockState().getBlock()) && state.hasProperty(WirelessTerminalBlock.ACTIVE)
                && state.getValue(WirelessTerminalBlock.ACTIVE) != lit) {
            level.setBlock(worldPosition, state.setValue(WirelessTerminalBlock.ACTIVE, lit), Block.UPDATE_CLIENTS);
        }
        WirelessNetworkManager.NetworkDeviceInfo _devInfo = new WirelessNetworkManager.NetworkDeviceInfo(
                            worldPosition, "terminal", "无线终端", frequency, true, online, status.hops(), nextSignal);
        WirelessNetworkManager.registerLoadedDevice(level, _devInfo);
        if (boundTerminal != null) {
            WirelessNetworkManager.registerDevice(level, boundTerminal, _devInfo);
        }

        if (changed) {
            setChanged();
            syncToClients();
        }
    }

    private void syncToClients() {
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        int range = Config.SPEC.isLoaded() ? Config.WIRELESS_TERMINAL_RANGE.get() : 64;
        tooltip.add(Component.literal("    ").append(
                Component.translatable("block.create_electronic_revolution.wireless_terminal")
                        .withStyle(ChatFormatting.GOLD)));
        tooltip.add(Component.literal("    ").append(
                Component.translatable("gui.create_electronic_revolution.wireless.freq_label", frequency)
                        .withStyle(ChatFormatting.AQUA)));
        if (boundTerminal == null) {
            tooltip.add(Component.literal("    ").append(
                    Component.translatable("gui.create_electronic_revolution.wireless.unbound")
                            .withStyle(ChatFormatting.RED)));
        } else {
            tooltip.add(Component.literal("    ").append(
                    Component.translatable(signalOnline
                                    ? "gui.create_electronic_revolution.wireless.status_online"
                                    : "gui.create_electronic_revolution.wireless.status_out_of_range",
                            Math.max(0, linkHops))
                            .withStyle(signalOnline ? ChatFormatting.GREEN : ChatFormatting.RED)));
        }
        tooltip.add(Component.literal("    ").append(
                Component.translatable("gui.create_electronic_revolution.wireless.redstone_out", redstoneOutput, range)
                        .withStyle(ChatFormatting.GRAY)));
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (boundTerminal != null) {
            tag.putLong("BoundTerminal", boundTerminal.asLong());
        }
        tag.putString("Frequency", frequency);
        tag.putInt("RedstoneOut", redstoneOutput);
        tag.putBoolean("Online", signalOnline);
        tag.putInt("Hops", linkHops);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        this.boundTerminal = tag.contains("BoundTerminal") ? BlockPos.of(tag.getLong("BoundTerminal")) : null;
        this.frequency = tag.contains("Frequency") ? tag.getString("Frequency") : PRESETS[0];
        this.redstoneOutput = tag.getInt("RedstoneOut");
        this.signalOnline = tag.getBoolean("Online");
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
