package com.minecart.create_electronic_revolution.network;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.minecart.create_electronic_revolution.network.packet.CodeLibraryActionPacket;
import com.minecart.create_electronic_revolution.network.packet.ConsoleDialScrollPacket;
import com.minecart.create_electronic_revolution.network.packet.DiskLoadWarningPacket;
import com.minecart.create_electronic_revolution.network.packet.UpdateArticulatedMountPacket;
import com.minecart.create_electronic_revolution.network.packet.PlaySpeakerAudioPacket;
import com.minecart.create_electronic_revolution.network.packet.RefreshRadioHubPacket;
import com.minecart.create_electronic_revolution.network.packet.SaveGraphPacket;
import com.minecart.create_electronic_revolution.network.packet.TerminalActionPacket;
import com.minecart.create_electronic_revolution.network.packet.UpdateAirRaidSirenPacket;
import com.minecart.create_electronic_revolution.network.packet.UpdateControlConsolePacket;
import com.minecart.create_electronic_revolution.network.packet.UpdateDisplayMonitorPacket;
import com.minecart.create_electronic_revolution.network.packet.UpdateNetworkConnectorPacket;
import com.minecart.create_electronic_revolution.network.packet.UpdateSpeakerPacket;
import com.minecart.create_electronic_revolution.network.packet.UpdateMicrophonePacket;
import com.minecart.create_electronic_revolution.network.packet.UpdateWarningBeaconPacket;
import com.minecart.create_electronic_revolution.network.packet.UpdateWirelessTerminalPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * 模组网络通信管理类，负责注册并分发客户端与服务端之间的数据包。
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
                .named(ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "messages"))
                .networkProtocolVersion(() -> PROTOCOL_VERSION)
                .clientAcceptedVersions(PROTOCOL_VERSION::equals)
                .serverAcceptedVersions(PROTOCOL_VERSION::equals)
                .simpleChannel();

        INSTANCE.messageBuilder(TerminalActionPacket.class, nextId(), NetworkDirection.PLAY_TO_SERVER)
                .decoder(TerminalActionPacket::new)
                .encoder(TerminalActionPacket::toBytes)
                .consumerMainThread(TerminalActionPacket::handle)
                .add();

        INSTANCE.messageBuilder(SaveGraphPacket.class, nextId(), NetworkDirection.PLAY_TO_SERVER)
                .decoder(SaveGraphPacket::new)
                .encoder(SaveGraphPacket::toBytes)
                .consumerMainThread(SaveGraphPacket::handle)
                .add();

        INSTANCE.messageBuilder(UpdateNetworkConnectorPacket.class, nextId(), NetworkDirection.PLAY_TO_SERVER)
                .decoder(UpdateNetworkConnectorPacket::new)
                .encoder(UpdateNetworkConnectorPacket::toBytes)
                .consumerMainThread(UpdateNetworkConnectorPacket::handle)
                .add();

        INSTANCE.messageBuilder(UpdateWirelessTerminalPacket.class, nextId(), NetworkDirection.PLAY_TO_SERVER)
                .decoder(UpdateWirelessTerminalPacket::new)
                .encoder(UpdateWirelessTerminalPacket::toBytes)
                .consumerMainThread(UpdateWirelessTerminalPacket::handle)
                .add();

        INSTANCE.messageBuilder(RefreshRadioHubPacket.class, nextId(), NetworkDirection.PLAY_TO_SERVER)
                .decoder(RefreshRadioHubPacket::new)
                .encoder(RefreshRadioHubPacket::toBytes)
                .consumerMainThread(RefreshRadioHubPacket::handle)
                .add();

        INSTANCE.messageBuilder(UpdateDisplayMonitorPacket.class, nextId(), NetworkDirection.PLAY_TO_SERVER)
                .decoder(UpdateDisplayMonitorPacket::new)
                .encoder(UpdateDisplayMonitorPacket::toBytes)
                .consumerMainThread(UpdateDisplayMonitorPacket::handle)
                .add();

        INSTANCE.messageBuilder(UpdateControlConsolePacket.class, nextId(), NetworkDirection.PLAY_TO_SERVER)
                .decoder(UpdateControlConsolePacket::new)
                .encoder(UpdateControlConsolePacket::toBytes)
                .consumerMainThread(UpdateControlConsolePacket::handle)
                .add();

        INSTANCE.messageBuilder(UpdateSpeakerPacket.class, nextId(), NetworkDirection.PLAY_TO_SERVER)
                .decoder(UpdateSpeakerPacket::new)
                .encoder(UpdateSpeakerPacket::toBytes)
                .consumerMainThread(UpdateSpeakerPacket::handle)
                .add();

        INSTANCE.messageBuilder(PlaySpeakerAudioPacket.class, nextId(), NetworkDirection.PLAY_TO_CLIENT)
                .decoder(PlaySpeakerAudioPacket::new)
                .encoder(PlaySpeakerAudioPacket::toBytes)
                .consumerMainThread(PlaySpeakerAudioPacket::handle)
                .add();

        INSTANCE.messageBuilder(UpdateAirRaidSirenPacket.class, nextId(), NetworkDirection.PLAY_TO_SERVER)
                .decoder(UpdateAirRaidSirenPacket::new)
                .encoder(UpdateAirRaidSirenPacket::toBytes)
                .consumerMainThread(UpdateAirRaidSirenPacket::handle)
                .add();

        INSTANCE.messageBuilder(UpdateWarningBeaconPacket.class, nextId(), NetworkDirection.PLAY_TO_SERVER)
                .decoder(UpdateWarningBeaconPacket::new)
                .encoder(UpdateWarningBeaconPacket::toBytes)
                .consumerMainThread(UpdateWarningBeaconPacket::handle)
                .add();

        INSTANCE.messageBuilder(UpdateMicrophonePacket.class, nextId(), NetworkDirection.PLAY_TO_SERVER)
                .decoder(UpdateMicrophonePacket::new)
                .encoder(UpdateMicrophonePacket::toBytes)
                .consumerMainThread(UpdateMicrophonePacket::handle)
                .add();

        INSTANCE.messageBuilder(DiskLoadWarningPacket.class, nextId(), NetworkDirection.PLAY_TO_CLIENT)
                .decoder(DiskLoadWarningPacket::new)
                .encoder(DiskLoadWarningPacket::toBytes)
                .consumerMainThread(DiskLoadWarningPacket::handle)
                .add();

        INSTANCE.messageBuilder(CodeLibraryActionPacket.class, nextId(), NetworkDirection.PLAY_TO_SERVER)
                .decoder(CodeLibraryActionPacket::new)
                .encoder(CodeLibraryActionPacket::toBytes)
                .consumerMainThread(CodeLibraryActionPacket::handle)
                .add();

        INSTANCE.messageBuilder(UpdateArticulatedMountPacket.class, nextId(), NetworkDirection.PLAY_TO_SERVER)
                .decoder(UpdateArticulatedMountPacket::decode)
                .encoder(UpdateArticulatedMountPacket::encode)
                .consumerMainThread(UpdateArticulatedMountPacket::handle)
                .add();

        INSTANCE.messageBuilder(ConsoleDialScrollPacket.class, nextId(), NetworkDirection.PLAY_TO_SERVER)
                .decoder(ConsoleDialScrollPacket::new)
                .encoder(ConsoleDialScrollPacket::toBytes)
                .consumerMainThread(ConsoleDialScrollPacket::handle)
                .add();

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
