package com.minecart.create_electronic_revolution.init;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 容器菜单（MenuType）注册中心。
 *
 * <p>注册完 MenuType 之后，客户端还需要在 {@code client/ClientSetup#registerScreens()}
 * 里用 {@code MenuScreens.register} 把 Menu 与 Screen 绑定，否则打开界面会显示「无界面」。</p>
 */
public class ModMenuTypes {

    public static final DeferredRegister<MenuType<?>> MENU_TYPES =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, CreateElectronicRevolution.MOD_ID);

    public static void register(IEventBus eventBus) {
        MENU_TYPES.register(eventBus);
    }
}
