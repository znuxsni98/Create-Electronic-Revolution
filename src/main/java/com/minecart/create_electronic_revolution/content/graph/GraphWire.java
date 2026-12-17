package com.minecart.create_electronic_revolution.content.graph;

import net.minecraft.nbt.CompoundTag;

import java.util.Objects;

/**
 * 节点之间的有向信号连线（输出引脚 -> 输入引脚）。
 */
public class GraphWire {

    public int fromNodeId;
    public int fromPin;
    public int toNodeId;
    public int toPin;

    public GraphWire(int fromNodeId, int fromPin, int toNodeId, int toPin) {
        this.fromNodeId = fromNodeId;
        this.fromPin = fromPin;
        this.toNodeId = toNodeId;
        this.toPin = toPin;
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("FromNode", fromNodeId);
        tag.putInt("FromPin", fromPin);
        tag.putInt("ToNode", toNodeId);
        tag.putInt("ToPin", toPin);
        return tag;
    }

    public static GraphWire fromNbt(CompoundTag tag) {
        return new GraphWire(
                tag.getInt("FromNode"),
                tag.getInt("FromPin"),
                tag.getInt("ToNode"),
                tag.getInt("ToPin")
        );
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof GraphWire wire)) return false;
        return fromNodeId == wire.fromNodeId && fromPin == wire.fromPin
                && toNodeId == wire.toNodeId && toPin == wire.toPin;
    }

    @Override
    public int hashCode() {
        return Objects.hash(fromNodeId, fromPin, toNodeId, toPin);
    }
}
