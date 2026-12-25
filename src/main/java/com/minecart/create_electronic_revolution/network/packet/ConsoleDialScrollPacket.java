package com.minecart.create_electronic_revolution.network.packet;

import com.minecart.create_electronic_revolution.init.blockentity.frontend.ControlConsoleBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 客户端 -> 服务端：在世界中瞄准自定义控制台旋钮/滑杆滚动鼠标滚轮时，按设定精度（最细 1%）精细调节数值。
 */
public class ConsoleDialScrollPacket {

    private final BlockPos pos;
    private final double gx;
    private final double gy;
    private final int stepDir;

    public ConsoleDialScrollPacket(BlockPos pos, double gx, double gy, int stepDir) {
        this.pos = pos;
        this.gx = gx;
        this.gy = gy;
        this.stepDir = stepDir >= 0 ? 1 : -1;
    }

    public ConsoleDialScrollPacket(FriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();
        this.gx = buf.readDouble();
        this.gy = buf.readDouble();
        this.stepDir = buf.readByte();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeDouble(gx);
        buf.writeDouble(gy);
        buf.writeByte(stepDir);
    }

    public boolean handle(Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer sp = ctx.getSender();
            if (sp != null && sp.level().isLoaded(pos)
                    && sp.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64.0
                    && sp.level().getBlockEntity(pos) instanceof ControlConsoleBlockEntity be) {
                be.scrollAtGrid(gx, gy, sp, stepDir);
            }
        });
        ctx.setPacketHandled(true);
        return true;
    }
}
