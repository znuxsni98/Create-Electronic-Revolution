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
import java.util.Set;

/**
 * 节点图容器：管理节点列表、连线、NBT 序列化、拓扑排序防环校验以及多选封装/解封。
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
            if (node.type == NodeType.SUBGRAPH && node.subGraph != null && node.subGraph.usesTimingNodes()) {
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

    public boolean connect(int fromNodeId, int fromPin, int toNodeId, int toPin) {
        if (fromNodeId == toNodeId) {
            return false;
        }
        GraphNode from = getNode(fromNodeId);
        GraphNode to = getNode(toNodeId);
        if (from == null || to == null) {
            return false;
        }
        if (fromPin < 0 || fromPin >= from.getOutputCount()
                || toPin < 0 || toPin >= to.getInputCount()) {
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
     * 将选中的多个节点封装为一个 {@link NodeType#SUBGRAPH} 模块节点，并自动重连所有跨边界连线。
     */
    @Nullable
    public GraphNode encapsulate(Set<Integer> selectedIds, String moduleName) {
        if (selectedIds == null || selectedIds.size() < 2) {
            return null;
        }
        List<GraphNode> selected = new ArrayList<>();
        int sumX = 0, sumY = 0;
        for (GraphNode n : nodes) {
            if (selectedIds.contains(n.id)) {
                selected.add(n);
                sumX += n.x;
                sumY += n.y;
            }
        }
        if (selected.size() < 2) {
            return null;
        }

        int cx = sumX / selected.size();
        int cy = sumY / selected.size();

        NodeGraph inner = new NodeGraph();
        Map<Integer, Integer> oldToInnerId = new HashMap<>();
        for (GraphNode n : selected) {
            GraphNode clone = n.copy();
            int newInnerId = inner.nextNodeId++;
            oldToInnerId.put(n.id, newInnerId);
            clone.id = newInnerId;
            clone.x = n.x - cx;
            clone.y = n.y - cy;
            inner.nodes.add(clone);
        }

        GraphNode subNode = new GraphNode(nextNodeId++, NodeType.SUBGRAPH, cx, cy);
        subNode.textParam = (moduleName == null || moduleName.isBlank()) ? "封装模块" : moduleName;
        subNode.subGraph = inner;

        List<GraphWire> incomingExternal = new ArrayList<>();
        List<GraphWire> outgoingExternal = new ArrayList<>();
        List<GraphWire> remainingWires = new ArrayList<>();

        for (GraphWire w : wires) {
            boolean fromIn = selectedIds.contains(w.fromNodeId);
            boolean toIn = selectedIds.contains(w.toNodeId);
            if (fromIn && toIn) {
                inner.wires.add(new GraphWire(
                        oldToInnerId.get(w.fromNodeId), w.fromPin,
                        oldToInnerId.get(w.toNodeId), w.toPin));
            } else if (!fromIn && toIn) {
                incomingExternal.add(w);
            } else if (fromIn) {
                outgoingExternal.add(w);
            } else {
                remainingWires.add(w);
            }
        }

        // 暴露外部输入引脚
        for (GraphWire w : incomingExternal) {
            int innerToId = oldToInnerId.get(w.toNodeId);
            int pinIdx = subNode.subInputBindings.size();
            subNode.subInputNames.add("入" + (pinIdx + 1));
            subNode.subInputBindings.add(new int[]{innerToId, w.toPin});
            remainingWires.add(new GraphWire(w.fromNodeId, w.fromPin, subNode.id, pinIdx));
        }

        // 暴露外部输出引脚（同一内部输出引脚可复用到多个外部目标）
        Map<Long, Integer> outKeyToPin = new HashMap<>();
        for (GraphWire w : outgoingExternal) {
            int innerFromId = oldToInnerId.get(w.fromNodeId);
            long key = (((long) innerFromId) << 32) | (w.fromPin & 0xFFFFFFFFL);
            int outPinIdx = outKeyToPin.computeIfAbsent(key, k -> {
                int idx = subNode.subOutputBindings.size();
                subNode.subOutputNames.add("出" + (idx + 1));
                subNode.subOutputBindings.add(new int[]{innerFromId, w.fromPin});
                return idx;
            });
            remainingWires.add(new GraphWire(subNode.id, outPinIdx, w.toNodeId, w.toPin));
        }

        // 替换主图中的节点与连线
        nodes.removeIf(n -> selectedIds.contains(n.id));
        nodes.add(subNode);
        wires.clear();
        wires.addAll(remainingWires);
        return subNode;
    }

    /**
     * 将一个 {@link NodeType#SUBGRAPH} 封装模块解封展开回当前画布，并恢复所有外部连线。
     */
    public List<Integer> unpackSubgraph(int subgraphNodeId) {
        GraphNode subNode = getNode(subgraphNodeId);
        if (subNode == null || subNode.type != NodeType.SUBGRAPH || subNode.subGraph == null) {
            return List.of();
        }

        Map<Integer, Integer> innerToMainId = new HashMap<>();
        List<Integer> restoredIds = new ArrayList<>();
        for (GraphNode innerNode : subNode.subGraph.nodes) {
            GraphNode clone = innerNode.copy();
            int newMainId = nextNodeId++;
            innerToMainId.put(innerNode.id, newMainId);
            clone.id = newMainId;
            clone.x = subNode.x + innerNode.x;
            clone.y = subNode.y + innerNode.y;
            nodes.add(clone);
            restoredIds.add(newMainId);
        }

        List<GraphWire> newWires = new ArrayList<>();
        for (GraphWire w : wires) {
            if (w.toNodeId == subgraphNodeId) {
                if (w.toPin >= 0 && w.toPin < subNode.subInputBindings.size()) {
                    int[] bind = subNode.subInputBindings.get(w.toPin);
                    Integer targetMain = innerToMainId.get(bind[0]);
                    if (targetMain != null) {
                        newWires.add(new GraphWire(w.fromNodeId, w.fromPin, targetMain, bind[1]));
                    }
                }
            } else if (w.fromNodeId == subgraphNodeId) {
                if (w.fromPin >= 0 && w.fromPin < subNode.subOutputBindings.size()) {
                    int[] bind = subNode.subOutputBindings.get(w.fromPin);
                    Integer srcMain = innerToMainId.get(bind[0]);
                    if (srcMain != null) {
                        newWires.add(new GraphWire(srcMain, bind[1], w.toNodeId, w.toPin));
                    }
                }
            } else {
                newWires.add(w);
            }
        }

        for (GraphWire iw : subNode.subGraph.wires) {
            Integer f = innerToMainId.get(iw.fromNodeId);
            Integer t = innerToMainId.get(iw.toNodeId);
            if (f != null && t != null) {
                newWires.add(new GraphWire(f, iw.fromPin, t, iw.toPin));
            }
        }

        nodes.removeIf(n -> n.id == subgraphNodeId);
        wires.clear();
        wires.addAll(newWires);
        return restoredIds;
    }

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
