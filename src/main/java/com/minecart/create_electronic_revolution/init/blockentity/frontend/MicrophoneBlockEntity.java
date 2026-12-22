package com.minecart.create_electronic_revolution.init.blockentity.frontend;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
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
public class MicrophoneBlockEntity extends BlockEntity implements IHaveGoggleInformation {

    private static final Set<MicrophoneBlockEntity> ACTIVE_MICS = ConcurrentHashMap.newKeySet();

    private String channelName = "chat_msg";
    private String senderChannel = "chat_sender";
    private int range = 32;
    private boolean includeUuid = false;
    private String lastSender = "";
    private String lastMessage = "";

    public MicrophoneBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MICROPHONE.get(), pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide) {
            ACTIVE_MICS.add(this);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        ACTIVE_MICS.remove(this);
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        ACTIVE_MICS.remove(this);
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
