package com.minecart.create_electronic_revolution.client;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.minecart.create_electronic_revolution.client.renderer.DiskWriterRenderer;
import com.minecart.create_electronic_revolution.client.renderer.ProcessorRackRenderer;
import com.minecart.create_electronic_revolution.client.renderer.StorageRackRenderer;
import com.minecart.create_electronic_revolution.client.screen.ControlTerminalScreen;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.minecart.create_electronic_revolution.init.ModMenuTypes;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * 客户端专属注册中心：绑定控制终端蓝图编辑器与处理器架/储存器架/磁盘写入器的 3D 渲染器。
 */
@Mod.EventBusSubscriber(modid = CreateElectronicRevolution.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClientSetup {

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() ->
                MenuScreens.register(ModMenuTypes.CONTROL_TERMINAL_MENU.get(), ControlTerminalScreen::new));
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModBlockEntities.PROCESSOR_RACK.get(), ProcessorRackRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.STORAGE_RACK.get(), StorageRackRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.DISK_WRITER.get(), DiskWriterRenderer::new);
    }
}
