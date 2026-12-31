package com.minecart.create_electronic_revolution.network.packet;

import com.minecart.create_electronic_revolution.init.blockentity.frontend.ArticulatedMountBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 客户端 -> 服务端同步万向控制台/屏幕配置（连杆长度与数量、面板长宽、画面拆分、预制动作与频道）。
 */
public class UpdateArticulatedMountPacket {

    private final BlockPos pos;
    private final CompoundTag configTag;
    private final int applyPresetIndex;

    public UpdateArticulatedMountPacket(BlockPos pos, CompoundTag configTag, int applyPresetIndex) {
        this.pos = pos;
        this.configTag = configTag == null ? new CompoundTag() : configTag;
        this.applyPresetIndex = applyPresetIndex;
    }

    public static void encode(UpdateArticulatedMountPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.pos);
        buf.writeNbt(msg.configTag);
        buf.writeVarInt(msg.applyPresetIndex);
    }

    public static UpdateArticulatedMountPacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        CompoundTag tag = buf.readNbt();
        int idx = buf.readVarInt();
        return new UpdateArticulatedMountPacket(pos, tag, idx);
    }

    public static void handle(UpdateArticulatedMountPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null) return;
            if (!player.level().isLoaded(msg.pos)) return;
            if (player.distanceToSqr(msg.pos.getX() + 0.5, msg.pos.getY() + 0.5, msg.pos.getZ() + 0.5) > 144.0) {
                return;
            }
            if (player.level().getBlockEntity(msg.pos) instanceof ArticulatedMountBlockEntity be) {
                be.applyConfigTag(msg.configTag);
                if (msg.applyPresetIndex >= 0) {
                    be.applyPreset(msg.applyPresetIndex);
                }
            }
        });
        ctx.setPacketHandled(true);
    }
}
