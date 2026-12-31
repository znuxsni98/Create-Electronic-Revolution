package com.minecart.create_electronic_revolution.network.packet;

import com.minecart.create_electronic_revolution.init.blockentity.frontend.ControlConsoleBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * 客户端 -> 服务端：保存模块化控制台的 32×32 自由布局组件列表。
 */
public class UpdateControlConsolePacket {

    private final BlockPos pos;
    private final String title;
    private final List<ControlConsoleBlockEntity.ConsoleWidget> widgets;
    private final boolean autoGroupEnabled;

    public UpdateControlConsolePacket(BlockPos pos, String title,
                                      List<ControlConsoleBlockEntity.ConsoleWidget> widgets,
                                      boolean autoGroupEnabled) {
        this.pos = pos;
        this.title = title == null ? "" : title;
        this.widgets = widgets == null ? List.of() : widgets;
        this.autoGroupEnabled = autoGroupEnabled;
    }

    public UpdateControlConsolePacket(FriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();
        this.title = buf.readUtf(64);
        int count = Math.max(0, Math.min(128, buf.readVarInt()));
        List<ControlConsoleBlockEntity.ConsoleWidget> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int id = buf.readVarInt();
            int type = buf.readVarInt();
            int gx = buf.readVarInt();
            int gy = buf.readVarInt();
            ControlConsoleBlockEntity.ConsoleWidget w = new ControlConsoleBlockEntity.ConsoleWidget(id, type, gx, gy);
            w.gw = buf.readVarInt();
            w.gh = buf.readVarInt();
            w.label = buf.readUtf(24);
            w.channel = buf.readUtf(48);
            w.colorIndex = buf.readVarInt();
            w.lowColorIndex = buf.readVarInt();
            w.midColorIndex = buf.readVarInt();
            w.highColorIndex = buf.readVarInt();
            w.lowSplit = buf.readFloat();
            w.highSplit = buf.readFloat();
            w.clampSplits();
            w.minValue = buf.readDouble();
            w.maxValue = buf.readDouble();
            w.step = buf.readDouble();
            w.currentValue = buf.readDouble();
            w.dialSegments = Math.max(2, Math.min(100, buf.readVarInt()));
            list.add(w);
        }
        this.widgets = list;
        this.autoGroupEnabled = !buf.isReadable() || buf.readBoolean();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeUtf(title, 64);
        int count = Math.min(128, widgets.size());
        buf.writeVarInt(count);
        for (int i = 0; i < count; i++) {
            ControlConsoleBlockEntity.ConsoleWidget w = widgets.get(i);
            buf.writeVarInt(w.id);
            buf.writeVarInt(w.type);
            buf.writeVarInt(w.gx);
            buf.writeVarInt(w.gy);
            buf.writeVarInt(w.gw);
            buf.writeVarInt(w.gh);
            buf.writeUtf(w.label == null ? "" : w.label, 24);
            buf.writeUtf(w.channel == null ? "" : w.channel, 48);
            buf.writeVarInt(w.colorIndex);
            buf.writeVarInt(w.lowColorIndex);
            buf.writeVarInt(w.midColorIndex);
            buf.writeVarInt(w.highColorIndex);
            buf.writeFloat(w.lowSplit);
            buf.writeFloat(w.highSplit);
            buf.writeDouble(w.minValue);
            buf.writeDouble(w.maxValue);
            buf.writeDouble(w.step);
            buf.writeDouble(w.currentValue);
            buf.writeVarInt(Math.max(2, Math.min(100, w.dialSegments)));
        }
        buf.writeBoolean(autoGroupEnabled);
    }

    public boolean handle(Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ServerPlayer player = ctx.getSender();
        if (player != null && player.level().isLoaded(pos)
                && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 256.0) {
            if (player.level().getBlockEntity(pos) instanceof ControlConsoleBlockEntity console) {
                console.applyConfigWithPlayer(player, title, widgets, autoGroupEnabled);
            }
        }
        ctx.setPacketHandled(true);
        return true;
    }
}
