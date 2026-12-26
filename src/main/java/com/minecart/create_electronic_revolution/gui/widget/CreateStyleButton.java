package com.minecart.create_electronic_revolution.gui.widget;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/**
 * 纯正机械动力风格立体斜角按钮（替代原版灰石按钮）。
 *
 * <p>支持木质顶栏/标签按钮、深胡桃木元件条目（带左侧分类色条）以及黄铜高亮激活态。</p>
 */
public class CreateStyleButton extends Button {

    public enum Style {
        /** 羊皮纸顶栏与分类标签使用的胡桃木立体按钮 */
        WOOD,
        /** 左侧元件列表使用的深木槽卡片按钮（可附带左侧分类色条） */
        PALETTE_ITEM,
        /** 黄铜强调按钮（如开机/激活状态） */
        BRASS
    }

    private Style style;
    private boolean selected = false;
    private int accentColor = 0;

    public CreateStyleButton(int x, int y, int width, int height, Component message,
                             OnPress onPress, Style style) {
        super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
        this.style = style;
    }

    public CreateStyleButton withAccent(int color) {
        this.accentColor = color;
        return this;
    }

    public void setSelected(boolean selected) {
        this.selected = selected;
    }

    public boolean isSelected() {
        return selected;
    }

    public void setStyle(Style style) {
        this.style = style;
    }

    @Override
    protected void renderWidget(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();
        boolean hovered = this.isHoveredOrFocused();

        int border = 0xFF2B1C14;
        int fill;
        int topBevel;
        int bottomShadow;
        int textColor;

        if (!this.active) {
            fill = 0xFF4A3D34;
            topBevel = 0xFF5B4C42;
            bottomShadow = 0xFF332822;
            textColor = 0xFF8C7E72;
        } else if (selected || style == Style.BRASS) {
            fill = hovered ? 0xFFD9B664 : 0xFFC5A04E;
            topBevel = 0xFFECD38E;
            bottomShadow = 0xFF8C6B2C;
            textColor = 0xFF2B1C14;
        } else if (style == Style.PALETTE_ITEM) {
            fill = hovered ? 0xFF5F4638 : 0xFF4B362A;
            topBevel = hovered ? 0xFF7B5D4B : 0xFF634839;
            bottomShadow = 0xFF2F2119;
            textColor = hovered ? 0xFFFFF4DC : 0xFFEAE0CE;
        } else {
            // WOOD
            fill = hovered ? 0xFF8C664E : 0xFF755440;
            topBevel = hovered ? 0xFFA97F63 : 0xFF916A52;
            bottomShadow = 0xFF4A3326;
            textColor = hovered ? 0xFFFFF6E4 : 0xFFF2E6D0;
        }

        // 外边框
        gui.fill(x, y, x + w, y + h, border);
        // 主底色
        gui.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
        // 上/左高光斜角
        gui.fill(x + 1, y + 1, x + w - 1, y + 2, topBevel);
        gui.fill(x + 1, y + 1, x + 2, y + h - 1, topBevel);
        // 下/右暗部斜角
        gui.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, bottomShadow);
        gui.fill(x + w - 2, y + 1, x + w - 1, y + h - 1, bottomShadow);

        // 元件卡片左侧分类色条
        int textLeftPad = 0;
        if (style == Style.PALETTE_ITEM && accentColor != 0) {
            gui.fill(x + 1, y + 1, x + 4, y + h - 1, accentColor);
            textLeftPad = 3;
        }

        // 选中态四角黄铜铆钉
        if (selected) {
            gui.fill(x + 2, y + 2, x + 3, y + 3, 0xFFFFF3C4);
            gui.fill(x + w - 3, y + 2, x + w - 2, y + 3, 0xFFFFF3C4);
        }

        Font font = Minecraft.getInstance().font;
        String text = getMessage().getString();
        int leftPad = (accentColor != 0) ? 6 : 3;
        int rightPad = 3;
        int availW = Math.max(4, w - leftPad - rightPad);
        int textW = font.width(text);
        int ty = y + (h - 8) / 2;

        if (textW <= availW) {
            int tx = x + leftPad + (availW - textW) / 2;
            gui.drawString(font, text, tx, ty, textColor, style != Style.BRASS && !selected);
        } else {
            // 长文字自动左右往返平滑滚动（带两端停顿与裁剪）
            int overflow = textW - availW;
            double speedPxPerSec = 26.0;
            double travelSec = overflow / speedPxPerSec;
            double pauseSec = 0.85;
            double halfCycle = pauseSec + travelSec + pauseSec;
            double t = ((System.currentTimeMillis() / 1000.0) % (halfCycle * 2.0));
            double frac;
            if (t < halfCycle) {
                double lt = t - pauseSec;
                frac = Math.max(0.0, Math.min(1.0, lt / Math.max(0.01, travelSec)));
            } else {
                double lt = (t - halfCycle) - pauseSec;
                frac = 1.0 - Math.max(0.0, Math.min(1.0, lt / Math.max(0.01, travelSec)));
            }
            int scrollX = (int) Math.round(overflow * frac);
            gui.enableScissor(x + leftPad, y + 1, x + w - rightPad, y + h - 1);
            gui.drawString(font, text, x + leftPad - scrollX, ty, textColor, style != Style.BRASS && !selected);
            gui.disableScissor();
        }
    }
}
