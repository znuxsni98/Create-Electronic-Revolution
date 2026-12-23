package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.computer.graph.GraphComment;
import com.minecart.create_electronic_revolution.computer.graph.GraphNode;
import com.minecart.create_electronic_revolution.computer.graph.GroupTreeData;
import com.minecart.create_electronic_revolution.computer.graph.NodeGraph;
import com.minecart.create_electronic_revolution.computer.graph.NodeType;
import com.minecart.create_electronic_revolution.wireless.WirelessNetworkManager;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;
import java.util.Map;

/**
 * 节点图辅助工具：
 * 1. 渲染画布与老旧硬盘中的区域标签框/便签注释（GraphComment）；
 * 2. 长方形集线器节点（BUS_HUB）的自动吸附、自动建立端口连线与联动移动；
 * 3. 将设备分组一键转换为组读取（GROUP_DEVICE_READ）或组控制（GROUP_DEVICE_ACTUATE）节点。
 */
final class TerminalHubAndCommentHelper {

    private static final int SNAP_RADIUS = 28;
    private static final int NODE_W = 112;

    private TerminalHubAndCommentHelper() {}

    static void renderComments(GuiGraphics gui, Font font, NodeGraph graph,
                               int canvasLeft, int canvasTop, double panX, double panY, float zoom) {
        if (graph == null || graph.getComments().isEmpty()) return;
        for (GraphComment c : graph.getComments()) {
            int sx = (int) Math.round(canvasLeft + panX + c.x * zoom);
            int sy = (int) Math.round(canvasTop + panY + c.y * zoom);
            int sw = Math.max(40, (int) Math.round(c.w * zoom));
            int sh = Math.max(20, (int) Math.round(c.h * zoom));
            int rgb = c.color & 0x00FFFFFF;
            if (c.isBox) {
                // 区域标签框：半透明底色 + 实色顶栏 + 边框
                gui.fill(sx, sy, sx + sw, sy + sh, 0x38000000 | rgb);
                int hdrH = Math.max(12, (int) Math.round(16 * zoom));
                gui.fill(sx, sy, sx + sw, sy + hdrH, 0xB8000000 | rgb);
                gui.fill(sx, sy, sx + sw, sy + 1, 0xCC000000 | rgb);
                gui.fill(sx, sy + sh - 1, sx + sw, sy + sh, 0xCC000000 | rgb);
                gui.fill(sx, sy, sx + 1, sy + sh, 0xCC000000 | rgb);
                gui.fill(sx + sw - 1, sy, sx + sw, sy + sh, 0xCC000000 | rgb);
                if (!c.title.isEmpty() && zoom >= 0.45F) {
                    gui.drawString(font, c.title, sx + 4, sy + 3, 0xFFF7F2E2, true);
                }
                if (!c.body.isEmpty() && zoom >= 0.55F && sh > hdrH + 10) {
                    gui.drawString(font, c.body, sx + 4, sy + hdrH + 3, 0xFFD9E3EC, false);
                }
            } else {
                // 紧凑文字便签标签
                gui.fill(sx, sy, sx + sw, sy + sh, 0xD83A3320);
                gui.fill(sx, sy, sx + 3, sy + sh, 0xFF000000 | rgb);
                if (!c.title.isEmpty() && zoom >= 0.45F) {
                    gui.drawString(font, c.title, sx + 6, sy + 3, 0xFFFFE082, false);
                }
                if (!c.body.isEmpty() && zoom >= 0.55F) {
                    gui.drawString(font, c.body, sx + 6, sy + 13, 0xFFEBE4D1, false);
                }
            }
        }
    }

    /**
     * 拖动 BUS_HUB 集线器节点时，带动所有已吸附在该集线器上的节点同步联动移动。
     */
    static void moveSnappedChildrenWithHub(NodeGraph graph, GraphNode movedHub, int dx, int dy) {
        if (graph == null || movedHub == null || movedHub.type != NodeType.BUS_HUB || (dx == 0 && dy == 0)) return;
        for (GraphNode other : graph.getNodes()) {
            if (other.id != movedHub.id && other.snappedToHubId == movedHub.id) {
                other.x += dx;
                other.y += dy;
            }
        }
    }

    /**
     * 拖拽松手后检测是否靠近某个 BUS_HUB 集线器节点：
     * - 靠近集线器左侧：磁吸对齐，记录 snappedToHubId，并自动将该节点的输出引脚连到集线器对应输入口；
     * - 靠近集线器右侧：磁吸对齐，记录 snappedToHubId，并自动将集线器对应输出口连到该节点的输入引脚；
     * - 集线器靠近集线器上下端：磁吸对齐并自动级联对应端口。
     */
    static boolean trySnapAndAutoWire(NodeGraph graph, GraphNode dragged) {
        if (graph == null || dragged == null) return false;
        dragged.snappedToHubId = -1;
        for (GraphNode hub : graph.getNodes()) {
            if (hub.id == dragged.id || hub.type != NodeType.BUS_HUB) continue;
            int hubSlots = hub.getHubSlotCount();
            int hubH = 24 + hubSlots * 16;

            // 1. 吸附在集线器左侧（dragged.x + NODE_W 接近 hub.x）
            int distLeft = Math.abs((dragged.x + NODE_W) - hub.x);
            if (distLeft <= SNAP_RADIUS && dragged.y + 40 >= hub.y - 20 && dragged.y <= hub.y + hubH + 20) {
                dragged.x = hub.x - NODE_W - 6;
                dragged.snappedToHubId = hub.id;
                int slotStart = Math.max(0, Math.min(hubSlots - 1, (dragged.y - hub.y) / 16));
                int outCount = dragged.getOutputCount();
                for (int p = 0; p < outCount && (slotStart + p) < hubSlots; p++) {
                    graph.connect(dragged.id, p, hub.id, slotStart + p);
                }
                return true;
            }

            // 2. 吸附在集线器右侧（dragged.x 接近 hub.x + NODE_W）
            int distRight = Math.abs(dragged.x - (hub.x + NODE_W));
            if (distRight <= SNAP_RADIUS && dragged.y + 40 >= hub.y - 20 && dragged.y <= hub.y + hubH + 20) {
                dragged.x = hub.x + NODE_W + 6;
                dragged.snappedToHubId = hub.id;
                int slotStart = Math.max(0, Math.min(hubSlots - 1, (dragged.y - hub.y) / 16));
                int inCount = dragged.getInputCount();
                for (int p = 0; p < inCount && (slotStart + p) < hubSlots; p++) {
                    graph.connect(hub.id, slotStart + p, dragged.id, p);
                }
                return true;
            }

            // 3. 集线器与集线器上下对齐吸附
            if (dragged.type == NodeType.BUS_HUB && Math.abs(dragged.x - hub.x) <= SNAP_RADIUS
                    && Math.abs(dragged.y - (hub.y + hubH)) <= SNAP_RADIUS) {
                dragged.x = hub.x;
                dragged.y = hub.y + hubH + 4;
                dragged.snappedToHubId = hub.id;
                return true;
            }
        }
        return false;
    }

    /**
     * 将设备分组一键生成为「组读取节点（多输出）」或「组控制节点（多输入）」。
     */
    static GraphNode spawnGroupDeviceNode(NodeGraph graph, GroupTreeData.GroupNode group,
                                          Map<String, WirelessNetworkManager.NetworkDeviceInfo> devMap,
                                          boolean actuatorMode, int spawnX, int spawnY) {
        NodeType type = actuatorMode ? NodeType.GROUP_DEVICE_ACTUATE : NodeType.GROUP_DEVICE_READ;
        GraphNode node = graph.addNode(type, spawnX, spawnY);
        node.textParam = group.name;
        node.groupDeviceFreqs.clear();
        node.groupPortLabels.clear();
        collectGroupDevicesRec(group, devMap, actuatorMode, node.groupDeviceFreqs, node.groupPortLabels);
        return node;
    }

    private static void collectGroupDevicesRec(GroupTreeData.GroupNode grp,
                                               Map<String, WirelessNetworkManager.NetworkDeviceInfo> devMap,
                                               boolean actuatorMode, List<String> freqs, List<String> labels) {
        for (String key : grp.itemKeys) {
            WirelessNetworkManager.NetworkDeviceInfo info = devMap.get(key);
            if (info == null || info.actuator() != actuatorMode) continue;
            String freq = (info.frequency() != null && !info.frequency().isEmpty()) ? info.frequency() : info.label();
            if (freq == null || freq.isEmpty()) continue;
            freqs.add(freq);
            labels.add(info.label() != null && !info.label().isEmpty() ? info.label() : freq);
        }
        for (GroupTreeData.GroupNode child : grp.children) {
            collectGroupDevicesRec(child, devMap, actuatorMode, freqs, labels);
        }
    }
}
