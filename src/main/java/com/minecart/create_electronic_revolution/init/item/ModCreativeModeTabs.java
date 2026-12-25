package com.minecart.create_electronic_revolution.init.item;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.minecart.create_electronic_revolution.computer.graph.PresetProgramManager;
import com.minecart.create_electronic_revolution.init.item.custom.OldHardDriveItem;
import com.minecart.create_electronic_revolution.init.block.ModBlocks;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * 创造模式物品栏标签页注册。
 */
public class ModCreativeModeTabs {

    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, CreateElectronicRevolution.MOD_ID);

    public static final RegistryObject<CreativeModeTab> MAIN_TAB =
            CREATIVE_MODE_TABS.register("main_tab", () -> CreativeModeTab.builder()
                    .icon(() -> new ItemStack(ModItems.AMETHYST_TRANSISTOR.get()))
                    .title(Component.translatable("itemGroup.create_electronic_revolution.main_tab"))
                    .displayItems((parameters, output) -> {
                        output.accept(ModBlocks.CONTROL_TERMINAL.get());
                        output.accept(ModBlocks.POWER_SUPPLY.get());
                        output.accept(ModBlocks.PROCESSOR_RACK.get());
                        output.accept(ModBlocks.STORAGE_RACK.get());
                        output.accept(ModBlocks.DISK_WRITER.get());
                        output.accept(ModBlocks.DISPLAY_MONITOR.get());
                        output.accept(ModBlocks.CONTROL_CONSOLE.get());
                        output.accept(ModBlocks.VERTICAL_CONTROL_CONSOLE.get());
                        output.accept(ModBlocks.MICROPHONE.get());
                        output.accept(ModBlocks.SPEAKER.get());
                        output.accept(ModBlocks.AIR_RAID_SIREN.get());
                        output.accept(ModBlocks.DIRECTIONAL_STRESSOMETER.get());
                        output.accept(ModBlocks.WARNING_BEACON.get());
                        output.accept(ModBlocks.RADIO_HUB.get());
                        output.accept(ModBlocks.WIRELESS_RELAY.get());
                        output.accept(ModBlocks.WIRELESS_TERMINAL.get());
                        output.accept(ModBlocks.ADVANCED_WIRELESS_TERMINAL.get());
                        output.accept(ModItems.NETWORK_CONNECTOR.get());
                        output.accept(ModBlocks.CODE_LIBRARY_TABLE.get());
                        output.accept(ModBlocks.THIN_DISPLAY_MONITOR.get());
                        output.accept(ModBlocks.ARTICULATED_CONSOLE.get());
                        output.accept(ModBlocks.ARTICULATED_DISPLAY.get());
                        output.accept(ModBlocks.CABLE_HUB.get());
                        output.accept(ModBlocks.SOLID_CABLE.get());
                        output.accept(ModBlocks.NODE_CABLE_POST.get());
                        output.accept(ModBlocks.CONNECTION_PANEL.get());
                        output.accept(ModItems.CABLE_SPOOL.get());

                        output.accept(ModItems.AMETHYST_TRANSISTOR.get());
                        output.accept(ModItems.STORAGE_DRIVE.get());
                        output.accept(ModItems.PROGRAM_DISK.get());
                        for (String presetId : PresetProgramManager.BUILTIN_IDS) {
                            output.accept(OldHardDriveItem.createWithPreset(presetId));
                        }
                    })
                    .build());

    public static void register(IEventBus eventBus) {
        CREATIVE_MODE_TABS.register(eventBus);
    }
}
