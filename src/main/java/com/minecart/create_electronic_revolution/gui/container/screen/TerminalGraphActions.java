package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.computer.graph.GraphNode;
import com.minecart.create_electronic_revolution.computer.graph.GraphWire;
import com.minecart.create_electronic_revolution.computer.graph.NodeGraph;
import com.minecart.create_electronic_revolution.computer.graph.NodeType;
import com.minecart.create_electronic_revolution.init.blockentity.rack.ControlTerminalBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 控制终端节点图编辑动作控制器：
 * 负责节点多选复制/粘贴/克隆、按坐标持久化的撤销/重做快照栈，以及上下游依赖链路 BFS 高亮计算。
 */
final class TerminalGraphActions {

    static final int MAX_UNDO_STEPS = 120;
    private static final Map<BlockPos, Deque<CompoundTag>> PERSISTED_UNDO = new HashMap<>();
    private static final Map<BlockPos, Deque<CompoundTag>> PERSISTED_REDO = new HashMap<>();

    public static void clearPersistedHistory() {
        PERSISTED_UNDO.clear();
        PERSISTED_REDO.clear();
    }

    private final ControlTerminalScreen s;
    private final List<GraphNode> clipboardNodes = new ArrayList<>();
    private final List<GraphWire> clipboardWires = new ArrayList<>();

    TerminalGraphActions(ControlTerminalScreen screen) {
        this.s = screen;
    }

    boolean hasClipboard() {
        return !clipboardNodes.isEmpty();
    }

    Deque<CompoundTag> undoDeque() {
        return PERSISTED_UNDO.computeIfAbsent(s.getMenu().getBlockPos().immutable(), k -> new ArrayDeque<>());
    }

    Deque<CompoundTag> redoDeque() {
        return PERSISTED_REDO.computeIfAbsent(s.getMenu().getBlockPos().immutable(), k -> new ArrayDeque<>());
    }

    void pushUndoSnapshot() {
        NodeGraph target = s.activeGraph();
        if (target == null) return;
        Deque<CompoundTag> u = undoDeque();
        u.push(target.toWorkingCanvasNbt());
        while (u.size() > MAX_UNDO_STEPS) {
            u.removeLast();
        }
        redoDeque().clear();
    }

    void performUndo() {
        Deque<CompoundTag> u = undoDeque();
        if (u.isEmpty()) {
            s.showToast("没有可撤销的操作");
            return;
        }
        s.commitTextEditIfOpen();
        NodeGraph target = s.activeGraph();
        Deque<CompoundTag> r = redoDeque();
        r.push(target.toWorkingCanvasNbt());
        while (r.size() > MAX_UNDO_STEPS) {
            r.removeLast();
        }
        CompoundTag snap = u.pop();
        target.loadWorkingCanvasFromNbt(snap);
        s.selectedNodeIds.removeIf(id -> target.getNode(id) == null);
        if (s.editingModule == null) {
            s.syncGraphToServer();
        }
        s.showToast("已撤销");
    }

    void performRedo() {
        Deque<CompoundTag> r = redoDeque();
        if (r.isEmpty()) {
            s.showToast("没有可重做的操作");
            return;
        }
        s.commitTextEditIfOpen();
        NodeGraph target = s.activeGraph();
        Deque<CompoundTag> u = undoDeque();
        u.push(target.toWorkingCanvasNbt());
        while (u.size() > MAX_UNDO_STEPS) {
            u.removeLast();
        }
        CompoundTag snap = r.pop();
        target.loadWorkingCanvasFromNbt(snap);
        s.selectedNodeIds.removeIf(id -> target.getNode(id) == null);
        if (s.editingModule == null) {
            s.syncGraphToServer();
        }
        s.showToast("已重做");
    }

    void duplicateNodeSet(NodeGraph target, Set<Integer> sourceIds, int offsetX, int offsetY) {
        if (sourceIds == null || sourceIds.isEmpty()) {
            return;
        }
        List<GraphNode> toCopy = new ArrayList<>();
        for (GraphNode n : target.getNodes()) {
            if (sourceIds.contains(n.id)) {
                toCopy.add(n);
            }
        }
        if (toCopy.isEmpty()) {
            return;
        }
        if (s.editingModule == null) {
            ControlTerminalBlockEntity be = s.getMenu().getBlockEntity();
            int maxNodes = be != null ? Math.max(1, be.getSnapshot().maxStorage) : 8;
            if (target.computeStorageUsage() + toCopy.size() > maxNodes) {
                s.showToast(Component.translatable("gui.create_electronic_revolution.toast.node_limit", maxNodes).getString());
                return;
            }
        }

        pushUndoSnapshot();
        int sw = s.editingModule != null ? GraphNode.scopeWidth(s.editingScopeTier) : 0;
        int sh = s.editingModule != null ? GraphNode.scopeHeight(s.editingScopeTier) : 0;
        Map<Integer, Integer> idMap = new HashMap<>();
        Set<Integer> newSelection = new LinkedHashSet<>();

        for (GraphNode orig : toCopy) {
            int nx = orig.x + offsetX;
            int ny = orig.y + offsetY;
            if (s.editingModule != null) {
                int nh = s.getNodeHeight(orig);
                nx = Math.max(6, Math.min(Math.max(6, sw - ControlTerminalScreen.NODE_W - 6), nx));
                ny = Math.max(6, Math.min(Math.max(6, sh - nh - 6), ny));
            }
            GraphNode copy = target.addNode(orig.type, nx, ny);
            copyNodeProps(orig, copy);
            idMap.put(orig.id, copy.id);
            newSelection.add(copy.id);
        }

        List<GraphWire> existingWires = new ArrayList<>(target.getWires());
        for (GraphWire w : existingWires) {
            Integer nf = idMap.get(w.fromNodeId);
            Integer nt = idMap.get(w.toNodeId);
            if (nf != null && nt != null) {
                if (target.connect(nf, w.fromPin, nt, w.toPin)) {
                    GraphWire addedWire = target.getWires().get(target.getWires().size() - 1);
                    for (int[] wp : w.waypoints) {
                        addedWire.waypoints.add(new int[]{wp[0] + offsetX, wp[1] + offsetY});
                    }
                }
            }
        }

        s.selectedNodeIds.clear();
        s.selectedNodeIds.addAll(newSelection);
        if (s.editingModule == null) {
            s.syncGraphToServer();
        }
        s.showToast("已复制 " + newSelection.size() + " 个节点");
    }

    static void copyNodeProps(GraphNode orig, GraphNode copy) {
        copy.paramA = orig.paramA;
        copy.paramB = orig.paramB;
        copy.textParam = orig.textParam;
        copy.itemParamA = orig.itemParamA;
        copy.itemParamB = orig.itemParamB;
        copy.inlineConstA = orig.inlineConstA;
        copy.inlineValA = orig.inlineValA;
        copy.inlineConstB = orig.inlineConstB;
        copy.inlineValB = orig.inlineValB;
        copy.speakerFlags = orig.speakerFlags;
        copy.speakerChat = orig.speakerChat;
        copy.speakerTitle = orig.speakerTitle;
        copy.speakerSubtitle = orig.speakerSubtitle;
        copy.speakerTopBar = orig.speakerTopBar;
        copy.displayConfigNbt = orig.displayConfigNbt == null ? null : orig.displayConfigNbt.copy();
        if (orig.type == NodeType.SUBGRAPH && orig.subGraph != null) {
            copy.moduleId = orig.moduleId;
            copy.subGraph = orig.subGraph.copy();
            copy.rebuildSubgraphPortsFromInner();
        }
    }

    void copySelectionToClipboard() {
        NodeGraph target = s.activeGraph();
        if (s.selectedNodeIds.isEmpty()) {
            return;
        }
        clipboardNodes.clear();
        clipboardWires.clear();
        for (GraphNode n : target.getNodes()) {
            if (s.selectedNodeIds.contains(n.id)) {
                clipboardNodes.add(n.copy());
            }
        }
        for (GraphWire w : target.getWires()) {
            if (s.selectedNodeIds.contains(w.fromNodeId) && s.selectedNodeIds.contains(w.toNodeId)) {
                clipboardWires.add(w.copy());
            }
        }
        s.showToast("已复制 " + clipboardNodes.size() + " 个节点到剪贴板");
    }

    void pasteClipboard() {
        if (clipboardNodes.isEmpty()) {
            return;
        }
        NodeGraph target = s.activeGraph();
        if (s.editingModule == null) {
            ControlTerminalBlockEntity be = s.getMenu().getBlockEntity();
            int maxNodes = be != null ? Math.max(1, be.getSnapshot().maxStorage) : 8;
            if (target.computeStorageUsage() + clipboardNodes.size() > maxNodes) {
                s.showToast(Component.translatable("gui.create_electronic_revolution.toast.node_limit", maxNodes).getString());
                return;
            }
        }
        pushUndoSnapshot();
        int sw = s.editingModule != null ? GraphNode.scopeWidth(s.editingScopeTier) : 0;
        int sh = s.editingModule != null ? GraphNode.scopeHeight(s.editingScopeTier) : 0;
        Map<Integer, Integer> idMap = new HashMap<>();
        Set<Integer> newSel = new LinkedHashSet<>();

        for (GraphNode orig : clipboardNodes) {
            int nx = orig.x + 24;
            int ny = orig.y + 24;
            if (s.editingModule != null) {
                int nh = s.getNodeHeight(orig);
                nx = Math.max(6, Math.min(Math.max(6, sw - ControlTerminalScreen.NODE_W - 6), nx));
                ny = Math.max(6, Math.min(Math.max(6, sh - nh - 6), ny));
            }
            GraphNode copy = target.addNode(orig.type, nx, ny);
            copyNodeProps(orig, copy);
            idMap.put(orig.id, copy.id);
            newSel.add(copy.id);
            orig.x = nx;
            orig.y = ny;
        }
        for (GraphWire w : clipboardWires) {
            Integer nf = idMap.get(w.fromNodeId);
            Integer nt = idMap.get(w.toNodeId);
            if (nf != null && nt != null) {
                if (target.connect(nf, w.fromPin, nt, w.toPin)) {
                    GraphWire addedWire = target.getWires().get(target.getWires().size() - 1);
                    for (int[] wp : w.waypoints) {
                        wp[0] += 24;
                        wp[1] += 24;
                        addedWire.waypoints.add(new int[]{wp[0], wp[1]});
                    }
                }
            }
        }
        s.selectedNodeIds.clear();
        s.selectedNodeIds.addAll(newSel);
        if (s.editingModule == null) {
            s.syncGraphToServer();
        }
        s.showToast("已粘贴 " + newSel.size() + " 个节点");
    }

    void recomputeUpstreamDownstream(NodeGraph target) {
        s.upstreamHighlightIds.clear();
        s.downstreamHighlightIds.clear();
        if (!ControlTerminalScreen.isRelationHighlightEnabled() || s.selectedNodeIds.isEmpty() || target == null) {
            return;
        }
        int maxDepth = ControlTerminalScreen.getRelationHighlightDepth();
        List<GraphWire> wires = target.getWires();

        Deque<int[]> qUp = new ArrayDeque<>();
        for (int sid : s.selectedNodeIds) qUp.add(new int[]{sid, 0});
        while (!qUp.isEmpty()) {
            int[] pair = qUp.poll();
            int cur = pair[0];
            int depth = pair[1];
            if (maxDepth > 0 && depth >= maxDepth) continue;
            for (GraphWire w : wires) {
                if (w.toNodeId == cur && !s.selectedNodeIds.contains(w.fromNodeId) && s.upstreamHighlightIds.add(w.fromNodeId)) {
                    qUp.add(new int[]{w.fromNodeId, depth + 1});
                }
            }
        }

        Deque<int[]> qDown = new ArrayDeque<>();
        for (int sid : s.selectedNodeIds) qDown.add(new int[]{sid, 0});
        while (!qDown.isEmpty()) {
            int[] pair = qDown.poll();
            int cur = pair[0];
            int depth = pair[1];
            if (maxDepth > 0 && depth >= maxDepth) continue;
            for (GraphWire w : wires) {
                if (w.fromNodeId == cur && !s.selectedNodeIds.contains(w.toNodeId) && s.downstreamHighlightIds.add(w.toNodeId)) {
                    qDown.add(new int[]{w.toNodeId, depth + 1});
                }
            }
        }
    }
}
