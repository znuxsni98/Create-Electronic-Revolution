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
    public static final ForgeConfigSpec.BooleanValue EDITOR_LEFT_DRAG_PANS;
    public static final ForgeConfigSpec.BooleanValue EDITOR_SCRATCH_STYLE;
    public static final ForgeConfigSpec.BooleanValue EDITOR_AUTO_FUSE_CONSTANT;
    public static final ForgeConfigSpec.BooleanValue EDITOR_OVERLAP_WIRE_COLOR;

    // ==================== 机器参数 ====================

    public static final ForgeConfigSpec.IntValue DEFAULT_ENERGY_USAGE;

    // ==================== 计算机机柜参数 ====================

    public static final ForgeConfigSpec.IntValue MAX_CLUSTER_BLOCKS;
    public static final ForgeConfigSpec.IntValue BOOT_DURATION_TICKS;

    public static final ForgeConfigSpec.IntValue POWER_SUPPLY_CAPACITY;
    public static final ForgeConfigSpec.IntValue POWER_SUPPLY_MAX_RECEIVE;
    public static final ForgeConfigSpec.IntValue RACK_BASE_ENERGY_PER_TICK;
    public static final ForgeConfigSpec.IntValue ENERGY_PER_ELECTRON_TUBE;
    public static final ForgeConfigSpec.IntValue ENERGY_PER_AMETHYST_TRANSISTOR;

    public static final ForgeConfigSpec.IntValue NODES_PER_ELECTRON_TUBE;
    public static final ForgeConfigSpec.IntValue NODES_PER_AMETHYST_TRANSISTOR;
    public static final ForgeConfigSpec.IntValue BASE_MAINFRAME_TICK_INTERVAL;

    public static final ForgeConfigSpec.IntValue PROGRAMS_PER_STORAGE_RACK;
    public static final ForgeConfigSpec.IntValue CHANNELS_PER_STORAGE_RACK;
    public static final ForgeConfigSpec.IntValue MEMORY_SLOTS_PER_STORAGE_RACK;

    public static final ForgeConfigSpec.IntValue MINI_MAX_NODES;
    public static final ForgeConfigSpec.IntValue MINI_MAX_CHANNELS;
    public static final ForgeConfigSpec.IntValue MINI_TICK_INTERVAL;
    public static final ForgeConfigSpec.IntValue MINI_ENERGY_CAPACITY;
    public static final ForgeConfigSpec.IntValue MINI_ENERGY_PER_TICK;

    static {
        BUILDER.push("debug");
        DEBUG_LOGGING = BUILDER
                .comment("是否输出详细调试日志，正式游玩建议关闭")
                .define("debugLogging", false);
        BUILDER.pop();

        BUILDER.push("editor");
        EDITOR_LEFT_DRAG_PANS = BUILDER
                .comment("控制终端节点图操作方式：true = 左键拖拽平移、右键框选/选择（默认）；false = 左键框选/选择、右键平移")
                .define("leftDragPansRightSelects", true);
        EDITOR_SCRATCH_STYLE = BUILDER
                .comment("节点图外观风格：false = 机械动力蓝图风格（默认）；true = Scratch 直白积木风格")
                .define("scratchBlockStyle", false);
        EDITOR_AUTO_FUSE_CONSTANT = BUILDER
                .comment("将常数节点拖拽到二元运算节点上时是否自动融合（如 X+Y 变为 X+3）")
                .define("autoFuseConstant", true);
        EDITOR_OVERLAP_WIRE_COLOR = BUILDER
                .comment("多条连线发生重叠时是否自动为重叠线切换区分颜色")
                .define("overlapWireAutoColor", true);
        BUILDER.pop();

        BUILDER.push("machines");
        DEFAULT_ENERGY_USAGE = BUILDER
                .comment("机器每 tick 的基础能耗 (FE/tick)")
                .defineInRange("defaultEnergyUsage", 20, 0, 100000);
        BUILDER.pop();

        BUILDER.push("computer");
        MAX_CLUSTER_BLOCKS = BUILDER
                .comment("单台大型机集群允许连接的最大机柜方块数量")
                .defineInRange("maxClusterBlocks", 64, 4, 256);
        BOOT_DURATION_TICKS = BUILDER
                .comment("主机启动自检耗时 (ticks, 20 ticks = 1 秒)")
                .defineInRange("bootDurationTicks", 40, 1, 600);

        POWER_SUPPLY_CAPACITY = BUILDER
                .comment("单个机柜供电器的内置储电上限 (FE)")
                .defineInRange("powerSupplyCapacity", 100000, 1000, 10000000);
        POWER_SUPPLY_MAX_RECEIVE = BUILDER
                .comment("单个机柜供电器的最大输入功率 (FE/tick)")
                .defineInRange("powerSupplyMaxReceive", 4000, 100, 1000000);
        RACK_BASE_ENERGY_PER_TICK = BUILDER
                .comment("大型机运行时的基础能耗 (FE/tick)")
                .defineInRange("rackBaseEnergyPerTick", 20, 0, 100000);
        ENERGY_PER_ELECTRON_TUBE = BUILDER
                .comment("每个普通电子管增加的能耗 (FE/tick)")
                .defineInRange("energyPerElectronTube", 4, 0, 10000);
        ENERGY_PER_AMETHYST_TRANSISTOR = BUILDER
                .comment("每个紫水晶晶体管增加的能耗 (FE/tick)")
                .defineInRange("energyPerAmethystTransistor", 8, 0, 10000);

        NODES_PER_ELECTRON_TUBE = BUILDER
                .comment("每个普通电子管提供的节点算力上限")
                .defineInRange("nodesPerElectronTube", 8, 1, 256);
        NODES_PER_AMETHYST_TRANSISTOR = BUILDER
                .comment("每个紫水晶晶体管提供的节点算力上限")
                .defineInRange("nodesPerAmethystTransistor", 4, 1, 256);
        BASE_MAINFRAME_TICK_INTERVAL = BUILDER
                .comment("大型机基础求值周期 (ticks)，每插 1 个紫水晶晶体管缩短 1 tick，最低 1 tick (20Hz)")
                .defineInRange("baseMainframeTickInterval", 5, 1, 100);

        PROGRAMS_PER_STORAGE_RACK = BUILDER
                .comment("每个储存器架提供的常驻程序容量")
                .defineInRange("programsPerStorageRack", 4, 1, 64);
        CHANNELS_PER_STORAGE_RACK = BUILDER
                .comment("每个储存器架提供的信道挂载上限")
                .defineInRange("channelsPerStorageRack", 16, 1, 512);
        MEMORY_SLOTS_PER_STORAGE_RACK = BUILDER
                .comment("每个储存器架提供的持久变量槽位数")
                .defineInRange("memorySlotsPerStorageRack", 32, 1, 1024);

        MINI_MAX_NODES = BUILDER
                .comment("控制终端独立运行时（迷你模式）的最大节点数")
                .defineInRange("miniMaxNodes", 8, 1, 64);
        MINI_MAX_CHANNELS = BUILDER
                .comment("控制终端独立运行时（迷你模式）的最大信道数")
                .defineInRange("miniMaxChannels", 2, 1, 32);
        MINI_TICK_INTERVAL = BUILDER
                .comment("控制终端独立运行时（迷你模式）的求值周期 (ticks)")
                .defineInRange("miniTickInterval", 10, 1, 100);
        MINI_ENERGY_CAPACITY = BUILDER
                .comment("控制终端独立运行时内置缓冲电量 (FE)")
                .defineInRange("miniEnergyCapacity", 8000, 100, 1000000);
        MINI_ENERGY_PER_TICK = BUILDER
                .comment("控制终端独立运行时的基础能耗 (FE/tick)，设为 0 可免电测试")
                .defineInRange("miniEnergyPerTick", 4, 0, 10000);
        BUILDER.pop();
    }

    public static final ForgeConfigSpec SPEC = BUILDER.build();

    @SubscribeEvent
    static void onLoad(final ModConfigEvent event) {
        CreateElectronicRevolution.LOGGER.debug("[{}] 配置文件加载完成。", CreateElectronicRevolution.MOD_ID);
    }
}
