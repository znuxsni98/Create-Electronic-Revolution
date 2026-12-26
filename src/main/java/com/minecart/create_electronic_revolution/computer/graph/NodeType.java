package com.minecart.create_electronic_revolution.computer.graph;

/**
 * 节点类型目录：覆盖 I/O（含变量、频段与机械动力无线红石发射）、数学、逻辑、时序、调试与封装子图节点。
 */
public enum NodeType {

    // ===== 1. 输入 / 输出与变量 (I/O) =====
    CONSTANT("constant", Category.IO, false, new String[]{}, new String[]{"输出"}),
    UI_BUTTON("ui_button", Category.IO, false, new String[]{}, new String[]{"信号"}),
    UI_SWITCH("ui_switch", Category.IO, false, new String[]{}, new String[]{"状态"}),
    VAR_GET("var_get", Category.IO, false, new String[]{}, new String[]{"值"}),
    VAR_SET("var_set", Category.IO, false, new String[]{"值"}, new String[]{"透传"}),
    REDSTONE_IN("redstone_in", Category.IO, false, new String[]{}, new String[]{"强度"}),
    REDSTONE_OUT("redstone_out", Category.IO, false, new String[]{"强度"}, new String[]{}),
    ITEM_PARAM("item_param", Category.IO, false, new String[]{}, new String[]{"物品"}),
    ITEM_TAG_PARAM("item_tag_param", Category.IO, false, new String[]{}, new String[]{"类型"}),

    // ===== 1.5 网络与设备控制 (Network) =====
    NET_DEVICE_READ("net_device_read", Category.NETWORK, false, new String[]{}, new String[]{"数据"}),
    NET_DEVICE_ACTUATE("net_device_actuate", Category.NETWORK, false, new String[]{"控制"}, new String[]{}),
    CHANNEL_IN("channel_in", Category.NETWORK, false, new String[]{}, new String[]{"信号"}),
    CHANNEL_OUT("channel_out", Category.NETWORK, false, new String[]{"信号"}, new String[]{}),
    CREATE_LINK_OUT("create_link_out", Category.NETWORK, false, new String[]{"触发"}, new String[]{}),
    CREATE_LINK_IN("create_link_in", Category.NETWORK, false, new String[]{}, new String[]{"信号"}),
    STOCK_READ("stock_read", Category.NETWORK, false, new String[]{}, new String[]{"库存"}),
    STOCK_ITEM_COUNT("stock_item_count", Category.NETWORK, false, new String[]{"物品"}, new String[]{"数量"}),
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
    RANDOM("random", Category.MATH, false, new String[]{"最小", "最大"}, new String[]{"随机"}),
    SQRT("sqrt", Category.MATH, false, new String[]{"输入"}, new String[]{"根"}),
    POW("pow", Category.MATH, false, new String[]{"底数", "指数"}, new String[]{"幂"}),
    COS("cos", Category.MATH, false, new String[]{"角度"}, new String[]{"余弦"}),
    FLOOR("floor", Category.MATH, false, new String[]{"输入"}, new String[]{"整数"}),
    CEIL("ceil", Category.MATH, false, new String[]{"输入"}, new String[]{"整数"}),
    LERP("lerp", Category.MATH, false, new String[]{"A", "B", "比例"}, new String[]{"值"}),
    SIGN("sign", Category.MATH, false, new String[]{"输入"}, new String[]{"符号"}),
    NEGATE("negate", Category.MATH, false, new String[]{"输入"}, new String[]{"负值"}),
    FRAC("frac", Category.MATH, false, new String[]{"输入"}, new String[]{"小数"}),
    TAN("tan", Category.MATH, false, new String[]{"角度"}, new String[]{"正切"}),
    EXP("exp", Category.MATH, false, new String[]{"输入"}, new String[]{"指数"}),
    LOG("log", Category.MATH, false, new String[]{"输入"}, new String[]{"对数"}),
    DEADZONE("deadzone", Category.MATH, false, new String[]{"输入", "阈值"}, new String[]{"结果"}),
    STEP("step", Category.MATH, false, new String[]{"输入", "阈值"}, new String[]{"阶跃"}),
    WRAP("wrap", Category.MATH, false, new String[]{"输入", "最小", "最大"}, new String[]{"循环"}),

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
    IN_RANGE("in_range", Category.LOGIC, false, new String[]{"值", "最小", "最大"}, new String[]{"真假"}),
    EQ("eq", Category.LOGIC, false, new String[]{"A", "B"}, new String[]{"真假"}),
    NEQ("neq", Category.LOGIC, false, new String[]{"A", "B"}, new String[]{"真假"}),
    GT("gt", Category.LOGIC, false, new String[]{"A", "B"}, new String[]{"真假"}),
    GTE("gte", Category.LOGIC, false, new String[]{"A", "B"}, new String[]{"真假"}),
    LT("lt", Category.LOGIC, false, new String[]{"A", "B"}, new String[]{"真假"}),
    LTE("lte", Category.LOGIC, false, new String[]{"A", "B"}, new String[]{"真假"}),
    XNOR("xnor", Category.LOGIC, false, new String[]{"A", "B"}, new String[]{"结果"}),
    IS_ZERO("is_zero", Category.LOGIC, false, new String[]{"输入"}, new String[]{"真假"}),

    // ===== 4. 时序与进阶控制 (Timing - 需紫水晶晶体管解锁) =====
    DELAY("delay", Category.TIMING, true, new String[]{"输入"}, new String[]{"输出"}),
    LATCH("latch", Category.TIMING, true, new String[]{"置位S", "复位R"}, new String[]{"状态"}),
    PULSE("pulse", Category.TIMING, true, new String[]{"触发"}, new String[]{"脉冲"}),
    COUNTER("counter", Category.TIMING, true, new String[]{"计数", "归零"}, new String[]{"累计"}),
    CLOCK("clock", Category.TIMING, true, new String[]{"启用"}, new String[]{"节拍"}),
    SMOOTH("smooth", Category.TIMING, true, new String[]{"输入"}, new String[]{"平滑"}),
    EDGE_DETECT("edge_detect", Category.TIMING, true, new String[]{"信号"}, new String[]{"沿脉冲"}),
    PID("pid", Category.TIMING, true, new String[]{"设定值", "反馈值"}, new String[]{"控制量"}),
    MEM_HOLD("mem_hold", Category.TIMING, true, new String[]{"输入", "锁存"}, new String[]{"保持"}),
    DIFF("diff", Category.TIMING, true, new String[]{"输入"}, new String[]{"增量"}),
    RISING_EDGE("rising_edge", Category.TIMING, true, new String[]{"信号"}, new String[]{"脉冲"}),
    FALLING_EDGE("falling_edge", Category.TIMING, true, new String[]{"信号"}, new String[]{"脉冲"}),
    TOGGLE("toggle", Category.TIMING, true, new String[]{"触发", "复位"}, new String[]{"状态"}),
    INTEGRATOR("integrator", Category.TIMING, true, new String[]{"增量", "复位"}, new String[]{"累计"}),

    // ===== 4.5 显示 / 音频 (Display & Audio) =====
    SPEAKER_BROADCAST("speaker_broadcast", Category.AUDIO, false, new String[]{"触发"}, new String[]{}),
    SPEAKER_VOLUME("speaker_volume", Category.AUDIO, false, new String[]{"音量"}, new String[]{}),
    SPEAKER_TRACK("speaker_track", Category.AUDIO, false, new String[]{"曲目"}, new String[]{}),
    AUDIO_PLAY_IMPORT("audio_play_import", Category.AUDIO, false, new String[]{"触发", "音量"}, new String[]{}),
    AUDIO_VOICE_CASSIE("audio_voice_cassie", Category.AUDIO, false, new String[]{"触发", "文本", "数值", "音量"}, new String[]{"输出"}),
    BEACON_CONTROL("beacon_control", Category.AUDIO, false, new String[]{"开关"}, new String[]{}),
    DISPLAY_CONFIG("display_config", Category.DISPLAY, false, new String[]{"启用"}, new String[]{"输出"}),
    DISPLAY_WRITE("display_write", Category.DISPLAY, false, new String[]{"数值"}, new String[]{"输出"}),
    DISPLAY_BAR("display_bar", Category.DISPLAY, false, new String[]{"当前", "满值"}, new String[]{"百分比"}),
    DISPLAY_STATUS("display_status", Category.DISPLAY, false, new String[]{"状态"}, new String[]{"输出"}),
    DISPLAY_TEXT("display_text", Category.DISPLAY, false, new String[]{"触发"}, new String[]{"输出"}),
    DISPLAY_TITLE("display_title", Category.DISPLAY, false, new String[]{"触发"}, new String[]{"输出"}),
    DISPLAY_THEME("display_theme", Category.DISPLAY, false, new String[]{"告警"}, new String[]{"输出"}),
    DISPLAY_CLEAR("display_clear", Category.DISPLAY, false, new String[]{"息屏"}, new String[]{"输出"}),
    GFX_PIXEL("gfx_pixel", Category.DISPLAY, false, new String[]{"X", "Y", "颜色"}, new String[]{"输出"}),
    GFX_RECT("gfx_rect", Category.DISPLAY, false, new String[]{"X", "Y", "宽", "高", "颜色"}, new String[]{"输出"}),
    GFX_LINE("gfx_line", Category.DISPLAY, false, new String[]{"X1", "Y1", "X2", "Y2", "颜色"}, new String[]{"输出"}),
    GFX_TEXT("gfx_text", Category.DISPLAY, false, new String[]{"X", "Y", "颜色"}, new String[]{"输出"}),
    GFX_IMAGE("gfx_image", Category.DISPLAY, false, new String[]{"X", "Y", "宽", "高", "显示"}, new String[]{"输出"}),

    // ===== 5. 调试 (Debug) =====
    PROBE("probe", Category.DEBUG, false, new String[]{"监测"}, new String[]{"透传"}),
    OUTPUT_DISPLAY("output_display", Category.DEBUG, false, new String[]{"输入1"}, new String[]{"输出1"}),

    // ===== 5.5 列表与文本处理 (Data) =====
    TEXT_CONST("text_const", Category.DATA, false, new String[]{}, new String[]{"文本"}),
    LIST_CREATE("list_create", Category.DATA, false, new String[]{"A", "B", "C"}, new String[]{"列表"}),
    LIST_APPEND("list_append", Category.DATA, false, new String[]{"列表", "元素"}, new String[]{"新列表"}),
    LIST_GET("list_get", Category.DATA, false, new String[]{"列表", "索引"}, new String[]{"元素"}),
    LIST_LENGTH("list_length", Category.DATA, false, new String[]{"列表"}, new String[]{"长度"}),
    LIST_SLICE("list_slice", Category.DATA, false, new String[]{"列表", "起始", "结束"}, new String[]{"子列表"}),
    LIST_JOIN("list_join", Category.DATA, false, new String[]{"列表"}, new String[]{"文本"}),
    STR_COMPARE("str_compare", Category.DATA, false, new String[]{"文本A", "文本B"}, new String[]{"匹配"}),
    STR_CONTAINS("str_contains", Category.DATA, false, new String[]{"文本", "关键词"}, new String[]{"包含"}),
    STR_SPLIT("str_split", Category.DATA, false, new String[]{"文本"}, new String[]{"列表"}),
    STR_LENGTH("str_length", Category.DATA, false, new String[]{"文本"}, new String[]{"长度"}),
    CHAT_READ("chat_read", Category.DATA, false, new String[]{}, new String[]{"文本"}),

    // ===== 6. 封装模块、子结构调用与内部端口 (Module) =====
    SUB_INPUT("sub_input", Category.MODULE, false, new String[]{}, new String[]{"信号"}),
    SUB_OUTPUT("sub_output", Category.MODULE, false, new String[]{"信号"}, new String[]{}),
    SUBGRAPH("subgraph", Category.MODULE, false, new String[]{}, new String[]{}),
    FILE_CALL("file_call", Category.MODULE, false, new String[]{"入参1", "入参2", "入参3", "入参4"}, new String[]{"结果1", "结果2", "结果3"}),
    FILE_INPUT("file_input", Category.MODULE, false, new String[]{}, new String[]{"入参1", "入参2", "入参3", "入参4"}),
    FILE_OUTPUT("file_output", Category.MODULE, false, new String[]{"结果1", "结果2", "结果3"}, new String[]{}),
    FILE_BUS_SEND("file_bus_send", Category.MODULE, false, new String[]{"数值"}, new String[]{"透传"}),
    FILE_BUS_RECV("file_bus_recv", Category.MODULE, false, new String[]{}, new String[]{"数值"}),
    GROUP_DEVICE_READ("group_device_read", Category.NETWORK, false, new String[]{}, new String[]{"设备1", "设备2", "设备3", "设备4"}),
    GROUP_DEVICE_ACTUATE("group_device_actuate", Category.NETWORK, false, new String[]{"设备1", "设备2", "设备3", "设备4"}, new String[]{}),
    BUS_HUB("bus_hub", Category.MODULE, false, new String[]{"口1", "口2", "口3", "口4", "口5", "口6"}, new String[]{"口1", "口2", "口3", "口4", "口5", "口6"}),
    MOUNT_POSE("mount_pose", Category.DISPLAY, false, new String[]{"动作号", "触发"}, new String[]{}),
    MOUNT_ANGLE("mount_angle", Category.DISPLAY, false, new String[]{"偏航Yaw", "俯仰Pitch"}, new String[]{});

    public enum Category {
        IO("io", 0xFF4A6B82),
        MATH("math", 0xFF9E7B3B),
        LOGIC("logic", 0xFF517552),
        TIMING("timing", 0xFF795694),
        NETWORK("network", 0xFF3E7A7C),
        DISPLAY("display", 0xFF3E7A9E),
        AUDIO("audio", 0xFF9E5A7B),
        DATA("data", 0xFF3E7A62),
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
            case ADD, SUB, MUL, DIV, MIN, MAX, MOD, AVG, COMPARE, DEADZONE, STEP, EQ, NEQ, GT, GTE, LT, LTE, XNOR -> true;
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

    public String getDescription() {
        return switch (this) {
            case CONSTANT -> "输出固定的常数值（可点击数值手动输入）";
            case UI_BUTTON -> "画布内可点击的虚拟按钮节点（点击切换 0 / 1 输出信号，适合调试与手动触发）";
            case UI_SWITCH -> "画布内可点击的拨动开关节点（点击切换 开 1 / 关 0，右键可自定义名称）";
            case TEXT_CONST -> "输出固定文本字符串（点击参数栏编辑，可连入语音合成播报或字符串节点）";
            case VAR_GET -> "读取持久化变量的值";
            case VAR_SET -> "将输入值写入持久化变量并透传";
            case REDSTONE_IN -> "读取主控台周围最大红石强度 (0~15)";
            case REDSTONE_OUT -> "向主控台周围输出红石强度 (0~15)";
            case ITEM_PARAM -> "物品参数节点：点击选择物品（可连线至仓储库存读取节点）";
            case ITEM_TAG_PARAM -> "物品类型/标签参数：例如 #forge:ingots/iron 或 #minecraft:planks";
            case NET_DEVICE_READ -> "按名称/ID读取无线网络连接器采集的数据";
            case NET_DEVICE_ACTUATE -> "按名称/ID远程控制设备（无输入时不改变设备）";
            case CHANNEL_IN -> "从字符串信道总线读取数值";
            case CHANNEL_OUT -> "向字符串信道总线写入数值（无输入时不写入）";
            case SPEAKER_BROADCAST -> "触发指定频道的工业音响，并可自定义聊天框/标题/副标题/顶部横幅广播内容";
            case DISPLAY_WRITE -> "向指定显示屏频道写入实时数值，驱动工业显示器的数值/进度条/状态灯行";
            case DISPLAY_TEXT -> "当触发信号有效时，向指定显示屏文本频道推送自定义文字（格式：频道|文本）";
            case SPEAKER_VOLUME -> "动态调节指定频道工业音响的播放音量（输入 0~100 百分比）";
            case SPEAKER_TRACK -> "按曲目序号动态切换指定频道工业音响的播放音频";
            case BEACON_CONTROL -> "通过指定频道直接启停旋转警报灯（>= 0.5 开启）";
            case DISPLAY_CONFIG -> "在计算机中集中配置目标显示屏的标题、主题色与监控行（点击参数栏打开配置）";
            case DISPLAY_BAR -> "计算当前值/满值百分比并写入指定显示屏进度条频道";
            case DISPLAY_STATUS -> "将布尔信号转换为 0/1 并写入指定显示屏状态灯频道";
            case DISPLAY_TITLE -> "当触发信号有效时动态修改目标显示屏的顶部标题（格式：频道|标题）";
            case DISPLAY_THEME -> "控制指定显示屏频道的主题色（0=绿 1=黄 2=蓝 3=红，或逻辑告警自动切红）";
            case GFX_PIXEL -> "在显示屏坐标 (0~100) 绘制单个像素点（颜色为十六进制整数或预设色号）";
            case GFX_RECT -> "在显示屏坐标 (0~100) 绘制自由矩形色块（CC 电脑风格基础图形）";
            case GFX_LINE -> "在显示屏两点 (X1,Y1)-(X2,Y2) 之间绘制直线";
            case GFX_TEXT -> "在显示屏任意坐标 (X,Y) 绘制自由定位文本（参数填 频道|文本）";
            case GFX_IMAGE -> "在显示屏绘制导入的 PNG 图片（放入 config/create_electronic_revolution/images/，参数填 频道|文件名）";
            case AUDIO_PLAY_IMPORT -> "播放导入的 WAV 音频（放入 config/create_electronic_revolution/audio/，参数填 文件名）";
            case AUDIO_VOICE_CASSIE -> "语音合成播报（未完成）：上升沿触发，当前使用 Minecraft 自带讲述人朗读，支持 {val} 数值插入";
            case DISPLAY_CLEAR -> "当息屏信号 >= 0.5 时熄灭或清空指定频道工业显示器";
            case CREATE_LINK_OUT -> "向机械动力无线红石网络发射信号";
            case CREATE_LINK_IN -> "监听机械动力无线红石网络信号";
            case STOCK_READ -> "读取机械动力仓储库存（左侧选物品/右侧改名称，未选物品读总量）";
            case STOCK_ITEM_COUNT -> "按物品/标签读取机械动力仓储库存（可连入物品参数或直接点击设置）";
            case STOCK_REQUEST -> "触发红石发包器请求（无输入时不触发）";
            case TRAIN_STATUS -> "读取列车站台/轨道观测器到站状态";
            case ADD -> "输出 A + B";
            case SUB -> "输出 A - B";
            case MUL -> "输出 A × B";
            case DIV -> "输出 A ÷ B（除数为 0 时输出 0）";
            case ABS -> "输出输入值的绝对值";
            case MIN -> "输出 A 与 B 中较小的值";
            case MAX -> "输出 A 与 B 中较大的值";
            case CLAMP -> "将输入限制在 [最小, 最大] 区间（点击手动输入）";
            case MAP -> "将输入按预设区间线性映射";
            case ROUND -> "对输入四舍五入取整";
            case MOD -> "输出 A 除以 B 的余数";
            case SIN -> "输出角度（度）的正弦值";
            case AVG -> "输出 A 与 B 的平均值";
            case RANDOM -> "在 [最小, 最大] 间生成随机数（未连线默认 0~1）";
            case SQRT -> "输出输入值的平方根（负数按 0 处理）";
            case POW -> "输出 底数 的 指数 次幂";
            case COS -> "输出角度（度）的余弦值";
            case FLOOR -> "向下取整为不大于输入的最大整数";
            case CEIL -> "向上取整为不小于输入的最小整数";
            case LERP -> "按比例(0~1)在 A 与 B 之间线性插值";
            case SIGN -> "正数输出 1，负数输出 -1，0 输出 0";
            case NEGATE -> "输出输入的相反数 (-x)";
            case FRAC -> "输出输入的小数部分 (x - floor(x))";
            case TAN -> "输出角度（度）的正切值";
            case EXP -> "输出自然指数 e^x";
            case LOG -> "输出自然对数 ln(x)（非正数按 0 处理）";
            case DEADZONE -> "绝对值小于阈值时输出 0，否则透传";
            case STEP -> "输入 ≥ 阈值时输出 1，否则输出 0";
            case WRAP -> "将输入循环取模映射到 [最小, 最大) 区间";
            case COMPARE -> "比较 A 与 B，满足条件输出 1，否则 0";
            case AND -> "A 和 B 都非 0 时输出 1";
            case OR -> "A 或 B 任一非 0 时输出 1";
            case XOR -> "A 与 B 布尔状态不同时输出 1";
            case NOT -> "输入为 0 时输出 1，否则输出 0";
            case NAND -> "A 和 B 都非 0 时输出 0，否则输出 1";
            case NOR -> "A 和 B 都为 0 时输出 1，否则输出 0";
            case SWITCH -> "条件非 0 输出真值，否则输出假值";
            case HYSTERESIS -> "双阈值施密特触发器防抖开关（点击手动输入）";
            case IN_RANGE -> "当 最小 ≤ 值 ≤ 最大 时输出 1，否则输出 0";
            case EQ -> "判断 A 是否等于 B";
            case NEQ -> "判断 A 是否不等于 B";
            case GT -> "判断 A 是否大于 B";
            case GTE -> "判断 A 是否大于等于 B";
            case LT -> "判断 A 是否小于 B";
            case LTE -> "判断 A 是否小于等于 B";
            case XNOR -> "同或门：A 与 B 布尔状态相同时输出 1";
            case IS_ZERO -> "判断输入是否近似等于 0";
            case DELAY -> "将输入信号延迟指定刻数后输出";
            case LATCH -> "RS 锁存器：置位S置1，复位R清0";
            case PULSE -> "输入上升沿时输出指定刻数的脉冲";
            case COUNTER -> "计数输入上升沿时累计加 1，归零非 0 时清 0";
            case CLOCK -> "启用时按设定周期输出方波/脉冲节拍";
            case SMOOTH -> "对输入进行指数平滑滤波";
            case EDGE_DETECT -> "检测上升沿/跳变并输出单周期脉冲";
            case PID -> "PID 比例积分闭环控制器（点击手动输入 Kp/Ki）";
            case MEM_HOLD -> "锁存非 0 时保持上次数值，否则跟随输入";
            case DIFF -> "输出当前值与上一周期值的差值";
            case RISING_EDGE -> "信号从 0 变为 1 时输出一拍脉冲";
            case FALLING_EDGE -> "信号从 1 变为 0 时输出一拍脉冲";
            case TOGGLE -> "触发信号上升沿时翻转输出 0/1，复位端清零";
            case INTEGRATOR -> "每拍累加增量输入值，复位端清零";
            case PROBE -> "实时监测信号并原样透传";
            case OUTPUT_DISPLAY -> "多通道实时数值显示并透传";
            case SUB_INPUT -> "封装模块内部输入端口";
            case SUB_OUTPUT -> "封装模块内部输出端口";
            case SUBGRAPH -> "双击进入查看或编辑封装模块内部逻辑";
            case LIST_CREATE -> "创建列表：将连入项或参数文本（逗号分隔）组装为列表";
            case LIST_APPEND -> "列表追加：向列表末尾追加一个新元素并输出新列表";
            case LIST_GET -> "列表取值：按 0 起始索引读取列表中的指定元素";
            case LIST_LENGTH -> "列表长度：返回当前列表包含的元素个数";
            case LIST_SLICE -> "列表截取：按 [起始, 结束) 索引截取子列表";
            case LIST_JOIN -> "列表拼合：按参数分隔符（默认逗号）将列表拼合为文本";
            case STR_COMPARE -> "文本比较：比较两段文本（参数填 eq/neq/contains/starts/ends，默认 eq）";
            case STR_CONTAINS -> "文本包含：判断源文本是否包含关键词（可连线或在参数栏填写）";
            case STR_SPLIT -> "文本拆分：按参数分隔符（默认逗号）将文本拆分为列表";
            case STR_LENGTH -> "文本长度：返回输入文本的字符数量";
            case CHAT_READ -> "频道文本读取：读取麦克风或显示屏文本频道中的最新字符串";
            case FILE_CALL -> "子结构调用：调用同计算机项目树中的指定 .cer 文件，传入最多 3 路参数并接收 2 路返回值";
            case FILE_INPUT -> "子结构入口：接收来自其他子结构 FILE_CALL 传入的 3 路参数";
            case FILE_OUTPUT -> "子结构出口：将最多 2 路计算结果返回给调用方子结构";
            case FILE_BUS_SEND -> "内部总线发送：向同计算机共享内部总线写入命名信号，供其他子结构直接读取";
            case FILE_BUS_RECV -> "内部总线接收：从同计算机共享内部总线读取其他子结构写入的命名信号";
            case GROUP_DEVICE_READ -> "分组设备读取：将设备分组内的全部读取类设备合并为一个多输出节点";
            case GROUP_DEVICE_ACTUATE -> "分组设备控制：将设备分组内的全部控制类设备合并为一个多输入节点";
            case BUS_HUB -> "长方形集线器节点：可调 1~6 个命名接口（名称显示在左侧），靠近节点/集线器自动吸附连线并联动移动";
            case MOUNT_POSE -> "万向动作控制：触发万向控制台/屏幕平滑过渡至指定预制动作姿态";
            case MOUNT_ANGLE -> "万向角度控制：实时向万向控制台/屏幕输出偏航/俯仰角度并平滑过渡";
        };
    }

    /** 返回节点在节点栏中的内置整理子分组名称 */
    public String getSubGroup() {
        return switch (this) {
            case CONSTANT, VAR_GET, VAR_SET -> "基础与变量";
            case REDSTONE_IN, REDSTONE_OUT, ITEM_PARAM, ITEM_TAG_PARAM -> "红石与物品";
            case NET_DEVICE_READ, NET_DEVICE_ACTUATE, GROUP_DEVICE_READ, GROUP_DEVICE_ACTUATE -> "有线/无线设备";
            case CHANNEL_IN, CHANNEL_OUT, CREATE_LINK_IN, CREATE_LINK_OUT -> "频道与无线红石";
            case STOCK_READ, STOCK_ITEM_COUNT, STOCK_REQUEST, TRAIN_STATUS -> "机械动力物流";
            case ADD, SUB, MUL, DIV, MOD, NEGATE, AVG -> "四则基础";
            case MIN, MAX, CLAMP, MAP, LERP, DEADZONE, STEP, WRAP -> "范围与插值";
            case ABS, ROUND, FLOOR, CEIL, FRAC, SIGN, SQRT, POW, EXP, LOG, SIN, COS, TAN, RANDOM -> "进阶数学";
            case COMPARE, EQ, NEQ, GT, GTE, LT, LTE, IN_RANGE, IS_ZERO -> "数值比较";
            case AND, OR, XOR, NOT, NAND, NOR, XNOR, SWITCH, HYSTERESIS -> "布尔与切换";
            case EDGE_DETECT, RISING_EDGE, FALLING_EDGE, PULSE, TOGGLE, LATCH -> "边沿与触发";
            case DELAY, CLOCK, COUNTER, SMOOTH, DIFF, INTEGRATOR, PID, MEM_HOLD -> "计时与闭环";
            case DISPLAY_CONFIG, DISPLAY_WRITE, DISPLAY_BAR, DISPLAY_STATUS, DISPLAY_TEXT, DISPLAY_TITLE, DISPLAY_THEME, DISPLAY_CLEAR -> "工业显示屏";
            case SPEAKER_BROADCAST, SPEAKER_VOLUME, SPEAKER_TRACK, BEACON_CONTROL -> "音响与警报";
            case MOUNT_POSE, MOUNT_ANGLE -> "万向机械臂";
            case LIST_CREATE, LIST_APPEND, LIST_GET, LIST_LENGTH, LIST_SLICE, LIST_JOIN -> "列表处理";
            case STR_COMPARE, STR_CONTAINS, STR_SPLIT, STR_LENGTH, CHAT_READ -> "文本与聊天";
            case FILE_CALL, FILE_INPUT, FILE_OUTPUT, FILE_BUS_SEND, FILE_BUS_RECV -> "多文件协作";
            case SUBGRAPH, SUB_INPUT, SUB_OUTPUT, BUS_HUB -> "封装与集线器";
            default -> "其他";
        };
    }
}
