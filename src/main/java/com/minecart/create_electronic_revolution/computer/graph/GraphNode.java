package com.minecart.create_electronic_revolution.computer.graph;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 节点图中的单个节点实例（支持普通节点、机械动力无线双物品频率节点、封装端口节点与可复用封装模块 {@link NodeType#SUBGRAPH}）。
 */
public class GraphNode {

    public int id;
    public NodeType type;
    public int x;
    public int y;
    public double paramA;
    public double paramB;
    /** 无线频段名、变量名、封装端口名或封装模块自定义名称。 */
    public String textParam = "";
    /** 兼容机械动力无线红石（CREATE_LINK_OUT）的双物品频率注册名（如 minecraft:redstone）。 */
    public String itemParamA = "";
    public String itemParamB = "";
    /** 常数拖动融合到二元运算引脚 A/B（如 X+Y 融合为 X+3）。 */
    public boolean inlineConstA = false;
    public double inlineValA = 0.0;
    public boolean inlineConstB = false;
    public double inlineValB = 0.0;
    // ===== 音响广播节点（SPEAKER_BROADCAST）专属配置 =====
    public int speakerFlags = SimpleChannelBus.FLAG_CHAT | SimpleChannelBus.FLAG_TITLE;
    public String speakerChat = "[设施广播] 警报已触发";
    public String speakerTitle = "注意";
    public String speakerSubtitle = "设施状态异常";
    public String speakerTopBar = "设施广播运行中";
    // ===== 显示屏配置节点（DISPLAY_CONFIG）专属配置 =====
    public CompoundTag displayConfigNbt = null;
    // ===== 长方形集线器节点（BUS_HUB）与分组设备节点专属配置 =====
    /** BUS_HUB 各端口左侧显示的自定义名称（长度 1..6） */
    public final List<String> hubPortNames = new ArrayList<>();
    /** 若当前节点吸附在某个 BUS_HUB 上，记录该集线器节点 ID，拖动集线器时联动移动 */
    public int snappedToHubId = -1;
    /** GROUP_DEVICE_READ / GROUP_DEVICE_ACTUATE 的引脚频道列表与显示名 */
    public final List<String> groupDeviceFreqs = new ArrayList<>();
    public final List<String> groupPortLabels = new ArrayList<>();

    // ===== 封装模块（SUBGRAPH）专属数据 =====
    /** 关联的封装模块库唯一 ID（用于选择栏修改后同步刷新画布上的所有实例）。 */
    public String moduleId = "";
    public NodeGraph subGraph = null;
    public final List<String> subInputNames = new ArrayList<>();
    /** 每个外部输入引脚映射到内部 [innerNodeId, innerPin]。 */
    public final List<int[]> subInputBindings = new ArrayList<>();
    public final List<String> subOutputNames = new ArrayList<>();
    /** 每个外部输出引脚映射到内部 [innerNodeId, innerPin]。 */
    public final List<int[]> subOutputBindings = new ArrayList<>();

    public GraphNode(int id, NodeType type, int x, int y) {
        this.id = id;
        this.type = type;
        this.x = x;
        this.y = y;
        initDefaults();
    }

    private void initDefaults() {
        switch (type) {
            case CONSTANT -> paramA = 1.0;
            case CLAMP -> {
                paramA = 0.0;
                paramB = 15.0;
            }
            case HYSTERESIS -> {
                paramA = 4.0;
                paramB = 10.0;
            }
            case MAP -> paramA = 0.0;
            case COMPARE -> paramA = 0.0;
            case DELAY, PULSE -> paramA = 5.0;
            case CLOCK -> paramA = 20.0;
            case SMOOTH -> paramA = 0.25;
            case CHANNEL_IN, CHANNEL_OUT -> textParam = "基地.警报";
            case SPEAKER_BROADCAST -> textParam = "alarm";
            case DISPLAY_WRITE -> textParam = "rpm";
            case DISPLAY_TEXT -> textParam = "status|运行正常";
            case SPEAKER_VOLUME, SPEAKER_TRACK -> textParam = "alarm";
            case BUS_HUB -> {
                paramA = 4.0;
                for (int i = 1; i <= 6; i++) hubPortNames.add("接口" + i);
            }
            case MOUNT_POSE, MOUNT_ANGLE -> textParam = "mount_1";
            case BEACON_CONTROL -> textParam = "beacon";
            case DISPLAY_CONFIG -> textParam = "main";
            case DISPLAY_BAR -> textParam = "bar_1";
            case DISPLAY_STATUS -> textParam = "running";
            case DISPLAY_TITLE -> textParam = "main|主控监控";
            case DISPLAY_THEME -> textParam = "main";
            case DISPLAY_CLEAR -> textParam = "main";
            case NET_DEVICE_READ, NET_DEVICE_ACTUATE -> textParam = "link_1";
            case CREATE_LINK_OUT -> {
                itemParamA = "minecraft:redstone";
                itemParamB = "";
            }
            case VAR_GET, VAR_SET -> textParam = "变量1";
            case SUB_INPUT -> textParam = "输入";
            case SUB_OUTPUT -> textParam = "输出";
            case OUTPUT_DISPLAY -> paramA = 0.0;
            case SUBGRAPH -> {
                textParam = "封装模块";
                paramA = 1.0;
            }
            default -> {
                paramA = 0.0;
                paramB = 0.0;
            }
        }
    }

    /**
     * 根据子图内部的 {@link NodeType#SUB_INPUT} 与 {@link NodeType#SUB_OUTPUT} 节点，
     * 按纵坐标从上到下重建封装模块的外部输入/输出引脚列表与显示名称。
     */
    public void rebuildSubgraphPortsFromInner() {
        if (type != NodeType.SUBGRAPH || subGraph == null) {
            return;
        }
        List<GraphNode> ins = new ArrayList<>();
        List<GraphNode> outs = new ArrayList<>();
        for (GraphNode inner : subGraph.getNodes()) {
            if (inner.type == NodeType.SUB_INPUT) {
                ins.add(inner);
            } else if (inner.type == NodeType.SUB_OUTPUT) {
                outs.add(inner);
            }
        }
        Comparator<GraphNode> byY = Comparator.comparingInt((GraphNode n) -> n.y).thenComparingInt(n -> n.id);
        ins.sort(byY);
        outs.sort(byY);

        subInputNames.clear();
        subInputBindings.clear();
        for (int i = 0; i < ins.size(); i++) {
            GraphNode port = ins.get(i);
            String label = (port.textParam == null || port.textParam.isBlank()) ? ("输入" + (i + 1)) : port.textParam.trim();
            subInputNames.add(label);
            subInputBindings.add(new int[]{port.id, 0});
        }

        subOutputNames.clear();
        subOutputBindings.clear();
        for (int i = 0; i < outs.size(); i++) {
            GraphNode port = outs.get(i);
            String label = (port.textParam == null || port.textParam.isBlank()) ? ("输出" + (i + 1)) : port.textParam.trim();
            subOutputNames.add(label);
            subOutputBindings.add(new int[]{port.id, 0});
        }
    }

    public static int scopeWidth(int tier) {
        return switch (Math.max(0, Math.min(2, tier))) {
            case 0 -> 440;
            case 2 -> 960;
            default -> 680;
        };
    }

    public static int scopeHeight(int tier) {
        return switch (Math.max(0, Math.min(2, tier))) {
            case 0 -> 210;
            case 2 -> 420;
            default -> 300;
        };
    }

    public static String scopeTierLabel(int tier) {
        return switch (Math.max(0, Math.min(2, tier))) {
            case 0 -> "小";
            case 2 -> "大";
            default -> "中";
        };
    }

    public int getDisplayChannelCount() {
        return Math.max(0, Math.min(6, (int) Math.round(paramA)));
    }

    public String[] getInputNames() {
        if (type == NodeType.SUBGRAPH) {
            return subInputNames.toArray(new String[0]);
        }
        if (type == NodeType.OUTPUT_DISPLAY) {
            return new String[]{"输入"};
        }
        String[] base = type.getInputNames();
        if (!inlineConstA && !inlineConstB) {
            return base;
        }
        String[] copy = base.clone();
        if (inlineConstA && copy.length > 0) {
            copy[0] = "常:" + formatShort(inlineValA);
        }
        if (inlineConstB && copy.length > 1) {
            copy[1] = "常:" + formatShort(inlineValB);
        }
        return copy;
    }

    public boolean hasFusedConstant() {
        return inlineConstA || inlineConstB;
    }

    public String getFusedDisplayTitle() {
        String a = inlineConstA ? formatShort(inlineValA) : "X";
        String b = inlineConstB ? formatShort(inlineValB) : "Y";
        return switch (type) {
            case ADD -> a + " + " + b + " = Z";
            case SUB -> a + " - " + b + " = Z";
            case MUL -> a + " × " + b + " = Z";
            case DIV -> a + " ÷ " + b + " = Z";
            case MIN -> "min(" + a + "," + b + ")";
            case MAX -> "max(" + a + "," + b + ")";
            case COMPARE -> a + " " + getCompareSymbol() + " " + b;
            default -> "";
        };
    }

    private static String formatShort(double v) {
        if (Math.abs(v - Math.rint(v)) < 1e-3) {
            return Long.toString(Math.round(v));
        }
        return String.format("%.1f", v);
    }

    public String[] getOutputNames() {
        if (type == NodeType.SUBGRAPH) {
            return subOutputNames.toArray(new String[0]);
        }
        if (type == NodeType.OUTPUT_DISPLAY) {
            int n = getDisplayChannelCount();
            String[] arr = new String[n];
            for (int i = 0; i < n; i++) arr[i] = "输出" + (i + 1);
            return arr;
        }
        return type.getOutputNames();
    }

    public int getInputCount() {
        if (type == NodeType.SUBGRAPH) return subInputNames.size();
        if (type == NodeType.OUTPUT_DISPLAY) return 1;
        return type.getInputCount();
    }

    public int getOutputCount() {
        if (type == NodeType.SUBGRAPH) return subOutputNames.size();
        if (type == NodeType.OUTPUT_DISPLAY) return getDisplayChannelCount();
        return type.getOutputCount();
    }

    public String getCompareSymbol() {
        int mode = Math.floorMod((int) Math.round(paramA), 5);
        return switch (mode) {
            case 0 -> ">";
            case 1 -> ">=";
            case 2 -> "<";
            case 3 -> "<=";
            default -> "=";
        };
    }

    public String getMapLabel() {
        int mode = Math.floorMod((int) Math.round(paramA), 3);
        return switch (mode) {
            case 0 -> "0~15 → 0~100";
            case 1 -> "0~100 → 0~15";
            default -> "0~1 → 0~15";
        };
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Id", id);
        tag.putString("Type", type.getId());
        tag.putInt("X", x);
        tag.putInt("Y", y);
        tag.putDouble("ParamA", paramA);
        tag.putDouble("ParamB", paramB);
        tag.putString("TextParam", textParam == null ? "" : textParam);
        if (itemParamA != null && !itemParamA.isEmpty()) {
            tag.putString("ItemA", itemParamA);
        }
        if (itemParamB != null && !itemParamB.isEmpty()) {
            tag.putString("ItemB", itemParamB);
        }
        if (inlineConstA) {
            tag.putBoolean("InlineA", true);
            tag.putDouble("InlineValA", inlineValA);
        }
        if (inlineConstB) {
            tag.putBoolean("InlineB", true);
            tag.putDouble("InlineValB", inlineValB);
        }
        if (moduleId != null && !moduleId.isEmpty()) {
            tag.putString("ModuleId", moduleId);
        }
        if (type == NodeType.DISPLAY_CONFIG && displayConfigNbt != null) {
            tag.put("DispCfg", displayConfigNbt.copy());
        }
        if (type == NodeType.SPEAKER_BROADCAST) {
            tag.putInt("SpkFlags", speakerFlags);
            tag.putString("SpkChat", speakerChat == null ? "" : speakerChat);
            tag.putString("SpkTitle", speakerTitle == null ? "" : speakerTitle);
            tag.putString("SpkSub", speakerSubtitle == null ? "" : speakerSubtitle);
            tag.putString("SpkTop", speakerTopBar == null ? "" : speakerTopBar);
        }

        if (type == NodeType.SUBGRAPH && subGraph != null) {
            tag.put("SubGraph", subGraph.toNbt());

            ListTag inList = new ListTag();
            for (int i = 0; i < subInputNames.size() && i < subInputBindings.size(); i++) {
                CompoundTag item = new CompoundTag();
                item.putString("Name", subInputNames.get(i));
                item.putInt("Node", subInputBindings.get(i)[0]);
                item.putInt("Pin", subInputBindings.get(i)[1]);
                inList.add(item);
            }
            tag.put("SubInputs", inList);

            ListTag outList = new ListTag();
            for (int i = 0; i < subOutputNames.size() && i < subOutputBindings.size(); i++) {
                CompoundTag item = new CompoundTag();
                item.putString("Name", subOutputNames.get(i));
                item.putInt("Node", subOutputBindings.get(i)[0]);
                item.putInt("Pin", subOutputBindings.get(i)[1]);
                outList.add(item);
            }
            tag.put("SubOutputs", outList);
        }
        return tag;
    }

    public static GraphNode fromNbt(CompoundTag tag) {
        int id = tag.getInt("Id");
        NodeType type = NodeType.byId(tag.getString("Type"));
        GraphNode node = new GraphNode(id, type, tag.getInt("X"), tag.getInt("Y"));
        node.paramA = tag.getDouble("ParamA");
        node.paramB = tag.getDouble("ParamB");
        node.textParam = tag.getString("TextParam");
        node.itemParamA = tag.getString("ItemA");
        node.itemParamB = tag.getString("ItemB");
        node.inlineConstA = tag.getBoolean("InlineA");
        node.inlineValA = tag.getDouble("InlineValA");
        node.inlineConstB = tag.getBoolean("InlineB");
        node.inlineValB = tag.getDouble("InlineValB");
        node.moduleId = tag.getString("ModuleId");
        if (type == NodeType.DISPLAY_CONFIG && tag.contains("DispCfg", Tag.TAG_COMPOUND)) {
            node.displayConfigNbt = tag.getCompound("DispCfg").copy();
        }
        if (type == NodeType.SPEAKER_BROADCAST) {
            if (tag.contains("SpkFlags")) node.speakerFlags = tag.getInt("SpkFlags");
            if (tag.contains("SpkChat")) node.speakerChat = tag.getString("SpkChat");
            if (tag.contains("SpkTitle")) node.speakerTitle = tag.getString("SpkTitle");
            if (tag.contains("SpkSub")) node.speakerSubtitle = tag.getString("SpkSub");
            if (tag.contains("SpkTop")) node.speakerTopBar = tag.getString("SpkTop");
        }

        if (type == NodeType.SUBGRAPH && tag.contains("SubGraph", Tag.TAG_COMPOUND)) {
            node.subGraph = NodeGraph.fromNbt(tag.getCompound("SubGraph"));
            ListTag inList = tag.getList("SubInputs", Tag.TAG_COMPOUND);
            for (int i = 0; i < inList.size(); i++) {
                CompoundTag item = inList.getCompound(i);
                node.subInputNames.add(item.getString("Name"));
                node.subInputBindings.add(new int[]{item.getInt("Node"), item.getInt("Pin")});
            }
            ListTag outList = tag.getList("SubOutputs", Tag.TAG_COMPOUND);
            for (int i = 0; i < outList.size(); i++) {
                CompoundTag item = outList.getCompound(i);
                node.subOutputNames.add(item.getString("Name"));
                node.subOutputBindings.add(new int[]{item.getInt("Node"), item.getInt("Pin")});
            }
        }
        return node;
    }

    public GraphNode copy() {
        return fromNbt(toNbt());
    }

    public int getHubSlotCount() {
        return Math.max(1, Math.min(6, (int) Math.round(paramA <= 0 ? 4 : paramA)));
    }

    public String getHubPortName(int index) {
        if (index >= 0 && index < hubPortNames.size() && !hubPortNames.get(index).isBlank()) {
            return hubPortNames.get(index);
        }
        return "接口" + (index + 1);
    }

    public void setHubPortName(int index, String name) {
        while (hubPortNames.size() <= index) {
            hubPortNames.add("接口" + (hubPortNames.size() + 1));
        }
        hubPortNames.set(index, name == null ? "" : name.trim());
    }
}
