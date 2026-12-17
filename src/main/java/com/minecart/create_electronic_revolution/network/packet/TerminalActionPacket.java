package com.minecart.create_electronic_revolution.network.packet;

import com.minecart.create_electronic_revolution.content.rack.ControlTerminalBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 客户端 -> 服务端：控制终端操作（开机、关机、切换断电自启、重扫、存盘、读盘）。
 */
public class TerminalActionPacket {

    public enum Action {
        BOOT,
        SHUTDOWN,
        TOGGLE_AUTO_BOOT,
        RESCAN,
        BURN_TO_DISK,
        LOAD_FROM_DISK
    }

    private final BlockPos pos;
    private final Action action;

    public TerminalActionPacket(BlockPos pos, Action action) {
        this.pos = pos;
        this.action = action;
    }

    public TerminalActionPacket(FriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();
        this.action = buf.readEnum(Action.class);
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeEnum(action);
    }

    public void handle(Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null) {
                return;
            }
            Level level = player.level();
            if (!level.isLoaded(pos) || player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64.0) {
                return;
            }
            if (level.getBlockEntity(pos) instanceof ControlTerminalBlockEntity terminal) {
                ControlTerminalBlockEntity primary = terminal.resolvePrimaryTerminal();
                switch (action) {
                    case BOOT -> primary.requestBoot();
                    case SHUTDOWN -> primary.requestShutdown();
                    case TOGGLE_AUTO_BOOT -> primary.setAutoBoot(!primary.isAutoBoot());
                    case RESCAN -> primary.forceRescanNow();
                    case BURN_TO_DISK -> {
                        boolean ok = primary.burnGraphToConnectedDisk();
                        player.displayClientMessage(Component.translatable(ok
                                ? "message.create_electronic_revolution.disk_burn.ok"
                                : "message.create_electronic_revolution.disk_burn.fail"), true);
                    }
                    case LOAD_FROM_DISK -> {
                        boolean ok = primary.loadGraphFromConnectedDisk();
                        player.displayClientMessage(Component.translatable(ok
                                ? "message.create_electronic_revolution.disk_load.ok"
                                : "message.create_electronic_revolution.disk_load.fail"), true);
                    }
                }
            }
        });
        ctx.setPacketHandled(true);
    }
}
