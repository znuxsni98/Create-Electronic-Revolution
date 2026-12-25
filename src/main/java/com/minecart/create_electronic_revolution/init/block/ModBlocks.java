package com.minecart.create_electronic_revolution.init.block;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.minecart.create_electronic_revolution.init.block.custom.base.AbstractRackBlock;
import com.minecart.create_electronic_revolution.init.block.custom.frontend.AirRaidSirenBlock;
import com.minecart.create_electronic_revolution.init.block.custom.frontend.DirectionalStressometerBlock;
import com.minecart.create_electronic_revolution.init.block.custom.frontend.ControlConsoleBlock;
import com.minecart.create_electronic_revolution.init.block.custom.frontend.MicrophoneBlock;
import com.minecart.create_electronic_revolution.init.block.custom.frontend.VerticalControlConsoleBlock;
import com.minecart.create_electronic_revolution.init.block.custom.frontend.DisplayMonitorBlock;
import com.minecart.create_electronic_revolution.init.block.custom.frontend.SpeakerBlock;
import com.minecart.create_electronic_revolution.init.block.custom.frontend.WarningBeaconBlock;
import com.minecart.create_electronic_revolution.init.block.custom.rack.ControlTerminalBlock;
import com.minecart.create_electronic_revolution.init.block.custom.rack.DiskWriterBlock;
import com.minecart.create_electronic_revolution.init.block.custom.rack.PowerSupplyBlock;
import com.minecart.create_electronic_revolution.init.block.custom.rack.ProcessorRackBlock;
import com.minecart.create_electronic_revolution.init.block.custom.rack.StorageRackBlock;
import com.minecart.create_electronic_revolution.init.block.custom.wireless.AdvancedWirelessTerminalBlock;
import com.minecart.create_electronic_revolution.init.block.custom.wireless.NetworkConnectorBlock;
import com.minecart.create_electronic_revolution.init.block.custom.wireless.RadioHubBlock;
import com.minecart.create_electronic_revolution.init.block.custom.wireless.WirelessRelayBlock;
import com.minecart.create_electronic_revolution.init.block.custom.wireless.WirelessTerminalBlock;
import com.minecart.create_electronic_revolution.init.block.custom.frontend.ArticulatedMountBlock;
import com.minecart.create_electronic_revolution.init.block.custom.frontend.ThinDisplayMonitorBlock;
import com.minecart.create_electronic_revolution.init.block.custom.rack.CodeLibraryTableBlock;
import com.minecart.create_electronic_revolution.init.block.custom.wireless.CableHubBlock;
import com.minecart.create_electronic_revolution.init.block.custom.wireless.ConnectionPanelBlock;
import com.minecart.create_electronic_revolution.init.block.custom.wireless.NodeCablePostBlock;
import com.minecart.create_electronic_revolution.init.block.custom.wireless.SolidCableBlock;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.function.Supplier;

/**
 * 方块注册中心。
 */
public class ModBlocks {

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, CreateElectronicRevolution.MOD_ID);

    public static final RegistryObject<Block> CONTROL_TERMINAL = registryBlock(
            "control_terminal",
            () -> new ControlTerminalBlock(rackProperties(7)));

    public static final RegistryObject<Block> POWER_SUPPLY = registryBlock(
            "power_supply",
            () -> new PowerSupplyBlock(rackProperties(6)));

    public static final RegistryObject<Block> PROCESSOR_RACK = registryBlock(
            "processor_rack",
            () -> new ProcessorRackBlock(rackProperties(8)));

    public static final RegistryObject<Block> STORAGE_RACK = registryBlock(
            "storage_rack",
            () -> new StorageRackBlock(rackProperties(4)));

    public static final RegistryObject<Block> DISK_WRITER = registryBlock(
            "disk_writer",
            () -> new DiskWriterBlock(rackProperties(5)));

    public static final RegistryObject<Block> DISPLAY_MONITOR = registryBlock(
            "display_monitor",
            () -> new DisplayMonitorBlock(frontendProperties(8)));

    public static final RegistryObject<Block> CONTROL_CONSOLE = registryBlock(
            "control_console",
            () -> new ControlConsoleBlock(frontendProperties(4)));

    public static final RegistryObject<Block> VERTICAL_CONTROL_CONSOLE = registryBlock(
            "vertical_control_console",
            () -> new VerticalControlConsoleBlock(frontendProperties(4)));

    public static final RegistryObject<Block> MICROPHONE = registryBlock(
            "microphone",
            () -> new MicrophoneBlock(frontendProperties(2)));

    public static final RegistryObject<Block> SPEAKER = registryBlock(
            "speaker",
            () -> new SpeakerBlock(frontendProperties(2)));

    public static final RegistryObject<Block> AIR_RAID_SIREN = registryBlock(
            "air_raid_siren",
            () -> new AirRaidSirenBlock(frontendProperties(3)));

    public static final RegistryObject<Block> DIRECTIONAL_STRESSOMETER = registryBlock(
            "directional_stressometer",
            () -> new DirectionalStressometerBlock(frontendProperties(0)));

    public static final RegistryObject<Block> WARNING_BEACON = registryBlock(
            "warning_beacon",
            () -> new WarningBeaconBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(2.0F, 5.0F)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()
                    .noOcclusion()
                    .lightLevel(state -> state.hasProperty(WarningBeaconBlock.ACTIVE)
                            && state.getValue(WarningBeaconBlock.ACTIVE) ? 14 : 0)));

    public static final RegistryObject<Block> RADIO_HUB = registryBlock(
            "radio_hub",
            () -> new RadioHubBlock(wirelessProperties(9)));

    public static final RegistryObject<Block> WIRELESS_RELAY = registryBlock(
            "wireless_relay",
            () -> new WirelessRelayBlock(wirelessProperties(6)));

    public static final RegistryObject<Block> WIRELESS_TERMINAL = registryBlock(
            "wireless_terminal",
            () -> new WirelessTerminalBlock(wirelessProperties(5)));

    public static final RegistryObject<Block> ADVANCED_WIRELESS_TERMINAL = registryBlock(
            "advanced_wireless_terminal",
            () -> new AdvancedWirelessTerminalBlock(wirelessProperties(8)));

    public static final RegistryObject<Block> NETWORK_CONNECTOR = BLOCKS.register(
            "network_connector",
            () -> new NetworkConnectorBlock(wirelessProperties(6)));

    public static final RegistryObject<Block> CODE_LIBRARY_TABLE = registryBlock(
            "code_library_table",
            () -> new CodeLibraryTableBlock(rackProperties(4)));

    public static final RegistryObject<Block> THIN_DISPLAY_MONITOR = registryBlock(
            "thin_display_monitor",
            () -> new ThinDisplayMonitorBlock(frontendProperties(8)));

    public static final RegistryObject<Block> ARTICULATED_CONSOLE = registryBlock(
            "articulated_console",
            () -> new ArticulatedMountBlock(frontendProperties(4), false));

    public static final RegistryObject<Block> ARTICULATED_DISPLAY = registryBlock(
            "articulated_display",
            () -> new ArticulatedMountBlock(frontendProperties(8), true));

    public static final RegistryObject<Block> CABLE_HUB = registryBlock(
            "cable_hub",
            () -> new CableHubBlock(wirelessProperties(5)));

    public static final RegistryObject<Block> SOLID_CABLE = registryBlock(
            "solid_cable",
            () -> new SolidCableBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL).strength(1.2F, 3.0F).sound(SoundType.METAL).noOcclusion()));

    public static final RegistryObject<Block> NODE_CABLE_POST = registryBlock(
            "node_cable_post",
            () -> new NodeCablePostBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL).strength(1.5F, 4.0F).sound(SoundType.METAL).noOcclusion()));

    public static final RegistryObject<Block> CONNECTION_PANEL = registryBlock(
            "connection_panel",
            () -> new ConnectionPanelBlock(wirelessProperties(5)));


    private static BlockBehaviour.Properties frontendProperties(int lightLevel) {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.METAL)
                .strength(3.0F, 6.0F)
                .sound(SoundType.METAL)
                .requiresCorrectToolForDrops()
                .noOcclusion()
                .lightLevel(state -> lightLevel);
    }

    private static BlockBehaviour.Properties rackProperties(int activeLightLevel) {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.METAL)
                .strength(3.5F, 6.0F)
                .sound(SoundType.METAL)
                .requiresCorrectToolForDrops()
                .noOcclusion()
                .lightLevel(state -> state.hasProperty(AbstractRackBlock.ACTIVE)
                        && state.getValue(AbstractRackBlock.ACTIVE) ? activeLightLevel : 0);
    }

    private static BlockBehaviour.Properties wirelessProperties(int activeLightLevel) {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.METAL)
                .strength(2.5F, 5.0F)
                .sound(SoundType.METAL)
                .requiresCorrectToolForDrops()
                .noOcclusion()
                .lightLevel(state -> {
                    if (state.hasProperty(RadioHubBlock.ACTIVE) && state.getValue(RadioHubBlock.ACTIVE)) {
                        return activeLightLevel;
                    }
                    if (state.hasProperty(WirelessRelayBlock.ACTIVE) && state.getValue(WirelessRelayBlock.ACTIVE)) {
                        return activeLightLevel;
                    }
                    if (state.hasProperty(WirelessTerminalBlock.ACTIVE) && state.getValue(WirelessTerminalBlock.ACTIVE)) {
                        return activeLightLevel;
                    }
                    if (state.hasProperty(AdvancedWirelessTerminalBlock.ACTIVE) && state.getValue(AdvancedWirelessTerminalBlock.ACTIVE)) {
                        return activeLightLevel;
                    }
                    if (state.hasProperty(NetworkConnectorBlock.ACTIVE) && state.getValue(NetworkConnectorBlock.ACTIVE)) {
                        return activeLightLevel;
                    }
                    return 0;
                });
    }

    private static <T extends Block> RegistryObject<T> registryBlock(String name, Supplier<T> block) {
        RegistryObject<T> registered = BLOCKS.register(name, block);
        com.minecart.create_electronic_revolution.init.item.ModItems.ITEMS.register(
                name, () -> new BlockItem(registered.get(), new Item.Properties()));
        return registered;
    }

    public static void register(IEventBus eventBus) {
        BLOCKS.register(eventBus);
    }
}
