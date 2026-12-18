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
 * 节点图容器：管理节点列表、连线、可复用封装模块库（ModuleLibrary）、NBT 序列化与拓扑排序防环校验。
 */
public class NodeGraph {

    private final List<GraphNode> nodes = new ArrayList<>();
    private final List<GraphWire> wires = new ArrayList<>();
    /** 已完成的封装模块库：在左侧「封装」选择栏展示，支持反复放置与右侧按钮修改。 */
    private final List<GraphNode> moduleLibrary = new ArrayList<>();
    private int nextNodeId = 1;
    private int nextModuleId = 1;

    public List<GraphNode> getNodes() {
        return nodes;
    }

    public List<GraphWire> getWires() {
        return wires;
    }

    public List<GraphNode> getModuleLibrary() {
        return moduleLibrary;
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
     * 创建一个新的空白封装范围模板（内置 1 个默认输入端口 + 1 个默认输出端口）。
     */
    public GraphNode createBlankModuleTemplate(int sizeTier, String name) {
        GraphNode template = new GraphNode(0, NodeType.SUBGRAPH, 0, 0);
        template.moduleId = "mod_" + (nextModuleId++);
        template.paramA = Math.max(0, Math.min(2, sizeTier));
        template.textParam = (name == null || name.isBlank()) ? ("封装模块 " + (moduleLibrary.size() + 1)) : name.trim();
        NodeGraph inner = new NodeGraph();
        int sw = GraphNode.scopeWidth((int) template.paramA);
        int sh = GraphNode.scopeHeight((int) template.paramA);
        GraphNode inPort = inner.addNode(NodeType.SUB_INPUT, 18, sh / 2 - 28);
        inPort.textParam = "输入A";
        GraphNode outPort = inner.addNode(NodeType.SUB_OUTPUT, sw - 128, sh / 2 - 28);
        outPort.textParam = "输出";
        template.subGraph = inner;
        template.rebuildSubgraphPortsFromInner();
        return template;
    }

    /**
     * 将封装编辑完成的模板存入模块库（存在同 moduleId 则更新），并自动同步主画布上的全部该模块实例。
     */
    public GraphNode saveOrUpdateModule(GraphNode editedTemplate) {
        editedTemplate.type = NodeType.SUBGRAPH;
        if (editedTemplate.subGraph == null) {
            editedTemplate.subGraph = new NodeGraph();
        }
        editedTemplate.rebuildSubgraphPortsFromInner();
        if (editedTemplate.moduleId == null || editedTemplate.moduleId.isEmpty()) {
            editedTemplate.moduleId = "mod_" + (nextModuleId++);
        }
        if (editedTemplate.textParam == null || editedTemplate.textParam.isBlank()) {
            editedTemplate.textParam = "封装模块 " + (moduleLibrary.size() + 1);
        }

        GraphNode stored = editedTemplate.copy();
        stored.id = 0;
        stored.x = 0;
        stored.y = 0;

        boolean replaced = false;
        for (int i = 0; i < moduleLibrary.size(); i++) {
            if (stored.moduleId.equals(moduleLibrary.get(i).moduleId)) {
                moduleLibrary.set(i, stored);
                replaced = true;
                break;
            }
        }
        if (!replaced) {
            moduleLibrary.add(stored);
        }
        syncInstancesFromModule(stored);
        return stored;
    }

    @Nullable
    public GraphNode findModule(String moduleId) {
        if (moduleId == null || moduleId.isEmpty()) {
            return null;
        }
        for (GraphNode m : moduleLibrary) {
            if (moduleId.equals(m.moduleId)) {
                return m;
            }
        }
        return null;
    }

    /**
     * 从模块库中实例化一个封装模块到当前画布。
     */
    public GraphNode instantiateModule(GraphNode template, int x, int y) {
        GraphNode instance = template.copy();
        instance.id = nextNodeId++;
        instance.x = x;
        instance.y = y;
        instance.rebuildSubgraphPortsFromInner();
        nodes.add(instance);
        return instance;
    }

    /**
     * 将模块库中更新后的结构同步回主画布所有引用该 moduleId 的实例，并清理越界连线。
     */
    public void syncInstancesFromModule(GraphNode template) {
        if (template.moduleId == null || template.moduleId.isEmpty()) {
            return;
        }
        for (GraphNode node : nodes) {
            if (node.type == NodeType.SUBGRAPH && template.moduleId.equals(node.moduleId)) {
                node.textParam = template.textParam;
                node.paramA = template.paramA;
                node.subGraph = template.subGraph != null ? template.subGraph.copy() : new NodeGraph();
                node.rebuildSubgraphPortsFromInner();
                int inCnt = node.getInputCount();
                int outCnt = node.getOutputCount();
                wires.removeIf(w -> (w.toNodeId == node.id && w.toPin >= inCnt)
                        || (w.fromNodeId == node.id && w.fromPin >= outCnt));
            }
        }
    }

    /**
     * 将选中的节点快速转换为一个带 SUB_INPUT/SUB_OUTPUT 端口的封装模块并加入模块库。
     */
    @Nullable
    public GraphNode encapsulate(Set<Integer> selectedIds, String moduleName, int sizeTier) {
        if (selectedIds == null || selectedIds.isEmpty()) {
            return null;
        }
        List<GraphNode> selected = new ArrayList<>();
        int sumX = 0, sumY = 0;
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE;
        for (GraphNode n : nodes) {
            if (selectedIds.contains(n.id)) {
                selected.add(n);
                sumX += n.x;
                sumY += n.y;
                if (n.x < minX) minX = n.x;
                if (n.y < minY) minY = n.y;
            }
        }
        if (selected.isEmpty()) {
            return null;
        }

        int cx = sumX / selected.size();
        int cy = sumY / selected.size();
        int sw = GraphNode.scopeWidth(sizeTier);

        NodeGraph inner = new NodeGraph();
        Map<Integer, Integer> oldToInnerId = new HashMap<>();
        for (GraphNode n : selected) {
            GraphNode clone = n.copy();
            int newInnerId = inner.nextNodeId++;
            oldToInnerId.put(n.id, newInnerId);
            clone.id = newInnerId;
            clone.x = (n.x - minX) + 140;
            clone.y = (n.y - minY) + 36;
            inner.nodes.add(clone);
        }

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

        GraphNode subNode = new GraphNode(nextNodeId++, NodeType.SUBGRAPH, cx, cy);
        subNode.moduleId = "mod_" + (nextModuleId++);
        subNode.paramA = Math.max(0, Math.min(2, sizeTier));
        subNode.textParam = (moduleName == null || moduleName.isBlank())
                ? ("封装模块 " + (moduleLibrary.size() + 1)) : moduleName;
        subNode.subGraph = inner;

        // 为每条外部输入生成可编辑名称的 SUB_INPUT 端口节点
        for (int i = 0; i < incomingExternal.size(); i++) {
            GraphWire w = incomingExternal.get(i);
            GraphNode inPort = inner.addNode(NodeType.SUB_INPUT, 18, 30 + i * 74);
            inPort.textParam = "输入" + (i + 1);
            int innerToId = oldToInnerId.get(w.toNodeId);
            inner.wires.add(new GraphWire(inPort.id, 0, innerToId, w.toPin));
            remainingWires.add(new GraphWire(w.fromNodeId, w.fromPin, subNode.id, i));
        }

        // 为每条外部输出生成可编辑名称的 SUB_OUTPUT 端口节点
        Map<Long, Integer> outKeyToPin = new HashMap<>();
        for (GraphWire w : outgoingExternal) {
            int innerFromId = oldToInnerId.get(w.fromNodeId);
            long key = (((long) innerFromId) << 32) | (w.fromPin & 0xFFFFFFFFL);
            int outPinIdx = outKeyToPin.computeIfAbsent(key, k -> {
                int idx = outKeyToPin.size();
                GraphNode outPort = inner.addNode(NodeType.SUB_OUTPUT, Math.max(260, sw - 128), 30 + idx * 74);
                outPort.textParam = "输出" + (idx + 1);
                inner.wires.add(new GraphWire(innerFromId, w.fromPin, outPort.id, 0));
                return idx;
            });
            remainingWires.add(new GraphWire(subNode.id, outPinIdx, w.toNodeId, w.toPin));
        }

        subNode.rebuildSubgraphPortsFromInner();
        saveOrUpdateModule(subNode);

        nodes.removeIf(n -> selectedIds.contains(n.id));
        nodes.add(subNode);
        wires.clear();
        wires.addAll(remainingWires);
        return subNode;
    }

    public List<Integer> unpackSubgraph(int subgraphNodeId) {
        GraphNode subNode = getNode(subgraphNodeId);
        if (subNode == null || subNode.type != NodeType.SUBGRAPH || subNode.subGraph == null) {
            return List.of();
        }

        Map<Integer, Integer> innerToMainId = new HashMap<>();
        List<Integer> restoredIds = new ArrayList<>();
        for (GraphNode innerNode : subNode.subGraph.nodes) {
            if (innerNode.type == NodeType.SUB_INPUT || innerNode.type == NodeType.SUB_OUTPUT) {
                continue;
            }
            GraphNode clone = innerNode.copy();
            int newMainId = nextNodeId++;
            innerToMainId.put(innerNode.id, newMainId);
            clone.id = newMainId;
            clone.x = subNode.x + innerNode.x - 140;
            clone.y = subNode.y + innerNode.y - 36;
            nodes.add(clone);
            restoredIds.add(newMainId);
        }

        List<GraphWire> newWires = new ArrayList<>();
        for (GraphWire w : wires) {
            if (w.toNodeId != subgraphNodeId && w.fromNodeId != subgraphNodeId) {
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
        tag.putInt("NextModuleId", nextModuleId);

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

        ListTag modList = new ListTag();
        for (GraphNode mod : moduleLibrary) {
            modList.add(mod.toNbt());
        }
        tag.put("ModuleLibrary", modList);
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
        graph.nextModuleId = Math.max(1, tag.getInt("NextModuleId"));

        ListTag wireList = tag.getList("Wires", Tag.TAG_COMPOUND);
        for (int i = 0; i < wireList.size(); i++) {
            GraphWire wire = GraphWire.fromNbt(wireList.getCompound(i));
            if (graph.getNode(wire.fromNodeId) != null && graph.getNode(wire.toNodeId) != null) {
                graph.wires.add(wire);
            }
        }

        ListTag modList = tag.getList("ModuleLibrary", Tag.TAG_COMPOUND);
        for (int i = 0; i < modList.size(); i++) {
            GraphNode mod = GraphNode.fromNbt(modList.getCompound(i));
            graph.moduleLibrary.add(mod);
        }
        graph.nextModuleId = Math.max(graph.nextModuleId, graph.moduleLibrary.size() + 1);
        return graph;
    }

    public NodeGraph copy() {
        return fromNbt(toNbt());
    }
}
