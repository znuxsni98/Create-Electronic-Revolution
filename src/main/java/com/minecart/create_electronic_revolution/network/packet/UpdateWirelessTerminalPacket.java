package com.minecart.create_electronic_revolution.network.packet;

import com.minecart.create_electronic_revolution.init.blockentity.wireless.AdvancedWirelessTerminalBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.wireless.WirelessTerminalBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * C2S 同步包：从无线网络终端 / 高级网络无线终端 GUI 保存频段、模式与机械动力桥接物品配置。
 */
public class UpdateWirelessTerminalPacket {

    private final BlockPos pos;
    private final String frequency;
    private final int mode;
    private final String createItemA;
    private final String createItemB;

    public UpdateWirelessTerminalPacket(BlockPos pos, String frequency, int mode, String createItemA, String createItemB) {
        this.pos = pos;
        this.frequency = frequency == null ? "" : frequency;
        this.mode = mode;
        this.createItemA = createItemA == null ? "" : createItemA;
        this.createItemB = createItemB == null ? "" : createItemB;
    }

    public UpdateWirelessTerminalPacket(FriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();
        this.frequency = buf.readUtf(64);
        this.mode = buf.readVarInt();
        this.createItemA = buf.readUtf(96);
        this.createItemB = buf.readUtf(96);
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeUtf(frequency, 64);
        buf.writeVarInt(mode);
        buf.writeUtf(createItemA, 96);
        buf.writeUtf(createItemB, 96);
    }

    public void handle(Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null || player.level() == null || !player.level().isLoaded(pos)) {
                return;
            }
            if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 100.0) {
                return;
            }
            BlockEntity be = player.level().getBlockEntity(pos);
            if (be instanceof WirelessTerminalBlockEntity wt) {
                wt.setFrequency(frequency, player);
            } else if (be instanceof AdvancedWirelessTerminalBlockEntity awt) {
                awt.applyGuiConfig(frequency, mode, createItemA, createItemB, player);
            }
        });
        ctx.setPacketHandled(true);
    }
}
