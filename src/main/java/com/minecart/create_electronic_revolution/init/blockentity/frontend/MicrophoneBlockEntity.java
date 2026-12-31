package com.minecart.create_electronic_revolution.init.blockentity.frontend;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.minecart.create_electronic_revolution.computer.graph.SimpleChannelBus;
import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.minecart.create_electronic_revolution.init.item.custom.NetworkConnectorItem;
import com.minecart.create_electronic_revolution.wireless.CableNetworkManager;
import com.minecart.create_electronic_revolution.wireless.WirelessNetworkManager;
import net.minecraft.world.level.Level;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 工业麦克风方块实体：
 * 监听服务端玩家聊天事件，在拾音半径内将聊天文本、发送者名称及可选 UUID 推送到计算机频道总线。
 */
@Mod.EventBusSubscriber(modid = CreateElectronicRevolution.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class MicrophoneBlockEntity extends BlockEntity implements IHaveGoggleInformation, NetworkConnectorItem.IWirelessBindable {

    private static final Set<MicrophoneBlockEntity> ACTIVE_MICS = ConcurrentHashMap.newKeySet();

    public static void clearAll() {
        ACTIVE_MICS.clear();
    }

    private String channelName = "chat_msg";
    private String senderChannel = "chat_sender";
    private int range = 32;
    private boolean includeUuid = false;
    private String lastSender = "";
    private String lastMessage = "";
    @Nullable
    private BlockPos boundTerminal = null;
    private long wiredRefreshTick = -1000L;
    private boolean signalOnline = true;
    private int lastHops = 0;
    private int netTickCounter = 0;

    public MicrophoneBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MICROPHONE.get(), pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide) {
            ACTIVE_MICS.add(this);
            syncMicNetworkNow(level, worldPosition);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        ACTIVE_MICS.remove(this);
        if (level != null && !level.isClientSide) {
            WirelessNetworkManager.unregisterLoadedDevice(level, worldPosition);
            if (boundTerminal != null) {
                WirelessNetworkManager.unregisterDevice(level, boundTerminal, worldPosition);
            }
        }
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        ACTIVE_MICS.remove(this);
        if (level != null && !level.isClientSide) {
            WirelessNetworkManager.unregisterLoadedDevice(level, worldPosition);
            if (boundTerminal != null) {
                WirelessNetworkManager.unregisterDevice(level, boundTerminal, worldPosition);
            }
        }
    }

    @Override
    public void bindToTerminal(BlockPos terminalPos) {
        if (level != null && !level.isClientSide && this.boundTerminal != null && !this.boundTerminal.equals(terminalPos)) {
            WirelessNetworkManager.unregisterDevice(level, this.boundTerminal, worldPosition);
        }
        this.boundTerminal = terminalPos != null ? terminalPos.immutable() : null;
        setChanged();
        if (level != null && !level.isClientSide) {
            syncMicNetworkNow(level, worldPosition);
            syncToTrackingClients();
        }
    }

    @Nullable
    public BlockPos getBoundTerminal() {
        return boundTerminal;
    }

    public boolean isWiredLinked() {
        return level != null && boundTerminal != null && (level.getGameTime() - wiredRefreshTick) <= 45L;
    }

    public void serverTick(Level level, BlockPos pos, BlockState state) {
        if (level == null || level.isClientSide || isRemoved()) return;
        netTickCounter++;
        if (netTickCounter >= 20) {
            netTickCounter = 0;
            syncMicNetworkNow(level, pos);
        }
    }

    public void syncMicNetworkNow(Level level, BlockPos pos) {
        if (level == null || level.isClientSide) return;
        if (boundTerminal == null || !isWiredLinked()) {
            BlockPos found = CableNetworkManager.findTerminalViaCableOrNeighbor(level, pos);
            if (found != null) {
                if (this.boundTerminal != null && !this.boundTerminal.equals(found)) {
                    WirelessNetworkManager.unregisterDevice(level, this.boundTerminal, pos);
                }
                this.boundTerminal = found.immutable();
                this.wiredRefreshTick = level.getGameTime();
                setChanged();
            }
        }
        boolean wired = isWiredLinked();
        boolean online = true;
        int hops = 0;
        if (boundTerminal != null && !wired) {
            int r = Config.SPEC.isLoaded() ? Config.WIRELESS_TERMINAL_RANGE.get() : 64;
            WirelessNetworkManager.LinkStatus st = WirelessNetworkManager.checkLink(level, boundTerminal, pos, r);
            online = st.terminalOnline() && st.inRange();
            hops = st.hops();
        }
        this.signalOnline = online || wired;
        this.lastHops = wired ? 0 : hops;

        String ch = (channelName == null || channelName.isBlank()) ? "chat_msg" : channelName.trim();
        String lbl = "工业麦克风 [" + ch + "]";
        String key = "mic:" + pos.getX() + "," + pos.getY() + "," + pos.getZ();
        WirelessNetworkManager.NetworkDeviceInfo loadedInfo = new WirelessNetworkManager.NetworkDeviceInfo(
                pos, "microphone", lbl, ch, false, this.signalOnline, this.lastHops,
                lastMessage.isEmpty() ? 0.0 : 1.0, boundTerminal != null, "", key);
        WirelessNetworkManager.registerLoadedDevice(level, loadedInfo);
        if (boundTerminal != null) {
            WirelessNetworkManager.registerDevice(level, boundTerminal, loadedInfo);
        }
    }

    public String getChannelName() { return channelName; }
    public String getSenderChannel() { return senderChannel; }
    public int getRange() { return range; }
    public boolean isIncludeUuid() { return includeUuid; }
    public String getLastSender() { return lastSender; }
    public String getLastMessage() { return lastMessage; }

    public void applyConfig(String channel, String senderCh, int range, boolean includeUuid) {
        this.channelName = (channel == null || channel.isBlank()) ? "chat_msg" : channel.trim();
        this.senderChannel = senderCh == null ? "" : senderCh.trim();
        this.range = Math.max(4, Math.min(128, range));
        this.includeUuid = includeUuid;
        setChanged();
        if (level != null && !level.isClientSide) {
            syncMicNetworkNow(level, worldPosition);
        }
        syncToTrackingClients();
    }

    @SubscribeEvent
    public static void onServerChat(ServerChatEvent event) {
        ServerPlayer player = event.getPlayer();
        if (player == null || !(player.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        String rawMsg = event.getRawText();
        String senderName = player.getName().getString();
        String senderUuid = player.getStringUUID();

        for (MicrophoneBlockEntity mic : ACTIVE_MICS) {
            if (mic.isRemoved() || mic.level != serverLevel) {
                continue;
            }
            double distSq = player.distanceToSqr(
                    mic.worldPosition.getX() + 0.5,
                    mic.worldPosition.getY() + 0.5,
                    mic.worldPosition.getZ() + 0.5
            );
            if (distSq <= (double) mic.range * mic.range) {
                mic.handleCapturedChat(serverLevel, senderName, senderUuid, rawMsg);
            }
        }
    }

    private void handleCapturedChat(ServerLevel serverLevel, String senderName, String senderUuid, String rawMsg) {
        String senderTag = includeUuid ? (senderName + "|" + senderUuid) : senderName;
        String formatted = "[" + senderTag + "] " + rawMsg;
        this.lastSender = senderTag;
        this.lastMessage = rawMsg;

        if (!channelName.isBlank()) {
            SimpleChannelBus.writeText(serverLevel, channelName, formatted);
            SimpleChannelBus.write(serverLevel, channelName, 1.0);
        }
        if (!senderChannel.isBlank()) {
            SimpleChannelBus.writeText(serverLevel, senderChannel, senderTag);
        }
        setChanged();
        syncToTrackingClients();
    }

    private void syncToTrackingClients() {
        if (level instanceof ServerLevel serverLevel) {
            Packet<ClientGamePacketListener> packet = getUpdatePacket();
            if (packet != null) {
                serverLevel.getChunkSource().chunkMap
                        .getPlayers(new ChunkPos(worldPosition), false)
                        .forEach(p -> p.connection.send(packet));
            }
        }
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(
                Component.literal("工业麦克风").withStyle(ChatFormatting.GOLD)));
        tooltip.add(Component.literal("    消息频道: " + channelName
                + (senderChannel.isBlank() ? "" : " | 发送者频道: " + senderChannel))
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.literal("    拾音范围: " + range + " 格 | 附带 UUID: " + (includeUuid ? "是" : "否"))
                .withStyle(ChatFormatting.GRAY));
        if (!lastMessage.isEmpty()) {
            String preview = lastMessage.length() > 24 ? lastMessage.substring(0, 24) + "..." : lastMessage;
            tooltip.add(Component.literal("    最近拾取: [" + lastSender + "] " + preview)
                    .withStyle(ChatFormatting.GREEN));
        }
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putString("Channel", channelName);
        tag.putString("SenderChannel", senderChannel);
        tag.putInt("Range", range);
        tag.putBoolean("IncludeUuid", includeUuid);
        if (boundTerminal != null) {
            tag.putLong("BoundTerminal", boundTerminal.asLong());
        }
        tag.putString("LastSender", lastSender);
        tag.putString("LastMessage", lastMessage);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("Channel")) this.channelName = tag.getString("Channel");
        if (tag.contains("SenderChannel")) this.senderChannel = tag.getString("SenderChannel");
        if (tag.contains("Range")) this.range = Math.max(4, Math.min(128, tag.getInt("Range")));
        this.includeUuid = tag.getBoolean("IncludeUuid");
        this.boundTerminal = tag.contains("BoundTerminal") ? BlockPos.of(tag.getLong("BoundTerminal")) : null;
        this.lastSender = tag.getString("LastSender");
        this.lastMessage = tag.getString("LastMessage");
    }

    @Override
    public CompoundTag getUpdateTag() { return saveWithoutMetadata(); }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
