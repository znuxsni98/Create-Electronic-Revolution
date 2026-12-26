package com.minecart.create_electronic_revolution.network.packet;

import com.minecart.create_electronic_revolution.client.audio.CustomAudioManager;
import com.minecart.create_electronic_revolution.client.render.SpeakerBroadcastHud;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.SpeakerBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 服务端 -> 客户端：控制工业音响按设定范围播放/停止音频，并可选在范围内显示顶部广播横幅。
 */
public class PlaySpeakerAudioPacket {

    private final BlockPos pos;
    private final String trackId;
    private final float volume;
    private final boolean loop;
    private final boolean play;
    private final float range;
    private final String topBannerText;

    public PlaySpeakerAudioPacket(BlockPos pos, String trackId, float volume,
                                  boolean loop, boolean play, float range, String topBannerText) {
        this.pos = pos;
        this.trackId = trackId == null ? "builtin:chime" : trackId;
        this.volume = volume;
        this.loop = loop;
        this.play = play;
        this.range = Math.max(8.0F, Math.min(128.0F, range));
        this.topBannerText = topBannerText == null ? "" : topBannerText;
    }

    public PlaySpeakerAudioPacket(FriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();
        this.trackId = buf.readUtf(512);
        this.volume = buf.readFloat();
        this.loop = buf.readBoolean();
        this.play = buf.readBoolean();
        this.range = buf.readFloat();
        this.topBannerText = buf.readUtf(128);
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeUtf(trackId, 512);
        buf.writeFloat(volume);
        buf.writeBoolean(loop);
        buf.writeBoolean(play);
        buf.writeFloat(range);
        buf.writeUtf(topBannerText, 128);
    }

    public void handle(Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
            Minecraft mc = Minecraft.getInstance();
            if (play) {
                if (mc == null || mc.level == null || mc.player == null || mc.isPaused()) {
                    return;
                }
                if (pos.equals(BlockPos.ZERO) && trackId.startsWith("cassie:")) {
                    String script = trackId.substring(7);
                    CustomAudioManager.playCassieBroadcast(null, script, volume, range);
                    String sub = com.minecart.create_electronic_revolution.client.audio.CassieVoiceEngine.extractSubtitle(script);
                    if (!sub.isEmpty()) {
                        SpeakerBroadcastHud.showTopBanner("[语音广播] " + sub, 5200L);
                    }
                } else {
                    CustomAudioManager.playSpeakerTrack(pos, trackId, volume, loop, range);
                }
                if (!topBannerText.isEmpty() && mc.player != null) {
                    double distSq = mc.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                    if (distSq <= (double) range * range) {
                        SpeakerBroadcastHud.showTopBanner(topBannerText, 4500L);
                    }
                }
            } else {
                CustomAudioManager.stopAt(pos);
            }
            if (mc != null && mc.level != null) {
                BlockEntity be = mc.level.getBlockEntity(pos);
                if (be instanceof SpeakerBlockEntity speaker) {
                    speaker.triggerClientVisualPulse(play);
                }
            }
        }));
        ctx.setPacketHandled(true);
    }
}
