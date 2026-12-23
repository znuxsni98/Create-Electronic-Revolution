package com.minecart.create_electronic_revolution.init;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.minecart.create_electronic_revolution.gui.container.menu.CodeLibraryTableMenu;
import com.minecart.create_electronic_revolution.gui.container.menu.ControlTerminalMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 容器菜单（MenuType）注册中心：仅保留控制终端的蓝图节点编程界面，其余机柜模块全部走世界中直插可视化交互。
 */
public class ModMenuTypes {

    public static final DeferredRegister<MenuType<?>> MENU_TYPES =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, CreateElectronicRevolution.MOD_ID);

    public static final RegistryObject<MenuType<ControlTerminalMenu>> CONTROL_TERMINAL_MENU =
            MENU_TYPES.register("control_terminal_menu", () -> IForgeMenuType.create(ControlTerminalMenu::new));

    public static final RegistryObject<MenuType<CodeLibraryTableMenu>> CODE_LIBRARY_TABLE_MENU =
            MENU_TYPES.register("code_library_table_menu", () -> IForgeMenuType.create(CodeLibraryTableMenu::new));

    public static void register(IEventBus eventBus) {
        MENU_TYPES.register(eventBus);
    }
}
