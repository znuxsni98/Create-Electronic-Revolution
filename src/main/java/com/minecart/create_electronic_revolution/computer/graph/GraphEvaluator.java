package com.minecart.create_electronic_revolution.computer.graph;

import com.minecart.create_electronic_revolution.Config;
import net.minecraft.nbt.CompoundTag;
import java.util.Arrays;
import com.simibubi.create.Create;
import com.simibubi.create.content.redstone.link.RedstoneLinkNetworkHandler;
import net.createmod.catnip.data.Couple;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 服务端权威节点图求值器：
 * <ul>
 *   <li>缓存邻接表 {@code wiresBySource} 与增量脏节点传播；</li>
 *   <li>封装模块（SUBGRAPH）内部修改时同步增量重编译子求值器，彻底修复封装内部连线修改后输出为 0 的问题；</li>
 *   <li>支持持久化变量表同步与机械动力无线红石（CREATE_LINK_OUT）双物品频率发射。</li>
 * </ul>
 */
public class GraphEvaluator {

    public record CreateLinkSignal(String itemA, String itemB, int strength) {}

    private static final double EPS = 1e-6;

    private List<GraphNode> compiledOrder = Collections.emptyList();
    private final Map<Integer, List<GraphWire>> wiresBySource = new HashMap<>();
    private final Map<Integer, double[]> nodeInputs = new HashMap<>();
    private final Map<Integer, Double> lastOutputs = new HashMap<>();
    private final Map<Integer, String> lastTextOutputs = new HashMap<>();
    private final Map<Integer, List<String>> lastListOutputs = new HashMap<>();
    private final Map<String, Double> internalBus = new HashMap<>();
    private final Map<String, GraphEvaluator> fileCallEvaluators = new HashMap<>();
    private double[] fileCallArgs = new double[]{0.0, 0.0, 0.0, 0.0};
    private double[] fileCallResults = new double[]{0.0, 0.0, 0.0};
    private ProjectFileTree rootProjectTree = null;
    private final Map<String, Integer> fileCallNbtHash = new HashMap<>();
    private int callDepth = 0;
    private final Map<Integer, double[]> lastMultiOutputs = new HashMap<>();
    private final Map<Integer, Integer> lastRedstoneByNode = new HashMap<>();
    private final Map<Integer, CreateLinkSignal> activeCreateLinks = new HashMap<>();
    private final Map<Integer, GraphEvaluator> subEvaluators = new HashMap<>();
    private final Set<Integer> pendingDirtyNodes = new HashSet<>();

    private boolean initialized = false;
    private int lastIncomingRedstone = Integer.MIN_VALUE;
    private boolean lastTimingUnlocked = false;
    private final Map<Integer, Double> lastChannelReads = new HashMap<>();
    private final Map<String, Double> variables = new HashMap<>();
    private final Map<Integer, Double> lastVarReads = new HashMap<>();
    private final Map<Long, Double> lastInjectedInputs = new HashMap<>();
    private Map<Long, Double> currentInjectedInputs = Collections.emptyMap();

    // 时序与状态节点运行态
    private final Map<Integer, Deque<Double>> delayBuffers = new HashMap<>();
    private final Map<Integer, Boolean> latchStates = new HashMap<>();
    private final Map<Integer, Boolean> hystStates = new HashMap<>();
    private final Map<Integer, Integer> pulseCounters = new HashMap<>();
    private final Map<Integer, Boolean> pulsePrevInputs = new HashMap<>();
    private final Map<Integer, Integer> counters = new HashMap<>();
    private final Map<Integer, Boolean> counterPrevInputs = new HashMap<>();
    private final Map<Integer, Integer> clockTimers = new HashMap<>();
    private final Map<Integer, Double> smoothStates = new HashMap<>();
    private final Map<Integer, Boolean> edgePrevInputs = new HashMap<>();
    private final Map<Integer, Double> pidIntegrals = new HashMap<>();
    private final Map<Integer, Double> pidPrevErrors = new HashMap<>();
    private final Map<Integer, Double> memHoldState = new HashMap<>();
    private final Map<Integer, Double> lastDiffInput = new HashMap<>();
    private final Map<Integer, Boolean> risingPrev = new HashMap<>();
    private final Map<Integer, Boolean> fallingPrev = new HashMap<>();
    private final Map<Integer, Boolean> togglePrev = new HashMap<>();
    private final Map<Integer, Boolean> toggleState = new HashMap<>();
    private final Map<Integer, Double> integratorState = new HashMap<>();
    private final Set<String> connectedInputPins = new HashSet<>();
    private NodeGraph currentEvalGraph = null;

    private int lastRedstoneOutput = 0;

    public void recompile(NodeGraph graph) {
        rebuildCompiledStructure(graph);
        resetRuntime();
        if (graph != null) {
            variables.putAll(graph.getDeclaredVariables());
        }
    }

    public void updateGraphIncremental(NodeGraph oldGraph, NodeGraph newGraph) {
        rebuildCompiledStructure(newGraph);
        if (!initialized || oldGraph == null) {
            if (newGraph != null) {
                variables.putAll(newGraph.getDeclaredVariables());
            }
            markAllDirty();
            return;
        }

        // 同步变量管理界面中创建/修改/删除的声明变量
        Map<String, Double> oldVars = oldGraph.getDeclaredVariables();
        Map<String, Double> newVars = newGraph.getDeclaredVariables();
        for (Map.Entry<String, Double> entry : newVars.entrySet()) {
            Double prev = oldVars.get(entry.getKey());
            if (prev == null || Math.abs(prev - entry.getValue()) > EPS) {
                variables.put(entry.getKey(), entry.getValue());
            }
        }
        for (String removedKey : oldVars.keySet()) {
            if (!newVars.containsKey(removedKey)) {
                variables.remove(removedKey);
            }
        }

        Set<Integer> liveIds = new HashSet<>();
        for (GraphNode n : compiledOrder) {
            liveIds.add(n.id);
        }
        pruneDeletedNodes(liveIds);

        // 1. 检测新增或参数/类型/子图内部发生变化的节点
        for (GraphNode next : compiledOrder) {
            GraphNode prev = oldGraph.getNode(next.id);
            if (prev == null || isNodeLogicChanged(prev, next)) {
                pendingDirtyNodes.add(next.id);
                if (prev != null && prev.type != next.type) {
                    clearSingleNodeState(next.id);
                } else if (next.type == NodeType.SUBGRAPH) {
                    GraphEvaluator child = subEvaluators.get(next.id);
                    if (child != null && next.subGraph != null) {
                        child.updateGraphIncremental(prev != null ? prev.subGraph : null, next.subGraph);
                    } else {
                        subEvaluators.remove(next.id);
                    }
                }
            }
        }

        // 2. 检测连线拓扑变化，只将受影响的目标节点标脏
        Set<Long> oldWireKeys = collectWireKeys(oldGraph.getWires());
        Set<Long> newWireKeys = collectWireKeys(newGraph.getWires());
        for (GraphWire w : oldGraph.getWires()) {
            if (!newWireKeys.contains(wireKey(w)) && liveIds.contains(w.toNodeId)) {
                pendingDirtyNodes.add(w.toNodeId);
            }
        }
        for (GraphWire w : newGraph.getWires()) {
            if (!oldWireKeys.contains(wireKey(w)) && liveIds.contains(w.toNodeId)) {
                pendingDirtyNodes.add(w.toNodeId);
                if (liveIds.contains(w.fromNodeId)) {
                    pendingDirtyNodes.add(w.fromNodeId);
                }
            }
        }
    }

    private boolean isInputPinConnected(int nodeId, int pin) {
        return connectedInputPins.contains(nodeId + ":" + pin);
    }

    private void rebuildCompiledStructure(NodeGraph graph) {
        List<GraphNode> order = graph != null ? graph.compileTopologicalOrder() : null;
        this.compiledOrder = order == null ? Collections.emptyList() : order;
        this.wiresBySource.clear();
        this.connectedInputPins.clear();
        if (graph != null) {
            for (GraphWire wire : graph.getWires()) {
                this.wiresBySource.computeIfAbsent(wire.fromNodeId, k -> new ArrayList<>()).add(wire);
                this.connectedInputPins.add(wire.toNodeId + ":" + wire.toPin);
            }
        }
    }

    private static boolean isNodeLogicChanged(GraphNode a, GraphNode b) {
        if (a.type != b.type) {
            return true;
        }
        if (Math.abs(a.paramA - b.paramA) > EPS || Math.abs(a.paramB - b.paramB) > EPS) {
            return true;
        }
        if (a.inlineConstA != b.inlineConstA || Math.abs(a.inlineValA - b.inlineValA) > EPS
                || a.inlineConstB != b.inlineConstB || Math.abs(a.inlineValB - b.inlineValB) > EPS) {
            return true;
        }
        if (!Objects.equals(a.textParam, b.textParam)
                || !Objects.equals(a.itemParamA, b.itemParamA)
                || !Objects.equals(a.itemParamB, b.itemParamB)) {
            return true;
        }
        if (a.type == NodeType.SUBGRAPH) {
            if (a.subInputBindings.size() != b.subInputBindings.size()
                    || a.subOutputBindings.size() != b.subOutputBindings.size()) {
                return true;
            }
            if ((a.subGraph == null) != (b.subGraph == null)) {
                return true;
            }
            if (a.subGraph != null && !isGraphLogicallyEqual(a.subGraph, b.subGraph)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isGraphLogicallyEqual(NodeGraph g1, NodeGraph g2) {
        if (g1 == g2) return true;
        if (g1 == null || g2 == null) return false;
        List<GraphNode> n1 = g1.getNodes();
        List<GraphNode> n2 = g2.getNodes();
        if (n1.size() != n2.size()) return false;
        List<GraphWire> w1 = g1.getWires();
        List<GraphWire> w2 = g2.getWires();
        if (w1.size() != w2.size()) return false;
        for (int i = 0; i < n1.size(); i++) {
            GraphNode a = n1.get(i);
            GraphNode b = n2.get(i);
            if (a.id != b.id || isNodeLogicChanged(a, b)) return false;
        }
        for (int i = 0; i < w1.size(); i++) {
            GraphWire a = w1.get(i);
            GraphWire b = w2.get(i);
            if (a.fromNodeId != b.fromNodeId || a.fromPin != b.fromPin
                    || a.toNodeId != b.toNodeId || a.toPin != b.toPin) {
                return false;
            }
        }
        return true;
    }

    private static Set<Long> collectWireKeys(List<GraphWire> wires) {
        Set<Long> set = new HashSet<>();
        for (GraphWire w : wires) {
            set.add(wireKey(w));
        }
        return set;
    }

    private static long wireKey(GraphWire w) {
        return (((long) w.fromNodeId & 0xFFFFL) << 48)
                | (((long) w.fromPin & 0xFFL) << 40)
                | (((long) w.toNodeId & 0xFFFFL) << 16)
                | ((long) w.toPin & 0xFFL);
    }

    private void pruneDeletedNodes(Set<Integer> liveIds) {
        nodeInputs.keySet().retainAll(liveIds);
        lastOutputs.keySet().retainAll(liveIds);
        lastMultiOutputs.keySet().retainAll(liveIds);
        lastRedstoneByNode.keySet().retainAll(liveIds);
        activeCreateLinks.keySet().retainAll(liveIds);
        subEvaluators.keySet().retainAll(liveIds);
        lastChannelReads.keySet().retainAll(liveIds);
        lastVarReads.keySet().retainAll(liveIds);
        delayBuffers.keySet().retainAll(liveIds);
        latchStates.keySet().retainAll(liveIds);
        hystStates.keySet().retainAll(liveIds);
        pulseCounters.keySet().retainAll(liveIds);
        pulsePrevInputs.keySet().retainAll(liveIds);
        counters.keySet().retainAll(liveIds);
        counterPrevInputs.keySet().retainAll(liveIds);
        clockTimers.keySet().retainAll(liveIds);
        smoothStates.keySet().retainAll(liveIds);
        pendingDirtyNodes.retainAll(liveIds);
    }

    private void clearSingleNodeState(int id) {
        delayBuffers.remove(id);
        latchStates.remove(id);
        hystStates.remove(id);
        pulseCounters.remove(id);
        pulsePrevInputs.remove(id);
        counters.remove(id);
        counterPrevInputs.remove(id);
        clockTimers.remove(id);
        smoothStates.remove(id);
        subEvaluators.remove(id);
        activeCreateLinks.remove(id);
    }

    private void markAllDirty() {
        for (GraphNode node : compiledOrder) {
            pendingDirtyNodes.add(node.id);
        }
    }

    public void resetRuntime() {
        nodeInputs.clear();
        lastOutputs.clear();
        lastMultiOutputs.clear();
        lastRedstoneByNode.clear();
        activeCreateLinks.clear();
        subEvaluators.clear();
        pendingDirtyNodes.clear();
        lastChannelReads.clear();
        lastVarReads.clear();
        variables.clear();
        lastInjectedInputs.clear();
        delayBuffers.clear();
        latchStates.clear();
        hystStates.clear();
        pulseCounters.clear();
        pulsePrevInputs.clear();
        counters.clear();
        counterPrevInputs.clear();
        clockTimers.clear();
        smoothStates.clear();
        memHoldState.clear();
        lastDiffInput.clear();
        risingPrev.clear();
        fallingPrev.clear();
        togglePrev.clear();
        toggleState.clear();
        integratorState.clear();
        lastRedstoneOutput = 0;
        initialized = false;
        lastIncomingRedstone = Integer.MIN_VALUE;
    }

    public int getLastRedstoneOutput() {
        return lastRedstoneOutput;
    }

    public Map<Integer, Double> getLastOutputs() {
        return lastOutputs;
    }

    public Map<Integer, double[]> getLastMultiOutputs() {
        return lastMultiOutputs;
    }

    public Map<String, Double> getVariables() {
        return variables;
    }

    public Map<Integer, CreateLinkSignal> getActiveCreateLinks() {
        return activeCreateLinks;
    }

    public void evaluate(Level level, NodeGraph graph, int incomingRedstone, boolean timingUnlocked) {
        if (callDepth == 0 && tryEvaluateAsActiveSubnet(level, graph, incomingRedstone, timingUnlocked)) {
            return;
        }
        evaluateWithInjectedInputs(level, graph, incomingRedstone, timingUnlocked, Collections.emptyMap());
    }

    private void evaluateWithInjectedInputs(Level level, NodeGraph graph, int incomingRedstone,
                                            boolean timingUnlocked, Map<Long, Double> injectedInputs) {
        this.currentEvalGraph = graph;
        if (compiledOrder.isEmpty() && !graph.isEmpty()) {
            recompile(graph);
        }
        if (compiledOrder.isEmpty()) {
            lastRedstoneOutput = 0;
            activeCreateLinks.clear();
            return;
        }

        boolean fullPass = !initialized || (timingUnlocked != lastTimingUnlocked);
        boolean redstoneChanged = (incomingRedstone != lastIncomingRedstone);

        this.currentInjectedInputs = injectedInputs;
        Set<Integer> dirty = new HashSet<>(pendingDirtyNodes);
        pendingDirtyNodes.clear();

        // 1. 准备输入缓冲，识别外部输入变化与必须按周期步进的时序节点
        for (GraphNode node : compiledOrder) {
            int inCount = node.getInputCount();
            double[] arr = nodeInputs.get(node.id);
            if (arr == null || arr.length != inCount) {
                arr = new double[inCount];
                nodeInputs.put(node.id, arr);
                dirty.add(node.id);
            }
            if (fullPass) {
                dirty.add(node.id);
            }
            if (node.type == NodeType.SUB_INPUT) {
                long key = (((long) node.id) << 32);
                double nextInj = injectedInputs.getOrDefault(key, 0.0);
                double prevInj = lastInjectedInputs.getOrDefault(key, 0.0);
                Double prevOut = lastOutputs.get(node.id);
                if (prevOut == null || Math.abs(prevOut - nextInj) > EPS || Math.abs(nextInj - prevInj) > EPS || fullPass) {
                    dirty.add(node.id);
                }
            }
            if (!injectedInputs.isEmpty() || !lastInjectedInputs.isEmpty()) {
                for (int i = 0; i < inCount; i++) {
                    long key = (((long) node.id) << 32) | (i & 0xFFFFFFFFL);
                    double nextInj = injectedInputs.getOrDefault(key, 0.0);
                    double prevInj = lastInjectedInputs.getOrDefault(key, 0.0);
                    if (Math.abs(nextInj - prevInj) > EPS || fullPass) {
                        arr[i] = nextInj;
                        dirty.add(node.id);
                    }
                }
            }
            switch (node.type) {
                case CONSTANT -> {
                    Double prevOut = lastOutputs.get(node.id);
                    if (prevOut == null || Math.abs(prevOut - node.paramA) > EPS) {
                        dirty.add(node.id);
                    }
                }
                case VAR_GET -> {
                    String vk = normalizeVarName(node.textParam);
                    double cur = variables.getOrDefault(vk, 0.0);
                    Double prev = lastVarReads.get(node.id);
                    if (prev == null || Math.abs(cur - prev) > EPS) {
                        lastVarReads.put(node.id, cur);
                        dirty.add(node.id);
                    }
                }
                case REDSTONE_IN -> {
                    if (redstoneChanged) {
                        dirty.add(node.id);
                    }
                }
                case CHANNEL_IN, NET_DEVICE_READ, STOCK_READ, STOCK_ITEM_COUNT, TRAIN_STATUS -> {
                    double cur = SimpleChannelBus.read(level, node.textParam);
                    Double prev = lastChannelReads.get(node.id);
                    if (prev == null || Math.abs(cur - prev) > EPS) {
                        lastChannelReads.put(node.id, cur);
                        dirty.add(node.id);
                    }
                }
                case DELAY, PULSE, CLOCK, SMOOTH, CREATE_LINK_IN, EDGE_DETECT, RISING_EDGE, FALLING_EDGE, INTEGRATOR, PID, RANDOM, MEM_HOLD, DIFF, SUBGRAPH, CHAT_READ, FILE_CALL, FILE_INPUT, FILE_OUTPUT, FILE_BUS_SEND, FILE_BUS_RECV, NET_DEVICE_ACTUATE, CHANNEL_OUT, DISPLAY_WRITE, GFX_PIXEL, GFX_RECT, GFX_LINE, GFX_TEXT, GFX_IMAGE, AUDIO_PLAY_IMPORT, AUDIO_VOICE_CASSIE -> dirty.add(node.id);
                default -> {
                }
            }
        }

        if (!dirty.isEmpty() && !fullPass) {
            for (GraphNode node : compiledOrder) {
                if (dirty.contains(node.id)) {
                    double[] targetIn = nodeInputs.get(node.id);
                    if (targetIn != null) {
                        for (int i = 0; i < targetIn.length; i++) {
                            long key = (((long) node.id) << 32) | (i & 0xFFFFFFFFL);
                            targetIn[i] = injectedInputs.getOrDefault(key, 0.0);
                        }
                    }
                }
            }
            for (GraphNode node : compiledOrder) {
                List<GraphWire> outgoing = wiresBySource.get(node.id);
                if (outgoing == null) {
                    continue;
                }
                double[] cachedOut = lastMultiOutputs.get(node.id);
                if (cachedOut == null) {
                    continue;
                }
                for (GraphWire wire : outgoing) {
                    if (dirty.contains(wire.toNodeId)) {
                        double[] targetIn = nodeInputs.get(wire.toNodeId);
                        if (targetIn != null && wire.toPin >= 0 && wire.toPin < targetIn.length) {
                            targetIn[wire.toPin] = (wire.fromPin >= 0 && wire.fromPin < cachedOut.length)
                                    ? cachedOut[wire.fromPin] : 0.0;
                        }
                    }
                }
            }
        }

        // 2. 拓扑序增量求值
        for (GraphNode node : compiledOrder) {
            if (!dirty.contains(node.id)) {
                continue;
            }
            double[] in = nodeInputs.get(node.id);
            double[] prevMulti = lastMultiOutputs.get(node.id);
            double[] multiOut;

            if (node.type == NodeType.FILE_INPUT) {
                multiOut = new double[]{fileCallArgs[0], fileCallArgs[1], fileCallArgs[2], fileCallArgs[3]};
            } else if (node.type == NodeType.FILE_OUTPUT) {
                fileCallResults[0] = in.length > 0 ? in[0] : 0.0;
                fileCallResults[1] = in.length > 1 ? in[1] : 0.0;
                fileCallResults[2] = in.length > 2 ? in[2] : 0.0;
                multiOut = new double[]{fileCallResults[0], fileCallResults[1], fileCallResults[2]};
            } else if (node.type == NodeType.FILE_CALL) {
                multiOut = evaluateFileCall(node, in, level, incomingRedstone, timingUnlocked);
            } else if (node.type == NodeType.BUS_HUB) {
                int slots = node.getHubSlotCount();
                multiOut = new double[slots];
                for (int i = 0; i < slots; i++) {
                    multiOut[i] = i < in.length ? in[i] : 0.0;
                }
            } else if (node.type == NodeType.GROUP_DEVICE_READ) {
                int cnt = Math.max(1, node.groupDeviceFreqs.size());
                multiOut = new double[cnt];
                for (int i = 0; i < node.groupDeviceFreqs.size(); i++) {
                    multiOut[i] = SimpleChannelBus.read(level, node.groupDeviceFreqs.get(i));
                }
            } else if (node.type == NodeType.GROUP_DEVICE_ACTUATE) {
                for (int i = 0; i < node.groupDeviceFreqs.size() && i < in.length; i++) {
                    if (isInputPinConnected(node.id, i)) {
                        SimpleChannelBus.write(level, node.groupDeviceFreqs.get(i), in[i]);
                    }
                }
                multiOut = new double[]{0.0};
            } else if (node.type == NodeType.SUBGRAPH && node.subGraph != null) {
                GraphEvaluator child = subEvaluators.computeIfAbsent(node.id, k -> {
                    GraphEvaluator ev = new GraphEvaluator();
                    ev.recompile(node.subGraph);
                    return ev;
                });
                // 共享变量表引用视图：先同步父图变量，执行后再写回
                child.variables.putAll(this.variables);

                Map<Long, Double> childInject = new HashMap<>();
                for (int i = 0; i < node.subInputBindings.size() && i < in.length; i++) {
                    int[] bind = node.subInputBindings.get(i);
                    long key = (((long) bind[0]) << 32) | (bind[1] & 0xFFFFFFFFL);
                    childInject.put(key, in[i]);
                }
                child.evaluateWithInjectedInputs(level, node.subGraph, incomingRedstone, timingUnlocked, childInject);
                this.variables.putAll(child.variables);
                lastRedstoneByNode.put(node.id, child.getLastRedstoneOutput());

                int outCount = Math.max(1, node.subOutputBindings.size());
                multiOut = new double[outCount];
                for (int i = 0; i < node.subOutputBindings.size(); i++) {
                    int[] bind = node.subOutputBindings.get(i);
                    double[] innerVals = child.lastMultiOutputs.get(bind[0]);
                    double v = (innerVals != null && bind[1] >= 0 && bind[1] < innerVals.length)
                            ? innerVals[bind[1]]
                            : child.lastOutputs.getOrDefault(bind[0], 0.0);
                    multiOut[i] = Double.isFinite(v) ? v : 0.0;
                }
            } else if (node.type == NodeType.OUTPUT_DISPLAY) {
                double val = (in.length > 0 && Double.isFinite(in[0])) ? in[0] : 0.0;
                int ch = Math.max(1, node.getOutputCount());
                multiOut = new double[ch];
                Arrays.fill(multiOut, val);
            } else {
                double out;
                if (node.type.requiresTiming() && !timingUnlocked) {
                    out = 0.0;
                } else {
                    if (node.inlineConstA && in.length > 0) {
                        in[0] = node.inlineValA;
                    }
                    if (node.inlineConstB && in.length > 1) {
                        in[1] = node.inlineValB;
                    }
                    out = computeNode(level, node, in, incomingRedstone);
                }
                if (!Double.isFinite(out)) {
                    out = 0.0;
                }
                multiOut = new double[]{out};
            }

            lastMultiOutputs.put(node.id, multiOut);
            lastOutputs.put(node.id, multiOut.length > 0 ? multiOut[0] : 0.0);

            if (node.type == NodeType.REDSTONE_OUT) {
                int clamped = (int) Math.round(Math.max(0.0, Math.min(15.0, in[0])));
                lastRedstoneByNode.put(node.id, clamped);
            } else if (node.type == NodeType.CHANNEL_OUT || node.type == NodeType.NET_DEVICE_ACTUATE || node.type == NodeType.STOCK_REQUEST) {
                boolean hasIn = node.inlineConstA || connectedInputPins.contains(node.id + ":0");
                if (hasIn) {
                    SimpleChannelBus.write(level, node.textParam, in[0]);
                }
            } else if (node.type == NodeType.SPEAKER_BROADCAST) {
                boolean hasIn = node.inlineConstA || connectedInputPins.contains(node.id + ":0");
                if (hasIn) {
                    SimpleChannelBus.write(level, node.textParam, in[0]);
                    if (in[0] >= 0.5) {
                        String valStr = String.format(java.util.Locale.ROOT, "%.1f", in[0]);
                        long gt = level != null ? level.getGameTime() : 0L;
                        SimpleChannelBus.writeSpeakerAnnouncement(level, node.textParam,
                                new SimpleChannelBus.SpeakerAnnouncement(
                                        node.speakerFlags,
                                        (node.speakerChat == null ? "" : node.speakerChat).replace("{val}", valStr),
                                        (node.speakerTitle == null ? "" : node.speakerTitle).replace("{val}", valStr),
                                        (node.speakerSubtitle == null ? "" : node.speakerSubtitle).replace("{val}", valStr),
                                        (node.speakerTopBar == null ? "" : node.speakerTopBar).replace("{val}", valStr),
                                        gt));
                    }
                }
            } else if (node.type == NodeType.DISPLAY_WRITE) {
                boolean hasIn = node.inlineConstA || connectedInputPins.contains(node.id + ":0");
                if (hasIn && node.textParam != null && !node.textParam.isBlank()) {
                    SimpleChannelBus.write(level, node.textParam, in[0]);
                }
            } else if (node.type == NodeType.GFX_PIXEL || node.type == NodeType.GFX_RECT
                    || node.type == NodeType.GFX_LINE || node.type == NodeType.GFX_TEXT || node.type == NodeType.GFX_IMAGE) {
                String raw = (node.textParam == null || node.textParam.isBlank()) ? "main" : node.textParam.trim();
                int sep = raw.indexOf('|');
                String ch = sep >= 0 ? raw.substring(0, sep).trim() : raw;
                String payload = sep >= 0 ? raw.substring(sep + 1).trim() : "";
                if (!ch.isEmpty() && level != null) {
                    long gt = level.getGameTime();
                    String slot = "n_" + node.id;
                    if (node.type == NodeType.GFX_PIXEL) {
                        int col = resolveGfxColor(in.length > 2 ? in[2] : 0x55FF99);
                        SimpleChannelBus.writeGfxCmd(level, ch, slot,
                                new SimpleChannelBus.GfxDrawCmd(SimpleChannelBus.GfxDrawCmd.KIND_PIXEL,
                                        (float) in[0], (float) in[1], 1.5F, 1.5F, col, "", gt));
                    } else if (node.type == NodeType.GFX_RECT) {
                        int col = resolveGfxColor(in.length > 4 ? in[4] : 0x55FF99);
                        SimpleChannelBus.writeGfxCmd(level, ch, slot,
                                new SimpleChannelBus.GfxDrawCmd(SimpleChannelBus.GfxDrawCmd.KIND_RECT,
                                        (float) in[0], (float) in[1], (float) in[2], (float) in[3], col, "", gt));
                    } else if (node.type == NodeType.GFX_LINE) {
                        int col = resolveGfxColor(in.length > 4 ? in[4] : 0x55FF99);
                        SimpleChannelBus.writeGfxCmd(level, ch, slot,
                                new SimpleChannelBus.GfxDrawCmd(SimpleChannelBus.GfxDrawCmd.KIND_LINE,
                                        (float) in[0], (float) in[1], (float) in[2], (float) in[3], col, "", gt));
                    } else if (node.type == NodeType.GFX_TEXT) {
                        int col = resolveGfxColor(in.length > 2 ? in[2] : 0xFFFFFF);
                        String txt = payload.isEmpty() ? "TEXT" : payload;
                        SimpleChannelBus.writeGfxCmd(level, ch, slot,
                                new SimpleChannelBus.GfxDrawCmd(SimpleChannelBus.GfxDrawCmd.KIND_TEXT,
                                        (float) in[0], (float) in[1], 0F, 0F, col, txt, gt));
                    } else if (node.type == NodeType.GFX_IMAGE) {
                        float w = in.length > 2 && in[2] > 0.1 ? (float) in[2] : 100.0F;
                        float h = in.length > 3 && in[3] > 0.1 ? (float) in[3] : 100.0F;
                        SimpleChannelBus.writeGfxCmd(level, ch, slot,
                                new SimpleChannelBus.GfxDrawCmd(SimpleChannelBus.GfxDrawCmd.KIND_IMAGE,
                                        (float) in[0], (float) in[1], w, h, 0xFFFFFFFF, payload, gt));
                    }
                }
            } else if (node.type == NodeType.AUDIO_PLAY_IMPORT) {
                boolean hasIn = node.inlineConstA || connectedInputPins.contains(node.id + ":0");
                if (hasIn && in.length > 0 && in[0] >= 0.5 && node.textParam != null && !node.textParam.isBlank()) {
                    float vol = (in.length > 1 && in[1] > 0.01) ? (float) in[1] : 0.85F;
                    String fn = node.textParam.trim();
                    net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                            () -> () -> com.minecart.create_electronic_revolution.client.media.MediaAssetManager.playImportedAudio(fn, vol));
                }
            } else if (node.type == NodeType.AUDIO_VOICE_CASSIE) {
                boolean hasIn = node.inlineConstA || connectedInputPins.contains(node.id + ":0");
                boolean high = hasIn && in.length > 0 && in[0] >= 0.5;
                boolean prevTrig = edgePrevInputs.getOrDefault(node.id, false);
                edgePrevInputs.put(node.id, high);
                lastOutputs.put(node.id, high ? 1.0 : 0.0);
                if (high && !prevTrig) {
                    String rawScript = isInputPinConnected(node.id, 1)
                            ? resolveTextForPin(node, 1, in.length > 1 ? in[1] : 0.0)
                            : (node.textParam == null ? "" : node.textParam.trim());
                    if (rawScript == null || rawScript.isBlank()) {
                        rawScript = "bell_start warning {val} bell_end";
                    }
                    double numVal = (in.length > 2) ? in[2] : 0.0;
                    String valStr = (Math.abs(numVal - Math.rint(numVal)) < 1e-3)
                            ? String.valueOf(Math.round(numVal))
                            : String.format(java.util.Locale.ROOT, "%.1f", numVal);
                    String script = rawScript.replace("{val}", valStr);
                    float vol = (in.length > 3 && in[3] > 0.01) ? (float) in[3] : 0.95F;
                    com.minecart.create_electronic_revolution.network.ModMessages.sendToAll(
                            new com.minecart.create_electronic_revolution.network.packet.PlaySpeakerAudioPacket(
                                    net.minecraft.core.BlockPos.ZERO, "cassie:" + script, vol, false, true, 128.0F, ""));
                }
            } else if (node.type == NodeType.DISPLAY_TEXT) {
                boolean hasIn = node.inlineConstA || connectedInputPins.contains(node.id + ":0");
                if (hasIn && in[0] >= 0.5 && node.textParam != null && !node.textParam.isBlank()) {
                    String raw = node.textParam.trim();
                    int sep = raw.indexOf('|');
                    String ch = sep >= 0 ? raw.substring(0, sep).trim() : raw;
                    String msg = sep >= 0 ? raw.substring(sep + 1).trim() : raw;
                    String valStr = String.format(java.util.Locale.ROOT, "%.1f", in[0]);
                    if (!ch.isEmpty()) {
                        SimpleChannelBus.writeDisplayText(level, ch, msg.replace("{val}", valStr));
                    }
                }
            } else if (node.type == NodeType.DISPLAY_THEME) {
                boolean hasIn = node.inlineConstA || connectedInputPins.contains(node.id + ":0");
                if (hasIn && node.textParam != null && !node.textParam.isBlank()) {
                    double v = in[0];
                    int themeIdx;
                    if (v >= 0.5 && v <= 1.0001) {
                        themeIdx = 3; // 布尔告警 1 -> 警报红
                    } else if (v >= 0.0 && v < 0.5) {
                        themeIdx = 0; // 正常 0 -> 磷光绿
                    } else {
                        themeIdx = Math.floorMod((int) Math.round(v), 4);
                    }
                    SimpleChannelBus.writeDisplayTheme(level, node.textParam, themeIdx);
                }
            } else if (node.type == NodeType.SPEAKER_VOLUME) {
                boolean hasIn = node.inlineConstA || connectedInputPins.contains(node.id + ":0");
                if (hasIn && node.textParam != null && !node.textParam.isBlank()) {
                    SimpleChannelBus.writeSpeakerVolume(level, node.textParam, (float) Math.max(0.0, Math.min(2.0, in[0] / 100.0)));
                }
            } else if (node.type == NodeType.SPEAKER_TRACK) {
                boolean hasIn = node.inlineConstA || connectedInputPins.contains(node.id + ":0");
                if (hasIn && node.textParam != null && !node.textParam.isBlank()) {
                    SimpleChannelBus.writeSpeakerTrack(level, node.textParam, Math.max(0, (int) Math.round(in[0])));
                }
            } else if (node.type == NodeType.BEACON_CONTROL) {
                boolean hasIn = node.inlineConstA || connectedInputPins.contains(node.id + ":0");
                if (hasIn && node.textParam != null && !node.textParam.isBlank()) {
                    SimpleChannelBus.write(level, node.textParam, in[0] >= 0.5 ? 1.0 : 0.0);
                }
            } else if (node.type == NodeType.DISPLAY_CONFIG) {
                boolean hasIn = node.inlineConstA || connectedInputPins.contains(node.id + ":0");
                boolean active = !hasIn || in[0] >= 0.5;
                if (active && node.textParam != null && !node.textParam.isBlank() && node.displayConfigNbt != null) {
                    SimpleChannelBus.writeDisplayConfig(level, node.textParam, node.displayConfigNbt);
                }
            } else if (node.type == NodeType.DISPLAY_BAR) {
                if (node.textParam != null && !node.textParam.isBlank()) {
                    double maxV = Math.abs(in[1]) > 1e-6 ? in[1] : 100.0;
                    double pct = Math.max(0.0, Math.min(100.0, (in[0] / maxV) * 100.0));
                    SimpleChannelBus.write(level, node.textParam, pct);
                }
            } else if (node.type == NodeType.DISPLAY_STATUS) {
                boolean hasIn = node.inlineConstA || connectedInputPins.contains(node.id + ":0");
                if (hasIn && node.textParam != null && !node.textParam.isBlank()) {
                    SimpleChannelBus.write(level, node.textParam, in[0] >= 0.5 ? 1.0 : 0.0);
                }
            } else if (node.type == NodeType.DISPLAY_TITLE) {
                boolean hasIn = node.inlineConstA || connectedInputPins.contains(node.id + ":0");
                if (hasIn && in[0] >= 0.5 && node.textParam != null && !node.textParam.isBlank()) {
                    String raw = node.textParam.trim();
                    int sep = raw.indexOf('|');
                    String ch = sep >= 0 ? raw.substring(0, sep).trim() : raw;
                    String title = sep >= 0 ? raw.substring(sep + 1).trim() : raw;
                    if (!ch.isEmpty()) SimpleChannelBus.writeDisplayTitle(level, ch, title);
                }
            } else if (node.type == NodeType.DISPLAY_CLEAR) {
                boolean hasIn = node.inlineConstA || connectedInputPins.contains(node.id + ":0");
                if (hasIn && node.textParam != null && !node.textParam.isBlank()) {
                    SimpleChannelBus.writeDisplayClear(level, node.textParam, in[0] >= 0.5);
                }
            } else if (node.type == NodeType.CREATE_LINK_OUT) {
                int strength = 0;
                if (isTruthy(in[0])) {
                    strength = in[0] > 1.0 ? Math.min(15, (int) Math.round(in[0])) : 15;
                }
                activeCreateLinks.put(node.id, new CreateLinkSignal(
                        node.itemParamA == null ? "" : node.itemParamA,
                        node.itemParamB == null ? "" : node.itemParamB,
                        strength));
            }

            List<GraphWire> outgoing = wiresBySource.get(node.id);
            if (outgoing != null) {
                for (GraphWire wire : outgoing) {
                    double[] targetIn = nodeInputs.get(wire.toNodeId);
                    if (targetIn != null && wire.toPin >= 0 && wire.toPin < targetIn.length) {
                        double val = (wire.fromPin >= 0 && wire.fromPin < multiOut.length)
                                ? multiOut[wire.fromPin] : 0.0;
                        boolean targetUncomputed = !lastOutputs.containsKey(wire.toNodeId);
                        boolean changed = fullPass || prevMulti == null || targetUncomputed || Math.abs(targetIn[wire.toPin] - val) > EPS;
                        targetIn[wire.toPin] = val;
                        if (changed) {
                            dirty.add(wire.toNodeId);
                        }
                    }
                }
            }
        }

        int redstoneOut = 0;
        for (int sig : lastRedstoneByNode.values()) {
            if (sig > redstoneOut) {
                redstoneOut = sig;
            }
        }
        this.lastRedstoneOutput = redstoneOut;
        this.lastIncomingRedstone = incomingRedstone;
        this.lastTimingUnlocked = timingUnlocked;
        this.lastInjectedInputs.clear();
        this.lastInjectedInputs.putAll(injectedInputs);
        if (callDepth == 0 && (internalBus.containsKey("main.avail_budget") || internalBus.containsKey("主网_安全预算"))) {
            autoDispatchSubnets(level, graph, incomingRedstone, timingUnlocked, false);
        }
        this.initialized = true;
    }


    private static int resolveGfxColor(double raw) {
        int iv = (int) Math.round(raw);
        if (iv <= 0) return 0xFF55FF99;
        if (iv <= 15) {
            int[] ccPalette = {
                    0xFFF0F0F0, 0xFFF2B233, 0xFFE57FD8, 0xFF99B2F2,
                    0xFFDEDE6C, 0xFF7FCC19, 0xFFF2B2CC, 0xFF4C4C4C,
                    0xFF999999, 0xFF4C99B2, 0xFFB266E5, 0xFF3366CC,
                    0xFF7F664C, 0xFF57A64E, 0xFFCC4C4C, 0xFF191919
            };
            return ccPalette[iv & 15];
        }
        return 0xFF000000 | (iv & 0x00FFFFFF);
    }

    private double computeNode(Level level, GraphNode node, double[] in, int incomingRedstone) {
        return switch (node.type) {
            case CONSTANT -> node.paramA;
            case UI_BUTTON -> node.paramA > 0.5 ? 1.0 : 0.0;
            case TEXT_CONST -> {
                String txt = (node.textParam == null) ? "" : node.textParam;
                lastTextOutputs.put(node.id, txt);
                yield txt.isEmpty() ? 0.0 : 1.0;
            }
            case VAR_GET -> variables.getOrDefault(normalizeVarName(node.textParam), 0.0);
            case VAR_SET -> {
                variables.put(normalizeVarName(node.textParam), in[0]);
                yield in[0];
            }
            case REDSTONE_IN -> incomingRedstone;
            case REDSTONE_OUT -> in[0];
            case ITEM_PARAM, ITEM_TAG_PARAM -> (node.itemParamA != null && !node.itemParamA.isBlank()) ? 1.0 : 0.0;
            case STOCK_READ -> {
                if (node.itemParamA != null && !node.itemParamA.isBlank()) {
                    yield SimpleChannelBus.readStockItem(level, node.textParam, node.itemParamA);
                }
                yield lastChannelReads.getOrDefault(node.id, SimpleChannelBus.read(level, node.textParam));
            }
            case STOCK_ITEM_COUNT -> {
                String filter = resolveItemFilterForNode(currentEvalGraph, node);
                yield SimpleChannelBus.readStockItem(level, node.textParam, filter);
            }
            case CHANNEL_IN, NET_DEVICE_READ, TRAIN_STATUS -> lastChannelReads.getOrDefault(node.id, SimpleChannelBus.read(level, node.textParam));
            case DISPLAY_BAR -> Math.max(0.0, Math.min(100.0, (in[0] / (Math.abs(in[1]) > 1e-6 ? in[1] : 100.0)) * 100.0));
            case CHANNEL_OUT, SPEAKER_BROADCAST, SPEAKER_VOLUME, SPEAKER_TRACK, BEACON_CONTROL, DISPLAY_CONFIG, DISPLAY_WRITE, DISPLAY_STATUS, DISPLAY_TEXT, DISPLAY_TITLE, DISPLAY_THEME, DISPLAY_CLEAR, NET_DEVICE_ACTUATE, STOCK_REQUEST -> in[0];
            case CREATE_LINK_IN -> readCreateRedstoneLink(node.itemParamA, node.itemParamB);
            case CREATE_LINK_OUT -> isTruthy(in[0]) ? (in[0] > 1.0 ? Math.min(15.0, Math.round(in[0])) : 15.0) : 0.0;
            case ADD -> in[0] + in[1];
            case SUB -> in[0] - in[1];
            case MUL -> in[0] * in[1];
            case DIV -> Math.abs(in[1]) < 1e-6 ? 0.0 : in[0] / in[1];
            case ABS -> Math.abs(in[0]);
            case MIN -> Math.min(in[0], in[1]);
            case MAX -> Math.max(in[0], in[1]);
            case CLAMP -> {
                double lo = Math.min(node.paramA, node.paramB);
                double hi = Math.max(node.paramA, node.paramB);
                yield Math.max(lo, Math.min(hi, in[0]));
            }
            case ROUND -> Math.rint(in[0]);
            case MOD -> Math.abs(in[1]) < 1e-6 ? 0.0 : (in[0] % in[1]);
            case SIN -> Math.sin(Math.toRadians(in[0]));
            case AVG -> (in[0] + in[1]) * 0.5;
            case RANDOM -> {
                boolean hasMin = node.inlineConstA || connectedInputPins.contains(node.id + ":0");
                boolean hasMax = node.inlineConstB || connectedInputPins.contains(node.id + ":1");
                double lo = hasMin ? in[0] : 0.0;
                double hi = hasMax ? in[1] : 1.0;
                if (hi < lo) { double tmp = lo; lo = hi; hi = tmp; }
                yield (Math.abs(hi - lo) < 1e-9) ? lo : (lo + Math.random() * (hi - lo));
            }
            case SQRT -> Math.sqrt(Math.max(0.0, in[0]));
            case POW -> Math.pow(in[0], in[1]);
            case COS -> Math.cos(Math.toRadians(in[0]));
            case FLOOR -> Math.floor(in[0]);
            case CEIL -> Math.ceil(in[0]);
            case LERP -> {
                double t = Math.max(0.0, Math.min(1.0, in.length > 2 ? in[2] : 0.0));
                yield in[0] + (in[1] - in[0]) * t;
            }
            case SIGN -> in[0] > EPS ? 1.0 : (in[0] < -EPS ? -1.0 : 0.0);
            case IN_RANGE -> {
                double lo = Math.min(in[1], in.length > 2 ? in[2] : in[1]);
                double hi = Math.max(in[1], in.length > 2 ? in[2] : in[1]);
                yield (in[0] >= lo - EPS && in[0] <= hi + EPS) ? 1.0 : 0.0;
            }
            case MEM_HOLD -> {
                if (isTruthy(in[1])) {
                    yield memHoldState.getOrDefault(node.id, in[0]);
                }
                memHoldState.put(node.id, in[0]);
                yield in[0];
            }
            case DIFF -> {
                double prev = lastDiffInput.getOrDefault(node.id, in[0]);
                lastDiffInput.put(node.id, in[0]);
                yield in[0] - prev;
            }
            case NEGATE -> -in[0];
            case FRAC -> in[0] - Math.floor(in[0]);
            case TAN -> {
                double v = Math.tan(Math.toRadians(in[0]));
                yield Double.isFinite(v) ? v : 0.0;
            }
            case EXP -> {
                double v = Math.exp(Math.max(-50.0, Math.min(50.0, in[0])));
                yield Double.isFinite(v) ? v : 0.0;
            }
            case LOG -> in[0] > EPS ? Math.log(in[0]) : 0.0;
            case DEADZONE -> Math.abs(in[0]) < Math.abs(in[1]) ? 0.0 : in[0];
            case STEP -> in[0] >= in[1] - EPS ? 1.0 : 0.0;
            case WRAP -> {
                double lo = Math.min(in[1], in.length > 2 ? in[2] : in[1]);
                double hi = Math.max(in[1], in.length > 2 ? in[2] : in[1]);
                double span = hi - lo;
                if (span < EPS) yield lo;
                double m = (in[0] - lo) % span;
                if (m < 0) m += span;
                yield lo + m;
            }
            case EQ -> Math.abs(in[0] - in[1]) < EPS ? 1.0 : 0.0;
            case NEQ -> Math.abs(in[0] - in[1]) >= EPS ? 1.0 : 0.0;
            case GT -> in[0] > in[1] + EPS ? 1.0 : 0.0;
            case GTE -> in[0] >= in[1] - EPS ? 1.0 : 0.0;
            case LT -> in[0] < in[1] - EPS ? 1.0 : 0.0;
            case LTE -> in[0] <= in[1] + EPS ? 1.0 : 0.0;
            case XNOR -> (isLogicTruthy(in[0]) == isLogicTruthy(in[1])) ? 1.0 : 0.0;
            case IS_ZERO -> Math.abs(in[0]) < EPS ? 1.0 : 0.0;
            case RISING_EDGE -> {
                boolean cur = isTruthy(in[0]);
                boolean prev = risingPrev.getOrDefault(node.id, false);
                risingPrev.put(node.id, cur);
                yield (cur && !prev) ? 1.0 : 0.0;
            }
            case FALLING_EDGE -> {
                boolean cur = isTruthy(in[0]);
                boolean prev = fallingPrev.getOrDefault(node.id, false);
                fallingPrev.put(node.id, cur);
                yield (!cur && prev) ? 1.0 : 0.0;
            }
            case TOGGLE -> {
                boolean trig = isTruthy(in[0]);
                boolean reset = in.length > 1 && isTruthy(in[1]);
                boolean prev = togglePrev.getOrDefault(node.id, false);
                boolean st = toggleState.getOrDefault(node.id, false);
                if (reset) {
                    st = false;
                } else if (trig && !prev) {
                    st = !st;
                }
                togglePrev.put(node.id, trig);
                toggleState.put(node.id, st);
                yield st ? 1.0 : 0.0;
            }
            case INTEGRATOR -> {
                if (in.length > 1 && isTruthy(in[1])) {
                    integratorState.put(node.id, 0.0);
                    yield 0.0;
                }
                double acc = integratorState.getOrDefault(node.id, 0.0) + in[0];
                integratorState.put(node.id, acc);
                yield acc;
            }
            case NAND -> !(isLogicTruthy(in[0]) && isLogicTruthy(in[1])) ? 1.0 : 0.0;
            case NOR -> !(isLogicTruthy(in[0]) || isLogicTruthy(in[1])) ? 1.0 : 0.0;
            case MAP -> {
                int mode = Math.floorMod((int) Math.round(node.paramA), 3);
                yield switch (mode) {
                    case 0 -> (in[0] / 15.0) * 100.0;
                    case 1 -> (in[0] / 100.0) * 15.0;
                    default -> (isTruthy(in[0]) ? 15.0 : 0.0);
                };
            }
            case COMPARE -> {
                int mode = Math.floorMod((int) Math.round(node.paramA), 5);
                boolean res = switch (mode) {
                    case 0 -> in[0] > in[1];
                    case 1 -> in[0] >= in[1];
                    case 2 -> in[0] < in[1];
                    case 3 -> in[0] <= in[1];
                    default -> Math.abs(in[0] - in[1]) < 1e-4;
                };
                yield res ? 1.0 : 0.0;
            }
            case AND -> (isLogicTruthy(in[0]) && isLogicTruthy(in[1])) ? 1.0 : 0.0;
            case OR -> (isLogicTruthy(in[0]) || isLogicTruthy(in[1])) ? 1.0 : 0.0;
            case XOR -> (isLogicTruthy(in[0]) ^ isLogicTruthy(in[1])) ? 1.0 : 0.0;
            case NOT -> isLogicTruthy(in[0]) ? 0.0 : 1.0;
            case SWITCH -> isLogicTruthy(in[0]) ? in[1] : in[2];
            case HYSTERESIS -> {
                double lo = Math.min(node.paramA, node.paramB);
                double hi = Math.max(node.paramA, node.paramB);
                boolean cur = hystStates.getOrDefault(node.id, false);
                if (in[0] >= hi) {
                    cur = true;
                } else if (in[0] <= lo) {
                    cur = false;
                }
                hystStates.put(node.id, cur);
                yield cur ? 1.0 : 0.0;
            }
            case DELAY -> {
                int steps = Math.max(1, Math.min(200, (int) Math.round(node.paramA)));
                Deque<Double> buf = delayBuffers.computeIfAbsent(node.id, k -> new ArrayDeque<>());
                buf.addLast(in[0]);
                if (buf.size() > steps) {
                    yield buf.removeFirst();
                }
                yield 0.0;
            }
            case LATCH -> {
                boolean set = isTruthy(in[0]);
                boolean reset = isTruthy(in[1]);
                boolean current = latchStates.getOrDefault(node.id, false);
                if (reset) {
                    current = false;
                } else if (set) {
                    current = true;
                }
                latchStates.put(node.id, current);
                yield current ? 1.0 : 0.0;
            }
            case PULSE -> {
                boolean trigger = isTruthy(in[0]);
                boolean prev = pulsePrevInputs.getOrDefault(node.id, false);
                pulsePrevInputs.put(node.id, trigger);
                int remaining = pulseCounters.getOrDefault(node.id, 0);
                if (trigger && !prev) {
                    remaining = Math.max(1, Math.min(200, (int) Math.round(node.paramA)));
                }
                if (remaining > 0) {
                    pulseCounters.put(node.id, remaining - 1);
                    yield 1.0;
                }
                yield 0.0;
            }
            case COUNTER -> {
                boolean inc = isTruthy(in[0]);
                boolean reset = isTruthy(in[1]);
                boolean prev = counterPrevInputs.getOrDefault(node.id, false);
                counterPrevInputs.put(node.id, inc);
                int count = counters.getOrDefault(node.id, 0);
                if (reset) {
                    count = 0;
                } else if (inc && !prev) {
                    count++;
                }
                counters.put(node.id, count);
                yield count;
            }
            case CLOCK -> {
                if (!isTruthy(in[0])) {
                    yield 0.0;
                }
                int period = Math.max(2, Math.min(200, (int) Math.round(node.paramA)));
                int t = clockTimers.getOrDefault(node.id, 0) + 1;
                if (t >= period) {
                    t = 0;
                }
                clockTimers.put(node.id, t);
                yield t < (period / 2) ? 1.0 : 0.0;
            }
            case SMOOTH -> {
                double alpha = Math.max(0.05, Math.min(1.0, node.paramA));
                double prev = smoothStates.getOrDefault(node.id, in[0]);
                double next = prev + alpha * (in[0] - prev);
                smoothStates.put(node.id, next);
                yield next;
            }
            case EDGE_DETECT -> {
                boolean cur = isTruthy(in[0]);
                boolean prev = edgePrevInputs.getOrDefault(node.id, false);
                edgePrevInputs.put(node.id, cur);
                yield (cur && !prev) ? 1.0 : 0.0;
            }
            case PID -> {
                double kp = (Math.abs(node.paramA) < 1e-6) ? 0.5 : node.paramA;
                double ki = (Math.abs(node.paramB) < 1e-6) ? 0.02 : node.paramB;
                double error = in[0] - in[1];
                double integral = Math.max(-500.0, Math.min(500.0, pidIntegrals.getOrDefault(node.id, 0.0) + error));
                double prevErr = pidPrevErrors.getOrDefault(node.id, error);
                double derivative = error - prevErr;
                pidIntegrals.put(node.id, integral);
                pidPrevErrors.put(node.id, error);
                yield error * kp + integral * ki + derivative * (kp * 0.25);
            }
            case PROBE, OUTPUT_DISPLAY -> in.length > 0 ? in[0] : 0.0;
            case SUB_INPUT -> currentInjectedInputs.getOrDefault((((long) node.id) << 32), 0.0);
            case SUB_OUTPUT -> in[0];
            case LIST_CREATE -> {
                List<String> list = new ArrayList<>();
                boolean anyConnected = false;
                for (int pIdx = 0; pIdx < 3; pIdx++) {
                    if (isInputPinConnected(node.id, pIdx)) {
                        anyConnected = true;
                        list.add(resolveTextForPin(node, pIdx, in[pIdx]));
                    }
                }
                if (!anyConnected && node.textParam != null && !node.textParam.isBlank()) {
                    for (String part : node.textParam.split(",")) {
                        list.add(part.trim());
                    }
                }
                lastListOutputs.put(node.id, list);
                lastTextOutputs.put(node.id, String.join(",", list));
                yield list.size();
            }
            case LIST_APPEND -> {
                List<String> list = new ArrayList<>(resolveListForPin(node, 0, in[0]));
                String elem = isInputPinConnected(node.id, 1)
                        ? resolveTextForPin(node, 1, in[1])
                        : (node.textParam == null ? "" : node.textParam.trim());
                if (!elem.isEmpty()) list.add(elem);
                lastListOutputs.put(node.id, list);
                lastTextOutputs.put(node.id, String.join(",", list));
                yield list.size();
            }
            case LIST_GET -> {
                List<String> list = resolveListForPin(node, 0, in[0]);
                int idx = isInputPinConnected(node.id, 1) ? (int) Math.floor(in[1]) : (int) Math.floor(node.paramA);
                if (idx >= 0 && idx < list.size()) {
                    String item = list.get(idx);
                    lastTextOutputs.put(node.id, item);
                    try {
                        yield Double.parseDouble(item);
                    } catch (NumberFormatException ignored) {
                        yield item.isEmpty() ? 0.0 : 1.0;
                    }
                }
                lastTextOutputs.put(node.id, "");
                yield 0.0;
            }
            case LIST_LENGTH -> {
                List<String> list = resolveListForPin(node, 0, in[0]);
                yield list.size();
            }
            case LIST_SLICE -> {
                List<String> list = resolveListForPin(node, 0, in[0]);
                int start = isInputPinConnected(node.id, 1) ? (int) Math.floor(in[1]) : (int) Math.floor(node.paramA);
                int end = isInputPinConnected(node.id, 2) ? (int) Math.floor(in[2]) : (int) Math.floor(node.paramB);
                start = Math.max(0, Math.min(list.size(), start));
                if (end <= 0 || end > list.size()) end = list.size();
                List<String> sliced = (start < end) ? new ArrayList<>(list.subList(start, end)) : new ArrayList<>();
                lastListOutputs.put(node.id, sliced);
                lastTextOutputs.put(node.id, String.join(",", sliced));
                yield sliced.size();
            }
            case LIST_JOIN -> {
                List<String> list = resolveListForPin(node, 0, in[0]);
                String sep = (node.textParam == null || node.textParam.isEmpty()) ? "," : node.textParam;
                String joined = String.join(sep, list);
                lastTextOutputs.put(node.id, joined);
                yield joined.length();
            }
            case STR_COMPARE -> {
                String a = resolveTextForPin(node, 0, in[0]);
                String b = isInputPinConnected(node.id, 1) ? resolveTextForPin(node, 1, in[1]) : (node.textParam == null ? "" : node.textParam);
                String mode = (node.textParam == null || node.textParam.isBlank()) ? "eq" : node.textParam.trim().toLowerCase();
                boolean matched = switch (mode) {
                    case "neq", "!=" -> !a.equals(b);
                    case "contains" -> a.contains(b);
                    case "starts" -> a.startsWith(b);
                    case "ends" -> a.endsWith(b);
                    default -> a.equals(b);
                };
                yield matched ? 1.0 : 0.0;
            }
            case STR_CONTAINS -> {
                String text = resolveTextForPin(node, 0, in[0]);
                String kw = isInputPinConnected(node.id, 1) ? resolveTextForPin(node, 1, in[1]) : (node.textParam == null ? "" : node.textParam);
                yield (!kw.isEmpty() && text.contains(kw)) ? 1.0 : 0.0;
            }
            case STR_SPLIT -> {
                String text = resolveTextForPin(node, 0, in[0]);
                String sep = (node.textParam == null || node.textParam.isEmpty()) ? "," : node.textParam;
                List<String> parts = new ArrayList<>();
                if (!text.isEmpty()) {
                    for (String part : text.split(java.util.regex.Pattern.quote(sep))) {
                        parts.add(part.trim());
                    }
                }
                lastListOutputs.put(node.id, parts);
                lastTextOutputs.put(node.id, text);
                yield parts.size();
            }
            case STR_LENGTH -> {
                String text = resolveTextForPin(node, 0, in[0]);
                yield text.length();
            }
            case CHAT_READ -> {
                String ch = (node.textParam == null || node.textParam.isBlank()) ? "chat_msg" : node.textParam.trim();
                String msg = SimpleChannelBus.readText(level, ch);
                lastTextOutputs.put(node.id, msg == null ? "" : msg);
                yield (msg == null || msg.isEmpty()) ? 0.0 : msg.length();
            }
            case FILE_BUS_SEND -> {
                String key = (node.textParam == null || node.textParam.isBlank()) ? "bus_1" : node.textParam.trim();
                internalBus.put(key, in[0]);
                yield in[0];
            }
            case FILE_BUS_RECV -> {
                String key = (node.textParam == null || node.textParam.isBlank()) ? "bus_1" : node.textParam.trim();
                yield internalBus.getOrDefault(key, 0.0);
            }
            case MOUNT_POSE -> {
                if (node.textParam != null && !node.textParam.isBlank() && in.length > 1 && in[1] > 0.5) {
                    SimpleChannelBus.write(level, node.textParam.trim() + ".pose", in[0]);
                }
                yield 0.0;
            }
            case MOUNT_ANGLE -> {
                if (node.textParam != null && !node.textParam.isBlank()) {
                    String base = node.textParam.trim();
                    if (isInputPinConnected(node.id, 0)) SimpleChannelBus.write(level, base + ".yaw", in[0]);
                    if (isInputPinConnected(node.id, 1)) SimpleChannelBus.write(level, base + ".pitch", in[1]);
                }
                yield 0.0;
            }
            case FILE_CALL, FILE_INPUT, FILE_OUTPUT, SUBGRAPH, BUS_HUB, GROUP_DEVICE_READ, GROUP_DEVICE_ACTUATE, GFX_PIXEL, GFX_RECT, GFX_LINE, GFX_TEXT, GFX_IMAGE, AUDIO_PLAY_IMPORT -> 0.0;
            case AUDIO_VOICE_CASSIE -> (in.length > 0 && in[0] >= 0.5) ? 1.0 : 0.0;
        };
    }

    
    private String resolveItemFilterForNode(NodeGraph graph, GraphNode targetNode) {
        if (targetNode == null) {
            return "";
        }
        if (graph != null) {
            // 优先从 pin 0 连接的 ITEM_PARAM / ITEM_TAG_PARAM 源节点读取物品/标签参数
            for (GraphWire w : graph.getWires()) {
                if (w.toNodeId == targetNode.id && w.toPin == 0) {
                    GraphNode src = graph.getNode(w.fromNodeId);
                if (src != null && (src.type == NodeType.ITEM_PARAM || src.type == NodeType.ITEM_TAG_PARAM)
                        && src.itemParamA != null && !src.itemParamA.isBlank()) {
                    return src.type == NodeType.ITEM_TAG_PARAM && !src.itemParamA.startsWith("#")
                            ? "#" + src.itemParamA.trim()
                            : src.itemParamA.trim();
                    }
                }
            }
        }
        return targetNode.itemParamA == null ? "" : targetNode.itemParamA.trim();
    }

    private static double readCreateRedstoneLink(String itemA, String itemB) {
        try {
            Item a = (itemA == null || itemA.isBlank()) ? null : ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(itemA));
            Item b = (itemB == null || itemB.isBlank()) ? null : ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(itemB));
            ItemStack stA = a == null ? ItemStack.EMPTY : new ItemStack(a);
            ItemStack stB = b == null ? ItemStack.EMPTY : new ItemStack(b);
            RedstoneLinkNetworkHandler.Frequency fA = RedstoneLinkNetworkHandler.Frequency.of(stA);
            RedstoneLinkNetworkHandler.Frequency fB = RedstoneLinkNetworkHandler.Frequency.of(stB);
            return Create.REDSTONE_LINK_NETWORK_HANDLER.hasAnyLoadedPower(Couple.create(fA, fB)) ? 15.0 : 0.0;
        } catch (Throwable ignored) {
            return 0.0;
        }
    }

    private static String normalizeVarName(String name) {
        return (name == null || name.isBlank()) ? "变量1" : name.trim();
    }

    private static boolean isTruthy(double v) {
        return Math.abs(v) > 1e-4;
    }

    private static boolean isLogicTruthy(double v) {
        int mode = Config.SPEC.isLoaded() ? Config.EDITOR_LOGIC_MATH_MODE.get() : 0;
        if (mode == 2) {
            return Math.abs(v - 1.0) < 1e-4;
        }
        return Math.abs(v) > 1e-4;
    }

    public CompoundTag serializeLiveMultiOutputs() {
        CompoundTag tag = new CompoundTag();
        for (Map.Entry<Integer, double[]> entry : lastMultiOutputs.entrySet()) {
            double[] arr = entry.getValue();
            if (arr != null && arr.length > 1) {
                CompoundTag sub = new CompoundTag();
                sub.putInt("Len", arr.length);
                for (int i = 0; i < arr.length; i++) {
                    sub.putDouble("V" + i, arr[i]);
                }
                tag.put(Integer.toString(entry.getKey()), sub);
            }
        }
        return tag;
    }

    public static Map<Integer, double[]> deserializeLiveMultiOutputs(CompoundTag tag) {
        Map<Integer, double[]> map = new HashMap<>();
        if (tag == null) return map;
        for (String key : tag.getAllKeys()) {
            try {
                int id = Integer.parseInt(key);
                CompoundTag sub = tag.getCompound(key);
                int len = Math.max(0, Math.min(32, sub.getInt("Len")));
                double[] arr = new double[len];
                for (int i = 0; i < len; i++) {
                    arr[i] = sub.getDouble("V" + i);
                }
                map.put(id, arr);
            } catch (NumberFormatException ignored) {
            }
        }
        return map;
    }

    public CompoundTag serializeLiveValues() {
        CompoundTag tag = new CompoundTag();
        for (Map.Entry<Integer, Double> entry : lastOutputs.entrySet()) {
            tag.putDouble(Integer.toString(entry.getKey()), entry.getValue());
        }
        return tag;
    }

    public static Map<Integer, Double> deserializeLiveValues(CompoundTag tag) {
        Map<Integer, Double> map = new HashMap<>();
        if (tag == null) {
            return map;
        }
        for (String key : tag.getAllKeys()) {
            try {
                map.put(Integer.parseInt(key), tag.getDouble(key));
            } catch (NumberFormatException ignored) {
            }
        }
        return map;
    }

    public CompoundTag serializeLiveVariables() {
        CompoundTag tag = new CompoundTag();
        for (Map.Entry<String, Double> entry : variables.entrySet()) {
            tag.putDouble(entry.getKey(), entry.getValue());
        }
        return tag;
    }

    public static Map<String, Double> deserializeLiveVariables(CompoundTag tag) {
        Map<String, Double> map = new HashMap<>();
        if (tag == null) {
            return map;
        }
        for (String key : tag.getAllKeys()) {
            map.put(key, tag.getDouble(key));
        }
        return map;
    }

    private String resolveTextForPin(GraphNode targetNode, int pin, double fallbackNum) {
        if (currentEvalGraph != null) {
            for (GraphWire w : currentEvalGraph.getWires()) {
                if (!w.disconnected && w.toNodeId == targetNode.id && w.toPin == pin) {
                    String t = lastTextOutputs.get(w.fromNodeId);
                    if (t != null) return t;
                    GraphNode src = currentEvalGraph.getNode(w.fromNodeId);
                    if (src != null && src.textParam != null && !src.textParam.isEmpty()
                            && (src.type == NodeType.CONSTANT || src.type == NodeType.CHAT_READ)) {
                        return src.textParam;
                    }
                }
            }
        }
        return Double.toString(fallbackNum);
    }

    private List<String> resolveListForPin(GraphNode targetNode, int pin, double fallbackNum) {
        if (currentEvalGraph != null) {
            for (GraphWire w : currentEvalGraph.getWires()) {
                if (!w.disconnected && w.toNodeId == targetNode.id && w.toPin == pin) {
                    List<String> l = lastListOutputs.get(w.fromNodeId);
                    if (l != null) return l;
                    String t = lastTextOutputs.get(w.fromNodeId);
                    if (t != null && !t.isEmpty()) {
                        List<String> out = new ArrayList<>();
                        for (String part : t.split(",")) out.add(part.trim());
                        return out;
                    }
                }
            }
        }
        return Collections.emptyList();
    }

    private double[] evaluateFileCall(GraphNode node, double[] in, Level level, int incomingRedstone, boolean timingUnlocked) {
        if (callDepth >= 8 || currentEvalGraph == null || node.textParam == null || node.textParam.isBlank()) {
            return new double[]{0.0, 0.0, 0.0};
        }
        ProjectFileTree tree = this.rootProjectTree != null ? this.rootProjectTree : currentEvalGraph.getProjectTree();
        if (tree == null) {
            return new double[]{0.0, 0.0, 0.0};
        }
        ProjectFileTree.Entry target = tree.findFileByName(node.textParam);
        if (target == null || target.graphNbt == null || target.graphNbt.isEmpty()) {
            return new double[]{0.0, 0.0, 0.0};
        }
        NodeGraph sub = NodeGraph.fromNbt(target.graphNbt);
        String callKey = target.id + "#" + node.id;
        GraphEvaluator subEval = fileCallEvaluators.computeIfAbsent(callKey, k -> new GraphEvaluator());
        subEval.callDepth = this.callDepth + 1;
        subEval.rootProjectTree = tree;
        int nbtHash = target.graphNbt.hashCode();
        Integer prevHash = fileCallNbtHash.get(callKey);
        if (prevHash == null || prevHash != nbtHash || !subEval.initialized) {
            subEval.recompile(sub);
            fileCallNbtHash.put(callKey, nbtHash);
        }
        subEval.variables.putAll(this.variables);
        subEval.internalBus.putAll(this.internalBus);
        subEval.fileCallArgs = new double[]{
                in.length > 0 ? in[0] : 0.0,
                in.length > 1 ? in[1] : 0.0,
                in.length > 2 ? in[2] : 0.0,
                in.length > 3 ? in[3] : 0.0
        };
        subEval.fileCallResults = new double[]{0.0, 0.0, 0.0};
        subEval.evaluate(level, sub, incomingRedstone, timingUnlocked);
        this.variables.putAll(subEval.variables);
        this.internalBus.putAll(subEval.internalBus);
        return new double[]{subEval.fileCallResults[0], subEval.fileCallResults[1], subEval.fileCallResults[2]};
    }

    /**
     * 当主网通过内部总线发布 "main.avail_budget" 时，自动发现项目树中 subnets 目录（或以「子网」/「net_」命名）的全部子网文件，
     * 按「有顺序 > 无顺序、冲突自动顺延」规则排序并依次传递剩余应力预算执行。
     * 玩家只需克隆任意子网文件并在子网内配置参数即可自动接入调度，无需修改主网调度文件。
     */
    private static boolean isRealSubnetEntry(ProjectFileTree.Entry e, Set<String> subnetFolderIds) {
        if (e == null || e.folder || e.name == null) return false;
        String lower = e.name.toLowerCase(java.util.Locale.ROOT);
        if (e.name.contains("排序") || lower.contains("sort")) return false;
        if (subnetFolderIds.contains(e.parentId)) return true;
        return e.name.matches("^子网\\d+.*") || lower.matches("^net_?\\d+.*");
    }

    /**
     * 当玩家在编辑器中切到某个子网标签页（含 file_input）查看或调试时，
     * 自动在后台继续运行项目中的主网调度文件（发布 main.avail_budget），并把当前激活子网纳入调度，
     * 同时将该子网的实时节点输出回填到主评估器，防止切到子网页后预算/总开关归零导致转速变 0。
     */
    private boolean tryEvaluateAsActiveSubnet(Level level, NodeGraph graph, int incomingRedstone, boolean timingUnlocked) {
        if (graph == null) return false;
        boolean hasFileInput = false;
        boolean sendsMainBudget = false;
        for (GraphNode n : graph.getNodes()) {
            if (n.type == NodeType.FILE_INPUT) hasFileInput = true;
            if (n.type == NodeType.FILE_BUS_SEND && ("main.avail_budget".equals(n.textParam) || "主网_安全预算".equals(n.textParam))) sendsMainBudget = true;
        }
        if (!hasFileInput || sendsMainBudget) return false;

        ProjectFileTree tree = graph.getProjectTree();
        if (tree == null) return false;
        String activeId = tree.getActiveFileId();

        ProjectFileTree.Entry mainEntry = null;
        NodeGraph mainGraph = null;
        for (ProjectFileTree.Entry e : tree.getEntries()) {
            if (e == null || e.folder || e.id.equals(activeId)) continue;
            if (e.graphNbt == null || e.graphNbt.isEmpty()) continue;
            NodeGraph parsed = NodeGraph.fromNbt(e.graphNbt);
            for (GraphNode n : parsed.getNodes()) {
                if (n.type == NodeType.FILE_BUS_SEND && ("main.avail_budget".equals(n.textParam) || "主网_安全预算".equals(n.textParam))) {
                    mainEntry = e;
                    mainGraph = parsed;
                    break;
                }
            }
            if (mainEntry != null) break;
        }
        if (mainEntry == null || mainGraph == null) return false;

        // 1. 后台运行主网调度文件，保持 main.avail_budget 与 main.master_enable 实时刷新
        String mainKey = "auto_main_" + mainEntry.id;
        GraphEvaluator mainEval = fileCallEvaluators.computeIfAbsent(mainKey, k -> new GraphEvaluator());
        mainEval.callDepth = 1;
        mainEval.rootProjectTree = tree;
        int mainHash = mainEntry.graphNbt.hashCode();
        Integer prevMainHash = fileCallNbtHash.get(mainKey);
        if (prevMainHash == null || prevMainHash != mainHash || !mainEval.initialized) {
            mainEval.recompile(mainGraph);
            fileCallNbtHash.put(mainKey, mainHash);
        }
        for (Map.Entry<String, Double> ve : mainGraph.getDeclaredVariables().entrySet()) {
            mainEval.variables.putIfAbsent(ve.getKey(), ve.getValue());
        }
        mainEval.evaluate(level, mainGraph, incomingRedstone, timingUnlocked);
        this.variables.putAll(mainEval.variables);
        this.internalBus.putAll(mainEval.internalBus);

        // 2. 连同当前正在查看的子网标签页一起按顺位调度，并将当前子网的实时值回显到编辑器
        autoDispatchSubnets(level, graph, incomingRedstone, timingUnlocked, true);
        this.lastIncomingRedstone = incomingRedstone;
        this.lastTimingUnlocked = timingUnlocked;
        this.initialized = true;
        return true;
    }

    private void autoDispatchSubnets(Level level, NodeGraph graph, int incomingRedstone, boolean timingUnlocked, boolean includeActive) {
        ProjectFileTree tree = this.rootProjectTree != null ? this.rootProjectTree : graph.getProjectTree();
        if (tree == null) return;
        String activeId = tree.getActiveFileId();
        Set<String> subnetFolderIds = new HashSet<>();
        for (ProjectFileTree.Entry e : tree.getEntries()) {
            if (e != null && e.folder && ("subnets".equalsIgnoreCase(e.name) || e.name.contains("子网"))) {
                subnetFolderIds.add(e.id);
            }
        }

        class SubnetCtx {
            final ProjectFileTree.Entry entry;
            final int index;
            final String prefix;
            final NodeGraph parsed;
            final boolean isActive;
            boolean enabled;
            boolean allowShutdown;
            boolean hasDir;
            double minRpm;
            double targetRpm;
            double effPrio;
            double meteredSu;
            double k;
            double prevRpm;
            boolean clutchTripped;
            boolean activeAfterShed;
            double assignedRpm;
            double assignedBudget;
            int finalOrder;

            SubnetCtx(ProjectFileTree.Entry e, int index, String prefix, NodeGraph parsed, boolean isActive) {
                this.entry = e;
                this.index = index;
                this.prefix = prefix;
                this.parsed = parsed;
                this.isActive = isActive;
            }
        }

        List<SubnetCtx> items = new ArrayList<>();
        int fallbackIdx = 1;
        for (ProjectFileTree.Entry e : tree.getEntries()) {
            if (e == null || e.folder) continue;
            boolean isActive = e.id.equals(activeId);
            if (isActive && !includeActive) continue;
            if (!isRealSubnetEntry(e, subnetFolderIds)) continue;
            NodeGraph sub;
            if (isActive) {
                sub = graph;
            } else {
                if (e.graphNbt == null || e.graphNbt.isEmpty()) continue;
                sub = NodeGraph.fromNbt(e.graphNbt);
            }
            int idx = fallbackIdx++;
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)").matcher(e.name);
            if (m.find()) {
                try { idx = Integer.parseInt(m.group(1)); } catch (NumberFormatException ignored) {}
            }
            String prefix = "net" + idx;
            SubnetCtx ctx = new SubnetCtx(e, idx, prefix, sub, isActive);

            // 读取子网参数（优先读取画布上玩家可直接点击修改的「常数 -> 写入变量」节点，再回退到声明变量）
            Map<String, Double> decl = sub.getDeclaredVariables();
            double vEn = readSubParam(sub, decl, prefix, "启用", 1.0);
            double vUseSw = readSubParam(sub, decl, prefix, "使用控制台开关", 0.0);
            double vTgt = readSubParam(sub, decl, prefix, "目标转速", 256.0);
            double vMin = readSubParam(sub, decl, prefix, "最小转速", 16.0);
            double vPrio = readSubParam(sub, decl, prefix, "优先级", readSubParam(sub, decl, prefix, "默认顺序", 0.0));
            double vShut = readSubParam(sub, decl, prefix, "可关闭", 1.0);
            double vHasDir = readSubParam(sub, decl, prefix, "有单向表", e.name.contains("无单向") ? 0.0 : 1.0);

            String cnPre = "子网" + idx;
            double chEn = readChannelPair(level, cnPre + "_开关", prefix + ".enable");
            boolean hasChTgt = hasChannelPair(level, cnPre + "_目标转速", prefix + ".target_rpm");
            double chTgt = readChannelPair(level, cnPre + "_目标转速", prefix + ".target_rpm");
            boolean hasChMin = hasChannelPair(level, cnPre + "_最小转速", prefix + ".min_rpm");
            double chMin = readChannelPair(level, cnPre + "_最小转速", prefix + ".min_rpm");
            double chDynPrio = readChannelPair(level, cnPre + "_动态优先级", prefix + ".dyn_priority");
            double chMainOv = SimpleChannelBus.read(level, "main." + prefix + "_order");

            double rawTgt = hasChTgt ? chTgt : vTgt;
            boolean explicitZeroStop = hasChTgt && rawTgt < 0.5;
            ctx.enabled = !explicitZeroStop && ((vUseSw >= 0.5 ? chEn : vEn) >= 0.5);
            ctx.allowShutdown = vShut >= 0.5;
            ctx.hasDir = vHasDir >= 0.5;
            double effMin = hasChMin ? chMin : vMin;
            ctx.minRpm = ctx.enabled ? Math.max(0.0, Math.min(256.0, effMin)) : 0.0;
            ctx.targetRpm = ctx.enabled ? Math.max(ctx.minRpm, Math.max(0.0, Math.min(256.0, rawTgt))) : 0.0;
            double basePrio = chMainOv > 0.5 ? chMainOv : vPrio;
            ctx.effPrio = basePrio + chDynPrio;
            ctx.clutchTripped = readChannelPair(level, cnPre + "_离合器", prefix + ".clutch_tripped") >= 0.5;
            ctx.meteredSu = ctx.hasDir ? Math.max(0.0, readChannelPair(level, cnPre + "_单向表", prefix + ".stress_used")) : 0.0;
            ctx.prevRpm = this.variables.getOrDefault("_sub_rpm_" + idx, 0.0);
            ctx.k = Math.max(0.05, this.variables.getOrDefault("_sub_k_" + idx, 16.0));
            items.add(ctx);
        }
        if (items.isEmpty()) return;

        // 1. 估算并记忆每路负载系数 k (SU/RPM)：有单向表直读，无单向表按全网差值反推
        double totalUsed = readBusPair("主网_总已用", "main.total_used", readChannelPair(level, "主应力表_已用", "src_total.used"));
        boolean mainOver = readBusPair("主网_过载", "main.overstressed", readChannelPair(level, "主应力表_过载", "src_total.overstressed")) >= 0.5;
        double baseSu = Math.max(0.0, this.variables.getOrDefault("主干固定负载SU", 0.0));
        double meteredSum = 0.0;
        double unmeteredWeightSum = 0.0;
        for (SubnetCtx c : items) {
            if (c.hasDir) meteredSum += c.meteredSu;
            else if (c.enabled) unmeteredWeightSum += Math.max(1.0, Math.max(c.prevRpm, 1.0) * c.k);
        }
        double unmeteredTotal = Math.max(0.0, totalUsed - meteredSum - baseSu);
        this.internalBus.put("main.unmetered_su", unmeteredTotal);

        for (SubnetCtx c : items) {
            double unmeteredShare = 0.0;
            if (!c.hasDir && c.enabled && unmeteredWeightSum > 1e-6) {
                double w = Math.max(1.0, Math.max(c.prevRpm, 1.0) * c.k);
                unmeteredShare = unmeteredTotal * (w / unmeteredWeightSum);
            }
            double s = c.hasDir ? c.meteredSu : unmeteredShare;
            boolean freeze = mainOver || c.clutchTripped;
            if (c.prevRpm >= 1.0 && s > 0.05) {
                double kMeas = s / c.prevRpm;
                if (kMeas >= c.k) {
                    // 负载上升：即使在过载瞬间也立即吸收真实峰值，确保迅速降速
                    c.k = kMeas;
                } else if (!freeze) {
                    // 正常运行时缓慢衰减，防止间歇机器抽搐
                    c.k = c.k * 0.95 + kMeas * 0.05;
                }
            } else if (freeze && c.prevRpm >= 1.0 && s <= 0.05) {
                // 过载停转导致读数归零时自动 1.15x 保守退避，迫使降速脱困
                c.k = Math.min(4096.0, c.k * 1.15);
            }
            c.k = Math.max(0.05, c.k);
            this.variables.put("_sub_k_" + c.index, c.k);
        }

        // 2. 按有效优先级从高到低排序（同优先级按子网编号顺延）
        items.sort((a, b) -> {
            int cmp = Double.compare(b.effPrio, a.effPrio);
            if (cmp != 0) return cmp;
            return Integer.compare(a.index, b.index);
        });
        for (int i = 0; i < items.size(); i++) {
            items.get(i).finalOrder = i + 1;
        }

        double safeBudget = Math.max(0.0, readBusPair("主网_安全预算", "main.avail_budget", 0.0));
        double masterEn = readBusPair("主网_总开关", "main.master_enable", 1.0);
        boolean masterOn = masterEn >= 0.5;

        // 3. 阶段 1：保底 min_rpm；若总保底超出安全预算，按优先级由低到高对「可关闭=1」子网停机
        double totalMinNeed = 0.0;
        for (SubnetCtx c : items) {
            c.activeAfterShed = masterOn && c.enabled;
            if (c.activeAfterShed) totalMinNeed += c.minRpm * c.k;
        }
        boolean anyShed = false;
        if (totalMinNeed > safeBudget + 1e-4) {
            for (int i = items.size() - 1; i >= 0 && totalMinNeed > safeBudget + 1e-4; i--) {
                SubnetCtx c = items.get(i);
                if (c.activeAfterShed && c.allowShutdown) {
                    c.activeAfterShed = false;
                    anyShed = true;
                    totalMinNeed -= c.minRpm * c.k;
                }
            }
        }
        SimpleChannelBus.write(level, "主网_切负荷警报", anyShed ? 1.0 : 0.0);

        double surplus = Math.max(0.0, safeBudget - totalMinNeed);
        for (SubnetCtx c : items) {
            c.assignedRpm = c.activeAfterShed ? c.minRpm : 0.0;
        }

        // 4. 阶段 2：按有效优先级分组注水分配余量
        //    - 未设优先级(全相同) -> 全部在同一组，同步提升，先达 target_rpm 即止，余量继续分给未达标路，全达标不分
        //    - 有明确静态/动态优先级 -> 高优先级组先拿满 target_rpm，余量再交给下一优先级组
        int pos = 0;
        while (pos < items.size() && surplus > 1e-4) {
            double tierPrio = items.get(pos).effPrio;
            List<SubnetCtx> tier = new ArrayList<>();
            while (pos < items.size() && Math.abs(items.get(pos).effPrio - tierPrio) < 0.01) {
                SubnetCtx c = items.get(pos++);
                if (c.activeAfterShed && c.targetRpm > c.assignedRpm + 1e-4) {
                    tier.add(c);
                }
            }
            // 同优先级组内精确多轮注水（同步提速，达标即停，余量续分）
            for (int pass = 0; pass < tier.size() && surplus > 1e-4; pass++) {
                double sumK = 0.0;
                for (SubnetCtx c : tier) {
                    if (c.targetRpm - c.assignedRpm > 1e-4) sumK += c.k;
                }
                if (sumK <= 1e-6) break;
                double delta = surplus / sumK;
                double spent = 0.0;
                for (SubnetCtx c : tier) {
                    double remH = c.targetRpm - c.assignedRpm;
                    if (remH <= 1e-4) continue;
                    double add = Math.min(remH, delta);
                    c.assignedRpm += add;
                    spent += add * c.k;
                }
                surplus = Math.max(0.0, surplus - spent);
            }
        }

        // 5. 计算每路精确配额并真正调用执行每个子网文件
        for (SubnetCtx c : items) {
            double flooredRpm = c.activeAfterShed ? Math.floor(Math.max(0.0, Math.min(256.0, c.assignedRpm))) : 0.0;
            c.assignedBudget = flooredRpm * c.k;
            this.variables.put("_sub_rpm_" + c.index, flooredRpm);

            String callKey = "auto_sub_" + c.entry.id;
            GraphEvaluator subEval = fileCallEvaluators.computeIfAbsent(callKey, k -> new GraphEvaluator());
            subEval.callDepth = this.callDepth + 1;
            subEval.rootProjectTree = tree;
            int nbtHash = c.isActive
                    ? (c.parsed.getNodes().size() * 31 + c.parsed.getWires().size())
                    : c.entry.graphNbt.hashCode();
            Integer prevHash = fileCallNbtHash.get(callKey);
            if (c.isActive || prevHash == null || prevHash != nbtHash || !subEval.initialized) {
                subEval.recompile(c.parsed);
                fileCallNbtHash.put(callKey, nbtHash);
            }
            Set<String> ownDeclared = c.parsed.getDeclaredVariables().keySet();
            for (Map.Entry<String, Double> ve : c.parsed.getDeclaredVariables().entrySet()) {
                subEval.variables.put(ve.getKey(), ve.getValue());
            }
            for (Map.Entry<String, Double> ve : this.variables.entrySet()) {
                if (!ownDeclared.contains(ve.getKey())) {
                    subEval.variables.putIfAbsent(ve.getKey(), ve.getValue());
                }
            }
            subEval.internalBus.putAll(this.internalBus);
            // 子网 file_input 引脚：[0]=最终顺位, [1]=本路分配到的精确应力预算(SU), [2]=当前估算负载系数k(SU/RPM), [3]=允许运行标志(0/1)
            subEval.fileCallArgs = new double[]{c.finalOrder, c.assignedBudget, c.k, c.activeAfterShed ? 1.0 : 0.0};
            subEval.fileCallResults = new double[]{flooredRpm, c.k, c.effPrio};
            subEval.evaluate(level, c.parsed, incomingRedstone, timingUnlocked);
            for (Map.Entry<String, Double> ve : subEval.variables.entrySet()) {
                if (!ownDeclared.contains(ve.getKey())) {
                    this.variables.put(ve.getKey(), ve.getValue());
                }
            }
            this.internalBus.putAll(subEval.internalBus);
            if (c.isActive) {
                this.lastOutputs.clear();
                this.lastOutputs.putAll(subEval.lastOutputs);
                this.lastMultiOutputs.clear();
                this.lastMultiOutputs.putAll(subEval.lastMultiOutputs);
                this.activeCreateLinks.clear();
                this.activeCreateLinks.putAll(subEval.activeCreateLinks);
                this.lastRedstoneOutput = subEval.lastRedstoneOutput;
            }
            double actualRpm = subEval.fileCallResults[0];
            SimpleChannelBus.write(level, "显示_子网" + c.index + "顺位", c.finalOrder);
            SimpleChannelBus.write(level, "显示_子网" + c.index + "转速", actualRpm);
            SimpleChannelBus.write(level, "子网" + c.index + "_负载系数", c.k);
            SimpleChannelBus.write(level, "子网" + c.index + "_运行中", c.activeAfterShed ? 1.0 : 0.0);
            SimpleChannelBus.write(level, "main.disp_order" + c.index, c.finalOrder);
            SimpleChannelBus.write(level, "main.disp_rpm" + c.index, actualRpm);
            SimpleChannelBus.write(level, c.prefix + ".est_k", c.k);
            SimpleChannelBus.write(level, c.prefix + ".eff_prio", c.effPrio);
        }
    }

    private double readBusPair(String cnKey, String enKey, double def) {
        if (this.internalBus.containsKey(cnKey)) return this.internalBus.get(cnKey);
        if (this.internalBus.containsKey(enKey)) return this.internalBus.get(enKey);
        return def;
    }

    private static boolean hasChannelPair(Level level, String cnKey, String enKey) {
        return SimpleChannelBus.hasValue(level, cnKey) || SimpleChannelBus.hasValue(level, enKey);
    }

    private static double readChannelPair(Level level, String cnKey, String enKey) {
        if (SimpleChannelBus.hasValue(level, cnKey)) return SimpleChannelBus.read(level, cnKey);
        if (SimpleChannelBus.hasValue(level, enKey)) return SimpleChannelBus.read(level, enKey);
        return 0.0;
    }

    private static double readSubParam(NodeGraph sub, Map<String, Double> decl, String prefix, String suffix, double def) {
        if (sub != null) {
            for (GraphNode n : sub.getNodes()) {
                if (n.type == NodeType.VAR_SET && n.textParam != null
                        && (n.textParam.equals(prefix + "_" + suffix) || n.textParam.endsWith(suffix))) {
                    for (GraphWire w : sub.getWires()) {
                        if (w.toNodeId == n.id && w.toPin == 0) {
                            GraphNode srcNode = sub.getNode(w.fromNodeId);
                            if (srcNode != null && srcNode.type == NodeType.CONSTANT) {
                                return srcNode.paramA;
                            }
                        }
                    }
                }
            }
        }
        return readSubVar(decl, prefix, suffix, def);
    }

    private static double readSubVar(Map<String, Double> decl, String prefix, String suffix, double def) {
        if (decl == null) return def;
        Double exact = decl.get(prefix + "_" + suffix);
        if (exact != null) return exact;
        for (Map.Entry<String, Double> e : decl.entrySet()) {
            if (e.getKey() != null && e.getKey().endsWith(suffix) && e.getValue() != null) {
                return e.getValue();
            }
        }
        return def;
    }
}
