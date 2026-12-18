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
 * 服务端权威节点图求值器：支持多引脚输出与递归封装模块（{@link NodeType#SUBGRAPH}）求值。
 */
public class GraphEvaluator {

    private List<GraphNode> compiledOrder = Collections.emptyList();
    private final Map<Integer, double[]> nodeInputs = new HashMap<>();
    private final Map<Integer, Double> lastOutputs = new HashMap<>();
    private final Map<Integer, double[]> lastMultiOutputs = new HashMap<>();
    private final Map<Integer, GraphEvaluator> subEvaluators = new HashMap<>();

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

    private int lastRedstoneOutput = 0;

    public void recompile(NodeGraph graph) {
        List<GraphNode> order = graph.compileTopologicalOrder();
        this.compiledOrder = order == null ? Collections.emptyList() : order;
        resetRuntime();
    }

    public void resetRuntime() {
        lastOutputs.clear();
        lastMultiOutputs.clear();
        subEvaluators.clear();
        delayBuffers.clear();
        latchStates.clear();
        hystStates.clear();
        pulseCounters.clear();
        pulsePrevInputs.clear();
        counters.clear();
        counterPrevInputs.clear();
        clockTimers.clear();
        smoothStates.clear();
        lastRedstoneOutput = 0;
    }

    public int getLastRedstoneOutput() {
        return lastRedstoneOutput;
    }

    public Map<Integer, Double> getLastOutputs() {
        return lastOutputs;
    }

    public void evaluate(Level level, NodeGraph graph, int incomingRedstone, boolean timingUnlocked) {
        evaluateWithInjectedInputs(level, graph, incomingRedstone, timingUnlocked, Collections.emptyMap());
    }

    private void evaluateWithInjectedInputs(Level level, NodeGraph graph, int incomingRedstone,
                                            boolean timingUnlocked, Map<Long, Double> injectedInputs) {
        if (compiledOrder.isEmpty() && !graph.isEmpty()) {
            recompile(graph);
        }
        if (compiledOrder.isEmpty()) {
            lastRedstoneOutput = 0;
            return;
        }

        for (GraphNode node : compiledOrder) {
            int inCount = node.getInputCount();
            double[] arr = nodeInputs.computeIfAbsent(node.id, k -> new double[inCount]);
            if (arr.length != inCount) {
                arr = new double[inCount];
                nodeInputs.put(node.id, arr);
            }
            for (int i = 0; i < arr.length; i++) {
                long key = (((long) node.id) << 32) | (i & 0xFFFFFFFFL);
                arr[i] = injectedInputs.getOrDefault(key, 0.0);
            }
        }

        Map<Integer, List<GraphWire>> wiresBySource = new HashMap<>();
        for (GraphWire wire : graph.getWires()) {
            wiresBySource.computeIfAbsent(wire.fromNodeId, k -> new java.util.ArrayList<>()).add(wire);
        }

        int redstoneOut = 0;

        for (GraphNode node : compiledOrder) {
            double[] in = nodeInputs.get(node.id);
            double[] multiOut;

            if (node.type == NodeType.SUBGRAPH && node.subGraph != null) {
                GraphEvaluator child = subEvaluators.computeIfAbsent(node.id, k -> {
                    GraphEvaluator ev = new GraphEvaluator();
                    ev.recompile(node.subGraph);
                    return ev;
                });
                Map<Long, Double> childInject = new HashMap<>();
                for (int i = 0; i < node.subInputBindings.size() && i < in.length; i++) {
                    int[] bind = node.subInputBindings.get(i);
                    long key = (((long) bind[0]) << 32) | (bind[1] & 0xFFFFFFFFL);
                    childInject.put(key, in[i]);
                }
                child.evaluateWithInjectedInputs(level, node.subGraph, incomingRedstone, timingUnlocked, childInject);
                redstoneOut = Math.max(redstoneOut, child.getLastRedstoneOutput());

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
            } else {
                double out;
                if (node.type.requiresTiming() && !timingUnlocked) {
                    out = 0.0;
                } else {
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
                redstoneOut = Math.max(redstoneOut, clamped);
            } else if (node.type == NodeType.CHANNEL_OUT) {
                SimpleChannelBus.write(level, node.textParam, in[0]);
            }

            List<GraphWire> outgoing = wiresBySource.get(node.id);
            if (outgoing != null) {
                for (GraphWire wire : outgoing) {
                    double[] targetIn = nodeInputs.get(wire.toNodeId);
                    if (targetIn != null && wire.toPin >= 0 && wire.toPin < targetIn.length) {
                        double val = (wire.fromPin >= 0 && wire.fromPin < multiOut.length)
                                ? multiOut[wire.fromPin] : 0.0;
                        targetIn[wire.toPin] = val;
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
            case ABS -> Math.abs(in[0]);
            case MIN -> Math.min(in[0], in[1]);
            case MAX -> Math.max(in[0], in[1]);
            case CLAMP -> {
                double lo = Math.min(node.paramA, node.paramB);
                double hi = Math.max(node.paramA, node.paramB);
                yield Math.max(lo, Math.min(hi, in[0]));
            }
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
            case AND -> (isTruthy(in[0]) && isTruthy(in[1])) ? 1.0 : 0.0;
            case OR -> (isTruthy(in[0]) || isTruthy(in[1])) ? 1.0 : 0.0;
            case XOR -> (isTruthy(in[0]) ^ isTruthy(in[1])) ? 1.0 : 0.0;
            case NOT -> isTruthy(in[0]) ? 0.0 : 1.0;
            case SWITCH -> isTruthy(in[0]) ? in[1] : in[2];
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
            case PROBE -> in[0];
            case SUBGRAPH -> 0.0;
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
