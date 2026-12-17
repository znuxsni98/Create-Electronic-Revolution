package com.minecart.create_electronic_revolution.client;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.minecart.create_electronic_revolution.client.screen.ControlTerminalScreen;
import com.minecart.create_electronic_revolution.client.screen.DiskWriterScreen;
import com.minecart.create_electronic_revolution.client.screen.ProcessorRackScreen;
import com.minecart.create_electronic_revolution.init.ModMenuTypes;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * 客户端专属注册中心。
 */
@Mod.EventBusSubscriber(modid = CreateElectronicRevolution.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClientSetup {

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(ClientSetup::registerScreens);
    }

    private static void registerScreens() {
        MenuScreens.register(ModMenuTypes.CONTROL_TERMINAL_MENU.get(), ControlTerminalScreen::new);
        MenuScreens.register(ModMenuTypes.PROCESSOR_RACK_MENU.get(), ProcessorRackScreen::new);
        MenuScreens.register(ModMenuTypes.DISK_WRITER_MENU.get(), DiskWriterScreen::new);
    }

    @SubscribeEvent
    public static void onRegisterRenderers(net.minecraftforge.client.event.EntityRenderersEvent.RegisterRenderers event) {
    }
}
