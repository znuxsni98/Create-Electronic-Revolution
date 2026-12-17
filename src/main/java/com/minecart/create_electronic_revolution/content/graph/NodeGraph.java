package com.minecart.create_electronic_revolution.content.graph;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;

/**
 * 节点图容器：管理节点列表、连线、NBT 序列化及拓扑排序防环校验。
 */
public class NodeGraph {

    private final List<GraphNode> nodes = new ArrayList<>();
    private final List<GraphWire> wires = new ArrayList<>();
    private int nextNodeId = 1;

    public List<GraphNode> getNodes() {
        return nodes;
    }

    public List<GraphWire> getWires() {
        return wires;
    }

    public int getNodeCount() {
        return nodes.size();
    }

    public boolean isEmpty() {
        return nodes.isEmpty();
    }

    public boolean usesTimingNodes() {
        for (GraphNode node : nodes) {
            if (node.type.requiresTiming()) {
                return true;
            }
        }
        return false;
    }

    public GraphNode addNode(NodeType type, int x, int y) {
        GraphNode node = new GraphNode(nextNodeId++, type, x, y);
        nodes.add(node);
        return node;
    }

    public void removeNode(int nodeId) {
        nodes.removeIf(n -> n.id == nodeId);
        wires.removeIf(w -> w.fromNodeId == nodeId || w.toNodeId == nodeId);
    }

    @Nullable
    public GraphNode getNode(int nodeId) {
        for (GraphNode node : nodes) {
            if (node.id == nodeId) {
                return node;
            }
        }
        return null;
    }

    /**
     * 连接两个引脚：同一输入引脚只允许一根连线（新连线会自动替换旧连线），并禁止自环。
     */
    public boolean connect(int fromNodeId, int fromPin, int toNodeId, int toPin) {
        if (fromNodeId == toNodeId) {
            return false;
        }
        GraphNode from = getNode(fromNodeId);
        GraphNode to = getNode(toNodeId);
        if (from == null || to == null) {
            return false;
        }
        if (fromPin < 0 || fromPin >= from.type.getOutputCount()
                || toPin < 0 || toPin >= to.type.getInputCount()) {
            return false;
        }
        wires.removeIf(w -> w.toNodeId == toNodeId && w.toPin == toPin);
        GraphWire candidate = new GraphWire(fromNodeId, fromPin, toNodeId, toPin);
        wires.add(candidate);
        if (compileTopologicalOrder() == null) {
            wires.remove(candidate);
            return false;
        }
        return true;
    }

    public void disconnectInput(int toNodeId, int toPin) {
        wires.removeIf(w -> w.toNodeId == toNodeId && w.toPin == toPin);
    }

    /**
     * Kahn 拓扑排序：返回求值顺序；如果检测到环则返回 {@code null}。
     */
    @Nullable
    public List<GraphNode> compileTopologicalOrder() {
        Map<Integer, GraphNode> nodeMap = new HashMap<>();
        Map<Integer, Integer> inDegree = new HashMap<>();
        Map<Integer, List<Integer>> outgoing = new HashMap<>();

        for (GraphNode node : nodes) {
            nodeMap.put(node.id, node);
            inDegree.put(node.id, 0);
            outgoing.put(node.id, new ArrayList<>());
        }

        for (GraphWire wire : wires) {
            if (!nodeMap.containsKey(wire.fromNodeId) || !nodeMap.containsKey(wire.toNodeId)) {
                continue;
            }
            outgoing.get(wire.fromNodeId).add(wire.toNodeId);
            inDegree.put(wire.toNodeId, inDegree.get(wire.toNodeId) + 1);
        }

        Queue<Integer> queue = new ArrayDeque<>();
        for (Map.Entry<Integer, Integer> entry : inDegree.entrySet()) {
            if (entry.getValue() == 0) {
                queue.add(entry.getKey());
            }
        }

        List<GraphNode> order = new ArrayList<>(nodes.size());
        while (!queue.isEmpty()) {
            int currentId = queue.poll();
            order.add(nodeMap.get(currentId));
            for (int nextId : outgoing.get(currentId)) {
                int deg = inDegree.get(nextId) - 1;
                inDegree.put(nextId, deg);
                if (deg == 0) {
                    queue.add(nextId);
                }
            }
        }

        return order.size() == nodes.size() ? order : null;
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("NextNodeId", nextNodeId);

        ListTag nodeList = new ListTag();
        for (GraphNode node : nodes) {
            nodeList.add(node.toNbt());
        }
        tag.put("Nodes", nodeList);

        ListTag wireList = new ListTag();
        for (GraphWire wire : wires) {
            wireList.add(wire.toNbt());
        }
        tag.put("Wires", wireList);
        return tag;
    }

    public static NodeGraph fromNbt(CompoundTag tag) {
        NodeGraph graph = new NodeGraph();
        if (tag == null || tag.isEmpty()) {
            return graph;
        }
        int maxId = 0;
        ListTag nodeList = tag.getList("Nodes", Tag.TAG_COMPOUND);
        for (int i = 0; i < nodeList.size(); i++) {
            GraphNode node = GraphNode.fromNbt(nodeList.getCompound(i));
            graph.nodes.add(node);
            if (node.id > maxId) {
                maxId = node.id;
            }
        }
        graph.nextNodeId = Math.max(maxId + 1, tag.getInt("NextNodeId"));

        ListTag wireList = tag.getList("Wires", Tag.TAG_COMPOUND);
        for (int i = 0; i < wireList.size(); i++) {
            GraphWire wire = GraphWire.fromNbt(wireList.getCompound(i));
            if (graph.getNode(wire.fromNodeId) != null && graph.getNode(wire.toNodeId) != null) {
                graph.wires.add(wire);
            }
        }
        return graph;
    }

    public NodeGraph copy() {
        return fromNbt(toNbt());
    }
}
