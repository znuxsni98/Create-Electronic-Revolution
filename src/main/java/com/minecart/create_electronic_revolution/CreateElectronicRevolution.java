package com.minecart.create_electronic_revolution;

import com.mojang.logging.LogUtils;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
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
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

/**
 * Create: Electronic Revolution 模组主类（Forge Mod 入口）。
 *
 * <p>负责在模组生命周期初期挂载所有 {@code DeferredRegister} 注册表、事件总线与配置文件。
 * 这里刻意保持“只做装配、不写业务”的风格：具体的注册内容全部散在 {@code init} 包下，
 * 后续新增内容时只需要改对应的注册类，主类基本不用再动。</p>
 */
@Mod(CreateElectronicRevolution.MOD_ID)
public class CreateElectronicRevolution {

    /**
     * 模组的唯一标识符（Mod ID）。
     * 游戏中所有属于本模组的内容命名空间都是它，例如 {@code create_electronic_revolution:xxx}。
     * 必须与 {@code resources/META-INF/mods.toml} 以及 {@code gradle.properties} 中的 mod_id 严格一致。
     */
    public static final String MOD_ID = "create_electronic_revolution";

    /** 全局统一日志输出工具，方便在后台排查 Bug。 */
    public static final Logger LOGGER = LogUtils.getLogger();

    /**
     * Create 生态的 Registrate 注册封装。
     *
     * <p>Create 附属模组几乎都会用到它：它把「方块 + 方块物品 + 创造栏 + 模型数据生成」
     * 打包成一行链式调用，比裸写 {@code DeferredRegister} 省很多样板代码。
     * 这里只创建实例，真正的注册内容交给 {@code init} 包下的类。</p>
     */
    public static final CreateRegistrate REGISTRATE = CreateRegistrate.create(MOD_ID);

    /**
     * 模组主构造函数。
     * Minecraft 在模组加载阶段会自动实例化本类。
     */
    public CreateElectronicRevolution(FMLJavaModLoadingContext context) {
        IEventBus modEventBus = context.getModEventBus();

        // 1. 通用初始化事件
        modEventBus.addListener(this::commonSetup);

        // 2. 内容注册：顺序不重要，但建议保持「物品/方块在前，依赖它们的类型在后」的可读顺序
        ModCreativeModeTabs.register(modEventBus);   // 创造模式物品栏标签页
        ModItems.register(modEventBus);              // 物品
        ModBlocks.register(modEventBus);             // 方块
        ModBlockEntities.register(modEventBus);      // 方块实体
        ModEntities.register(modEventBus);           // 实体
        ModMenuTypes.register(modEventBus);          // 容器菜单
        ModSounds.register(modEventBus);             // 音效
        ModEffects.register(modEventBus);            // 状态效果
        ModRecipes.register(modEventBus);            // 自定义配方类型

        // 3. Registrate 注册表必须挂到模组事件总线上，否则 REGISTRATE 里注册的内容不会生效
        REGISTRATE.registerEventListeners(modEventBus);

        // 4. 全局 FORGE 广播总线：接收服务器启动这类日常游戏事件
        MinecraftForge.EVENT_BUS.register(this);

        // 5. 配置文件：生成 config/create_electronic_revolution-common.toml
        context.registerConfig(ModConfig.Type.COMMON, Config.SPEC);

        // 6. 数据生成器（仅在 runData 任务里生效）
        modEventBus.addListener(ModDataGenerator::gatherData);
    }

    /**
     * 通用初始化阶段（FMLCommonSetupEvent）。
     * 在物品和方块都注册完毕后触发，客户端与服务端都会执行。
     */
    private void commonSetup(final FMLCommonSetupEvent event) {
        // 网络通道必须在工作线程里注册（enqueueWork 会排到主线程队列，避免并发问题）
        event.enqueueWork(ModMessages::register);
        LOGGER.info("[{}] 通用生命周期初始化完成 (Common Setup Finished).", MOD_ID);
    }

    /**
     * 服务器启动事件。
     * 进入单人世界或物理服务器启动时触发。
     */
    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        LOGGER.info("[{}] 服务器环境已就绪 (Server Starting).", MOD_ID);
    }
}
