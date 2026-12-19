package com.minecart.create_electronic_revolution.init.blockentity.wireless;

import com.minecart.create_electronic_revolution.init.block.custom.wireless.AdvancedWirelessTerminalBlock;
import com.minecart.create_electronic_revolution.init.item.custom.NetworkConnectorItem;
import com.minecart.create_electronic_revolution.wireless.WirelessNetworkManager;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.computer.graph.SimpleChannelBus;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.simibubi.create.Create;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.redstone.link.IRedstoneLinkable;
import com.simibubi.create.content.redstone.link.RedstoneLinkNetworkHandler;
import net.createmod.catnip.data.Couple;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 高级网络无线终端方块实体：
 * <ul>
 *   <li>模式 0：接收绑定频段输出红石信号（0~15）；</li>
 *   <li>模式 1：采集周围红石信号反向发射到绑定频段，供主机 {@code CHANNEL_IN} 读取；</li>
 *   <li>模式 2：将绑定频段直接桥接转发到机械动力无线红石网络（支持双物品频率）。</li>
 * </ul>
 */
public class AdvancedWirelessTerminalBlockEntity extends BlockEntity
        implements NetworkConnectorItem.IWirelessBindable, IHaveGoggleInformation, IRedstoneLinkable {

    public static final int MODE_RECEIVE_REDSTONE = 0;
    public static final int MODE_TRANSMIT_REDSTONE = 1;
    public static final int MODE_CREATE_BRIDGE = 2;

    private static final String[] PRESETS = {"基地.警报", "防线.开关", "产线.启停", "电力.调度"};

    @Nullable
    private BlockPos boundTerminal = null;
    private String frequency = PRESETS[0];
    private int mode = MODE_RECEIVE_REDSTONE;
    private String createItemA = "minecraft:redstone";
    private String createItemB = "";
    private int redstoneOutput = 0;
    private int createTransmitted = 0;
    private double liveSignalValue = 0.0;
    private boolean signalOnline = false;
    private int linkHops = -1;
    private boolean registeredInCreateLink = false;
    private int tickCounter = 0;
    private int blinkTicks = 0;
    private int heartbeatCounter = 0;

    public AdvancedWirelessTerminalBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ADVANCED_WIRELESS_TERMINAL.get(), pos, state);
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

    public int getMode() {
        return mode;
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

    public String getCreateItemA() {
        return createItemA;
    }

    public String getCreateItemB() {
        return createItemB;
    }

    public double getLiveSignalValue() {
        return liveSignalValue;
    }

    public void applyGuiConfig(String freq, int nextMode, String itemA, String itemB, @Nullable Player player) {
        unregisterCreateLink();
        if (freq != null && !freq.isBlank()) {
            this.frequency = freq.trim();
        }
        this.mode = Math.max(0, Math.min(2, nextMode));
        this.createItemA = itemA == null ? "" : itemA.trim();
        this.createItemB = itemB == null ? "" : itemB.trim();
        if (this.mode != MODE_RECEIVE_REDSTONE && this.redstoneOutput != 0) {
            this.redstoneOutput = 0;
            if (level != null && !level.isClientSide) {
                level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
            }
        }
        setChanged();
        syncToClients();
        if (player != null) {
            player.displayClientMessage(Component.translatable(
                    "gui.create_electronic_revolution.wireless.freq_set", this.frequency)
                    .withStyle(ChatFormatting.GOLD), true);
        }
    }

    public int getRedstoneOutput() {
        return mode == MODE_RECEIVE_REDSTONE ? redstoneOutput : 0;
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

    public void cycleMode(@Nullable Player player) {
        unregisterCreateLink();
        this.mode = (this.mode + 1) % 3;
        if (this.mode != MODE_RECEIVE_REDSTONE && this.redstoneOutput != 0) {
            this.redstoneOutput = 0;
            if (level != null && !level.isClientSide) {
                level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
            }
        }
        setChanged();
        syncToClients();
        if (player != null) {
            player.displayClientMessage(Component.translatable(modeTranslationKey(this.mode))
                    .withStyle(ChatFormatting.AQUA), true);
        }
    }

    public void setCreateLinkItem(int slot, ItemStack stack, @Nullable Player player) {
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        String id = key != null ? key.toString() : "";
        unregisterCreateLink();
        if (slot == 0) {
            this.createItemA = id;
        } else {
            this.createItemB = id;
        }
        setChanged();
        syncToClients();
        if (player != null) {
            player.displayClientMessage(Component.translatable(
                    "gui.create_electronic_revolution.wireless.create_slot_set", slot + 1, stack.getHoverName())
                    .withStyle(ChatFormatting.GOLD), true);
        }
    }

    public void serverTick() {
        if (isRemoved() || level == null || level.isClientSide) {
            return;
        }
        if (blinkTicks > 0) {
            blinkTicks--;
            if (blinkTicks == 0) {
                BlockState curSt = level.getBlockState(worldPosition);
                if (curSt.is(getBlockState().getBlock()) && curSt.hasProperty(AdvancedWirelessTerminalBlock.ACTIVE)
                        && curSt.getValue(AdvancedWirelessTerminalBlock.ACTIVE)) {
                    level.setBlock(worldPosition, curSt.setValue(AdvancedWirelessTerminalBlock.ACTIVE, false), Block.UPDATE_CLIENTS);
                }
            }
        }
        tickCounter++;
        if (tickCounter < 2) {
            return;
        }
        tickCounter = 0;

        int range = Config.SPEC.isLoaded() ? Config.WIRELESS_ADVANCED_RANGE.get() : 128;
        WirelessNetworkManager.LinkStatus status = boundTerminal != null
                ? WirelessNetworkManager.checkLink(level, boundTerminal, worldPosition, range)
                : WirelessNetworkManager.LinkStatus.UNBOUND;

        boolean online = status.terminalOnline() && status.inRange();
        int nextRedstone = 0;
        int nextCreate = 0;
        double nextLive = 0.0;

        if (online) {
            if (mode == MODE_RECEIVE_REDSTONE) {
                nextLive = SimpleChannelBus.read(level, frequency);
                if (Math.abs(nextLive) > 1e-4) {
                    nextRedstone = nextLive > 1.0 ? Math.min(15, (int) Math.round(nextLive)) : 1;
                }
            } else if (mode == MODE_TRANSMIT_REDSTONE) {
                int incoming = readIncomingRedstone();
                nextLive = incoming;
                SimpleChannelBus.write(level, frequency, incoming);
            } else if (mode == MODE_CREATE_BRIDGE) {
                nextLive = SimpleChannelBus.read(level, frequency);
                if (Math.abs(nextLive) > 1e-4) {
                    nextCreate = nextLive > 1.0 ? Math.min(15, (int) Math.round(nextLive)) : 15;
                }
            }
        }

        if (mode == MODE_CREATE_BRIDGE) {
            ensureCreateLinkRegistered();
            if (nextCreate != this.createTransmitted) {
                this.createTransmitted = nextCreate;
                Create.REDSTONE_LINK_NETWORK_HANDLER.updateNetworkOf(level, this);
            }
        } else {
            unregisterCreateLink();
            this.createTransmitted = 0;
        }

        boolean changed = (online != this.signalOnline) || (status.hops() != this.linkHops)
                || (nextRedstone != this.redstoneOutput) || (Math.abs(nextLive - this.liveSignalValue) > 1e-3);
        this.signalOnline = online;
        this.linkHops = status.hops();
        this.liveSignalValue = nextLive;

        if (nextRedstone != this.redstoneOutput) {
            this.redstoneOutput = nextRedstone;
            level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        }

        heartbeatCounter++;
        if (online && ((Math.abs(nextLive) > 1e-4 && heartbeatCounter % 5 == 0) || heartbeatCounter >= 15)) {
            if (heartbeatCounter >= 15) heartbeatCounter = 0;
            blinkTicks = 4;
        }
        BlockState state = level.getBlockState(worldPosition);
        boolean lit = blinkTicks > 0;
        if (state.is(getBlockState().getBlock()) && state.hasProperty(AdvancedWirelessTerminalBlock.ACTIVE)
                && state.getValue(AdvancedWirelessTerminalBlock.ACTIVE) != lit) {
            level.setBlock(worldPosition, state.setValue(AdvancedWirelessTerminalBlock.ACTIVE, lit), Block.UPDATE_CLIENTS);
        }
        WirelessNetworkManager.NetworkDeviceInfo _devInfo = new WirelessNetworkManager.NetworkDeviceInfo(
                            worldPosition, "advanced", "高级无线终端", frequency, mode != MODE_TRANSMIT_REDSTONE, online, status.hops(), nextLive);
        WirelessNetworkManager.registerLoadedDevice(level, _devInfo);
        if (boundTerminal != null) {
            WirelessNetworkManager.registerDevice(level, boundTerminal, _devInfo);
        }

        if (changed) {
            setChanged();
            syncToClients();
        }
    }

    private int readIncomingRedstone() {
        if (level == null) {
            return 0;
        }
        int max = 0;
        for (Direction dir : Direction.values()) {
            BlockPos nPos = worldPosition.relative(dir);
            if (level.isLoaded(nPos)) {
                int s = level.getSignal(nPos, dir);
                if (s > max) {
                    max = s;
                }
            }
        }
        return max;
    }

    private void ensureCreateLinkRegistered() {
        if (level != null && !level.isClientSide && !registeredInCreateLink) {
            Create.REDSTONE_LINK_NETWORK_HANDLER.addToNetwork(level, this);
            registeredInCreateLink = true;
        }
    }

    private void unregisterCreateLink() {
        if (level != null && !level.isClientSide && registeredInCreateLink) {
            this.createTransmitted = 0;
            Create.REDSTONE_LINK_NETWORK_HANDLER.updateNetworkOf(level, this);
            Create.REDSTONE_LINK_NETWORK_HANDLER.removeFromNetwork(level, this);
            registeredInCreateLink = false;
        }
    }

    @Override
    public void setRemoved() {
        if (level != null && !level.isClientSide && boundTerminal != null) {
            WirelessNetworkManager.unregisterDevice(level, boundTerminal, worldPosition);
        }
        unregisterCreateLink();
        if (level != null && !level.isClientSide) {
            WirelessNetworkManager.unregisterLoadedDevice(level, worldPosition);
        }
        super.setRemoved();
    }

    // ===== IRedstoneLinkable (机械动力无线红石桥接) =====

    @Override
    public int getTransmittedStrength() {
        return createTransmitted;
    }

    @Override
    public void setReceivedStrength(int power) {
    }

    @Override
    public boolean isListening() {
        return false;
    }

    @Override
    public boolean isAlive() {
        return !isRemoved() && level != null && mode == MODE_CREATE_BRIDGE;
    }

    @Override
    public Couple<RedstoneLinkNetworkHandler.Frequency> getNetworkKey() {
        return Couple.create(resolveFrequency(createItemA), resolveFrequency(createItemB));
    }

    @Override
    public BlockPos getLocation() {
        return worldPosition;
    }

    private static RedstoneLinkNetworkHandler.Frequency resolveFrequency(String itemId) {
        if (itemId == null || itemId.isBlank()) {
            return RedstoneLinkNetworkHandler.Frequency.EMPTY;
        }
        ResourceLocation rl = ResourceLocation.tryParse(itemId.trim());
        if (rl == null) {
            return RedstoneLinkNetworkHandler.Frequency.EMPTY;
        }
        Item item = ForgeRegistries.ITEMS.getValue(rl);
        if (item == null || item == Items.AIR) {
            return RedstoneLinkNetworkHandler.Frequency.EMPTY;
        }
        return RedstoneLinkNetworkHandler.Frequency.of(new ItemStack(item));
    }

    private static String modeTranslationKey(int m) {
        return switch (m) {
            case MODE_TRANSMIT_REDSTONE -> "gui.create_electronic_revolution.wireless.mode_tx";
            case MODE_CREATE_BRIDGE -> "gui.create_electronic_revolution.wireless.mode_create";
            default -> "gui.create_electronic_revolution.wireless.mode_rx";
        };
    }

    private void syncToClients() {
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        int range = Config.SPEC.isLoaded() ? Config.WIRELESS_ADVANCED_RANGE.get() : 128;
        tooltip.add(Component.literal("    ").append(
                Component.translatable("block.create_electronic_revolution.advanced_wireless_terminal")
                        .withStyle(ChatFormatting.GOLD)));
        tooltip.add(Component.literal("    ").append(
                Component.translatable(modeTranslationKey(mode)).withStyle(ChatFormatting.YELLOW)));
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
                Component.translatable("gui.create_electronic_revolution.wireless.live_val",
                        String.format("%.1f", liveSignalValue), range)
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
        tag.putInt("Mode", mode);
        tag.putString("CreateItemA", createItemA);
        tag.putString("CreateItemB", createItemB);
        tag.putInt("RedstoneOut", redstoneOutput);
        tag.putDouble("LiveVal", liveSignalValue);
        tag.putBoolean("Online", signalOnline);
        tag.putInt("Hops", linkHops);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        this.boundTerminal = tag.contains("BoundTerminal") ? BlockPos.of(tag.getLong("BoundTerminal")) : null;
        this.frequency = tag.contains("Frequency") ? tag.getString("Frequency") : PRESETS[0];
        this.mode = tag.getInt("Mode");
        this.createItemA = tag.contains("CreateItemA") ? tag.getString("CreateItemA") : "minecraft:redstone";
        this.createItemB = tag.getString("CreateItemB");
        this.redstoneOutput = tag.getInt("RedstoneOut");
        this.liveSignalValue = tag.getDouble("LiveVal");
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
