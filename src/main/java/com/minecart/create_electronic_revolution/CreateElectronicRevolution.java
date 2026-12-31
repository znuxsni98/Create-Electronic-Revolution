package com.minecart.create_electronic_revolution;

import com.minecart.create_electronic_revolution.client.ct.ModSpriteShifts;
import com.mojang.logging.LogUtils;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.MicrophoneBlockEntity;
import com.minecart.create_electronic_revolution.init.ModMenuTypes;
import com.minecart.create_electronic_revolution.init.block.ModBlocks;
import com.minecart.create_electronic_revolution.init.effect.ModEffects;
import com.minecart.create_electronic_revolution.init.entity.ModEntities;
import com.minecart.create_electronic_revolution.init.item.ModCreativeModeTabs;
import com.minecart.create_electronic_revolution.init.item.ModItems;
import com.minecart.create_electronic_revolution.init.recipe.ModRecipes;
import com.minecart.create_electronic_revolution.init.sound.ModSounds;
import com.minecart.create_electronic_revolution.network.ModMessages;
import com.simibubi.create.foundation.data.CreateRegistrate;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import com.minecart.create_electronic_revolution.computer.graph.SimpleChannelBus;
import com.minecart.create_electronic_revolution.wireless.WirelessNetworkManager;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

/**
 * Create: Electronic Revolution 模组主类（Forge Mod 入口）。
 */
@Mod(CreateElectronicRevolution.MOD_ID)
public class CreateElectronicRevolution {

    public static final String MOD_ID = "create_electronic_revolution";
    public static final Logger LOGGER = LogUtils.getLogger();
    public static final CreateRegistrate REGISTRATE = CreateRegistrate.create(MOD_ID);

    public CreateElectronicRevolution(FMLJavaModLoadingContext context) {
        IEventBus modEventBus = context.getModEventBus();

        // 客户端尽早注册机械动力无缝精灵图（必须在贴图图集拼接前执行）
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> ModSpriteShifts::init);

        // 1. 通用初始化事件
        modEventBus.addListener(this::commonSetup);

        // 2. 内容注册
        ModCreativeModeTabs.register(modEventBus);
        ModItems.register(modEventBus);
        ModBlocks.register(modEventBus);
        ModBlockEntities.register(modEventBus);
        ModEntities.register(modEventBus);
        ModMenuTypes.register(modEventBus);
        ModSounds.register(modEventBus);
        ModEffects.register(modEventBus);
        ModRecipes.register(modEventBus);

        // 3. Registrate 注册表挂载
        REGISTRATE.registerEventListeners(modEventBus);

        // 4. 全局 FORGE 事件总线
        MinecraftForge.EVENT_BUS.register(this);

        // 5. 配置文件
        context.registerConfig(ModConfig.Type.COMMON, Config.SPEC);

        // 6. 数据生成器
        modEventBus.addListener(ModDataGenerator::gatherData);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(ModMessages::register);
        LOGGER.info("[{}] 通用生命周期初始化完成 (Common Setup Finished).", MOD_ID);
    }

    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        LOGGER.info("[{}] 服务器环境已就绪 (Server Starting).", MOD_ID);
    }

    @SubscribeEvent
    public void onServerStopped(ServerStoppedEvent event) {
        SimpleChannelBus.clearAll();
        WirelessNetworkManager.clearAll();
        MicrophoneBlockEntity.clearAll();
        LOGGER.info("[{}] 已清理通道总线与无线网络静态缓存 (Server Stopped).", MOD_ID);
    }
}
