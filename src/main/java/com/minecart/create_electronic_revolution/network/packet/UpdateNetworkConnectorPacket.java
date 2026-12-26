package com.minecart.create_electronic_revolution.network.packet;

import com.minecart.create_electronic_revolution.init.blockentity.wireless.NetworkConnectorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 客户端在网络连接器 GUI 点击「确认保存」后发送到服务端的配置同步包。
 */
public class UpdateNetworkConnectorPacket {

    private final BlockPos pos;
    private final int mode;
    private final String frequency;
    private final String customLabel;
    private final int targetLine;
    private final int refreshInterval;

    public UpdateNetworkConnectorPacket(BlockPos pos, int mode, String frequency, String customLabel,
                                        int targetLine, int refreshInterval) {
        this.pos = pos;
        this.mode = mode;
        this.frequency = frequency == null ? "" : frequency;
        this.customLabel = customLabel == null ? "" : customLabel;
        this.targetLine = targetLine;
        this.refreshInterval = refreshInterval;
    }

    public UpdateNetworkConnectorPacket(FriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();
        this.mode = buf.readVarInt();
        this.frequency = buf.readUtf(64);
        this.customLabel = buf.readUtf(64);
        this.targetLine = buf.readVarInt();
        this.refreshInterval = buf.readVarInt();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeVarInt(mode);
        buf.writeUtf(frequency, 64);
        buf.writeUtf(customLabel, 64);
        buf.writeVarInt(targetLine);
        buf.writeVarInt(refreshInterval);
    }

    public boolean handle(Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null || !player.level().isLoaded(pos)) {
                return;
            }
            if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64.0) {
                return;
            }
            BlockEntity be = player.level().getBlockEntity(pos);
            if (be instanceof NetworkConnectorBlockEntity connector) {
                connector.applyGuiConfig(mode, frequency, customLabel, targetLine, refreshInterval, player);
            }
        });
        ctx.setPacketHandled(true);
        return true;
    }
}
