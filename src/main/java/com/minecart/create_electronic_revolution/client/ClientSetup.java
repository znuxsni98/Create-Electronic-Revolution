package com.minecart.create_electronic_revolution.client;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * 客户端专属注册中心。
 *
 * <p>本类只在物理客户端加载（{@code Dist.CLIENT}），集中负责
 * MenuScreens、EntityRenderers、BlockEntityRenderers、HUD 与按键绑定等纯客户端绑定。
 * <b>服务端类里绝对不要引用本类</b>，否则专用服务器会因为加载到客户端类而崩溃。</p>
 */
@Mod.EventBusSubscriber(modid = CreateElectronicRevolution.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClientSetup {

    /**
     * 客户端初始化阶段。
     *
     * <p>界面/渲染器注册一律放进 {@code event.enqueueWork(...)}，
     * 避免在并行的模组加载线程里直接操作客户端注册表。</p>
     */
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(ClientSetup::registerScreens);
    }

    /**
     * 把 MenuType 与 Screen 绑定起来。
     *
     * <p>Menu 是客户端与服务端之间同步槽位数据的「数据管道」，
     * Screen 是玩家真正看到的「视觉窗口」；
     * 只有在这里注册过，玩家打开对应容器时才会出现界面。</p>
     */
    private static void registerScreens() {
        // TODO: 例如
        // MenuScreens.register(ModMenuTypes.EXAMPLE_MENU.get(), ExampleScreen::new);
    }

    /**
     * 绑定实体渲染器。新增实体后必须在这里登记，否则实体出现时客户端会崩。
     */
    @SubscribeEvent
    public static void onRegisterRenderers(net.minecraftforge.client.event.EntityRenderersEvent.RegisterRenderers event) {
        // TODO: 例如
        // event.registerEntityRenderer(ModEntities.EXAMPLE.get(), ExampleRenderer::new);
    }
}
