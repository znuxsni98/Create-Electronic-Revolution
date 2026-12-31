package com.minecart.create_electronic_revolution.network.packet;

import com.minecart.create_electronic_revolution.init.blockentity.frontend.MicrophoneBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 客户端 -> 服务端：保存工业麦克风配置（消息频道、发送者频道、拾音范围、是否附带 UUID）。
 */
public class UpdateMicrophonePacket {

    private final BlockPos pos;
    private final String channelName;
    private final String senderChannel;
    private final int range;
    private final boolean includeUuid;

    public UpdateMicrophonePacket(BlockPos pos, String channelName, String senderChannel, int range, boolean includeUuid) {
        this.pos = pos;
        this.channelName = channelName == null ? "" : channelName;
        this.senderChannel = senderChannel == null ? "" : senderChannel;
        this.range = range;
        this.includeUuid = includeUuid;
    }

    public UpdateMicrophonePacket(FriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();
        this.channelName = buf.readUtf(64);
        this.senderChannel = buf.readUtf(64);
        this.range = buf.readInt();
        this.includeUuid = buf.readBoolean();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeUtf(channelName, 64);
        buf.writeUtf(senderChannel, 64);
        buf.writeInt(range);
        buf.writeBoolean(includeUuid);
    }

    public void handle(Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null || player.level() == null) return;
            if (!player.level().isLoaded(pos)) return;
            if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64.0) return;
            if (player.level().getBlockEntity(pos) instanceof MicrophoneBlockEntity mic) {
                mic.applyConfig(channelName, senderChannel, range, includeUuid);
            }
        });
        ctx.setPacketHandled(true);
    }
}
