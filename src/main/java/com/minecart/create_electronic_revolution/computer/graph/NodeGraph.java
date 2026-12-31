package com.minecart.create_electronic_revolution.computer.graph;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

/**
 * 节点图容器：管理节点列表、连线、已声明变量表（DeclaredVariables）、可复用封装模块库（ModuleLibrary）、NBT 序列化与拓扑排序防环校验。
 */
public class NodeGraph {

    private final List<GraphNode> nodes = new ArrayList<>();
    private final List<GraphWire> wires = new ArrayList<>();
    private final List<LabelBox> labelBoxes = new ArrayList<>();
    private int nextLabelBoxId = 1;

    public static class LabelBox {
        public int id;
        public int x, y, w, h;
        public String title;
        public int color; // ARGB 边框与底色主色调（渲染时自动加半透明）
        public boolean pinned = false;

        public LabelBox(int id, int x, int y, int w, int h, String title, int color) {
            this.id = id;
            this.x = x;
            this.y = y;
            this.w = Math.max(80, w);
            this.h = Math.max(50, h);
            this.title = (title == null || title.isEmpty()) ? "标签框" : title;
            this.color = color;
        }

        public LabelBox copy() {
            LabelBox c = new LabelBox(id, x, y, w, h, title, color);
            c.pinned = this.pinned;
            return c;
        }

        public CompoundTag toNbt() {
            CompoundTag t = new CompoundTag();
            t.putInt("Id", id);
            t.putInt("X", x);
            t.putInt("Y", y);
            t.putInt("W", w);
            t.putInt("H", h);
            t.putString("Title", title == null ? "" : title);
            t.putInt("Color", color);
            t.putBoolean("Pinned", pinned);
            return t;
        }

        public static LabelBox fromNbt(CompoundTag t) {
            return new LabelBox(
                    t.getInt("Id"),
                    t.getInt("X"),
                    t.getInt("Y"),
                    t.getInt("W"),
                    t.getInt("H"),
                    t.getString("Title"),
                    t.contains("Color") ? t.getInt("Color") : 0xFF4A8BB8
            );
        }
    }

    public List<LabelBox> getLabelBoxes() {
        return labelBoxes;
    }

    public LabelBox addLabelBox(int x, int y, int w, int h, String title, int color) {
        LabelBox box = new LabelBox(nextLabelBoxId++, x, y, w, h, title, color);
        labelBoxes.add(box);
        return box;
    }

    public void removeLabelBox(int id) {
        labelBoxes.removeIf(b -> b.id == id);
    }

    private final List<StickyNote> stickyNotes = new ArrayList<>();
    private int nextStickyNoteId = 1;

    public static class StickyNote {
        public int id;
        public int x, y, w, h;
        public String text;
        public int color; // ARGB 便签纸底色
        public boolean pinned = false;

        public StickyNote(int id, int x, int y, int w, int h, String text, int color) {
            this.id = id;
            this.x = x;
            this.y = y;
            this.w = Math.max(80, w);
            this.h = Math.max(50, h);
            this.text = (text == null) ? "" : text;
            this.color = color;
        }

        public StickyNote copy() {
            StickyNote c = new StickyNote(id, x, y, w, h, text, color);
            c.pinned = this.pinned;
            return c;
        }

        public CompoundTag toNbt() {
            CompoundTag t = new CompoundTag();
            t.putInt("Id", id);
            t.putInt("X", x);
            t.putInt("Y", y);
            t.putInt("W", w);
            t.putInt("H", h);
            t.putString("Text", text == null ? "" : text);
            t.putInt("Color", color);
            t.putBoolean("Pinned", pinned);
            return t;
        }

        public static StickyNote fromNbt(CompoundTag t) {
            return new StickyNote(
                    t.getInt("Id"),
                    t.getInt("X"),
                    t.getInt("Y"),
                    t.getInt("W"),
                    t.getInt("H"),
                    t.getString("Text"),
                    t.contains("Color") ? t.getInt("Color") : 0xFFF6E27F
            );
        }
    }

    public List<StickyNote> getStickyNotes() {
        return stickyNotes;
    }

    public StickyNote addStickyNote(int x, int y, int w, int h, String text, int color) {
        StickyNote note = new StickyNote(nextStickyNoteId++, x, y, w, h, text, color);
        stickyNotes.add(note);
        return note;
    }

    public void removeStickyNote(int id) {
        stickyNotes.removeIf(n -> n.id == id);
    }
    /** 已完成的封装模块库：在左侧「封装」选择栏展示，支持反复放置与右侧按钮修改。 */
    private final List<GraphNode> moduleLibrary = new ArrayList<>();
    /** 在独立变量管理界面中创建/赋值的持久化变量表（名称 -> 初始/设定值）。 */
    private final Map<String, Double> declaredVariables = new LinkedHashMap<>();
    private GroupTreeData variableGroups = new GroupTreeData();
    private GroupTreeData moduleGroups = new GroupTreeData();
    private GroupTreeData networkGroups = new GroupTreeData();
    private final List<GraphComment> comments = new ArrayList<>();
    private int nextCommentId = 1;

    public List<GraphComment> getComments() { return comments; }
    public GraphComment addComment(int x, int y, int w, int h, String title, String body, int color, boolean isBox) {
        GraphComment c = new GraphComment(nextCommentId++, x, y, w, h, title, body, color, isBox);
        comments.add(c);
        return c;
    }
    public void removeComment(int id) { comments.removeIf(c -> c.id == id); }
    private ProjectFileTree projectTree = new ProjectFileTree();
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

    public Map<String, Double> getDeclaredVariables() {
        return declaredVariables;
    }

    public void setVariable(String name, double value) {
        if (name == null || name.isBlank()) {
            return;
        }
        declaredVariables.put(name.trim(), Double.isFinite(value) ? value : 0.0);
    }

    public void removeVariable(String name) {
        if (name != null) {
            String clean = name.trim();
            declaredVariables.remove(clean);
            variableGroups.removeItemEverywhere(clean);
        }
    }

    public GroupTreeData getVariableGroups() {
        return variableGroups;
    }

    public GroupTreeData getModuleGroups() {
        return moduleGroups;
    }

    public GroupTreeData getNetworkGroups() {
        return networkGroups;
    }

    public ProjectFileTree getProjectTree() {
        return projectTree;
    }

    public CompoundTag toWorkingCanvasNbt() {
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
        if (!comments.isEmpty()) {
            ListTag cList = new ListTag();
            for (GraphComment c : comments) cList.add(c.toNbt());
            tag.put("Comments", cList);
            tag.putInt("NextCommentId", nextCommentId);
        }
        ListTag boxList = new ListTag();
        for (LabelBox box : labelBoxes) {
            boxList.add(box.toNbt());
        }
        tag.put("LabelBoxes", boxList);
        tag.putInt("NextLabelBoxId", nextLabelBoxId);
        ListTag noteList = new ListTag();
        for (StickyNote note : stickyNotes) {
            noteList.add(note.toNbt());
        }
        tag.put("StickyNotes", noteList);
        tag.putInt("NextStickyNoteId", nextStickyNoteId);
        if (!declaredVariables.isEmpty()) {
            CompoundTag varTag = new CompoundTag();
            for (Map.Entry<String, Double> entry : declaredVariables.entrySet()) {
                varTag.putDouble(entry.getKey(), entry.getValue());
            }
            tag.put("Variables", varTag);
        }
        return tag;
    }

    public void loadWorkingCanvasFromNbt(CompoundTag tag) {
        nodes.clear();
        wires.clear();
        nextNodeId = 1;
        if (tag == null || tag.isEmpty()) {
            return;
        }
        int maxId = 0;
        ListTag nodeList = tag.getList("Nodes", Tag.TAG_COMPOUND);
        for (int i = 0; i < nodeList.size(); i++) {
            GraphNode node = GraphNode.fromNbt(nodeList.getCompound(i));
            nodes.add(node);
            if (node.id > maxId) maxId = node.id;
        }
        nextNodeId = Math.max(tag.getInt("NextNodeId"), maxId + 1);
        ListTag wireList = tag.getList("Wires", Tag.TAG_COMPOUND);
        for (int i = 0; i < wireList.size(); i++) {
            wires.add(GraphWire.fromNbt(wireList.getCompound(i)));
        }
        labelBoxes.clear();
        int maxBoxId = 0;
        ListTag boxList = tag.getList("LabelBoxes", Tag.TAG_COMPOUND);
        for (int i = 0; i < boxList.size(); i++) {
            LabelBox box = LabelBox.fromNbt(boxList.getCompound(i));
            labelBoxes.add(box);
            if (box.id > maxBoxId) maxBoxId = box.id;
        }
        nextLabelBoxId = Math.max(tag.getInt("NextLabelBoxId"), maxBoxId + 1);
        stickyNotes.clear();
        int maxNoteId = 0;
        ListTag noteList = tag.getList("StickyNotes", Tag.TAG_COMPOUND);
        for (int i = 0; i < noteList.size(); i++) {
            StickyNote note = StickyNote.fromNbt(noteList.getCompound(i));
            stickyNotes.add(note);
            if (note.id > maxNoteId) maxNoteId = note.id;
        }
        nextStickyNoteId = Math.max(tag.getInt("NextStickyNoteId"), maxNoteId + 1);
        if (tag.contains("Variables", Tag.TAG_COMPOUND)) {
            CompoundTag varTag = tag.getCompound("Variables");
            for (String key : varTag.getAllKeys()) {
                declaredVariables.put(key, varTag.getDouble(key));
            }
        }
    }

    public void removeModuleFromLibrary(String moduleId) {
        if (moduleId == null || moduleId.isEmpty()) return;
        moduleLibrary.removeIf(m -> moduleId.equals(m.moduleId));
        moduleGroups.removeItemEverywhere(moduleId);
    }

    public int getNodeCount() {
        return nodes.size();
    }

    /** 单个节点的储存值消耗（默认 1，预留后续高消耗储存项目扩展） */
    public static int getNodeStorageCost(GraphNode node) {
        return 1;
    }

    /** 计算当前节点图总储存值消耗（每个节点与变量各消耗 1 点储存值） */
    public int computeStorageUsage() {
        int total = declaredVariables.size();
        for (GraphNode n : nodes) {
            total += getNodeStorageCost(n);
        }
        return total;
    }

    public boolean isEmpty() {
        return nodes.isEmpty();
    }

    /**
     * 判断整张工程图是否包含任何用户数据（不仅看当前激活文件节点数，也涵盖多文件工程树、模块库、变量、分组与便签）。
     */
    public boolean hasAnyData() {
        if (!nodes.isEmpty() || !moduleLibrary.isEmpty() || !declaredVariables.isEmpty()
                || !labelBoxes.isEmpty() || !stickyNotes.isEmpty() || !comments.isEmpty()
                || !variableGroups.isEmpty() || !moduleGroups.isEmpty() || !networkGroups.isEmpty()) {
            return true;
        }
        if (projectTree != null) {
            int fileCount = 0;
            int folderCount = 0;
            for (ProjectFileTree.Entry e : projectTree.getEntries()) {
                if (e.folder) {
                    folderCount++;
                } else {
                    fileCount++;
                    if (e.graphNbt != null && !e.graphNbt.isEmpty()) {
                        if (!e.graphNbt.getList("Nodes", Tag.TAG_COMPOUND).isEmpty()
                                || !e.graphNbt.getList("LabelBoxes", Tag.TAG_COMPOUND).isEmpty()
                                || !e.graphNbt.getList("StickyNotes", Tag.TAG_COMPOUND).isEmpty()
                                || !e.graphNbt.getList("Comments", Tag.TAG_COMPOUND).isEmpty()) {
                            return true;
                        }
                    }
                }
            }
            if (fileCount > 1 || folderCount > 1) {
                return true;
            }
        }
        return false;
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
        wires.removeIf(w -> !w.disconnected && w.toNodeId == toNodeId && w.toPin == toPin);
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

    public GraphNode instantiateModule(GraphNode template, int x, int y) {
        GraphNode instance = template.copy();
        instance.id = nextNodeId++;
        instance.x = x;
        instance.y = y;
        instance.rebuildSubgraphPortsFromInner();
        nodes.add(instance);
        return instance;
    }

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

        for (int i = 0; i < incomingExternal.size(); i++) {
            GraphWire w = incomingExternal.get(i);
            GraphNode inPort = inner.addNode(NodeType.SUB_INPUT, 18, 30 + i * 74);
            inPort.textParam = "输入" + (i + 1);
            int innerToId = oldToInnerId.get(w.toNodeId);
            inner.wires.add(new GraphWire(inPort.id, 0, innerToId, w.toPin));
            remainingWires.add(new GraphWire(w.fromNodeId, w.fromPin, subNode.id, i));
        }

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
        nodes.removeIf(n -> selectedIds.contains(n.id));
        nodes.add(subNode);
        wires.clear();
        wires.addAll(remainingWires);

        GraphNode stored = subNode.copy();
        stored.id = 0;
        stored.x = 0;
        stored.y = 0;
        moduleLibrary.add(stored);
        return subNode;
    }

    @Nullable
    public List<GraphNode> compileTopologicalOrder() {
        Map<Integer, GraphNode> byId = new HashMap<>();
        Map<Integer, Integer> inDegree = new HashMap<>();
        Map<Integer, List<Integer>> adj = new HashMap<>();

        for (GraphNode node : nodes) {
            byId.put(node.id, node);
            inDegree.put(node.id, 0);
            adj.put(node.id, new ArrayList<>());
        }

        for (GraphWire wire : wires) {
            if (!byId.containsKey(wire.fromNodeId) || !byId.containsKey(wire.toNodeId)) {
                continue;
            }
            adj.get(wire.fromNodeId).add(wire.toNodeId);
            inDegree.put(wire.toNodeId, inDegree.get(wire.toNodeId) + 1);
        }

        Queue<Integer> queue = new ArrayDeque<>();
        for (GraphNode node : nodes) {
            if (inDegree.get(node.id) == 0) {
                queue.add(node.id);
            }
        }

        List<GraphNode> result = new ArrayList<>(nodes.size());
        while (!queue.isEmpty()) {
            int id = queue.poll();
            result.add(byId.get(id));
            for (int next : adj.get(id)) {
                int deg = inDegree.get(next) - 1;
                inDegree.put(next, deg);
                if (deg == 0) {
                    queue.add(next);
                }
            }
        }

        return result.size() == nodes.size() ? result : null;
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
        if (!comments.isEmpty()) {
            ListTag cList = new ListTag();
            for (GraphComment c : comments) cList.add(c.toNbt());
            tag.put("Comments", cList);
            tag.putInt("NextCommentId", nextCommentId);
        }

        ListTag boxList = new ListTag();
        for (LabelBox box : labelBoxes) {
            boxList.add(box.toNbt());
        }
        tag.put("LabelBoxes", boxList);
        tag.putInt("NextLabelBoxId", nextLabelBoxId);

        ListTag noteList = new ListTag();
        for (StickyNote note : stickyNotes) {
            noteList.add(note.toNbt());
        }
        tag.put("StickyNotes", noteList);
        tag.putInt("NextStickyNoteId", nextStickyNoteId);

        ListTag libList = new ListTag();
        for (GraphNode mod : moduleLibrary) {
            libList.add(mod.toNbt());
        }
        tag.put("ModuleLibrary", libList);

        if (!declaredVariables.isEmpty()) {
            CompoundTag varTag = new CompoundTag();
            for (Map.Entry<String, Double> entry : declaredVariables.entrySet()) {
                varTag.putDouble(entry.getKey(), entry.getValue());
            }
            tag.put("Variables", varTag);
        }
        if (!variableGroups.isEmpty()) {
            tag.put("VarGroups", variableGroups.toNbt());
        }
        if (!moduleGroups.isEmpty()) {
            tag.put("ModGroups", moduleGroups.toNbt());
        }
        if (!networkGroups.isEmpty()) {
            tag.put("NetGroups", networkGroups.toNbt());
        }
        tag.put("ProjectTree", projectTree.toNbt());
        return tag;
    }

    public static NodeGraph fromNbt(CompoundTag tag) {
        NodeGraph graph = new NodeGraph();
        if (tag == null) {
            return graph;
        }
        int maxId = 0;
        ListTag nodeList = tag.getList("Nodes", Tag.TAG_COMPOUND);
        int nodeLimit = Math.min(4096, nodeList.size());
        for (int i = 0; i < nodeLimit; i++) {
            GraphNode node = GraphNode.fromNbt(nodeList.getCompound(i));
            graph.nodes.add(node);
            if (node.id > maxId) {
                maxId = node.id;
            }
        }
        graph.nextNodeId = Math.max(tag.getInt("NextNodeId"), maxId + 1);
        graph.nextModuleId = Math.max(1, tag.getInt("NextModuleId"));

        ListTag wireList = tag.getList("Wires", Tag.TAG_COMPOUND);
        int wireLimit = Math.min(16384, wireList.size());
        for (int i = 0; i < wireLimit; i++) {
            graph.wires.add(GraphWire.fromNbt(wireList.getCompound(i)));
        }
        int maxBoxId = 0;
        ListTag boxList = tag.getList("LabelBoxes", Tag.TAG_COMPOUND);
        int boxLimit = Math.min(1024, boxList.size());
        for (int i = 0; i < boxLimit; i++) {
            LabelBox box = LabelBox.fromNbt(boxList.getCompound(i));
            graph.labelBoxes.add(box);
            if (box.id > maxBoxId) maxBoxId = box.id;
        }
        graph.nextLabelBoxId = Math.max(tag.getInt("NextLabelBoxId"), maxBoxId + 1);

        int maxNoteId = 0;
        ListTag noteList = tag.getList("StickyNotes", Tag.TAG_COMPOUND);
        int noteLimit = Math.min(1024, noteList.size());
        for (int i = 0; i < noteLimit; i++) {
            StickyNote note = StickyNote.fromNbt(noteList.getCompound(i));
            graph.stickyNotes.add(note);
            if (note.id > maxNoteId) maxNoteId = note.id;
        }
        graph.nextStickyNoteId = Math.max(tag.getInt("NextStickyNoteId"), maxNoteId + 1);

        ListTag libList = tag.getList("ModuleLibrary", Tag.TAG_COMPOUND);
        int libLimit = Math.min(512, libList.size());
        for (int i = 0; i < libLimit; i++) {
            GraphNode mod = GraphNode.fromNbt(libList.getCompound(i));
            mod.id = 0;
            graph.moduleLibrary.add(mod);
        }
        if (graph.nextModuleId <= graph.moduleLibrary.size()) {
            graph.nextModuleId = graph.moduleLibrary.size() + 1;
        }

        if (tag.contains("Variables", Tag.TAG_COMPOUND)) {
            CompoundTag varTag = tag.getCompound("Variables");
            for (String key : varTag.getAllKeys()) {
                graph.declaredVariables.put(key, varTag.getDouble(key));
            }
        }
        if (tag.contains("VarGroups", Tag.TAG_COMPOUND)) {
            graph.variableGroups = GroupTreeData.fromNbt(tag.getCompound("VarGroups"));
        }
        if (tag.contains("ModGroups", Tag.TAG_COMPOUND)) {
            graph.moduleGroups = GroupTreeData.fromNbt(tag.getCompound("ModGroups"));
        }
        if (tag.contains("NetGroups", Tag.TAG_COMPOUND)) {
            graph.networkGroups = GroupTreeData.fromNbt(tag.getCompound("NetGroups"));
        }
        if (tag.contains("ProjectTree", Tag.TAG_COMPOUND)) {
            graph.projectTree = ProjectFileTree.fromNbt(tag.getCompound("ProjectTree"));
        }
        return graph;
    }

    public NodeGraph copy() {
        return fromNbt(toNbt());
    }
}
