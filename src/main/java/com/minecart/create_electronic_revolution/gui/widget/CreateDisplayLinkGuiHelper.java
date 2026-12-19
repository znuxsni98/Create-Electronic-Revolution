package com.minecart.create_electronic_revolution.gui.widget;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 机械动力「显示链接器」风格 GUI 公共绘制辅助类：
 * <ul>
 *   <li>顶部金黄羊皮纸标题栏 + 深褐外框；</li>
 *   <li>左右深木纹边框（左侧带竖向信号流导管与连接节点）；</li>
 *   <li>主面板石板灰底色 + 上下分区带向下箭头分隔线；</li>
 *   <li>方块图标凹槽、机械动力石板灰滚轮选择条与标准悬停列表提示框；</li>
 *   <li>底部浅灰状态条 + 右侧「✓」确认按钮 + 向右尖角尾翼 + 右下角 3D 方块预览。</li>
 * </ul>
 */
public final class CreateDisplayLinkGuiHelper {

    public static final int HEADER_H = 19;
    public static final int FOOTER_H = 26;
    public static final int TRIM_W = 16;

    // 颜色常量（还原机械动力 Display Link 界面）
    public static final int COL_OUTER = 0xFF1F1610;
    public static final int COL_HEADER_BG = 0xFFE6BC67;
    public static final int COL_HEADER_TOP = 0xFFF5D896;
    public static final int COL_HEADER_BOT = 0xFFB07F34;
    public static final int COL_HEADER_TEXT = 0xFF3E2614;

    public static final int COL_WOOD_BASE = 0xFF4C3621;
    public static final int COL_WOOD_LIGHT = 0xFF5A4129;
    public static final int COL_WOOD_DARK = 0xFF3D2A19;

    public static final int COL_SLATE_BG = 0xFF5C5C5C;
    public static final int COL_SLATE_BORDER = 0xFF424242;
    public static final int COL_SLATE_DIVIDER = 0xFF464646;

    public static final int COL_FOOTER_BG = 0xFFD4D4D4;
    public static final int COL_FOOTER_TOP = 0xFFF0F0F0;
    public static final int COL_FOOTER_BOT = 0xFF9A9A9A;

    private CreateDisplayLinkGuiHelper() {
    }

    /**
     * 绘制完整的机械动力显示链接器风格窗体框架。
     *
     * @param dividerRelY 分隔线相对窗口顶部 Y（传 <=0 则不画上下分区线）
     * @param topNodeY    左侧导管上节点相对顶部 Y
     * @param botNodeY    左侧导管下节点相对顶部 Y（<=0 则仅画单节点）
     */
    public static void drawDisplayLinkFrame(GuiGraphics gui, Font font, int x, int y, int w, int h,
                                            String title, int dividerRelY, int topNodeY, int botNodeY,
                                            int mouseX, int mouseY, ItemStack previewStack) {
        int bodyTop = y + HEADER_H;
        int bodyBot = y + h - FOOTER_H;

        // 1. 顶部金黄羊皮纸标题栏
        gui.fill(x - 1, y - 1, x + w + 1, bodyTop + 1, COL_OUTER);
        gui.fill(x, y, x + w, bodyTop, COL_HEADER_BG);
        gui.fill(x, y, x + w, y + 1, COL_HEADER_TOP);
        gui.fill(x, bodyTop - 1, x + w, bodyTop, COL_HEADER_BOT);
        int tw = font.width(title);
        gui.drawString(font, title, x + (w - tw) / 2, y + 6, COL_HEADER_TEXT, false);

        // 2. 中部主容器外框与左右木纹装饰边
        gui.fill(x - 1, bodyTop, x + w + 1, bodyBot, COL_OUTER);
        drawWoodTrim(gui, x, bodyTop, TRIM_W, bodyBot - bodyTop);
        drawWoodTrim(gui, x + w - TRIM_W, bodyTop, TRIM_W, bodyBot - bodyTop);

        // 左侧竖向银灰信号流导管
        int pipeX = x + TRIM_W / 2 - 1;
        gui.fill(pipeX - 1, bodyTop + 2, pipeX + 3, bodyBot - 2, 0xFF332619);
        gui.fill(pipeX, bodyTop + 2, pipeX + 2, bodyBot - 2, 0xFFB8B8B8);
        gui.fill(pipeX, bodyTop + 2, pipeX + 1, bodyBot - 2, 0xFFE2E2E2);
        if (topNodeY > 0) {
            drawPipeNode(gui, pipeX - 2, y + topNodeY, true);
        }
        if (botNodeY > 0) {
            drawPipeNode(gui, pipeX - 2, y + botNodeY, false);
        }

        // 3. 中部石板灰内容区
        int innerL = x + TRIM_W;
        int innerR = x + w - TRIM_W;
        gui.fill(innerL, bodyTop, innerR, bodyBot, COL_SLATE_BORDER);
        gui.fill(innerL + 1, bodyTop + 1, innerR - 1, bodyBot - 1, COL_SLATE_BG);

        // 上下分区线与中间向下箭头
        if (dividerRelY > HEADER_H && dividerRelY < h - FOOTER_H) {
            int dy = y + dividerRelY;
            gui.fill(innerL + 2, dy, innerR - 2, dy + 1, COL_SLATE_DIVIDER);
            gui.fill(innerL + 2, dy + 1, innerR - 2, dy + 2, 0xFF6B6B6B);
            int cx = (innerL + innerR) / 2;
            gui.fill(cx - 4, dy, cx + 5, dy + 2, COL_SLATE_BG);
            gui.fill(cx - 3, dy + 1, cx + 4, dy + 2, COL_SLATE_DIVIDER);
            gui.fill(cx - 2, dy + 2, cx + 3, dy + 3, COL_SLATE_DIVIDER);
            gui.fill(cx - 1, dy + 3, cx + 2, dy + 4, COL_SLATE_DIVIDER);
            gui.fill(cx, dy + 4, cx + 1, dy + 5, COL_SLATE_DIVIDER);
        }

        // 4. 底部浅灰确认栏 + 右侧尖角尾翼
        gui.fill(x - 1, bodyBot, x + w + 1, y + h + 1, COL_OUTER);
        gui.fill(x, bodyBot + 1, x + w, y + h, COL_FOOTER_BG);
        gui.fill(x, bodyBot + 1, x + w, bodyBot + 2, COL_FOOTER_TOP);
        gui.fill(x, y + h - 1, x + w, y + h, COL_FOOTER_BOT);

        // 确认按钮左侧竖向分割线
        int btnAreaX = x + w - 32;
        gui.fill(btnAreaX, bodyBot + 3, btnAreaX + 1, y + h - 2, 0xFF9C9C9C);
        gui.fill(btnAreaX + 1, bodyBot + 3, btnAreaX + 2, y + h - 2, 0xFFF2F2F2);

        // 右侧尖角箭头尾翼（还原机械动力界面右侧小三角）
        int tabCy = bodyBot + FOOTER_H / 2;
        for (int i = 0; i < 8; i++) {
            int half = 8 - i;
            gui.fill(x + w + i, tabCy - half - 1, x + w + i + 1, tabCy + half + 1, COL_OUTER);
            gui.fill(x + w + i, tabCy - half, x + w + i + 1, tabCy + half, COL_FOOTER_BG);
        }

        // 5. 确认「✓」按钮（位置固定：x + w - 25, bodyBot + 4, 18×18）
        int cx = getConfirmBtnX(x, w);
        int cy = getConfirmBtnY(y, h);
        boolean hov = isMouseOverConfirm(x, y, w, h, mouseX, mouseY);
        gui.fill(cx - 1, cy - 1, cx + 19, cy + 19, 0xFF3A3A3A);
        gui.fill(cx, cy, cx + 18, cy + 18, hov ? 0xFFAFAFAF : 0xFF989898);
        gui.fill(cx, cy, cx + 18, cy + 1, 0xFFE5E5E5);
        gui.fill(cx, cy, cx + 1, cy + 18, 0xFFE5E5E5);
        gui.fill(cx, cy + 17, cx + 18, cy + 18, 0xFF5A5A5A);
        gui.fill(cx + 17, cy, cx + 18, cy + 18, 0xFF5A5A5A);
        // 白色像素勾号
        drawCheckmark(gui, cx + 4, cy + 5, hov ? 0xFFFFFFFF : 0xFFF2F2F2);

        // 6. 右下角 3D 方块预览（仿机械动力 Display Link 图标）
        if (previewStack != null && !previewStack.isEmpty()) {
            PoseStack pose = gui.pose();
            pose.pushPose();
            pose.translate(x + w + 14, y + h - 22, 100);
            pose.scale(2.5F, 2.5F, 2.5F);
            gui.renderItem(previewStack, 0, 0);
            pose.popPose();
        }
    }

    public static int getConfirmBtnX(int x, int w) {
        return x + w - 25;
    }

    public static int getConfirmBtnY(int y, int h) {
        return y + h - FOOTER_H + 4;
    }

    public static boolean isMouseOverConfirm(int x, int y, int w, int h, double mx, double my) {
        int cx = getConfirmBtnX(x, w);
        int cy = getConfirmBtnY(y, h);
        return mx >= cx && mx <= cx + 18 && my >= cy && my <= cy + 18;
    }

    private static void drawWoodTrim(GuiGraphics gui, int x, int y, int w, int h) {
        gui.fill(x, y, x + w, y + h, COL_WOOD_BASE);
        // 细密斜纹木格纹理
        for (int py = y; py < y + h; py += 2) {
            for (int px = x; px < x + w; px += 2) {
                boolean alt = (((px - x) / 2 + (py - y) / 2) & 1) == 0;
                gui.fill(px, py, Math.min(px + 1, x + w), Math.min(py + 1, y + h), alt ? COL_WOOD_LIGHT : COL_WOOD_DARK);
            }
        }
    }

    private static void drawPipeNode(GuiGraphics gui, int x, int y, boolean funnel) {
        gui.fill(x - 1, y - 1, x + 7, y + 7, 0xFF2B2016);
        gui.fill(x, y, x + 6, y + 6, 0xFFAFAFAF);
        gui.fill(x, y, x + 6, y + 1, 0xFFEAEAEA);
        gui.fill(x + 1, y + 2, x + 5, y + 4, funnel ? 0xFF7A7A7A : 0xFF8C8C8C);
    }

    private static void drawCheckmark(GuiGraphics gui, int x, int y, int color) {
        // 阴影
        int sh = 0x66000000;
        drawCheckPixels(gui, x + 1, y + 1, sh);
        drawCheckPixels(gui, x, y, color);
    }

    private static void drawCheckPixels(GuiGraphics gui, int x, int y, int c) {
        gui.fill(x, y + 4, x + 2, y + 6, c);
        gui.fill(x + 1, y + 5, x + 3, y + 7, c);
        gui.fill(x + 2, y + 6, x + 4, y + 8, c);
        gui.fill(x + 3, y + 5, x + 5, y + 7, c);
        gui.fill(x + 4, y + 4, x + 6, y + 6, c);
        gui.fill(x + 5, y + 3, x + 7, y + 5, c);
        gui.fill(x + 6, y + 2, x + 8, y + 4, c);
        gui.fill(x + 7, y + 1, x + 9, y + 3, c);
        gui.fill(x + 8, y, x + 10, y + 2, c);
    }

    /**
     * 绘制带白色边框的方块图标槽（22×22）。
     */
    public static void drawIconSlot(GuiGraphics gui, int x, int y, ItemStack stack) {
        gui.fill(x - 1, y - 1, x + 21, y + 21, 0xFF3E3E3E);
        gui.fill(x, y, x + 20, y + 20, 0xFFEDEDED);
        gui.fill(x + 1, y + 1, x + 19, y + 19, 0xFF707070);
        gui.fill(x + 1, y + 1, x + 19, y + 2, 0xFF555555);
        if (stack != null && !stack.isEmpty()) {
            gui.renderItem(stack, x + 2, y + 2);
        }
    }

    /**
     * 绘制机械动力风格石板灰滚轮选择条（带左侧小三角箭头）。
     */
    public static void drawScrollBar(GuiGraphics gui, Font font, int x, int y, int w, int h,
                                     String text, boolean hovered, boolean enabled) {
        int bg = !enabled ? 0xFF747474 : (hovered ? 0xFF9E9E9E : 0xFF8C8C8C);
        gui.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF3E3E3E);
        gui.fill(x, y, x + w, y + h, bg);
        // 内凹上/左阴影，下/右亮边（机械动力标志性控件质感）
        gui.fill(x, y, x + w, y + 1, 0xFF6A6A6A);
        gui.fill(x, y, x + 1, y + h, 0xFF6A6A6A);
        gui.fill(x, y + h - 1, x + w, y + h, 0xFFEAEAEA);
        gui.fill(x + w - 1, y, x + w, y + h, 0xFFEAEAEA);

        // 左侧小三角指示箭头
        if (enabled) {
            int ay = y + h / 2;
            gui.fill(x - 3, ay - 2, x - 2, ay + 3, 0xFFEAEAEA);
            gui.fill(x - 4, ay - 1, x - 3, ay + 2, 0xFFEAEAEA);
            gui.fill(x - 5, ay, x - 4, ay + 1, 0xFFEAEAEA);
        }

        String clipped = font.plainSubstrByWidth(text, Math.max(8, w - 10));
        int col = enabled ? 0xFFF2F2F2 : 0xFFB8B8B8;
        gui.drawString(font, clipped, x + 6, y + (h - 8) / 2 + 1, col, true);
    }

    /**
     * 构造机械动力风格的滚轮选项 Tooltip（-> 当前项 / > 其他项 / 滚动选择）。
     */
    public static List<Component> buildScrollTooltip(String header, String[] options, int selectedIdx) {
        List<Component> list = new ArrayList<>();
        list.add(Component.literal("§9" + header));
        int maxShow = Math.min(options.length, 8);
        int start = 0;
        if (options.length > maxShow) {
            start = Math.max(0, Math.min(options.length - maxShow, selectedIdx - maxShow / 2));
        }
        for (int i = start; i < start + maxShow; i++) {
            if (i == selectedIdx) {
                list.add(Component.literal("§f-> " + options[i]));
            } else {
                list.add(Component.literal("§7> " + options[i]));
            }
        }
        if (options.length > maxShow) {
            list.add(Component.literal("§8... 共 " + options.length + " 项"));
        }
        list.add(Component.literal("§8§o滚动选择 / 点击切换"));
        return list;
    }
}
