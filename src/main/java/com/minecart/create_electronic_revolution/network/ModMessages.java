package com.minecart.create_electronic_revolution.network;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * 模组网络通信管理类，负责注册并分发客户端与服务端之间的数据包。
 *
 * <p>新增数据包分三步：
 * <ol>
 *   <li>在 {@code network/packet} 下写 Packet 类（至少需要 {@code decode/encode/handle} 三件套）；</li>
 *   <li>在 {@link #register()} 里用 {@code INSTANCE.messageBuilder(...)} 登记；</li>
 *   <li>用 {@link #sendToServer} / {@link #sendToPlayer} 发送。</li>
 * </ol>
 * 注意：{@code messageBuilder} 的第二个参数（包 id）必须唯一且稳定，
 * <b>不要在已有包中间插入新包</b>，否则新旧客户端会错位解析。</p>
 */
public class ModMessages {

    private static final String PROTOCOL_VERSION = "1";
    private static SimpleChannel INSTANCE;
    private static int packetId = 0;

    private static int nextId() {
        return packetId++;
    }

    public static void register() {
        INSTANCE = NetworkRegistry.ChannelBuilder
                // ResourceLocation(String,String) 在 1.20.1 已标记待删除，改用静态工厂
                .named(ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "messages"))
                .networkProtocolVersion(() -> PROTOCOL_VERSION)
                .clientAcceptedVersions(PROTOCOL_VERSION::equals)
                .serverAcceptedVersions(PROTOCOL_VERSION::equals)
                .simpleChannel();

        // TODO: 在这里登记数据包，例如
        // INSTANCE.messageBuilder(ExamplePacket.class, nextId(), NetworkDirection.PLAY_TO_SERVER)
        //         .decoder(ExamplePacket::new)
        //         .encoder(ExamplePacket::toBytes)
        //         .consumerMainThread(ExamplePacket::handle)
        //         .add();
    }

    public static <MSG> void sendToServer(MSG message) {
        INSTANCE.sendToServer(message);
    }

    public static <MSG> void sendToPlayer(MSG message, ServerPlayer player) {
        INSTANCE.send(PacketDistributor.PLAYER.with(() -> player), message);
    }

    public static <MSG> void sendToAll(MSG message) {
        INSTANCE.send(PacketDistributor.ALL.noArg(), message);
    }
}
