package com.minecart.create_electronic_revolution.network.packet;

import com.minecart.create_electronic_revolution.init.blockentity.frontend.SpeakerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 客户端 -> 服务端：保存工业音响配置（含传播范围）或触发广播测试播放。
 */
public class UpdateSpeakerPacket {

    private final BlockPos pos;
    private final String channel;
    private final String trackId;
    private final float volume;
    private final boolean loop;
    private final double threshold;
    private final int range;
    private final boolean testPlay;

    public UpdateSpeakerPacket(BlockPos pos, String channel, String trackId, float volume,
                               boolean loop, double threshold, int range, boolean testPlay) {
        this.pos = pos;
        this.channel = channel == null ? "" : channel;
        this.trackId = trackId == null ? "builtin:chime" : trackId;
        this.volume = volume;
        this.loop = loop;
        this.threshold = threshold;
        this.range = Math.max(8, Math.min(128, range));
        this.testPlay = testPlay;
    }

    public UpdateSpeakerPacket(FriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();
        this.channel = buf.readUtf(64);
        this.trackId = buf.readUtf(128);
        this.volume = buf.readFloat();
        this.loop = buf.readBoolean();
        this.threshold = buf.readDouble();
        this.range = buf.readVarInt();
        this.testPlay = buf.readBoolean();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeUtf(channel, 64);
        buf.writeUtf(trackId, 128);
        buf.writeFloat(volume);
        buf.writeBoolean(loop);
        buf.writeDouble(threshold);
        buf.writeVarInt(range);
        buf.writeBoolean(testPlay);
    }

    public void handle(Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null) return;
            if (!player.level().isLoaded(pos)) return;
            if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 100.0) return;
            BlockEntity be = player.level().getBlockEntity(pos);
            if (be instanceof SpeakerBlockEntity speaker) {
                speaker.applyConfig(channel, trackId, volume, loop, threshold, range);
                if (testPlay) {
                    speaker.broadcastPlayTest();
                }
            }
        });
        ctx.setPacketHandled(true);
    }
}
