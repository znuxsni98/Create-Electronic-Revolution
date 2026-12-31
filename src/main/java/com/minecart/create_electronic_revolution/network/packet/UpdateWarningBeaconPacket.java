package com.minecart.create_electronic_revolution.network.packet;

import com.minecart.create_electronic_revolution.init.blockentity.frontend.WarningBeaconBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 客户端 -> 服务端：保存旋转警报灯（预制设施警报）配置与伴随警报声。
 */
public class UpdateWarningBeaconPacket {

    private final BlockPos pos;
    private final String channel;
    private final double threshold;
    private final int presetIndex;
    private final int colorIndex;
    private final float spinSpeed;
    private final boolean strobe;
    private final boolean forceOn;
    private final int soundMode;
    private final float soundVolume;

    public UpdateWarningBeaconPacket(BlockPos pos, String channel, double threshold, int presetIndex,
                                     int colorIndex, float spinSpeed, boolean strobe, boolean forceOn,
                                     int soundMode, float soundVolume) {
        this.pos = pos;
        this.channel = channel == null ? "" : channel;
        this.threshold = threshold;
        this.presetIndex = presetIndex;
        this.colorIndex = colorIndex;
        this.spinSpeed = spinSpeed;
        this.strobe = strobe;
        this.forceOn = forceOn;
        this.soundMode = soundMode;
        this.soundVolume = soundVolume;
    }

    public UpdateWarningBeaconPacket(FriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();
        this.channel = buf.readUtf(64);
        this.threshold = buf.readDouble();
        this.presetIndex = buf.readVarInt();
        this.colorIndex = buf.readVarInt();
        this.spinSpeed = buf.readFloat();
        this.strobe = buf.readBoolean();
        this.forceOn = buf.readBoolean();
        this.soundMode = buf.readVarInt();
        this.soundVolume = buf.readFloat();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeUtf(channel, 64);
        buf.writeDouble(threshold);
        buf.writeVarInt(presetIndex);
        buf.writeVarInt(colorIndex);
        buf.writeFloat(spinSpeed);
        buf.writeBoolean(strobe);
        buf.writeBoolean(forceOn);
        buf.writeVarInt(soundMode);
        buf.writeFloat(soundVolume);
    }

    public void handle(Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null) return;
            if (!player.level().isLoaded(pos)) return;
            if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 100.0) return;
            BlockEntity be = player.level().getBlockEntity(pos);
            if (be instanceof WarningBeaconBlockEntity beacon) {
                beacon.applyConfig(channel, threshold, presetIndex, colorIndex,
                        spinSpeed, strobe, forceOn, soundMode, soundVolume);
            }
        });
        ctx.setPacketHandled(true);
    }
}
