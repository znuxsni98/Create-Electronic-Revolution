package com.minecart.create_electronic_revolution.client;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.minecart.create_electronic_revolution.client.ct.ModSpriteShifts;
import com.minecart.create_electronic_revolution.client.ct.RackCTBehaviour;
import com.minecart.create_electronic_revolution.client.render.AirRaidSirenRenderer;
import com.minecart.create_electronic_revolution.client.render.ClientDeviceLocator;
import com.minecart.create_electronic_revolution.client.render.DirectionalStressometerRenderer;
import com.minecart.create_electronic_revolution.client.render.DisplayMonitorSeamOverlay;
import com.minecart.create_electronic_revolution.client.render.ArticulatedMountRenderer;
import com.minecart.create_electronic_revolution.client.render.NodeCableRenderer;
import com.minecart.create_electronic_revolution.client.render.ControlConsoleRenderer;
import com.minecart.create_electronic_revolution.client.render.DiskWriterRenderer;
import com.minecart.create_electronic_revolution.client.render.DisplayMonitorRenderer;
import com.minecart.create_electronic_revolution.client.render.ProcessorRackRenderer;
import com.minecart.create_electronic_revolution.client.render.SpeakerRenderer;
import com.minecart.create_electronic_revolution.client.render.WarningBeaconRenderer;
import com.minecart.create_electronic_revolution.client.render.StorageRackRenderer;
import com.minecart.create_electronic_revolution.gui.container.screen.CodeLibraryTableScreen;
import com.minecart.create_electronic_revolution.gui.container.screen.ControlTerminalScreen;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.minecart.create_electronic_revolution.init.ModMenuTypes;
import com.minecart.create_electronic_revolution.init.block.ModBlocks;
import com.minecart.create_electronic_revolution.init.item.ModItems;
import com.simibubi.create.foundation.item.ItemDescription;
import com.simibubi.create.foundation.item.KineticStats;
import com.simibubi.create.foundation.item.TooltipModifier;
import net.createmod.catnip.lang.FontHelper;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.RegistryObject;
import com.simibubi.create.foundation.block.connected.CTModel;
import com.simibubi.create.foundation.model.ModelSwapper;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

import java.util.List;
import java.util.Map;

/**
 * 客户端注册中心：绑定控制终端界面、3D 方块实体渲染器以及机械动力原生 CTModel 无缝贴图包装。
 */
@Mod.EventBusSubscriber(modid = CreateElectronicRevolution.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClientSetup {

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        ModSpriteShifts.init();
        MinecraftForge.EVENT_BUS.register(ClientDeviceLocator.class);
        MinecraftForge.EVENT_BUS.register(DisplayMonitorSeamOverlay.class);
        MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            ControlTerminalScreen.clearClientCaches();
            com.minecart.create_electronic_revolution.client.audio.CassieVoiceEngine.clearRuntimeCaches();
            com.minecart.create_electronic_revolution.client.audio.CustomAudioManager.stopNarrator();
            com.minecart.create_electronic_revolution.client.media.MediaAssetManager.clearAll();
        });
        com.minecart.create_electronic_revolution.client.media.MediaAssetManager.ensureDirectories();
        com.minecart.create_electronic_revolution.client.audio.CassieVoiceEngine.ensureDirectories();
        event.enqueueWork(() -> {
            MenuScreens.register(ModMenuTypes.CONTROL_TERMINAL_MENU.get(), ControlTerminalScreen::new);
            MenuScreens.register(ModMenuTypes.CODE_LIBRARY_TABLE_MENU.get(), CodeLibraryTableScreen::new);
            for (RegistryObject<Item> entry : ModItems.ITEMS.getEntries()) {
                Item item = entry.get();
                TooltipModifier.REGISTRY.register(item,
                        new ItemDescription.Modifier(item, FontHelper.Palette.STANDARD_CREATE)
                                .andThen(TooltipModifier.mapNull(KineticStats.create(item))));
            }
        });
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModBlockEntities.PROCESSOR_RACK.get(), ProcessorRackRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.STORAGE_RACK.get(), StorageRackRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.DISK_WRITER.get(), DiskWriterRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.DISPLAY_MONITOR.get(), DisplayMonitorRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.CONTROL_CONSOLE.get(), ControlConsoleRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SPEAKER.get(), SpeakerRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.AIR_RAID_SIREN.get(), AirRaidSirenRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.DIRECTIONAL_STRESSOMETER.get(), DirectionalStressometerRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.WARNING_BEACON.get(), WarningBeaconRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.THIN_DISPLAY_MONITOR.get(), DisplayMonitorRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.ARTICULATED_MOUNT.get(), ArticulatedMountRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.NODE_CABLE_POST.get(), NodeCableRenderer::new);
    }

    @SubscribeEvent
    public static void onModifyBakingResult(ModelEvent.ModifyBakingResult event) {
        ModSpriteShifts.init();
        Map<ResourceLocation, BakedModel> models = event.getModels();
        RackCTBehaviour behaviour = new RackCTBehaviour();
        List<Block> racks = List.of(
                ModBlocks.CONTROL_TERMINAL.get(),
                ModBlocks.POWER_SUPPLY.get(),
                ModBlocks.PROCESSOR_RACK.get(),
                ModBlocks.STORAGE_RACK.get(),
                ModBlocks.DISK_WRITER.get()
        );
        for (Block rack : racks) {
            ModelSwapper.swapModels(models, ModelSwapper.getAllBlockStateModelLocations(rack),
                    original -> new CTModel(original, behaviour));
        }
    }
}
