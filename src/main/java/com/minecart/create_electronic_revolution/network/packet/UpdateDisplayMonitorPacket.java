package com.minecart.create_electronic_revolution.network.packet;

import com.minecart.create_electronic_revolution.init.blockentity.frontend.DisplayMonitorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * 客户端 -> 服务端：保存工业显示器配置（标题、主题色与监控行列表）。
 */
public class UpdateDisplayMonitorPacket {

    private final BlockPos pos;
    private final String title;
    private final int themeIndex;
    private final List<DisplayMonitorBlockEntity.MonitorRow> rows;

    public UpdateDisplayMonitorPacket(BlockPos pos, String title, int themeIndex,
                                      List<DisplayMonitorBlockEntity.MonitorRow> rows) {
        this.pos = pos;
        this.title = title == null ? "" : title;
        this.themeIndex = themeIndex;
        this.rows = rows == null ? List.of() : rows;
    }

    public UpdateDisplayMonitorPacket(FriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();
        this.title = buf.readUtf(64);
        this.themeIndex = buf.readVarInt();
        int count = Math.max(0, Math.min(DisplayMonitorBlockEntity.MAX_ROWS, buf.readVarInt()));
        List<DisplayMonitorBlockEntity.MonitorRow> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String label = buf.readUtf(32);
            String channel = buf.readUtf(48);
            int mode = buf.readVarInt();
            String unit = buf.readUtf(16);
            double maxVal = buf.readDouble();
            list.add(new DisplayMonitorBlockEntity.MonitorRow(label, channel, mode, unit, maxVal));
        }
        this.rows = list;
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeUtf(title, 64);
        buf.writeVarInt(themeIndex);
        int count = Math.min(DisplayMonitorBlockEntity.MAX_ROWS, rows.size());
        buf.writeVarInt(count);
        for (int i = 0; i < count; i++) {
            DisplayMonitorBlockEntity.MonitorRow r = rows.get(i);
            buf.writeUtf(r.label == null ? "" : r.label, 32);
            buf.writeUtf(r.channel == null ? "" : r.channel, 48);
            buf.writeVarInt(r.mode);
            buf.writeUtf(r.unit == null ? "" : r.unit, 16);
            buf.writeDouble(r.maxValue);
        }
    }

    public boolean handle(Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ServerPlayer player = ctx.getSender();
        if (player != null && player.level().isLoaded(pos)
                && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 256.0) {
            if (player.level().getBlockEntity(pos) instanceof DisplayMonitorBlockEntity monitor) {
                monitor.applyConfig(title, themeIndex, rows);
            }
        }
        ctx.setPacketHandled(true);
        return true;
    }
}
