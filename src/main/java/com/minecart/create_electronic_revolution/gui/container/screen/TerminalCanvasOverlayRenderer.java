package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.computer.graph.NodeGraph;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/**
 * 控制终端画布标注层渲染与命中检测辅助类（从 {@link ControlTerminalScreen} 拆分）：
 * 负责标签框（LabelBox）与便签（StickyNote）的绘制与坐标命中检测。
 */
final class TerminalCanvasOverlayRenderer {

    private TerminalCanvasOverlayRenderer() {}

    static void renderLabelBoxes(GuiGraphics gui, Font font, NodeGraph target,
                                 double viewMinX, double viewMinY, double viewMaxX, double viewMaxY,
                                 boolean draggingNewLabelBox,
                                 double newLabelStartWX, double newLabelStartWY,
                                 double newLabelCurWX, double newLabelCurWY) {
        for (NodeGraph.LabelBox box : target.getLabelBoxes()) {
            if (box.x + box.w < viewMinX || box.x > viewMaxX || box.y + box.h < viewMinY || box.y > viewMaxY) {
                continue;
            }
            int rgb = box.color & 0x00FFFFFF;
            gui.fill(box.x, box.y, box.x + box.w, box.y + box.h, rgb | 0x26000000);
            gui.fill(box.x, box.y, box.x + box.w, box.y + 14, rgb | 0x44000000);
            int border = rgb | 0xAA000000;
            gui.fill(box.x, box.y, box.x + box.w, box.y + 1, border);
            gui.fill(box.x, box.y + box.h - 1, box.x + box.w, box.y + box.h, border);
            gui.fill(box.x, box.y, box.x + 1, box.y + box.h, border);
            gui.fill(box.x + box.w - 1, box.y, box.x + box.w, box.y + box.h, border);
            String title = (box.title == null || box.title.isEmpty()) ? "标签框" : box.title;
            gui.drawString(font, Component.literal(title), box.x + 4, box.y + 3, 0xFFFFFFFF, true);
            int px = box.x + box.w - 12;
            int py = box.y + 2;
            gui.fill(px, py, px + 10, py + 10, box.pinned ? 0xCC7A5618 : 0x661E1812);
            gui.drawString(font, box.pinned ? "固" : "○", px + 1, py + 1, box.pinned ? 0xFFFFE066 : 0xFFB8B0A0, false);
            int hx = box.x + box.w - 8;
            int hy = box.y + box.h - 8;
            gui.fill(hx + 5, hy + 1, hx + 7, hy + 7, border);
            gui.fill(hx + 1, hy + 5, hx + 7, hy + 7, border);
            gui.fill(hx + 3, hy + 3, hx + 5, hy + 5, border);
        }
        if (draggingNewLabelBox) {
            int bx = (int) Math.round(Math.min(newLabelStartWX, newLabelCurWX));
            int by = (int) Math.round(Math.min(newLabelStartWY, newLabelCurWY));
            int bw = Math.max(20, (int) Math.round(Math.abs(newLabelCurWX - newLabelStartWX)));
            int bh = Math.max(20, (int) Math.round(Math.abs(newLabelCurWY - newLabelStartWY)));
            gui.fill(bx, by, bx + bw, by + bh, 0x33F2D272);
            gui.fill(bx, by, bx + bw, by + 1, 0xFFF2D272);
            gui.fill(bx, by + bh - 1, bx + bw, by + bh, 0xFFF2D272);
            gui.fill(bx, by, bx + 1, by + bh, 0xFFF2D272);
            gui.fill(bx + bw - 1, by, bx + bw, by + bh, 0xFFF2D272);
            gui.drawString(font, bw + "×" + bh, bx + 4, by + 4, 0xFFF2D272, true);
        }
    }

    static NodeGraph.LabelBox findLabelBoxAt(NodeGraph target, double wx, double wy) {
        List<NodeGraph.LabelBox> boxes = target.getLabelBoxes();
        for (int i = boxes.size() - 1; i >= 0; i--) {
            NodeGraph.LabelBox b = boxes.get(i);
            if (wx >= b.x && wx <= b.x + b.w && wy >= b.y && wy <= b.y + b.h) {
                return b;
            }
        }
        return null;
    }

    static NodeGraph.LabelBox findLabelBoxById(NodeGraph target, int id) {
        for (NodeGraph.LabelBox b : target.getLabelBoxes()) {
            if (b.id == id) return b;
        }
        return null;
    }

    static NodeGraph.StickyNote findStickyNoteAt(NodeGraph target, double wx, double wy) {
        List<NodeGraph.StickyNote> notes = target.getStickyNotes();
        for (int i = notes.size() - 1; i >= 0; i--) {
            NodeGraph.StickyNote n = notes.get(i);
            if (wx >= n.x && wx <= n.x + n.w && wy >= n.y && wy <= n.y + n.h) {
                return n;
            }
        }
        return null;
    }

    static NodeGraph.StickyNote findStickyNoteById(NodeGraph target, int id) {
        for (NodeGraph.StickyNote n : target.getStickyNotes()) {
            if (n.id == id) return n;
        }
        return null;
    }

    static void renderStickyNotes(GuiGraphics gui, Font font, NodeGraph target,
                                  double viewMinX, double viewMinY, double viewMaxX, double viewMaxY) {
        for (NodeGraph.StickyNote note : target.getStickyNotes()) {
            if (note.x + note.w < viewMinX || note.x > viewMaxX || note.y + note.h < viewMinY || note.y > viewMaxY) {
                continue;
            }
            int rgb = note.color & 0x00FFFFFF;
            int r = (rgb >> 16) & 0xFF;
            int g = (rgb >> 8) & 0xFF;
            int b = rgb & 0xFF;
            int bodyCol = 0xEE000000 | rgb;
            int headerCol = 0xFF000000 | (((r * 82) / 100) << 16) | (((g * 82) / 100) << 8) | ((b * 82) / 100);
            int borderCol = 0xFF000000 | (((r * 62) / 100) << 16) | (((g * 62) / 100) << 8) | ((b * 62) / 100);

            gui.fill(note.x + 2, note.y + 2, note.x + note.w + 2, note.y + note.h + 2, 0x44000000);
            gui.fill(note.x, note.y, note.x + note.w, note.y + note.h, bodyCol);
            gui.fill(note.x, note.y, note.x + note.w, note.y + 12, headerCol);
            gui.fill(note.x, note.y, note.x + note.w, note.y + 1, borderCol);
            gui.fill(note.x, note.y + note.h - 1, note.x + note.w, note.y + note.h, borderCol);
            gui.fill(note.x, note.y, note.x + 1, note.y + note.h, borderCol);
            gui.fill(note.x + note.w - 1, note.y, note.x + note.w, note.y + note.h, borderCol);
            gui.fill(note.x + note.w - 7, note.y + note.h - 7, note.x + note.w - 1, note.y + note.h - 1, headerCol);
            gui.drawString(font, "便签", note.x + 4, note.y + 2, 0xFF3A2C1A, false);
            int npx = note.x + note.w - 12;
            int npy = note.y + 1;
            gui.fill(npx, npy, npx + 10, npy + 10, note.pinned ? 0xCC7A5618 : 0x443A2C1A);
            gui.drawString(font, note.pinned ? "固" : "○", npx + 1, npy + 1, note.pinned ? 0xFFFFE066 : 0xFF4A3A24, false);

            String rawText = (note.text == null || note.text.isEmpty()) ? "双击或右键编辑便签" : note.text;
            int textColor = (note.text == null || note.text.isEmpty()) ? 0xFF6B5D4A : 0xFF231C14;
            int maxLineW = Math.max(24, note.w - 10);
            int curY = note.y + 15;
            int maxY = note.y + note.h - 10;
            String[] paragraphs = rawText.split("\n", -1);
            outer:
            for (String para : paragraphs) {
                if (para.isEmpty()) {
                    curY += 10;
                    if (curY > maxY) break;
                    continue;
                }
                for (FormattedCharSequence line : font.split(Component.literal(para), maxLineW)) {
                    if (curY > maxY) break outer;
                    gui.drawString(font, line, note.x + 5, curY, textColor, false);
                    curY += 10;
                }
            }
        }
    }
}
