package com.minecart.create_electronic_revolution.content.graph;

/**
 * 简单易懂的节点类型目录：按 5 大分类组织，覆盖基地防御与工厂控制的核心逻辑。
 */
public enum NodeType {

    // ===== 1. 输入 / 输出 (I/O) =====
    CONSTANT("constant", Category.IO, false, new String[]{}, new String[]{"输出"}),
    REDSTONE_IN("redstone_in", Category.IO, false, new String[]{}, new String[]{"强度"}),
    REDSTONE_OUT("redstone_out", Category.IO, false, new String[]{"强度"}, new String[]{}),
    CHANNEL_IN("channel_in", Category.IO, false, new String[]{}, new String[]{"数值"}),
    CHANNEL_OUT("channel_out", Category.IO, false, new String[]{"数值"}, new String[]{}),

    // ===== 2. 数学运算 (Math) =====
    ADD("add", Category.MATH, false, new String[]{"A", "B"}, new String[]{"和"}),
    SUB("sub", Category.MATH, false, new String[]{"A", "B"}, new String[]{"差"}),
    MUL("mul", Category.MATH, false, new String[]{"A", "B"}, new String[]{"积"}),
    DIV("div", Category.MATH, false, new String[]{"A", "B"}, new String[]{"商"}),
    CLAMP("clamp", Category.MATH, false, new String[]{"输入"}, new String[]{"结果"}),

    // ===== 3. 逻辑判断 (Logic) =====
    COMPARE("compare", Category.LOGIC, false, new String[]{"A", "B"}, new String[]{"真假"}),
    AND("and", Category.LOGIC, false, new String[]{"A", "B"}, new String[]{"结果"}),
    OR("or", Category.LOGIC, false, new String[]{"A", "B"}, new String[]{"结果"}),
    NOT("not", Category.LOGIC, false, new String[]{"输入"}, new String[]{"取反"}),
    SWITCH("switch", Category.LOGIC, false, new String[]{"条件", "真值", "假值"}, new String[]{"输出"}),

    // ===== 4. 时序控制 (Timing - 需紫水晶晶体管解锁) =====
    DELAY("delay", Category.TIMING, true, new String[]{"输入"}, new String[]{"输出"}),
    LATCH("latch", Category.TIMING, true, new String[]{"置位S", "复位R"}, new String[]{"状态"}),
    PULSE("pulse", Category.TIMING, true, new String[]{"触发"}, new String[]{"脉冲"}),

    // ===== 5. 调试 (Debug) =====
    PROBE("probe", Category.DEBUG, false, new String[]{"监测"}, new String[]{"透传"});

    public enum Category {
        IO("io", 0xFF3A7CA5),
        MATH("math", 0xFFC2822A),
        LOGIC("logic", 0xFF3D8C5A),
        TIMING("timing", 0xFF8B4CC4),
        DEBUG("debug", 0xFF566370);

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
