package com.minecart.create_electronic_revolution.network.packet;

import com.minecart.create_electronic_revolution.init.blockentity.rack.CodeLibraryTableBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 客户端 -> 服务端：触发代码库工作台的上传（程序盘->JSON）或下载（JSON->程序盘）。
 */
public class CodeLibraryActionPacket {

    public static final int ACTION_UPLOAD = 1;
    public static final int ACTION_DOWNLOAD = 2;

    private final BlockPos pos;
    private final int action;
    private final String fileName;

    public CodeLibraryActionPacket(BlockPos pos, int action, String fileName) {
        this.pos = pos;
        this.action = action;
        this.fileName = fileName == null ? "" : fileName;
    }

    public CodeLibraryActionPacket(FriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();
        this.action = buf.readVarInt();
        this.fileName = buf.readUtf(64);
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeVarInt(action);
        buf.writeUtf(fileName, 64);
    }

    public boolean handle(Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer sp = ctx.getSender();
            if (sp != null && sp.level().isLoaded(pos)
                    && sp.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64.0
                    && sp.level().getBlockEntity(pos) instanceof CodeLibraryTableBlockEntity be) {
                if (action == ACTION_UPLOAD) {
                    be.startUpload(fileName);
                } else if (action == ACTION_DOWNLOAD) {
                    be.startDownload(fileName);
                }
            }
        });
        ctx.setPacketHandled(true);
        return true;
    }
}
