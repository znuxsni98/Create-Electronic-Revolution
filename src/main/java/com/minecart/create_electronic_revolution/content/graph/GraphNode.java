package com.minecart.create_electronic_revolution.content.graph;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;

/**
 * 节点图中的单个节点实例（支持普通节点与封装子图节点 {@link NodeType#SUBGRAPH}）。
 */
public class GraphNode {

    public int id;
    public NodeType type;
    public int x;
    public int y;
    public double paramA;
    public double paramB;
    /** 无线频段名，或封装模块自定义名称。 */
    public String textParam = "";

    // ===== 封装模块（SUBGRAPH）专属数据 =====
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
            case SUBGRAPH -> textParam = "封装模块";
            default -> {
                paramA = 0.0;
                paramB = 0.0;
            }
        }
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
