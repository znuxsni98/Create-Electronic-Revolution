package com.minecart.create_electronic_revolution.network.packet;

import com.minecart.create_electronic_revolution.init.blockentity.frontend.ControlConsoleBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 客户端 -> 服务端：保存模块化控制台的 4×3 自定义组件布局。
 */
public class UpdateControlConsolePacket {

    private final BlockPos pos;
    private final String title;
    private final ControlConsoleBlockEntity.ConsoleWidget[] widgets;

    public UpdateControlConsolePacket(BlockPos pos, String title,
                                      ControlConsoleBlockEntity.ConsoleWidget[] widgets) {
        this.pos = pos;
        this.title = title == null ? "" : title;
        this.widgets = widgets;
    }

    public UpdateControlConsolePacket(FriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();
        this.title = buf.readUtf(64);
        this.widgets = new ControlConsoleBlockEntity.ConsoleWidget[ControlConsoleBlockEntity.SLOT_COUNT];
        for (int i = 0; i < ControlConsoleBlockEntity.SLOT_COUNT; i++) {
            ControlConsoleBlockEntity.ConsoleWidget w = new ControlConsoleBlockEntity.ConsoleWidget();
            w.type = buf.readVarInt();
            w.label = buf.readUtf(24);
            w.channel = buf.readUtf(48);
            w.colorIndex = buf.readVarInt();
            w.minValue = buf.readDouble();
            w.maxValue = buf.readDouble();
            w.step = buf.readDouble();
            w.currentValue = buf.readDouble();
            this.widgets[i] = w;
        }
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeUtf(title, 64);
        for (int i = 0; i < ControlConsoleBlockEntity.SLOT_COUNT; i++) {
            ControlConsoleBlockEntity.ConsoleWidget w = (widgets != null && i < widgets.length && widgets[i] != null)
                    ? widgets[i]
                    : new ControlConsoleBlockEntity.ConsoleWidget();
            buf.writeVarInt(w.type);
            buf.writeUtf(w.label == null ? "" : w.label, 24);
            buf.writeUtf(w.channel == null ? "" : w.channel, 48);
            buf.writeVarInt(w.colorIndex);
            buf.writeDouble(w.minValue);
            buf.writeDouble(w.maxValue);
            buf.writeDouble(w.step);
            buf.writeDouble(w.currentValue);
        }
    }

    public boolean handle(Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ServerPlayer player = ctx.getSender();
        if (player != null && player.level().isLoaded(pos)
                && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 100.0) {
            if (player.level().getBlockEntity(pos) instanceof ControlConsoleBlockEntity console) {
                console.applyConfig(title, widgets);
            }
        }
        ctx.setPacketHandled(true);
        return true;
    }
}
