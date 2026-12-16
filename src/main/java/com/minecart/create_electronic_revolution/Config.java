package com.minecart.create_electronic_revolution;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.config.ModConfigEvent;

/**
 * 模组通用配置类（Common Config）。
 *
 * <p>对应生成配置文件：{@code config/create_electronic_revolution-common.toml}。
 * 所有字段都用 {@code public static final ForgeConfigSpec.xxxValue} 暴露，
 * 其它类可以直接读取 {@code Config.XXX.get()}，无需再包一层缓存字段。</p>
 */
@Mod.EventBusSubscriber(modid = CreateElectronicRevolution.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class Config {

    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    // ==================== 调试 ====================

    public static final ForgeConfigSpec.BooleanValue DEBUG_LOGGING;

    // ==================== 机器参数 ====================

    public static final ForgeConfigSpec.IntValue DEFAULT_ENERGY_USAGE;

    static {
        BUILDER.push("debug");
        DEBUG_LOGGING = BUILDER
                .comment("是否输出详细调试日志，正式游玩建议关闭")
                .define("debugLogging", false);
        BUILDER.pop();

        BUILDER.push("machines");
        DEFAULT_ENERGY_USAGE = BUILDER
                .comment("机器每 tick 的基础能耗 (FE/tick)")
                .defineInRange("defaultEnergyUsage", 20, 0, 100000);
        BUILDER.pop();
    }

    public static final ForgeConfigSpec SPEC = BUILDER.build();

    @SubscribeEvent
    static void onLoad(final ModConfigEvent event) {
        CreateElectronicRevolution.LOGGER.debug("[{}] 配置文件加载完成。", CreateElectronicRevolution.MOD_ID);
    }
}
