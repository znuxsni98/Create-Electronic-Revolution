package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.computer.RackClusterSnapshot;
import com.minecart.create_electronic_revolution.computer.graph.GraphNode;
import com.minecart.create_electronic_revolution.computer.graph.GraphWire;
import com.minecart.create_electronic_revolution.computer.graph.NodeGraph;
import com.minecart.create_electronic_revolution.computer.graph.NodeType;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 类似 IDEA Problems 的计算机错误栏组件：
 * - 左下角显示错误/警告计数图标按钮；
 * - 点击弹出问题列表面板，静态诊断蓝图潜在问题，点击条目自动定位并选中对应节点。
 */
public class TerminalProblemsOverlay {

    public enum Severity {
        ERROR,
        WARNING
    }

    public record Problem(Severity severity, int nodeId, String title, String detail) {}

    private boolean open = false;
    private int scrollOffset = 0;
    private List<Problem> cachedProblems = new ArrayList<>();
    private int errorCount = 0;
    private int warningCount = 0;

    public boolean isOpen() { return open; }
    public void toggle() { open = !open; scrollOffset = 0; }
    public void close() { open = false; }

    public int getErrorCount() { return errorCount; }
    public int getWarningCount() { return warningCount; }

    /** 静态分析当前节点图中的潜在问题 */
    public void analyze(NodeGraph graph, RackClusterSnapshot snap) {
        List<Problem> list = new ArrayList<>();
        int errs = 0;
        int warns = 0;

        if (graph != null) {
            int usedStorage = graph.computeStorageUsage();
            int maxStorage = snap != null ? Math.max(1, snap.maxStorage) : 16;
            if (usedStorage > maxStorage) {
                list.add(new Problem(Severity.ERROR, -1,
                        "储存值超限 (" + usedStorage + "/" + maxStorage + ")",
                        "请在储存器架中增加储存盘（每盘 +16 储存值）"));
                errs++;
            }

            Set<Long> connectedInputs = new HashSet<>();
            int danglingCount = 0;
            int firstDanglingSrc = -1;
            for (GraphWire w : graph.getWires()) {
                if (w.disconnected) {
                    danglingCount++;
                    if (firstDanglingSrc < 0) firstDanglingSrc = w.fromNodeId;
                    continue;
                }
                connectedInputs.add((((long) w.toNodeId) << 32) | (w.toPin & 0xFFFFFFFFL));
            }
            if (danglingCount > 0) {
                list.add(new Problem(Severity.WARNING, firstDanglingSrc,
                        "存在 " + danglingCount + " 条未连接悬空线",
                        "按住 Z+左键拖回输入端重连，或右键删除"));
                warns++;
            }

            for (GraphNode node : graph.getNodes()) {
                String nodeName = Component.translatable(node.type.getTranslationKey()).getString();

                // 1. 子结构调用目标检查
                if (node.type == NodeType.FILE_CALL) {
                    if (node.textParam == null || node.textParam.isBlank()) {
                        list.add(new Problem(Severity.ERROR, node.id,
                                nodeName + " #" + node.id + " 未指定目标文件",
                                "点击参数栏填写项目树中的 .cer 文件名"));
                        errs++;
                    } else if (graph.getProjectTree().findFileByName(node.textParam) == null) {
                        list.add(new Problem(Severity.ERROR, node.id,
                                "找不到子结构文件: " + node.textParam,
                                "请确认项目树中存在同名 .cer 文件"));
                        errs++;
                    }
                }

                // 2. 频道/变量/总线名称为空检查
                boolean needsName = switch (node.type) {
                    case CHANNEL_IN, CHANNEL_OUT, VAR_GET, VAR_SET, NET_DEVICE_READ, NET_DEVICE_ACTUATE,
                         DISPLAY_WRITE, DISPLAY_TEXT, SPEAKER_BROADCAST, CHAT_READ, FILE_BUS_SEND, FILE_BUS_RECV -> true;
                    default -> false;
                };
                if (needsName && (node.textParam == null || node.textParam.isBlank())) {
                    list.add(new Problem(Severity.WARNING, node.id,
                            nodeName + " #" + node.id + " 未填写频道/名称",
                            "可能导致读写目标落到默认占位名"));
                    warns++;
                }

                // 3. 必需输入端未连接检查
                int inCount = node.getInputCount();
                if (inCount > 0 && node.type != NodeType.LIST_CREATE && node.type != NodeType.FILE_CALL && node.type != NodeType.FILE_OUTPUT) {
                    int missing = 0;
                    for (int pin = 0; pin < inCount; pin++) {
                        long key = (((long) node.id) << 32) | (pin & 0xFFFFFFFFL);
                        boolean fused = (pin == 1 && node.type.supportsConstantFusion() && node.inlineConstB);
                        if (!connectedInputs.contains(key) && !fused) {
                            missing++;
                        }
                    }
                    if (missing == inCount) {
                        list.add(new Problem(Severity.WARNING, node.id,
                                nodeName + " #" + node.id + " 无输入信号",
                                "所有输入引脚均未连接，输出可能恒为 0"));
                        warns++;
                    }
                }

                // 4. 除零风险检查
                if (node.type == NodeType.DIV || node.type == NodeType.MOD) {
                    if (node.inlineConstB && Math.abs(node.inlineValB) < 1e-6) {
                        list.add(new Problem(Severity.ERROR, node.id,
                                nodeName + " #" + node.id + " 除数常量为 0",
                                "除以 0 将输出 0，请修改除数参数"));
                        errs++;
                    }
                }
            }
        }

        this.cachedProblems = list;
        this.errorCount = errs;
        this.warningCount = warns;
    }

    /** 绘制左下角问题栏图标按钮 */
    public void renderIconButton(GuiGraphics gui, Font font, int btnX, int btnY, int mouseX, int mouseY) {
        int btnW = 72;
        int btnH = 14;
        boolean hovered = mouseX >= btnX && mouseX <= btnX + btnW && mouseY >= btnY && mouseY <= btnY + btnH;
        int bg = open ? 0xFF4F3A2B : (hovered ? 0xFF3E2D22 : 0xFF2B1E17);
        int border = errorCount > 0 ? 0xFFE05252 : (warningCount > 0 ? 0xFFF2C94C : 0xFF7D6A56);
        gui.fill(btnX, btnY, btnX + btnW, btnY + btnH, border);
        gui.fill(btnX + 1, btnY + 1, btnX + btnW - 1, btnY + btnH - 1, bg);

        // 小型错误/警告圆点图标 + 计数
        gui.fill(btnX + 4, btnY + 4, btnX + 10, btnY + 10, errorCount > 0 ? 0xFFE05252 : 0xFF55606E);
        gui.drawString(font, Integer.toString(errorCount), btnX + 13, btnY + 3,
                errorCount > 0 ? 0xFFFF8888 : 0xFF9EA6B2, false);

        gui.fill(btnX + 32, btnY + 4, btnX + 38, btnY + 10, warningCount > 0 ? 0xFFF2C94C : 0xFF55606E);
        gui.drawString(font, Integer.toString(warningCount), btnX + 41, btnY + 3,
                warningCount > 0 ? 0xFFF2D272 : 0xFF9EA6B2, false);

        gui.drawString(font, open ? "▼" : "▲", btnX + btnW - 10, btnY + 3, 0xFFD9CCB2, false);
    }

    public boolean hitIconButton(double mouseX, double mouseY, int btnX, int btnY) {
        return mouseX >= btnX && mouseX <= btnX + 72 && mouseY >= btnY && mouseY <= btnY + 14;
    }

    /** 绘制类似 IDEA 的底部问题面板 */
    public void renderPanel(GuiGraphics gui, Font font, int panelX, int panelBottomY, int panelW, int mouseX, int mouseY) {
        if (!open) return;
        int panelH = 112;
        int panelY = panelBottomY - panelH;
        gui.fill(panelX - 1, panelY - 1, panelX + panelW + 1, panelBottomY + 1, 0xFF2B1C14);
        gui.fill(panelX, panelY, panelX + panelW, panelBottomY, 0xF226282E);
        gui.fill(panelX, panelY, panelX + panelW, panelY + 16, 0xFF3A2A1E);
        gui.drawString(font, "问题栏 (Problems)  错误:" + errorCount + "  警告:" + warningCount,
                panelX + 6, panelY + 4, 0xFFF2D272, false);
        gui.drawString(font, "[×]", panelX + panelW - 18, panelY + 4, 0xFFE0A080, false);

        if (cachedProblems.isEmpty()) {
            gui.drawString(font, "未发现蓝图问题，当前电路状态良好。", panelX + 10, panelY + 32, 0xFF6EE08A, false);
            return;
        }

        int rowH = 22;
        int maxRows = (panelH - 20) / rowH;
        int maxScroll = Math.max(0, cachedProblems.size() - maxRows);
        scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset));

        for (int i = 0; i < maxRows && (i + scrollOffset) < cachedProblems.size(); i++) {
            Problem p = cachedProblems.get(i + scrollOffset);
            int ry = panelY + 18 + i * rowH;
            boolean hov = mouseX >= panelX + 2 && mouseX <= panelX + panelW - 2 && mouseY >= ry && mouseY < ry + rowH;
            if (hov) {
                gui.fill(panelX + 2, ry, panelX + panelW - 2, ry + rowH - 1, 0x44C8A458);
            }
            int badgeCol = p.severity == Severity.ERROR ? 0xFFE05252 : 0xFFF2C94C;
            gui.fill(panelX + 6, ry + 4, panelX + 12, ry + 10, badgeCol);
            gui.drawString(font, p.title, panelX + 16, ry + 2, badgeCol, false);
            gui.drawString(font, p.detail, panelX + 16, ry + 11, 0xFFB8B2A6, false);
        }
    }

    /** 处理面板点击，返回被点击条目关联的 nodeId（-2 表示未命中面板，-1 表示命中面板但无节点） */
    public int mouseClickedPanel(double mouseX, double mouseY, int panelX, int panelBottomY, int panelW) {
        if (!open) return -2;
        int panelH = 112;
        int panelY = panelBottomY - panelH;
        if (mouseX < panelX || mouseX > panelX + panelW || mouseY < panelY || mouseY > panelBottomY) {
            return -2;
        }
        // 右上角关闭按钮
        if (mouseY <= panelY + 16 && mouseX >= panelX + panelW - 22) {
            open = false;
            return -1;
        }
        int rowH = 22;
        int relY = (int) mouseY - (panelY + 18);
        if (relY >= 0) {
            int idx = scrollOffset + relY / rowH;
            if (idx >= 0 && idx < cachedProblems.size()) {
                return cachedProblems.get(idx).nodeId;
            }
        }
        return -1;
    }

    public boolean mouseScrolledPanel(double mouseX, double mouseY, double delta, int panelX, int panelBottomY, int panelW) {
        if (!open) return false;
        int panelH = 112;
        int panelY = panelBottomY - panelH;
        if (mouseX < panelX || mouseX > panelX + panelW || mouseY < panelY || mouseY > panelBottomY) {
            return false;
        }
        scrollOffset = Math.max(0, scrollOffset + (delta < 0 ? 1 : -1));
        return true;
    }
}
