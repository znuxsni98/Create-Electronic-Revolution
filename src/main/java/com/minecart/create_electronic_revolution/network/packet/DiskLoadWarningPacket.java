package com.minecart.create_electronic_revolution.network.packet;

import com.minecart.create_electronic_revolution.gui.container.screen.ControlTerminalScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 服务端 -> 客户端：加载程序磁盘/老旧硬盘时所需储存值超过当前计算机可用储存值，弹出警告弹窗并拒绝加载。
 */
public class DiskLoadWarningPacket {

    private final int requiredStorage;
    private final int availableStorage;

    public DiskLoadWarningPacket(int requiredStorage, int availableStorage) {
        this.requiredStorage = requiredStorage;
        this.availableStorage = availableStorage;
    }

    public DiskLoadWarningPacket(FriendlyByteBuf buf) {
        this.requiredStorage = buf.readInt();
        this.availableStorage = buf.readInt();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeInt(requiredStorage);
        buf.writeInt(availableStorage);
    }

    public void handle(Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
            if (Minecraft.getInstance().screen instanceof ControlTerminalScreen screen) {
                screen.showStorageOverflowPopup(requiredStorage, availableStorage);
            }
        }));
        ctx.setPacketHandled(true);
    }
}
