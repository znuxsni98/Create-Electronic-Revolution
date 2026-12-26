package com.minecart.create_electronic_revolution.network.packet;

import com.minecart.create_electronic_revolution.init.blockentity.rack.ControlTerminalBlockEntity;
import com.minecart.create_electronic_revolution.wireless.WirelessNetworkManager;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/**
 * 客户端 -> 服务端：控制终端操作（开机、关机、切换断电自启、重扫、存盘、读盘、一键接入扫描到的网络设备）。
 */
public class TerminalActionPacket {

    public enum Action {
        BOOT,
        SHUTDOWN,
        TOGGLE_AUTO_BOOT,
        RESCAN,
        BURN_TO_DISK,
        LOAD_FROM_DISK,
        BIND_DEVICE,
        RENAME_GROUP
    }

    private final BlockPos pos;
    private final Action action;
    @Nullable
    private final BlockPos targetPos;
    @Nullable
    private final String extraText;

    public TerminalActionPacket(BlockPos pos, Action action) {
        this(pos, action, null, null);
    }

    public TerminalActionPacket(BlockPos pos, Action action, @Nullable BlockPos targetPos) {
        this(pos, action, targetPos, null);
    }

    public TerminalActionPacket(BlockPos pos, Action action, @Nullable BlockPos targetPos, @Nullable String extraText) {
        this.pos = pos;
        this.action = action;
        this.targetPos = targetPos;
        this.extraText = extraText;
    }

    public TerminalActionPacket(FriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();
        this.action = buf.readEnum(Action.class);
        this.targetPos = buf.readBoolean() ? buf.readBlockPos() : null;
        this.extraText = buf.readBoolean() ? buf.readUtf(256) : null;
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeEnum(action);
        buf.writeBoolean(targetPos != null);
        if (targetPos != null) {
            buf.writeBlockPos(targetPos);
        }
        buf.writeBoolean(extraText != null);
        if (extraText != null) {
            buf.writeUtf(extraText, 256);
        }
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
                        int res = primary.loadGraphFromConnectedDisk(player);
                        if (res == 1) {
                            player.displayClientMessage(Component.translatable("message.create_electronic_revolution.disk_load.ok"), true);
                        } else if (res == -1) {
                            player.displayClientMessage(Component.literal("储存值不足，无法加载该磁盘！请增加储存盘"), true);
                        } else {
                            player.displayClientMessage(Component.translatable("message.create_electronic_revolution.disk_load.fail"), true);
                        }
                    }
                    case BIND_DEVICE -> {
                        if (targetPos != null) {
                            boolean ok = WirelessNetworkManager.bindScannedDevice(level, primary.getBlockPos(), targetPos);
                            if (ok) {
                                primary.forceRescanNow();
                            }
                            player.displayClientMessage(Component.translatable(ok
                                    ? "message.create_electronic_revolution.radio_hub.bind_ok"
                                    : "message.create_electronic_revolution.radio_hub.bind_fail"), true);
                        }
                    }
                    case RENAME_GROUP -> {
                        if (targetPos != null && extraText != null && !extraText.isBlank() && level.isLoaded(targetPos)) {
                            if (level.getBlockEntity(targetPos) instanceof com.minecart.create_electronic_revolution.init.blockentity.frontend.ControlConsoleBlockEntity console) {
                                console.setConsoleTitleFromNetwork(extraText);
                                primary.forceRescanNow();
                            }
                        }
                    }
                }
            }
        });
        ctx.setPacketHandled(true);
    }
}
