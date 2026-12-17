package com.minecart.create_electronic_revolution.init;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.minecart.create_electronic_revolution.content.rack.menu.ControlTerminalMenu;
import com.minecart.create_electronic_revolution.content.rack.menu.DiskWriterMenu;
import com.minecart.create_electronic_revolution.content.rack.menu.ProcessorRackMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 容器菜单（MenuType）注册中心。
 */
public class ModMenuTypes {

    public static final DeferredRegister<MenuType<?>> MENU_TYPES =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, CreateElectronicRevolution.MOD_ID);

    public static final RegistryObject<MenuType<ControlTerminalMenu>> CONTROL_TERMINAL_MENU =
            MENU_TYPES.register("control_terminal_menu", () -> IForgeMenuType.create(ControlTerminalMenu::new));

    public static final RegistryObject<MenuType<ProcessorRackMenu>> PROCESSOR_RACK_MENU =
            MENU_TYPES.register("processor_rack_menu", () -> IForgeMenuType.create(ProcessorRackMenu::new));

    public static final RegistryObject<MenuType<DiskWriterMenu>> DISK_WRITER_MENU =
            MENU_TYPES.register("disk_writer_menu", () -> IForgeMenuType.create(DiskWriterMenu::new));

    public static void register(IEventBus eventBus) {
        MENU_TYPES.register(eventBus);
    }
}
