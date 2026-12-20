package com.minecart.create_electronic_revolution.network.packet;

import com.minecart.create_electronic_revolution.client.audio.CustomAudioManager;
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
 * 服务端 -> 客户端：控制工业音响在客户端播放或停止音频。
 */
public class PlaySpeakerAudioPacket {

    private final BlockPos pos;
    private final String trackId;
    private final float volume;
    private final boolean loop;
    private final boolean play;

    public PlaySpeakerAudioPacket(BlockPos pos, String trackId, float volume, boolean loop, boolean play) {
        this.pos = pos;
        this.trackId = trackId == null ? "builtin:chime" : trackId;
        this.volume = volume;
        this.loop = loop;
        this.play = play;
    }

    public PlaySpeakerAudioPacket(FriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();
        this.trackId = buf.readUtf(128);
        this.volume = buf.readFloat();
        this.loop = buf.readBoolean();
        this.play = buf.readBoolean();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeUtf(trackId, 128);
        buf.writeFloat(volume);
        buf.writeBoolean(loop);
        buf.writeBoolean(play);
    }

    public void handle(Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
            if (play) {
                CustomAudioManager.playSpeakerTrack(pos, trackId, volume, loop);
            } else {
                CustomAudioManager.stopAt(pos);
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null) {
                BlockEntity be = mc.level.getBlockEntity(pos);
                if (be instanceof SpeakerBlockEntity speaker) {
                    speaker.triggerClientVisualPulse(play);
                }
            }
        }));
        ctx.setPacketHandled(true);
    }
}
