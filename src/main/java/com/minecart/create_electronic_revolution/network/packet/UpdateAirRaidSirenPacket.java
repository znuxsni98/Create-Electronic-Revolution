package com.minecart.create_electronic_revolution.network.packet;

import com.minecart.create_electronic_revolution.init.blockentity.frontend.AirRaidSirenBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 客户端 -> 服务端：更新旋转防空警报器的警报声类型、音量与静音状态。
 */
public class UpdateAirRaidSirenPacket {

    private final BlockPos pos;
    private final int sirenMode;
    private final float volume;
    private final boolean muted;

    public UpdateAirRaidSirenPacket(BlockPos pos, int sirenMode, float volume, boolean muted) {
        this.pos = pos;
        this.sirenMode = sirenMode;
        this.volume = volume;
        this.muted = muted;
    }

    public UpdateAirRaidSirenPacket(FriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();
        this.sirenMode = buf.readInt();
        this.volume = buf.readFloat();
        this.muted = buf.readBoolean();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeInt(sirenMode);
        buf.writeFloat(volume);
        buf.writeBoolean(muted);
    }

    public void handle(Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null) return;
            if (!player.level().isLoaded(pos)) return;
            if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 100.0) return;
            BlockEntity be = player.level().getBlockEntity(pos);
            if (be instanceof AirRaidSirenBlockEntity siren) {
                siren.applyConfig(sirenMode, volume, muted);
            }
        });
        ctx.setPacketHandled(true);
    }
}
