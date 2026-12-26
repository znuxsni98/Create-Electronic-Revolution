package com.minecart.create_electronic_revolution.computer.graph;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 节点之间的有向信号连线（输出引脚 -> 输入引脚），支持布线模式下添加任意数量的中间线节点（Waypoints）。
 */
public class GraphWire {

    public int fromNodeId;
    public int fromPin;
    public int toNodeId;
    public int toPin;
    /** 布线模式下用户添加的中间线节点坐标列表 [worldX, worldY]。 */
    public final List<int[]> waypoints = new ArrayList<>();
    /** Z+右键断开或替换接口不足后变为未连接的灰色悬空线（无端口小方块） */
    public boolean disconnected = false;
    /** true 表示输出端(from)悬空、输入端(to)仍连在下游节点；false 表示输入端(to)悬空、输出端(from)仍连在上游节点 */
    public boolean disconnectedFrom = false;
    public int freeX = 0;
    public int freeY = 0;

    public GraphWire(int fromNodeId, int fromPin, int toNodeId, int toPin) {
        this.fromNodeId = fromNodeId;
        this.fromPin = fromPin;
        this.toNodeId = toNodeId;
        this.toPin = toPin;
    }

    public GraphWire copy() {
        GraphWire clone = new GraphWire(fromNodeId, fromPin, toNodeId, toPin);
        for (int[] pt : waypoints) {
            clone.waypoints.add(new int[]{pt[0], pt[1]});
        }
        clone.disconnected = this.disconnected;
        clone.disconnectedFrom = this.disconnectedFrom;
        clone.freeX = this.freeX;
        clone.freeY = this.freeY;
        return clone;
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("FromNode", fromNodeId);
        tag.putInt("FromPin", fromPin);
        tag.putInt("ToNode", toNodeId);
        tag.putInt("ToPin", toPin);
        if (!waypoints.isEmpty()) {
            ListTag wpList = new ListTag();
            for (int[] pt : waypoints) {
                wpList.add(new IntArrayTag(new int[]{pt[0], pt[1]}));
            }
            tag.put("Waypoints", wpList);
        }
        if (disconnected) {
            tag.putBoolean("Disconnected", true);
            if (disconnectedFrom) {
                tag.putBoolean("DisconnectedFrom", true);
            }
            tag.putInt("FreeX", freeX);
            tag.putInt("FreeY", freeY);
        }
        return tag;
    }

    public static GraphWire fromNbt(CompoundTag tag) {
        GraphWire wire = new GraphWire(
                tag.getInt("FromNode"),
                tag.getInt("FromPin"),
                tag.getInt("ToNode"),
                tag.getInt("ToPin")
        );
        if (tag.contains("Waypoints", Tag.TAG_LIST)) {
            ListTag wpList = tag.getList("Waypoints", Tag.TAG_INT_ARRAY);
            for (int i = 0; i < wpList.size(); i++) {
                int[] arr = wpList.getIntArray(i);
                if (arr.length >= 2) {
                    wire.waypoints.add(new int[]{arr[0], arr[1]});
                }
            }
        }
        wire.disconnected = tag.getBoolean("Disconnected");
        wire.disconnectedFrom = tag.getBoolean("DisconnectedFrom");
        wire.freeX = tag.getInt("FreeX");
        wire.freeY = tag.getInt("FreeY");
        return wire;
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
