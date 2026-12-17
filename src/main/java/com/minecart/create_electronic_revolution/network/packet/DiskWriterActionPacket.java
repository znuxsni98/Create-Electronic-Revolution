package com.minecart.create_electronic_revolution.network.packet;

import com.minecart.create_electronic_revolution.content.rack.DiskWriterBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 客户端 -> 服务端：写入磁盘名称与引导盘标记。
 */
public class DiskWriterActionPacket {

    private final BlockPos pos;
    private final String programName;
    private final boolean bootable;

    public DiskWriterActionPacket(BlockPos pos, String programName, boolean bootable) {
        this.pos = pos;
        this.programName = programName == null ? "" : programName;
        this.bootable = bootable;
    }

    public DiskWriterActionPacket(FriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();
        this.programName = buf.readUtf(64);
        this.bootable = buf.readBoolean();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeUtf(programName, 64);
        buf.writeBoolean(bootable);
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
            if (level.getBlockEntity(pos) instanceof DiskWriterBlockEntity writer) {
                writer.updateDiskMetadata(programName, bootable);
            }
        });
        ctx.setPacketHandled(true);
    }
}
