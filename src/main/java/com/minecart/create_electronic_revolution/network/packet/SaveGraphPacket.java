package com.minecart.create_electronic_revolution.network.packet;

import com.minecart.create_electronic_revolution.computer.graph.NodeGraph;
import com.minecart.create_electronic_revolution.init.blockentity.rack.ControlTerminalBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 客户端 -> 服务端：提交蓝图节点编辑器中修改后的节点图。
 */
public class SaveGraphPacket {

    private final BlockPos pos;
    private final CompoundTag graphNbt;

    public SaveGraphPacket(BlockPos pos, NodeGraph graph) {
        this.pos = pos;
        this.graphNbt = graph == null ? new CompoundTag() : graph.toNbt();
    }

    public SaveGraphPacket(FriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();
        CompoundTag tag = buf.readNbt();
        this.graphNbt = tag == null ? new CompoundTag() : tag;
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeNbt(graphNbt);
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
                terminal.resolvePrimaryTerminal().updateGraph(NodeGraph.fromNbt(graphNbt));
            }
        });
        ctx.setPacketHandled(true);
    }
}
