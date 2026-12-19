package com.minecart.create_electronic_revolution.computer.graph;

/**
 * 节点类型目录：覆盖 I/O（含变量、频段与机械动力无线红石发射）、数学、逻辑、时序、调试与封装子图节点。
 */
public enum NodeType {

    // ===== 1. 输入 / 输出与变量 (I/O) =====
    CONSTANT("constant", Category.IO, false, new String[]{}, new String[]{"输出"}),
    VAR_GET("var_get", Category.IO, false, new String[]{}, new String[]{"值"}),
    VAR_SET("var_set", Category.IO, false, new String[]{"值"}, new String[]{"透传"}),
    REDSTONE_IN("redstone_in", Category.IO, false, new String[]{}, new String[]{"强度"}),
    REDSTONE_OUT("redstone_out", Category.IO, false, new String[]{"强度"}, new String[]{}),

    // ===== 1.5 网络与设备控制 (Network) =====
    NET_DEVICE_READ("net_device_read", Category.NETWORK, false, new String[]{}, new String[]{"数据"}),
    NET_DEVICE_ACTUATE("net_device_actuate", Category.NETWORK, false, new String[]{"控制"}, new String[]{}),
    CHANNEL_IN("channel_in", Category.NETWORK, false, new String[]{}, new String[]{"信号"}),
    CHANNEL_OUT("channel_out", Category.NETWORK, false, new String[]{"信号"}, new String[]{}),
    CREATE_LINK_OUT("create_link_out", Category.NETWORK, false, new String[]{"触发"}, new String[]{}),
    CREATE_LINK_IN("create_link_in", Category.NETWORK, false, new String[]{}, new String[]{"信号"}),
    STOCK_READ("stock_read", Category.NETWORK, false, new String[]{}, new String[]{"库存"}),
    STOCK_REQUEST("stock_request", Category.NETWORK, false, new String[]{"触发"}, new String[]{"已发"}),
    TRAIN_STATUS("train_status", Category.NETWORK, false, new String[]{}, new String[]{"到站"}),

    // ===== 2. 数学运算 (Math) =====
    ADD("add", Category.MATH, false, new String[]{"A", "B"}, new String[]{"和"}),
    SUB("sub", Category.MATH, false, new String[]{"A", "B"}, new String[]{"差"}),
    MUL("mul", Category.MATH, false, new String[]{"A", "B"}, new String[]{"积"}),
    DIV("div", Category.MATH, false, new String[]{"A", "B"}, new String[]{"商"}),
    ABS("abs", Category.MATH, false, new String[]{"输入"}, new String[]{"绝对值"}),
    MIN("min", Category.MATH, false, new String[]{"A", "B"}, new String[]{"较小"}),
    MAX("max", Category.MATH, false, new String[]{"A", "B"}, new String[]{"较大"}),
    CLAMP("clamp", Category.MATH, false, new String[]{"输入"}, new String[]{"结果"}),
    MAP("map", Category.MATH, false, new String[]{"输入"}, new String[]{"映射"}),
    ROUND("round", Category.MATH, false, new String[]{"输入"}, new String[]{"取整"}),
    MOD("mod", Category.MATH, false, new String[]{"A", "B"}, new String[]{"余数"}),
    SIN("sin", Category.MATH, false, new String[]{"角度"}, new String[]{"正弦"}),
    AVG("avg", Category.MATH, false, new String[]{"A", "B"}, new String[]{"均值"}),

    // ===== 3. 逻辑判断 (Logic) =====
    COMPARE("compare", Category.LOGIC, false, new String[]{"A", "B"}, new String[]{"真假"}),
    AND("and", Category.LOGIC, false, new String[]{"A", "B"}, new String[]{"结果"}),
    OR("or", Category.LOGIC, false, new String[]{"A", "B"}, new String[]{"结果"}),
    XOR("xor", Category.LOGIC, false, new String[]{"A", "B"}, new String[]{"结果"}),
    NOT("not", Category.LOGIC, false, new String[]{"输入"}, new String[]{"取反"}),
    NAND("nand", Category.LOGIC, false, new String[]{"A", "B"}, new String[]{"结果"}),
    NOR("nor", Category.LOGIC, false, new String[]{"A", "B"}, new String[]{"结果"}),
    SWITCH("switch", Category.LOGIC, false, new String[]{"条件", "真值", "假值"}, new String[]{"输出"}),
    HYSTERESIS("hysteresis", Category.LOGIC, false, new String[]{"输入"}, new String[]{"开关"}),

    // ===== 4. 时序与进阶控制 (Timing - 需紫水晶晶体管解锁) =====
    DELAY("delay", Category.TIMING, true, new String[]{"输入"}, new String[]{"输出"}),
    LATCH("latch", Category.TIMING, true, new String[]{"置位S", "复位R"}, new String[]{"状态"}),
    PULSE("pulse", Category.TIMING, true, new String[]{"触发"}, new String[]{"脉冲"}),
    COUNTER("counter", Category.TIMING, true, new String[]{"计数", "归零"}, new String[]{"累计"}),
    CLOCK("clock", Category.TIMING, true, new String[]{"启用"}, new String[]{"节拍"}),
    SMOOTH("smooth", Category.TIMING, true, new String[]{"输入"}, new String[]{"平滑"}),
    EDGE_DETECT("edge_detect", Category.TIMING, true, new String[]{"信号"}, new String[]{"沿脉冲"}),
    PID("pid", Category.TIMING, true, new String[]{"设定值", "反馈值"}, new String[]{"控制量"}),

    // ===== 5. 调试 (Debug) =====
    PROBE("probe", Category.DEBUG, false, new String[]{"监测"}, new String[]{"透传"}),
    OUTPUT_DISPLAY("output_display", Category.DEBUG, false, new String[]{"输入1"}, new String[]{"输出1"}),

    // ===== 6. 封装模块与内部端口 (Module) =====
    SUB_INPUT("sub_input", Category.MODULE, false, new String[]{}, new String[]{"信号"}),
    SUB_OUTPUT("sub_output", Category.MODULE, false, new String[]{"信号"}, new String[]{}),
    SUBGRAPH("subgraph", Category.MODULE, false, new String[]{}, new String[]{});

    public enum Category {
        IO("io", 0xFF4A6B82),
        MATH("math", 0xFF9E7B3B),
        LOGIC("logic", 0xFF517552),
        TIMING("timing", 0xFF795694),
        NETWORK("network", 0xFF3E7A7C),
        DEBUG("debug", 0xFF6B5344),
        MODULE("module", 0xFF8C5B38);

        private final String id;
        private final int headerColor;

        Category(String id, int headerColor) {
            this.id = id;
            this.headerColor = headerColor;
        }

        public String getId() {
            return id;
        }

        public int getHeaderColor() {
            return headerColor;
        }

        public String getTranslationKey() {
            return "gui.create_electronic_revolution.node_cat." + id;
        }
    }

    private final String id;
    private final Category category;
    private final boolean requiresTiming;
    private final String[] inputNames;
    private final String[] outputNames;

    NodeType(String id, Category category, boolean requiresTiming, String[] inputNames, String[] outputNames) {
        this.id = id;
        this.category = category;
        this.requiresTiming = requiresTiming;
        this.inputNames = inputNames;
        this.outputNames = outputNames;
    }

    public String getId() {
        return id;
    }

    public Category getCategory() {
        return category;
    }

    public boolean requiresTiming() {
        return requiresTiming;
    }

    public boolean supportsConstantFusion() {
        return switch (this) {
            case ADD, SUB, MUL, DIV, MIN, MAX, MOD, AVG, COMPARE -> true;
            default -> false;
        };
    }

    public String[] getInputNames() {
        return inputNames;
    }

    public String[] getOutputNames() {
        return outputNames;
    }

    public int getInputCount() {
        return inputNames.length;
    }

    public int getOutputCount() {
        return outputNames.length;
    }

    public String getTranslationKey() {
        return "gui.create_electronic_revolution.node." + id;
    }

    public static NodeType byId(String id) {
        for (NodeType type : values()) {
            if (type.id.equals(id)) {
                return type;
            }
        }
        return CONSTANT;
    }
}
