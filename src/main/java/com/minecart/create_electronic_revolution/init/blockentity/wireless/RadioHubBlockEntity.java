package com.minecart.create_electronic_revolution.init.blockentity.wireless;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.computer.ComputerState;
import com.minecart.create_electronic_revolution.computer.RackClusterHelper;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.minecart.create_electronic_revolution.init.block.custom.base.AbstractRackBlock;
import com.minecart.create_electronic_revolution.init.block.custom.wireless.RadioHubBlock;
import com.minecart.create_electronic_revolution.init.blockentity.rack.ControlTerminalBlockEntity;
import com.minecart.create_electronic_revolution.init.item.custom.NetworkConnectorItem;
import com.minecart.create_electronic_revolution.wireless.WirelessNetworkManager;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
 * 电波中枢方块实体：
 * <ul>
 *   <li>自动检测紧邻的计算机机柜集群并绑定主控制终端，也支持远程手动绑定；</li>
 *   <li>向 {@link WirelessNetworkManager} 注册自身为无线网络基站锚点，扩展覆盖范围并扫描范围内所有网络设备；</li>
 *   <li>扫描到的设备（包括未手动绑定的设备）将直接同步到控制终端「网络」栏。</li>
 * </ul>
 */
public class RadioHubBlockEntity extends BlockEntity implements NetworkConnectorItem.IWirelessBindable, IHaveGoggleInformation {

    @Nullable
    private BlockPos boundTerminal = null;
    private boolean hubOnline = false;
    private int discoveredCount = 0;
    private int tickCounter = 0;

    public RadioHubBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RADIO_HUB.get(), pos, state);
    }

    @Override
    public void bindToTerminal(BlockPos terminalPos) {
        if (level != null && !level.isClientSide && this.boundTerminal != null) {
            WirelessNetworkManager.unregisterHub(level, this.boundTerminal, worldPosition);
        }
        this.boundTerminal = terminalPos.immutable();
        if (level != null && !level.isClientSide) {
            WirelessNetworkManager.registerHub(level, this.boundTerminal, worldPosition);
        }
        setChanged();
        syncToClients();
    }

    private void tryAutoLinkAdjacentRack() {
        if (level == null || level.isClientSide) {
            return;
        }
        for (Direction dir : Direction.values()) {
            BlockPos adj = worldPosition.relative(dir);
            if (!level.isLoaded(adj)) continue;
            if (level.getBlockState(adj).getBlock() instanceof AbstractRackBlock) {
                RackClusterHelper.ClusterScanResult scan = RackClusterHelper.scanCluster(level, adj);
                if (scan.primaryTerminalPos != null) {
                    if (boundTerminal == null || !boundTerminal.equals(scan.primaryTerminalPos)) {
                        bindToTerminal(scan.primaryTerminalPos);
                    }
                    return;
                }
            }
        }
    }

    public void serverTick() {
        if (isRemoved() || level == null || level.isClientSide) {
            return;
        }
        tickCounter++;
        if (tickCounter < 10) {
            return;
        }
        tickCounter = 0;

        // 若尚未绑定（或原绑定的终端已拆除），尝试自动吸附相邻机柜主机
        if (boundTerminal == null
                || (level.isLoaded(boundTerminal) && !(level.getBlockEntity(boundTerminal) instanceof ControlTerminalBlockEntity))) {
            tryAutoLinkAdjacentRack();
        }

        boolean nextOnline = false;
        int nextDiscovered = 0;
        if (boundTerminal != null && level.isLoaded(boundTerminal)
                && level.getBlockEntity(boundTerminal) instanceof ControlTerminalBlockEntity terminal) {
            ControlTerminalBlockEntity primary = terminal.resolvePrimaryTerminal();
            WirelessNetworkManager.registerHub(level, primary.getBlockPos(), worldPosition);
            nextOnline = primary.getComputerState() == ComputerState.RUNNING;
            List<WirelessNetworkManager.NetworkDeviceInfo> devices =
                    WirelessNetworkManager.getDevicesForTerminal(level, primary.getBlockPos());
            nextDiscovered = devices.size();
        }

        boolean changed = (nextOnline != hubOnline) || (nextDiscovered != discoveredCount);
        this.hubOnline = nextOnline;
        this.discoveredCount = nextDiscovered;

        BlockState state = level.getBlockState(worldPosition);
        if (state.is(getBlockState().getBlock()) && state.hasProperty(RadioHubBlock.ACTIVE)
                && state.getValue(RadioHubBlock.ACTIVE) != nextOnline) {
            level.setBlock(worldPosition, state.setValue(RadioHubBlock.ACTIVE, nextOnline), Block.UPDATE_CLIENTS);
        }
        if (changed) {
            setChanged();
            syncToClients();
        }
    }

    public void reportStatusToPlayer(Player player) {
        if (player == null) return;
        int range = Config.SPEC.isLoaded() ? Config.RADIO_HUB_RANGE.get() : 96;
        if (boundTerminal == null) {
            player.displayClientMessage(Component.translatable("message.create_electronic_revolution.radio_hub.unbound"), true);
        } else {
            player.displayClientMessage(Component.translatable(
                    hubOnline ? "message.create_electronic_revolution.radio_hub.online"
                            : "message.create_electronic_revolution.radio_hub.offline",
                    range, discoveredCount), true);
        }
    }

    @Override
    public void setRemoved() {
        if (level != null && !level.isClientSide && boundTerminal != null) {
            WirelessNetworkManager.unregisterHub(level, boundTerminal, worldPosition);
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
        int range = Config.SPEC.isLoaded() ? Config.RADIO_HUB_RANGE.get() : 96;
        tooltip.add(Component.literal("    ").append(
                Component.translatable("block.create_electronic_revolution.radio_hub")
                        .withStyle(ChatFormatting.GOLD)));
        if (boundTerminal == null) {
            tooltip.add(Component.literal("    ").append(
                    Component.translatable("gui.create_electronic_revolution.radio_hub.unbound")
                            .withStyle(ChatFormatting.RED)));
        } else {
            tooltip.add(Component.literal("    ").append(
                    Component.translatable("gui.create_electronic_revolution.wireless.bound_pos",
                                    boundTerminal.getX(), boundTerminal.getY(), boundTerminal.getZ())
                            .withStyle(ChatFormatting.GRAY)));
            tooltip.add(Component.literal("    ").append(
                    Component.translatable(hubOnline
                                    ? "gui.create_electronic_revolution.radio_hub.status_online"
                                    : "gui.create_electronic_revolution.radio_hub.status_offline",
                                    discoveredCount)
                            .withStyle(hubOnline ? ChatFormatting.GREEN : ChatFormatting.YELLOW)));
        }
        tooltip.add(Component.literal("    ").append(
                Component.translatable("gui.create_electronic_revolution.radio_hub.range", range)
                        .withStyle(ChatFormatting.AQUA)));
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (boundTerminal != null) {
            tag.putLong("BoundTerminal", boundTerminal.asLong());
        }
        tag.putBoolean("Online", hubOnline);
        tag.putInt("Discovered", discoveredCount);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        this.boundTerminal = tag.contains("BoundTerminal") ? BlockPos.of(tag.getLong("BoundTerminal")) : null;
        this.hubOnline = tag.getBoolean("Online");
        this.discoveredCount = tag.getInt("Discovered");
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
