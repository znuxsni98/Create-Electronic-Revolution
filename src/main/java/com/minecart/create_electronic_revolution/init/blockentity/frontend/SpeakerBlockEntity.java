package com.minecart.create_electronic_revolution.init.blockentity.frontend;

import com.minecart.create_electronic_revolution.client.audio.CustomAudioManager;
import com.minecart.create_electronic_revolution.computer.graph.SimpleChannelBus;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.minecart.create_electronic_revolution.network.ModMessages;
import com.minecart.create_electronic_revolution.network.packet.PlaySpeakerAudioPacket;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 工业音响方块实体：
 * 监听指定计算机频道（或红石信号），触发时向客户端广播播放内置提示音或玩家导入的 .wav 音频。
 */
public class SpeakerBlockEntity extends BlockEntity implements IHaveGoggleInformation {

    private String channel = "alarm";
    private String trackId = "builtin:chime";
    private float volume = 0.85F;
    private boolean loop = false;
    private double threshold = 0.5;
    private boolean activePlaying = false;
    private boolean lastTriggered = false;
    private int tickCounter = 0;

    // 客户端 3D 振膜脉冲动画计时
    private int clientPulseTicks = 0;

    public SpeakerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SPEAKER.get(), pos, state);
    }

    public String getChannel() {
        return channel;
    }

    public String getTrackId() {
        return trackId;
    }

    public float getVolume() {
        return volume;
    }

    public boolean isLoop() {
        return loop;
    }

    public double getThreshold() {
        return threshold;
    }

    public boolean isActivePlaying() {
        return activePlaying;
    }

    public int getClientPulseTicks() {
        return clientPulseTicks;
    }

    public void triggerClientVisualPulse(boolean playing) {
        this.activePlaying = playing;
        this.clientPulseTicks = playing ? 24 : 0;
    }

    public void applyConfig(String channel, String trackId, float volume, boolean loop, double threshold) {
        this.channel = channel == null ? "" : channel.trim();
        this.trackId = (trackId == null || trackId.trim().isEmpty()) ? "builtin:chime" : trackId.trim();
        this.volume = Math.max(0.05F, Math.min(1.5F, volume));
        this.loop = loop;
        this.threshold = threshold;
        setChanged();
        syncToClient();
    }

    public void broadcastPlayTest() {
        if (level instanceof ServerLevel) {
            ModMessages.sendToAll(new PlaySpeakerAudioPacket(worldPosition, trackId, volume, false, true));
        }
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, SpeakerBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        be.tickCounter++;
        if (be.tickCounter % 4 != 0) return;

        double val = be.channel.isEmpty() ? 0.0 : SimpleChannelBus.read(serverLevel, be.channel);
        boolean redstone = level.hasNeighborSignal(pos);
        boolean triggered = redstone || (val >= be.threshold);

        if (triggered) {
            if (be.loop) {
                if (!be.activePlaying || be.tickCounter % 40 == 0) {
                    be.activePlaying = true;
                    ModMessages.sendToAll(new PlaySpeakerAudioPacket(pos, be.trackId, be.volume, true, true));
                    be.syncToClient();
                }
            } else if (!be.lastTriggered) {
                be.activePlaying = true;
                ModMessages.sendToAll(new PlaySpeakerAudioPacket(pos, be.trackId, be.volume, false, true));
                be.syncToClient();
            }
        } else {
            if (be.activePlaying) {
                be.activePlaying = false;
                if (be.loop) {
                    ModMessages.sendToAll(new PlaySpeakerAudioPacket(pos, be.trackId, be.volume, false, false));
                }
                be.syncToClient();
            }
        }
        be.lastTriggered = triggered;
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, SpeakerBlockEntity be) {
        if (be.clientPulseTicks > 0) {
            be.clientPulseTicks--;
        }
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> CustomAudioManager.tickAttenuation(pos));
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && level.isClientSide) {
            BlockPos pos = worldPosition.immutable();
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> CustomAudioManager.stopAt(pos));
        }
    }

    public void notifyBrokenOnServer() {
        if (level instanceof ServerLevel) {
            ModMessages.sendToAll(new PlaySpeakerAudioPacket(worldPosition, trackId, volume, false, false));
        }
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    工业音响").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.literal("    触发频道: " + (channel.isEmpty() ? "仅红石触发" : channel))
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.literal("    音频: " + trackId + " | 音量 " + Math.round(volume * 100) + "%")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("    模式: " + (loop ? "循环播放" : "上升沿单次")
                        + (activePlaying ? " [播放中]" : " [待机]"))
                .withStyle(activePlaying ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY));
        return true;
    }

    public void syncToClient() {
        if (level instanceof ServerLevel serverLevel) {
            ClientboundBlockEntityDataPacket pkt = ClientboundBlockEntityDataPacket.create(this);
            serverLevel.getChunkSource().chunkMap.getPlayers(new ChunkPos(worldPosition), false)
                    .forEach(player -> player.connection.send(pkt));
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putString("Channel", channel);
        tag.putString("TrackId", trackId);
        tag.putFloat("Volume", volume);
        tag.putBoolean("Loop", loop);
        tag.putDouble("Threshold", threshold);
        tag.putBoolean("ActivePlaying", activePlaying);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("Channel")) channel = tag.getString("Channel");
        if (tag.contains("TrackId")) trackId = tag.getString("TrackId");
        if (tag.contains("Volume")) volume = tag.getFloat("Volume");
        if (tag.contains("Loop")) loop = tag.getBoolean("Loop");
        if (tag.contains("Threshold")) threshold = tag.getDouble("Threshold");
        activePlaying = tag.getBoolean("ActivePlaying");
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = super.getUpdateTag();
        saveAdditional(tag);
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
