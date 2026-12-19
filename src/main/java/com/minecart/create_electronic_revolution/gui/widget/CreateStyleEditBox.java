package com.minecart.create_electronic_revolution.gui.widget;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/**
 * 机械动力羊皮纸风格输入框（参考包裹地址输入框）：
 * 暖白羊皮纸底色、上下浅棕内凹边线、深褐锐利外框、深墨色无阴影文字与柔和占位提示字。
 */
public class CreateStyleEditBox extends EditBox {

    private static final int COL_OUTER_BORDER = 0xFF1A1510;
    private static final int COL_FOCUS_ACCENT = 0xFFD4A048;
    private static final int COL_TOP_BEVEL = 0xFFE6DCC4;
    private static final int COL_BG_IDLE = 0xFFF6F1E1;
    private static final int COL_BG_FOCUSED = 0xFFFFFDF2;
    private static final int COL_BOTTOM_GROOVE = 0xFFD6C8A8;
    private static final int COL_TEXT_INK = 0xFF3A2618;
    private static final int COL_PLACEHOLDER = 0xFFB0A088;
    private static final int COL_CURSOR = 0xFF3A2618;
    private static final int COL_SELECTION = 0x55D4A048;

    private final Font boxFont;
    private String placeholder = "";
    private int frameTick = 0;

    public CreateStyleEditBox(Font font, int x, int y, int width, int height, Component message) {
        super(font, x, y, width, height, message);
        this.boxFont = font;
        this.setBordered(false);
        this.setTextColor(0x3A2618);
        this.setTextColorUneditable(0x7A6A56);
    }

    public CreateStyleEditBox withPlaceholder(String text) {
        this.placeholder = text == null ? "" : text;
        return this;
    }

    @Override
    public void tick() {
        super.tick();
        frameTick++;
    }

    @Override
    public void renderWidget(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        if (!this.isVisible()) {
            return;
        }
        int x = this.getX();
        int y = this.getY();
        int w = this.getWidth();
        int h = this.getHeight();
        boolean focused = this.isFocused();
        boolean hovered = this.isHoveredOrFocused();

        // 1. 外框（深黑褐边框 + 聚焦时内侧黄铜微光）
        gui.fill(x, y, x + w, y + h, COL_OUTER_BORDER);
        if (focused) {
            gui.fill(x + 1, y + 1, x + w - 1, y + h - 1, COL_FOCUS_ACCENT);
            gui.fill(x + 2, y + 2, x + w - 2, y + h - 2, COL_BG_FOCUSED);
        } else {
            gui.fill(x + 1, y + 1, x + w - 1, y + h - 1, hovered ? COL_BG_FOCUSED : COL_BG_IDLE);
        }

        // 2. 羊皮纸上下细沟槽（仿机械动力包裹地址栏）
        if (h >= 12) {
            gui.fill(x + 2, y + 2, x + w - 2, y + 3, COL_TOP_BEVEL);
            gui.fill(x + 2, y + h - 3, x + w - 2, y + h - 2, COL_BOTTOM_GROOVE);
        }

        // 3. 文本 / 占位符 / 光标（无阴影深墨色）
        String value = this.getValue();
        int innerLeft = x + 5;
        int innerRight = x + w - 5;
        int availW = Math.max(8, innerRight - innerLeft);
        int textY = y + (h - 8) / 2 + 1;

        if (value.isEmpty()) {
            if (!placeholder.isEmpty()) {
                String ph = boxFont.plainSubstrByWidth(placeholder, availW);
                gui.drawString(boxFont, ph, innerLeft, textY, COL_PLACEHOLDER, false);
            }
            if (focused && (frameTick / 6) % 2 == 0) {
                gui.fill(innerLeft, textY - 1, innerLeft + 1, textY + 9, COL_CURSOR);
            }
            return;
        }

        int cursor = Math.max(0, Math.min(value.length(), this.getCursorPosition()));
        // 简单的水平滚动窗口，确保光标始终可见
        int startIdx = 0;
        if (boxFont.width(value) > availW) {
            String beforeCursor = value.substring(0, cursor);
            while (startIdx < cursor && boxFont.width(beforeCursor.substring(startIdx)) > availW - 4) {
                startIdx++;
            }
        }
        String visible = boxFont.plainSubstrByWidth(value.substring(startIdx), availW);
        gui.drawString(boxFont, visible, innerLeft, textY, COL_TEXT_INK, false);

        // 光标绘制
        if (focused && (frameTick / 6) % 2 == 0) {
            int relCursor = Math.max(0, Math.min(visible.length(), cursor - startIdx));
            int cursorX = innerLeft + boxFont.width(visible.substring(0, relCursor));
            cursorX = Math.min(cursorX, innerRight);
            gui.fill(cursorX, textY - 1, cursorX + 1, textY + 9, COL_CURSOR);
        }
    }
}
