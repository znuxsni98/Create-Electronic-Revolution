package com.minecart.create_electronic_revolution.content.graph;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 服务端权威节点图求值器：按拓扑顺序逐节点计算输出，维护时序节点状态并缓存实时结果供客户端回显。
 */
public class GraphEvaluator {

    private List<GraphNode> compiledOrder = Collections.emptyList();
    private final Map<Integer, double[]> nodeInputs = new HashMap<>();
    private final Map<Integer, Double> lastOutputs = new HashMap<>();

    // 时序节点运行态
    private final Map<Integer, Deque<Double>> delayBuffers = new HashMap<>();
    private final Map<Integer, Boolean> latchStates = new HashMap<>();
    private final Map<Integer, Integer> pulseCounters = new HashMap<>();
    private final Map<Integer, Boolean> pulsePrevInputs = new HashMap<>();

    private int lastRedstoneOutput = 0;

    public void recompile(NodeGraph graph) {
        List<GraphNode> order = graph.compileTopologicalOrder();
        this.compiledOrder = order == null ? Collections.emptyList() : order;
        lastOutputs.clear();
        delayBuffers.clear();
        latchStates.clear();
        pulseCounters.clear();
        pulsePrevInputs.clear();
        lastRedstoneOutput = 0;
    }

    public void resetRuntime() {
        lastOutputs.clear();
        delayBuffers.clear();
        latchStates.clear();
        pulseCounters.clear();
        pulsePrevInputs.clear();
        lastRedstoneOutput = 0;
    }

    public int getLastRedstoneOutput() {
        return lastRedstoneOutput;
    }

    public Map<Integer, Double> getLastOutputs() {
        return lastOutputs;
    }

    public void evaluate(Level level, NodeGraph graph, int incomingRedstone, boolean timingUnlocked) {
        if (compiledOrder.isEmpty() && !graph.isEmpty()) {
            recompile(graph);
        }
        if (compiledOrder.isEmpty()) {
            lastRedstoneOutput = 0;
            return;
        }

        // 清空上一轮输入缓存
        for (GraphNode node : compiledOrder) {
            int inCount = node.type.getInputCount();
            double[] arr = nodeInputs.computeIfAbsent(node.id, k -> new double[inCount]);
            if (arr.length != inCount) {
                arr = new double[inCount];
                nodeInputs.put(node.id, arr);
            }
            for (int i = 0; i < arr.length; i++) {
                arr[i] = 0.0;
            }
        }

        // 按节点 ID 建立连线索引，便于 O(1) 分发输出
        Map<Integer, List<GraphWire>> wiresBySource = new HashMap<>();
        for (GraphWire wire : graph.getWires()) {
            wiresBySource.computeIfAbsent(wire.fromNodeId, k -> new java.util.ArrayList<>()).add(wire);
        }

        int redstoneOut = 0;

        for (GraphNode node : compiledOrder) {
            double[] in = nodeInputs.get(node.id);
            double out = 0.0;

            if (node.type.requiresTiming() && !timingUnlocked) {
                // 未安装紫水晶晶体管时，时序节点输出 0
                out = 0.0;
            } else {
                out = computeNode(level, node, in, incomingRedstone);
            }

            if (!Double.isFinite(out)) {
                out = 0.0;
            }
            lastOutputs.put(node.id, out);

            if (node.type == NodeType.REDSTONE_OUT) {
                int clamped = (int) Math.round(Math.max(0.0, Math.min(15.0, in[0])));
                redstoneOut = Math.max(redstoneOut, clamped);
            } else if (node.type == NodeType.CHANNEL_OUT) {
                SimpleChannelBus.write(level, node.textParam, in[0]);
            }

            List<GraphWire> outgoing = wiresBySource.get(node.id);
            if (outgoing != null) {
                for (GraphWire wire : outgoing) {
                    double[] targetIn = nodeInputs.get(wire.toNodeId);
                    if (targetIn != null && wire.toPin >= 0 && wire.toPin < targetIn.length) {
                        targetIn[wire.toPin] = out;
                    }
                }
            }
        }

        this.lastRedstoneOutput = redstoneOut;
    }

    private double computeNode(Level level, GraphNode node, double[] in, int incomingRedstone) {
        return switch (node.type) {
            case CONSTANT -> node.paramA;
            case REDSTONE_IN -> incomingRedstone;
            case REDSTONE_OUT -> in[0];
            case CHANNEL_IN -> SimpleChannelBus.read(level, node.textParam);
            case CHANNEL_OUT -> in[0];
            case ADD -> in[0] + in[1];
            case SUB -> in[0] - in[1];
            case MUL -> in[0] * in[1];
            case DIV -> Math.abs(in[1]) < 1e-6 ? 0.0 : in[0] / in[1];
            case CLAMP -> {
                double lo = Math.min(node.paramA, node.paramB);
                double hi = Math.max(node.paramA, node.paramB);
                yield Math.max(lo, Math.min(hi, in[0]));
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
            case AND -> (isTruthy(in[0]) && isTruthy(in[1])) ? 1.0 : 0.0;
            case OR -> (isTruthy(in[0]) || isTruthy(in[1])) ? 1.0 : 0.0;
            case NOT -> isTruthy(in[0]) ? 0.0 : 1.0;
            case SWITCH -> isTruthy(in[0]) ? in[1] : in[2];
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
            case PROBE -> in[0];
        };
    }

    private static boolean isTruthy(double v) {
        return Math.abs(v) > 1e-4;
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
}
