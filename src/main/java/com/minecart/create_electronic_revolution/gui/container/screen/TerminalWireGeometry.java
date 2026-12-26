package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.computer.graph.GraphNode;
import com.minecart.create_electronic_revolution.computer.graph.GraphWire;
import com.minecart.create_electronic_revolution.computer.graph.NodeGraph;
import com.minecart.create_electronic_revolution.computer.graph.NodeType;
import com.minecart.create_electronic_revolution.wireless.WirelessNetworkManager;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;

/**
 * 控制终端连线几何、折线重叠检测、信号脉冲绘制、8 控制点几何与图标/颜色辅助工具。
 */
final class TerminalWireGeometry {

    private TerminalWireGeometry() {
    }

    static List<int[]> buildWirePolyline(ControlTerminalScreen s, GraphWire wire, NodeGraph graph) {
        int sx, sy, ex, ey;
        if (wire.disconnected && wire.disconnectedFrom) {
            sx = wire.freeX;
            sy = wire.freeY;
            GraphNode to = graph.getNode(wire.toNodeId);
            if (to == null) {
                return List.of();
            }
            ex = s.inputPinWorldX(to);
            ey = s.inputPinWorldY(to, wire.toPin);
        } else {
            GraphNode from = graph.getNode(wire.fromNodeId);
            if (from == null) {
                return List.of();
            }
            sx = s.outputPinWorldX(from);
            sy = s.outputPinWorldY(from, wire.fromPin);
            if (wire.disconnected) {
                ex = wire.freeX;
                ey = wire.freeY;
            } else {
                GraphNode to = graph.getNode(wire.toNodeId);
                if (to == null) {
                    return List.of();
                }
                ex = s.inputPinWorldX(to);
                ey = s.inputPinWorldY(to, wire.toPin);
            }
        }

        List<int[]> pts = new ArrayList<>();
        pts.add(new int[]{sx, sy});

        if (wire.waypoints.isEmpty()) {
            int midX = (sx + ex) / 2;
            pts.add(new int[]{midX, sy});
            pts.add(new int[]{midX, ey});
            pts.add(new int[]{ex, ey});
            return pts;
        }

        int cx = sx;
        int cy = sy;
        for (int[] wp : wire.waypoints) {
            pts.add(new int[]{wp[0], cy});
            pts.add(new int[]{wp[0], wp[1]});
            cx = wp[0];
            cy = wp[1];
        }
        pts.add(new int[]{cx, ey});
        pts.add(new int[]{ex, ey});
        return pts;
    }

    static double distToSegment(double px, double py, double x1, double y1, double x2, double y2) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double lenSq = dx * dx + dy * dy;
        if (lenSq < 1e-6) {
            return Math.hypot(px - x1, py - y1);
        }
        double t = Math.max(0.0, Math.min(1.0, ((px - x1) * dx + (py - y1) * dy) / lenSq));
        return Math.hypot(px - (x1 + t * dx), py - (y1 + t * dy));
    }

    static boolean polylinesOverlap(List<int[]> p1, List<int[]> p2) {
        for (int i = 0; i + 1 < p1.size(); i++) {
            int[] a1 = p1.get(i), b1 = p1.get(i + 1);
            boolean h1 = (a1[1] == b1[1]);
            for (int j = 0; j + 1 < p2.size(); j++) {
                int[] a2 = p2.get(j), b2 = p2.get(j + 1);
                boolean h2 = (a2[1] == b2[1]);
                if (h1 && h2 && Math.abs(a1[1] - a2[1]) <= 3) {
                    int min1 = Math.min(a1[0], b1[0]), max1 = Math.max(a1[0], b1[0]);
                    int min2 = Math.min(a2[0], b2[0]), max2 = Math.max(a2[0], b2[0]);
                    if (Math.min(max1, max2) - Math.max(min1, min2) >= 6) {
                        return true;
                    }
                } else if (!h1 && !h2 && Math.abs(a1[0] - a2[0]) <= 3) {
                    int min1 = Math.min(a1[1], b1[1]), max1 = Math.max(a1[1], b1[1]);
                    int min2 = Math.min(a2[1], b2[1]), max2 = Math.max(a2[1], b2[1]);
                    if (Math.min(max1, max2) - Math.max(min1, min2) >= 6) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    static void drawSteppedWire(GuiGraphics gui, int x1, int y1, int x2, int y2, int color) {
        int midX = (x1 + x2) / 2;
        drawHLine(gui, x1, midX, y1, color);
        drawVLine(gui, midX, y1, y2, color);
        drawHLine(gui, midX, x2, y2, color);
    }

    static void drawHLine(GuiGraphics gui, int x1, int x2, int y, int color) {
        gui.fill(Math.min(x1, x2), y - 1, Math.max(x1, x2) + 1, y + 1, color);
    }

    static void drawVLine(GuiGraphics gui, int x, int y1, int y2, int color) {
        gui.fill(x - 1, Math.min(y1, y2), x + 1, Math.max(y1, y2) + 1, color);
    }

    static void drawSignalPulsesAlongPolyline(GuiGraphics gui, List<int[]> poly, long nowMs, int color) {
        double totalLen = 0.0;
        for (int i = 0; i + 1 < poly.size(); i++) {
            int[] a = poly.get(i);
            int[] b = poly.get(i + 1);
            totalLen += Math.hypot(b[0] - a[0], b[1] - a[1]);
        }
        if (totalLen < 12.0) return;
        double speed = 0.055;
        int count = totalLen > 140.0 ? 2 : 1;
        for (int k = 0; k < count; k++) {
            double dist = ((nowMs * speed) + k * (totalLen / count)) % totalLen;
            double acc = 0.0;
            for (int i = 0; i + 1 < poly.size(); i++) {
                int[] a = poly.get(i);
                int[] b = poly.get(i + 1);
                double seg = Math.hypot(b[0] - a[0], b[1] - a[1]);
                if (seg < 0.5) continue;
                if (acc + seg >= dist) {
                    double t = (dist - acc) / seg;
                    int px = (int) Math.round(a[0] + (b[0] - a[0]) * t);
                    int py = (int) Math.round(a[1] + (b[1] - a[1]) * t);
                    gui.fill(px - 2, py - 2, px + 3, py + 3, color);
                    gui.fill(px - 1, py - 1, px + 2, py + 2, 0xFFFFFFFF);
                    break;
                }
                acc += seg;
            }
        }
    }

    static int[][] getAdjustHandleCenters(int bx, int by, int bw, int bh) {
        int mx = bx + bw / 2;
        int my = by + bh / 2;
        int rx = bx + bw;
        int bottomY = by + bh;
        return new int[][]{
                {bx, by},       // 0: NW
                {mx, by},       // 1: N
                {rx, by},       // 2: NE
                {rx, my},       // 3: E
                {rx, bottomY},  // 4: SE
                {mx, bottomY},  // 5: S
                {bx, bottomY},  // 6: SW
                {bx, my}        // 7: W
        };
    }

    static int hitTestAdjustHandle(int bx, int by, int bw, int bh, double wx, double wy, float zoom) {
        double hitRadius = Math.max(5.5, 6.5 / Math.max(0.35, zoom));
        int[][] centers = getAdjustHandleCenters(bx, by, bw, bh);
        for (int i = 0; i < centers.length; i++) {
            if (Math.abs(wx - centers[i][0]) <= hitRadius && Math.abs(wy - centers[i][1]) <= hitRadius) {
                return i;
            }
        }
        return -1;
    }

    static String formatValue(double v) {
        if (Math.abs(v - Math.rint(v)) < 1e-3) {
            return Long.toString(Math.round(v));
        }
        return String.format("%.2f", v);
    }

    static ItemStack resolveDeviceIcon(WirelessNetworkManager.NetworkDeviceInfo dev) {
        if (dev == null || dev.deviceType() == null) return new ItemStack(Items.REDSTONE);
        return switch (dev.deviceType()) {
            case "relay" -> new ItemStack(Items.LIGHTNING_ROD);
            case "terminal", "advanced", "wireless_terminal", "advanced_wireless_terminal" -> new ItemStack(Items.REDSTONE_TORCH);
            case "connector" -> new ItemStack(Items.COMPARATOR);
            default -> {
                ResourceLocation rl = ResourceLocation.tryParse(dev.deviceType());
                if (rl != null) {
                    Item item = ForgeRegistries.ITEMS.getValue(rl);
                    if (item != null && item != Items.AIR) {
                        yield new ItemStack(item);
                    }
                }
                yield new ItemStack(Items.REDSTONE);
            }
        };
    }

    static int pinSignalColor(GraphNode node, boolean isOutput, int pinIndex) {
        if (node == null) return 0xFFE8B44C;
        if (node.type == NodeType.ITEM_PARAM || node.type == NodeType.ITEM_TAG_PARAM) {
            return 0xFF7AD4FF;
        }
        if (node.type == NodeType.STOCK_ITEM_COUNT && !isOutput && pinIndex == 0) {
            return 0xFF7AD4FF;
        }
        if (node.type.getCategory() == NodeType.Category.LOGIC
                || node.type == NodeType.COMPARE
                || node.type == NodeType.IN_RANGE
                || node.type == NodeType.IS_ZERO) {
            return 0xFF7BE09C;
        }
        if (node.type.getCategory() == NodeType.Category.TIMING) {
            return 0xFFC88CFF;
        }
        if (node.type.getCategory() == NodeType.Category.NETWORK) {
            return 0xFF5CC8E8;
        }
        return 0xFFE8B44C;
    }
}
