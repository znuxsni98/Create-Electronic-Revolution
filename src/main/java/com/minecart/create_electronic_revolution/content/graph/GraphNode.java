package com.minecart.create_electronic_revolution.content.graph;

import net.minecraft.nbt.CompoundTag;

/**
 * 节点图中的单个节点实例。
 */
public class GraphNode {

    public int id;
    public NodeType type;
    public int x;
    public int y;
    /** 通用数值参数 A：常数/延时/脉冲/节拍周期/下限/比较模式/映射模式/平滑系数。 */
    public double paramA;
    /** 通用数值参数 B：上限。 */
    public double paramB;
    /** 通用文本参数：无线频段名等。 */
    public String textParam = "";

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
                paramA = 4.0;  // 低于 4 断开
                paramB = 10.0; // 高于 10 闭合
            }
            case MAP -> paramA = 0.0; // 0: 0..15 -> 0..100, 1: 0..100 -> 0..15, 2: 0..1 -> 0..15
            case COMPARE -> paramA = 0.0; // 0: >
            case DELAY, PULSE -> paramA = 5.0;
            case CLOCK -> paramA = 20.0; // 默认 20 周期翻转一次
            case SMOOTH -> paramA = 0.25; // 平滑系数 alpha
            case CHANNEL_IN, CHANNEL_OUT -> textParam = "基地.警报";
            default -> {
                paramA = 0.0;
                paramB = 0.0;
            }
        }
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
        return tag;
    }

    public static GraphNode fromNbt(CompoundTag tag) {
        int id = tag.getInt("Id");
        NodeType type = NodeType.byId(tag.getString("Type"));
        GraphNode node = new GraphNode(id, type, tag.getInt("X"), tag.getInt("Y"));
        node.paramA = tag.getDouble("ParamA");
        node.paramB = tag.getDouble("ParamB");
        node.textParam = tag.getString("TextParam");
        return node;
    }

    public GraphNode copy() {
        return fromNbt(toNbt());
    }
}
