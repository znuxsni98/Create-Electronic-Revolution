package com.minecart.create_electronic_revolution.content.graph;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 节点图中的单个节点实例（支持普通节点、封装端口节点与可复用封装模块 {@link NodeType#SUBGRAPH}）。
 */
public class GraphNode {

    public int id;
    public NodeType type;
    public int x;
    public int y;
    public double paramA;
    public double paramB;
    /** 无线频段名、封装端口名或封装模块自定义名称。 */
    public String textParam = "";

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
            case SUB_INPUT -> textParam = "输入";
            case SUB_OUTPUT -> textParam = "输出";
            case SUBGRAPH -> {
                textParam = "封装模块";
                paramA = 1.0; // 默认中等封装范围（0=小 260×180, 1=中 420×280, 2=大 620×400）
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
            case 0 -> 280;
            case 2 -> 640;
            default -> 440;
        };
    }

    public static int scopeHeight(int tier) {
        return switch (Math.max(0, Math.min(2, tier))) {
            case 0 -> 190;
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

    public String[] getInputNames() {
        if (type == NodeType.SUBGRAPH) {
            return subInputNames.toArray(new String[0]);
        }
        return type.getInputNames();
    }

    public String[] getOutputNames() {
        if (type == NodeType.SUBGRAPH) {
            return subOutputNames.toArray(new String[0]);
        }
        return type.getOutputNames();
    }

    public int getInputCount() {
        return type == NodeType.SUBGRAPH ? subInputNames.size() : type.getInputCount();
    }

    public int getOutputCount() {
        return type == NodeType.SUBGRAPH ? subOutputNames.size() : type.getOutputCount();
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
        if (moduleId != null && !moduleId.isEmpty()) {
            tag.putString("ModuleId", moduleId);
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
        node.moduleId = tag.getString("ModuleId");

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
}
