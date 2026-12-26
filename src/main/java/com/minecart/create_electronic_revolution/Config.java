package com.minecart.create_electronic_revolution;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.config.ModConfigEvent;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 模组通用配置类（Common Config）。
 */
@Mod.EventBusSubscriber(modid = CreateElectronicRevolution.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class Config {

    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    // ==================== 调试与编辑器 ====================

    public static final ForgeConfigSpec.BooleanValue DEBUG_LOGGING;
    public static final ForgeConfigSpec.BooleanValue EDITOR_LEFT_DRAG_PANS;
    public static final ForgeConfigSpec.BooleanValue EDITOR_AUTO_FUSE_CONSTANT;
    public static final ForgeConfigSpec.BooleanValue EDITOR_OVERLAP_WIRE_COLOR;
    public static final ForgeConfigSpec.IntValue EDITOR_LOGIC_MATH_MODE;
    public static final ForgeConfigSpec.BooleanValue EDITOR_SIGNAL_PULSES;
    public static final ForgeConfigSpec.BooleanValue EDITOR_RELATION_HIGHLIGHT;
    public static final ForgeConfigSpec.IntValue EDITOR_RELATION_DEPTH;
    public static final ForgeConfigSpec.IntValue EDITOR_REPLACE_MISMATCH_MODE;
    public static final ForgeConfigSpec.BooleanValue EDITOR_COLLAPSE_BOX_MENU;
    public static final ForgeConfigSpec.ConfigValue<String> EDITOR_CONTEXT_MENU_HIDDEN;
    public static final ForgeConfigSpec.ConfigValue<String> EDITOR_CATEGORY_ORDER;

    // ==================== 机器参数 ====================

    public static final ForgeConfigSpec.IntValue DEFAULT_ENERGY_USAGE;

    // ==================== 无线网络参数 ====================

    public static final ForgeConfigSpec.IntValue WIRELESS_TERMINAL_RANGE;
    public static final ForgeConfigSpec.IntValue WIRELESS_RELAY_RANGE;
    public static final ForgeConfigSpec.IntValue WIRELESS_ADVANCED_RANGE;
    public static final ForgeConfigSpec.IntValue RADIO_HUB_RANGE;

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
        EDITOR_AUTO_FUSE_CONSTANT = BUILDER
                .comment("将常数节点拖拽到二元运算节点上时是否自动融合（如 X+Y 变为 X+3）")
                .define("autoFuseConstant", true);
        EDITOR_OVERLAP_WIRE_COLOR = BUILDER
                .comment("多条连线发生重叠时是否自动为重叠线切换区分颜色")
                .define("overlapWireAutoColor", true);
        EDITOR_LOGIC_MATH_MODE = BUILDER
                .comment("逻辑节点接收数学输入时的处理方式：0=黄框提醒并转0/1（默认），1=静默转0/1（无黄框），2=严格布尔（非0/1按0并黄框警告）")
                .defineInRange("logicMathInputMode", 0, 0, 2);
        EDITOR_SIGNAL_PULSES = BUILDER
                .comment("是否在激活连线上显示从输出端流向输入端的信号小方块")
                .define("signalFlowPulses", true);
        EDITOR_RELATION_HIGHLIGHT = BUILDER
                .comment("选中节点时是否高亮上下游关联节点与连线")
                .define("relationHighlight", true);
        EDITOR_RELATION_DEPTH = BUILDER
                .comment("上下游关联高亮最大层数：0=不限（全部），1~12=显示指定层数")
                .defineInRange("relationHighlightDepth", 0, 0, 12);
        EDITOR_REPLACE_MISMATCH_MODE = BUILDER
                .comment("节点替换时接口不足的处理模式：0=二次确认（默认），1=强制替换并提醒（多余连线变为未连接线），2=只提醒不替换")
                .defineInRange("replaceMismatchMode", 0, 0, 2);
        EDITOR_COLLAPSE_BOX_MENU = BUILDER
                .comment("右键菜单中是否将标签框/便签的缩放改名等操作折叠为单个二级菜单项（默认开启）")
                .define("collapseBoxContextMenu", true);
        EDITOR_CONTEXT_MENU_HIDDEN = BUILDER
                .comment("右键菜单中被玩家隐藏的功能项键名列表（英文逗号分隔）")
                .define("contextMenuHiddenItems", "");
        EDITOR_CATEGORY_ORDER = BUILDER
                .comment("控制终端左侧节点分类栏的自定义顺序（枚举名英文逗号分隔）")
                .define("categoryOrder", "");
        BUILDER.pop();

        BUILDER.push("wireless");
        WIRELESS_TERMINAL_RANGE = BUILDER
                .comment("无线网络终端单跳最大有效通信半径（格）")
                .defineInRange("wirelessTerminalRange", 64, 8, 512);
        WIRELESS_RELAY_RANGE = BUILDER
                .comment("中继站单跳覆盖与接力半径（格）")
                .defineInRange("wirelessRelayRange", 64, 8, 512);
        WIRELESS_ADVANCED_RANGE = BUILDER
                .comment("高级网络无线终端单跳最大有效通信半径（格）")
                .defineInRange("wirelessAdvancedRange", 128, 16, 1024);
        RADIO_HUB_RANGE = BUILDER
                .comment("电波中枢（计算机网络收发基站）的无线覆盖与设备扫描半径（格）")
                .defineInRange("radioHubRange", 96, 16, 512);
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
                .defineInRange("rackBaseEnergyPerTick", 20, 0, 10000);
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
                .comment("每个储存器架提供的频段挂载上限")
                .defineInRange("channelsPerStorageRack", 16, 1, 512);
        MEMORY_SLOTS_PER_STORAGE_RACK = BUILDER
                .comment("每个储存器架提供的持久变量槽位数")
                .defineInRange("memorySlotsPerStorageRack", 32, 1, 1024);

        MINI_MAX_NODES = BUILDER
                .comment("控制终端独立运行时（迷你模式）的最大节点数")
                .defineInRange("miniMaxNodes", 8, 1, 64);
        MINI_MAX_CHANNELS = BUILDER
                .comment("控制终端独立运行时（迷你模式）的最大频段数")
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

    public static boolean isContextMenuItemVisible(String key) {
        if (key == null || key.isEmpty() || !SPEC.isLoaded()) {
            return true;
        }
        String raw = EDITOR_CONTEXT_MENU_HIDDEN.get();
        if (raw == null || raw.isBlank()) {
            return true;
        }
        for (String part : raw.split(",")) {
            if (key.equals(part.trim())) {
                return false;
            }
        }
        return true;
    }

    public static void setContextMenuItemVisible(String key, boolean visible) {
        if (key == null || key.isEmpty() || !SPEC.isLoaded()) {
            return;
        }
        Set<String> hidden = new LinkedHashSet<>();
        String raw = EDITOR_CONTEXT_MENU_HIDDEN.get();
        if (raw != null && !raw.isBlank()) {
            for (String part : raw.split(",")) {
                String clean = part.trim();
                if (!clean.isEmpty()) {
                    hidden.add(clean);
                }
            }
        }
        if (visible) {
            hidden.remove(key);
        } else {
            hidden.add(key);
        }
        EDITOR_CONTEXT_MENU_HIDDEN.set(String.join(",", hidden));
        SPEC.save();
    }

    public static String getCategoryOrderRaw() {
        if (!SPEC.isLoaded()) {
            return "";
        }
        String raw = EDITOR_CATEGORY_ORDER.get();
        return raw == null ? "" : raw;
    }

    public static void setCategoryOrderRaw(String orderCsv) {
        if (!SPEC.isLoaded()) {
            return;
        }
        EDITOR_CATEGORY_ORDER.set(orderCsv == null ? "" : orderCsv);
        SPEC.save();
    }

    public static void resetContextMenuConfig() {
        if (!SPEC.isLoaded()) {
            return;
        }
        EDITOR_COLLAPSE_BOX_MENU.set(true);
        EDITOR_CONTEXT_MENU_HIDDEN.set("");
        SPEC.save();
    }

    @SubscribeEvent
    static void onLoad(final ModConfigEvent event) {
        CreateElectronicRevolution.LOGGER.debug("[{}] 配置文件加载完成。", CreateElectronicRevolution.MOD_ID);
    }
}
