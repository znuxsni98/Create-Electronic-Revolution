package com.minecart.create_electronic_revolution.init;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.minecart.create_electronic_revolution.init.block.ModBlocks;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.AirRaidSirenBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.DirectionalStressometerBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.ControlConsoleBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.MicrophoneBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.DisplayMonitorBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.SpeakerBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.WarningBeaconBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.rack.ControlTerminalBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.rack.DiskWriterBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.rack.PowerSupplyBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.rack.ProcessorRackBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.rack.StorageRackBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.wireless.AdvancedWirelessTerminalBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.wireless.NetworkConnectorBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.wireless.RadioHubBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.wireless.WirelessRelayBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.wireless.WirelessTerminalBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.ArticulatedMountBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.ThinDisplayMonitorBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.rack.CodeLibraryTableBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.wireless.CableHubBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.wireless.ConnectionPanelBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.wireless.NodeCablePostBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 方块实体注册中心。
 */
public class ModBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, CreateElectronicRevolution.MOD_ID);

    public static final RegistryObject<BlockEntityType<ControlTerminalBlockEntity>> CONTROL_TERMINAL =
            BLOCK_ENTITIES.register("control_terminal", () -> BlockEntityType.Builder
                    .of(ControlTerminalBlockEntity::new, ModBlocks.CONTROL_TERMINAL.get()).build(null));

    public static final RegistryObject<BlockEntityType<PowerSupplyBlockEntity>> POWER_SUPPLY =
            BLOCK_ENTITIES.register("power_supply", () -> BlockEntityType.Builder
                    .of(PowerSupplyBlockEntity::new, ModBlocks.POWER_SUPPLY.get()).build(null));

    public static final RegistryObject<BlockEntityType<ProcessorRackBlockEntity>> PROCESSOR_RACK =
            BLOCK_ENTITIES.register("processor_rack", () -> BlockEntityType.Builder
                    .of(ProcessorRackBlockEntity::new, ModBlocks.PROCESSOR_RACK.get()).build(null));

    public static final RegistryObject<BlockEntityType<StorageRackBlockEntity>> STORAGE_RACK =
            BLOCK_ENTITIES.register("storage_rack", () -> BlockEntityType.Builder
                    .of(StorageRackBlockEntity::new, ModBlocks.STORAGE_RACK.get()).build(null));

    public static final RegistryObject<BlockEntityType<DiskWriterBlockEntity>> DISK_WRITER =
            BLOCK_ENTITIES.register("disk_writer", () -> BlockEntityType.Builder
                    .of(DiskWriterBlockEntity::new, ModBlocks.DISK_WRITER.get()).build(null));

    public static final RegistryObject<BlockEntityType<DisplayMonitorBlockEntity>> DISPLAY_MONITOR =
            BLOCK_ENTITIES.register("display_monitor", () -> BlockEntityType.Builder
                    .of(DisplayMonitorBlockEntity::new, ModBlocks.DISPLAY_MONITOR.get()).build(null));

    public static final RegistryObject<BlockEntityType<ControlConsoleBlockEntity>> CONTROL_CONSOLE =
            BLOCK_ENTITIES.register("control_console", () -> BlockEntityType.Builder
                    .of(ControlConsoleBlockEntity::new, ModBlocks.CONTROL_CONSOLE.get(), ModBlocks.VERTICAL_CONTROL_CONSOLE.get()).build(null));

    public static final RegistryObject<BlockEntityType<MicrophoneBlockEntity>> MICROPHONE =
            BLOCK_ENTITIES.register("microphone", () -> BlockEntityType.Builder
                    .of(MicrophoneBlockEntity::new, ModBlocks.MICROPHONE.get()).build(null));

    public static final RegistryObject<BlockEntityType<SpeakerBlockEntity>> SPEAKER =
            BLOCK_ENTITIES.register("speaker", () -> BlockEntityType.Builder
                    .of(SpeakerBlockEntity::new, ModBlocks.SPEAKER.get()).build(null));

    public static final RegistryObject<BlockEntityType<AirRaidSirenBlockEntity>> AIR_RAID_SIREN =
            BLOCK_ENTITIES.register("air_raid_siren", () -> BlockEntityType.Builder
                    .of(AirRaidSirenBlockEntity::new, ModBlocks.AIR_RAID_SIREN.get()).build(null));

    public static final RegistryObject<BlockEntityType<DirectionalStressometerBlockEntity>> DIRECTIONAL_STRESSOMETER =
            BLOCK_ENTITIES.register("directional_stressometer", () -> BlockEntityType.Builder
                    .of(DirectionalStressometerBlockEntity::new, ModBlocks.DIRECTIONAL_STRESSOMETER.get()).build(null));

    public static final RegistryObject<BlockEntityType<WarningBeaconBlockEntity>> WARNING_BEACON =
            BLOCK_ENTITIES.register("warning_beacon", () -> BlockEntityType.Builder
                    .of(WarningBeaconBlockEntity::new, ModBlocks.WARNING_BEACON.get()).build(null));

    public static final RegistryObject<BlockEntityType<RadioHubBlockEntity>> RADIO_HUB =
            BLOCK_ENTITIES.register("radio_hub", () -> BlockEntityType.Builder
                    .of(RadioHubBlockEntity::new, ModBlocks.RADIO_HUB.get()).build(null));

    public static final RegistryObject<BlockEntityType<WirelessRelayBlockEntity>> WIRELESS_RELAY =
            BLOCK_ENTITIES.register("wireless_relay", () -> BlockEntityType.Builder
                    .of(WirelessRelayBlockEntity::new, ModBlocks.WIRELESS_RELAY.get()).build(null));

    public static final RegistryObject<BlockEntityType<WirelessTerminalBlockEntity>> WIRELESS_TERMINAL =
            BLOCK_ENTITIES.register("wireless_terminal", () -> BlockEntityType.Builder
                    .of(WirelessTerminalBlockEntity::new, ModBlocks.WIRELESS_TERMINAL.get()).build(null));

    public static final RegistryObject<BlockEntityType<AdvancedWirelessTerminalBlockEntity>> ADVANCED_WIRELESS_TERMINAL =
            BLOCK_ENTITIES.register("advanced_wireless_terminal", () -> BlockEntityType.Builder
                    .of(AdvancedWirelessTerminalBlockEntity::new, ModBlocks.ADVANCED_WIRELESS_TERMINAL.get()).build(null));

    public static final RegistryObject<BlockEntityType<NetworkConnectorBlockEntity>> NETWORK_CONNECTOR =
            BLOCK_ENTITIES.register("network_connector", () -> BlockEntityType.Builder
                    .of(NetworkConnectorBlockEntity::new, ModBlocks.NETWORK_CONNECTOR.get()).build(null));


    public static final RegistryObject<BlockEntityType<CodeLibraryTableBlockEntity>> CODE_LIBRARY_TABLE =
            BLOCK_ENTITIES.register("code_library_table", () -> BlockEntityType.Builder
                    .of(CodeLibraryTableBlockEntity::new, ModBlocks.CODE_LIBRARY_TABLE.get()).build(null));

    public static final RegistryObject<BlockEntityType<ThinDisplayMonitorBlockEntity>> THIN_DISPLAY_MONITOR =
            BLOCK_ENTITIES.register("thin_display_monitor", () -> BlockEntityType.Builder
                    .of(ThinDisplayMonitorBlockEntity::new, ModBlocks.THIN_DISPLAY_MONITOR.get()).build(null));

    public static final RegistryObject<BlockEntityType<ArticulatedMountBlockEntity>> ARTICULATED_MOUNT =
            BLOCK_ENTITIES.register("articulated_mount", () -> BlockEntityType.Builder
                    .of(ArticulatedMountBlockEntity::new, ModBlocks.ARTICULATED_CONSOLE.get(), ModBlocks.ARTICULATED_DISPLAY.get()).build(null));

    public static final RegistryObject<BlockEntityType<CableHubBlockEntity>> CABLE_HUB =
            BLOCK_ENTITIES.register("cable_hub", () -> BlockEntityType.Builder
                    .of(CableHubBlockEntity::new, ModBlocks.CABLE_HUB.get()).build(null));

    public static final RegistryObject<BlockEntityType<NodeCablePostBlockEntity>> NODE_CABLE_POST =
            BLOCK_ENTITIES.register("node_cable_post", () -> BlockEntityType.Builder
                    .of(NodeCablePostBlockEntity::new, ModBlocks.NODE_CABLE_POST.get()).build(null));

    public static final RegistryObject<BlockEntityType<ConnectionPanelBlockEntity>> CONNECTION_PANEL =
            BLOCK_ENTITIES.register("connection_panel", () -> BlockEntityType.Builder
                    .of(ConnectionPanelBlockEntity::new, ModBlocks.CONNECTION_PANEL.get()).build(null));

    public static void register(IEventBus eventBus) {
        BLOCK_ENTITIES.register(eventBus);
    }
}
