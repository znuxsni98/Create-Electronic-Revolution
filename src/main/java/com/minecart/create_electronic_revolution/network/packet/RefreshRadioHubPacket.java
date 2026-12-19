package com.minecart.create_electronic_revolution.network.packet;

import com.minecart.create_electronic_revolution.init.blockentity.wireless.RadioHubBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 客户端在电波中枢 GUI 点击「刷新」按钮时发送给服务端，触发立即重新吸附机柜并扫描网络设备。
 */
public class RefreshRadioHubPacket {

    private final BlockPos pos;

    public RefreshRadioHubPacket(BlockPos pos) {
        this.pos = pos;
    }

    public RefreshRadioHubPacket(FriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeBlockPos(this.pos);
    }

    public void handle(Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null) return;
            Level level = player.level();
            if (!level.isLoaded(pos)) return;
            if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 100.0) return;
            if (level.getBlockEntity(pos) instanceof RadioHubBlockEntity hub) {
                hub.forceRefreshNow();
            }
        });
        ctx.setPacketHandled(true);
    }
}
