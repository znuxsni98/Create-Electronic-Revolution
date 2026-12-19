package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.computer.graph.GraphNode;
import com.minecart.create_electronic_revolution.computer.graph.NodeType;
import com.minecart.create_electronic_revolution.gui.widget.CreateStyleButton;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/**
 * 节点图文详细介绍弹窗：点击节点标题栏的「?」按钮后打开，
 * 左侧绘制该节点的放大图解、引脚着色图例与连线流向示意，右侧展示功能说明、输入输出与操作提示。
 */
final class TerminalNodeHelpOverlay {

    private static final int PANEL_W = 340;
    private static final int PANEL_H = 228;

    private boolean open = false;
    private GraphNode targetNode = null;
    private int leftPos;
    private int topPos;
    private int imageWidth;
    private int imageHeight;
    private CreateStyleButton closeBtn;

    void init(int leftPos, int topPos, int imageWidth, int imageHeight) {
        this.leftPos = leftPos;
        this.topPos = topPos;
        this.imageWidth = imageWidth;
        this.imageHeight = imageHeight;
        int sx = leftPos + (imageWidth - PANEL_W) / 2;
        int sy = topPos + (imageHeight - PANEL_H) / 2;
        this.closeBtn = new CreateStyleButton(sx + PANEL_W - 62, sy + PANEL_H - 24, 52, 18,
                Component.literal("关闭"), b -> close(), CreateStyleButton.Style.BRASS);
    }

    boolean isOpen() {
        return open && targetNode != null;
    }

    void open(GraphNode node) {
        this.targetNode = node;
        this.open = (node != null);
    }

    void close() {
        this.open = false;
        this.targetNode = null;
    }

    boolean keyPressed(int keyCode) {
        if (!isOpen()) return false;
        if (keyCode == 256) {
            close();
            return true;
        }
        return true;
    }

    boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!isOpen()) return false;
        if (closeBtn != null && closeBtn.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        int sx = leftPos + (imageWidth - PANEL_W) / 2;
        int sy = topPos + (imageHeight - PANEL_H) / 2;
        if (mouseX < sx || mouseX > sx + PANEL_W || mouseY < sy || mouseY > sy + PANEL_H) {
            close();
        }
        return true;
    }

    void render(GuiGraphics gui, Font font, int mouseX, int mouseY, float partialTick) {
        if (!isOpen()) return;
        gui.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0x99000000);

        int sx = leftPos + (imageWidth - PANEL_W) / 2;
        int sy = topPos + (imageHeight - PANEL_H) / 2;

        // 外框与羊皮纸顶栏
        gui.fill(sx - 2, sy - 2, sx + PANEL_W + 2, sy + PANEL_H + 2, ControlTerminalScreen.COL_WOOD_OUTER);
        gui.fill(sx - 1, sy - 1, sx + PANEL_W + 1, sy + PANEL_H + 1, ControlTerminalScreen.COL_WOOD_LIGHT);
        gui.fill(sx, sy, sx + PANEL_W, sy + PANEL_H, ControlTerminalScreen.COL_WOOD_PANEL);
        gui.fill(sx, sy, sx + PANEL_W, sy + 22, ControlTerminalScreen.COL_PARCHMENT_MID);
        gui.fill(sx, sy + 21, sx + PANEL_W, sy + 22, ControlTerminalScreen.COL_WOOD_OUTER);

        NodeType type = targetNode.type;
        String nodeTitle = Component.translatable(type.getTranslationKey()).getString();
        String catName = Component.translatable(type.getCategory().getTranslationKey()).getString();

        // 标题栏彩色徽章 + 节点名 + 分类
        gui.fill(sx + 8, sy + 5, sx + 14, sy + 17, headerColor(type));
        gui.drawString(font, nodeTitle + "  —  节点图解说明", sx + 19, sy + 7, 0xFF3A2618, false);
        int catW = font.width(catName) + 10;
        gui.fill(sx + PANEL_W - catW - 8, sy + 4, sx + PANEL_W - 8, sy + 18, 0xFF5A402A);
        gui.drawString(font, catName, sx + PANEL_W - catW - 3, sy + 7, 0xFFF2D272, false);

        // 左栏：图解示意图区域
        int diagX = sx + 8;
        int diagY = sy + 28;
        int diagW = 140;
        int diagH = PANEL_H - 36;
        gui.fill(diagX, diagY, diagX + diagW, diagY + diagH, 0xFF23252A);
        gui.fill(diagX, diagY, diagX + diagW, diagY + 1, 0xFF4A3828);
        gui.fill(diagX, diagY + diagH - 1, diagX + diagW, diagY + diagH, 0xFF4A3828);
        gui.fill(diagX, diagY, diagX + 1, diagY + diagH, 0xFF4A3828);
        gui.fill(diagX + diagW - 1, diagY, diagX + diagW, diagY + diagH, 0xFF4A3828);

        // 网格背景点
        for (int gx = diagX + 8; gx < diagX + diagW - 4; gx += 12) {
            for (int gy = diagY + 8; gy < diagY + 118; gy += 12) {
                gui.fill(gx, gy, gx + 1, gy + 1, 0xFF383C44);
            }
        }

        // 绘制中心节点示意图 + 上下游连线箭头
        String[] inNames = targetNode.getInputNames();
        String[] outNames = targetNode.getOutputNames();
        int rows = Math.max(1, Math.max(inNames.length, outNames.length));
        int boxW = 92;
        int boxH = 14 + rows * 13 + 14;
        int bx = diagX + (diagW - boxW) / 2;
        int by = diagY + 14 + Math.max(0, (86 - boxH) / 2);

        gui.fill(bx - 1, by - 1, bx + boxW + 1, by + boxH + 1, 0xFFF2D272);
        gui.fill(bx, by, bx + boxW, by + boxH, 0xFF2A2C32);
        gui.fill(bx, by, bx + boxW, by + 13, headerColor(type));
        gui.drawString(font, font.plainSubstrByWidth(nodeTitle, boxW - 8), bx + 4, by + 3, 0xFFFFFFFF, true);

        // 输入引脚与左侧流入示意线
        for (int i = 0; i < inNames.length; i++) {
            int py = by + 13 + i * 13 + 6;
            int col = ControlTerminalScreen.pinSignalColor(targetNode, false, i);
            gui.fill(diagX + 6, py, bx - 3, py + 1, col);
            gui.fill(bx - 3, py - 3, bx + 3, py + 3, col);
            gui.fill(bx - 1, py - 1, bx + 1, py + 1, 0xFF23252A);
            gui.drawString(font, font.plainSubstrByWidth(inNames[i], 38), bx + 5, py - 3, 0xFFE2DDD0, false);
        }

        // 输出引脚与右侧流出示意线
        for (int i = 0; i < outNames.length; i++) {
            int py = by + 13 + i * 13 + 6;
            int col = ControlTerminalScreen.pinSignalColor(targetNode, true, i);
            gui.fill(bx + boxW + 3, py, diagX + diagW - 6, py + 1, col);
            gui.fill(bx + boxW - 3, py - 3, bx + boxW + 3, py + 3, 0xFF14161A);
            gui.fill(bx + boxW - 2, py - 2, bx + boxW + 2, py + 2, col);
            String ol = font.plainSubstrByWidth(outNames[i], 38);
            gui.drawString(font, ol, bx + boxW - 5 - font.width(ol), py - 3, 0xFFF2ECE0, false);
        }

        // 示意图底栏
        gui.fill(bx, by + boxH - 12, bx + boxW, by + boxH, 0xFF1B1D22);
        gui.drawString(font, "= 示例值", bx + 4, by + boxH - 10, 0xFF9AC8A8, false);

        // 左下：信号颜色图例
        int legY = diagY + 118;
        gui.fill(diagX + 4, legY, diagX + diagW - 4, legY + 1, 0xFF4A3828);
        gui.drawString(font, "引脚信号图例", diagX + 8, legY + 5, 0xFFF2D272, false);
        drawLegendItem(gui, font, diagX + 8, legY + 18, 0xFFE6B84C, "数值 / 通用 IO");
        drawLegendItem(gui, font, diagX + 8, legY + 31, 0xFF5CE1E6, "布尔逻辑 (0/1)");
        drawLegendItem(gui, font, diagX + 8, legY + 44, 0xFF7BE09C, "物品 / 标签 / 过滤器");
        drawLegendItem(gui, font, diagX + 8, legY + 57, 0xFFC77DFF, "时序 / 脉冲触发");

        // 右栏：文字详细介绍
        int tx = diagX + diagW + 10;
        int ty = diagY + 2;
        int tw = sx + PANEL_W - tx - 10;

        gui.drawString(font, "功能说明", tx, ty, 0xFFF2D272, false);
        ty += 12;
        String desc = type.getDescription();
        if (desc == null || desc.isBlank()) desc = "该节点参与程序图信号计算与控制。";
        for (FormattedCharSequence line : font.split(Component.literal(desc), tw)) {
            gui.drawString(font, line, tx, ty, 0xFFEFE8D8, false);
            ty += 10;
        }

        ty += 5;
        gui.drawString(font, "引脚与数据流", tx, ty, 0xFFF2D272, false);
        ty += 12;
        String ioLine = "输入 (" + inNames.length + "): " + (inNames.length == 0 ? "无" : String.join("、", inNames));
        for (FormattedCharSequence line : font.split(Component.literal(ioLine), tw)) {
            gui.drawString(font, line, tx, ty, 0xFFD2CCC0, false);
            ty += 10;
        }
        String outLine = "输出 (" + outNames.length + "): " + (outNames.length == 0 ? "无" : String.join("、", outNames));
        for (FormattedCharSequence line : font.split(Component.literal(outLine), tw)) {
            gui.drawString(font, line, tx, ty, 0xFFD2CCC0, false);
            ty += 10;
        }

        ty += 5;
        gui.drawString(font, "使用技巧", tx, ty, 0xFFF2D272, false);
        ty += 12;
        for (String tip : usageTipsFor(type)) {
            for (FormattedCharSequence line : font.split(Component.literal("• " + tip), tw)) {
                if (ty > sy + PANEL_H - 32) break;
                gui.drawString(font, line, tx, ty, 0xFFB8C4B8, false);
                ty += 10;
            }
        }

        if (closeBtn != null) {
            closeBtn.render(gui, mouseX, mouseY, partialTick);
        }
    }

    private static void drawLegendItem(GuiGraphics gui, Font font, int x, int y, int col, String label) {
        gui.fill(x, y + 1, x + 7, y + 8, 0xFF14161A);
        gui.fill(x + 1, y + 2, x + 6, y + 7, col);
        gui.drawString(font, label, x + 11, y + 1, 0xFFD8D4C8, false);
    }

    private static int headerColor(NodeType type) {
        return switch (type.getCategory()) {
            case IO -> 0xFF3E6A66;
            case MATH -> 0xFF7A5B2E;
            case LOGIC -> 0xFF3C6A4A;
            case TIMING -> 0xFF5D4678;
            case MODULE -> 0xFF4A5C7A;
            default -> 0xFF4C5562;
        };
    }

    private static List<String> usageTipsFor(NodeType type) {
        List<String> tips = new ArrayList<>();
        switch (type) {
            case ITEM_PARAM -> {
                tips.add("点击节点中部槽位打开物品选择面板，支持多物品与机械动力过滤器。");
                tips.add("可直接从 JEI/EMI 拖入物品；右键单个物品图标可直接移除。");
            }
            case ITEM_TAG_PARAM -> {
                tips.add("点击节点中部输入标签，例如 #forge:ingots/iron 或 #minecraft:logs。");
                tips.add("将输出连到「仓储物品查询」的物品输入端即可统计整类标签库存。");
            }
            case STOCK_ITEM_COUNT, STOCK_READ -> {
                tips.add("点击左侧槽位选物品/过滤器，点击右侧填写仓储连接器名称。");
                tips.add("未填名称或未设物品时，节点底栏会以琥珀色提示。");
            }
            case NET_DEVICE_READ, NET_DEVICE_ACTUATE -> {
                tips.add("点击中部填写设备名称/ID，或直接从左侧「设备」分类一键生成。");
                tips.add("控制类节点在无输入信号时不会强行改写目标设备状态。");
            }
            case CONSTANT -> {
                tips.add("点击中间数值手动输入，Shift+点击左右按 10 步进；右键可给常数命名。");
                tips.add("拖到二元运算节点上可自动融合为内联常数。");
            }
            default -> {
                tips.add("拖拽输出引脚到目标输入引脚建立连线，右键输入引脚快速断线。");
                tips.add("选中节点后可按 Ctrl+C / Ctrl+V 复制，Ctrl+Z / Ctrl+Y 撤销重做。");
            }
        }
        return tips;
    }
}
