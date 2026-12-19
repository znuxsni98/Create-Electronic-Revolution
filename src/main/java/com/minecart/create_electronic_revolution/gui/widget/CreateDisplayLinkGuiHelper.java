package com.minecart.create_electronic_revolution.gui.widget;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 机械动力「显示链接器」风格 GUI 公共绘制辅助类：
 * 直接复用机械动力原生 {@code create:textures/gui/display_link.png} 像素贴图（1:1 原生 227px 宽，支持任意纵向高度切片拼接），
 * 完整还原金黄标题栏、木纹侧边、银灰信号导管、石板灰主面板、底部确认条与右下角 3D 方块预览。
 */
public final class CreateDisplayLinkGuiHelper {

    public static final ResourceLocation CREATE_DISPLAY_LINK_TEX =
            ResourceLocation.fromNamespaceAndPath("create", "textures/gui/display_link.png");

    public static final int NATIVE_W = 227;
    public static final int HEADER_H = 16;
    public static final int FOOTER_H = 26;
    public static final int TRIM_W = 16;

    public static final int COL_HEADER_TEXT = 0xFF3E2614;
    public static final int COL_SLATE_BG = 0xFF5C5C5C;
    public static final int COL_SLATE_DIVIDER = 0xFF464646;

    private CreateDisplayLinkGuiHelper() {
    }

    /**
     * 绘制基于机械动力原生 {@code display_link.png} 的显示链接器风格窗体框架。
     * 建议传入 {@code w = 227}（原生像素宽度）以获得 1:1 无拉伸机械动力原版质感。
     */
    public static void drawDisplayLinkFrame(GuiGraphics gui, Font font, int x, int y, int w, int h,
                                            String title, int dividerRelY, int topNodeY, int botNodeY,
                                            int mouseX, int mouseY, ItemStack previewStack) {
        int bodyTop = y + HEADER_H;
        int bodyBot = y + h - FOOTER_H;
        int bodyH = Math.max(20, bodyBot - bodyTop);

        // 1. 直接绘制机械动力原生 display_link.png（当 w == 227 时 1:1 像素对齐；否则左右裁剪拼接）
        if (w == NATIVE_W) {
            // 顶部金黄标题栏 (0, 0, 227, 16)
            gui.blit(CREATE_DISPLAY_LINK_TEX, x, y, 0, 0, NATIVE_W, HEADER_H, 256, 256);

            // 中部木纹边 + 左侧导管 + 石板灰背景：纵向平铺贴图切片 (v=20..76, 高 56px)
            int curY = bodyTop;
            int remaining = bodyH;
            while (remaining > 0) {
                int sliceH = Math.min(56, remaining);
                gui.blit(CREATE_DISPLAY_LINK_TEX, x, curY, 0, 20, NATIVE_W, sliceH, 256, 256);
                curY += sliceH;
                remaining -= sliceH;
            }
            // 用干净的石板灰覆盖中部区域以清除原贴图中固定高度的预设凹槽，保留左右原生木纹边与导管
            gui.fill(x + TRIM_W + 1, bodyTop + 1, x + w - TRIM_W - 1, bodyBot - 1, COL_SLATE_BG);

            // 底部浅灰确认栏 + 右侧尖角尾翼 (0, 136, 236, 26)
            gui.blit(CREATE_DISPLAY_LINK_TEX, x, bodyBot, 0, 136, 236, FOOTER_H, 256, 256);
        } else {
            // 兼容非 227 宽度的界面：左半 + 中部拉伸 + 右半拼接
            int leftW = 32;
            int rightW = 42;
            int midW = Math.max(10, w - leftW - rightW);
            gui.blit(CREATE_DISPLAY_LINK_TEX, x, y, 0, 0, leftW, HEADER_H, 256, 256);
            gui.blit(CREATE_DISPLAY_LINK_TEX, x + leftW, y, midW, HEADER_H, 32, 0, 100, HEADER_H, 256, 256);
            gui.blit(CREATE_DISPLAY_LINK_TEX, x + w - rightW, y, NATIVE_W - rightW, 0, rightW, HEADER_H, 256, 256);

            int curY = bodyTop;
            int remaining = bodyH;
            while (remaining > 0) {
                int sliceH = Math.min(56, remaining);
                gui.blit(CREATE_DISPLAY_LINK_TEX, x, curY, 0, 20, TRIM_W + 2, sliceH, 256, 256);
                gui.blit(CREATE_DISPLAY_LINK_TEX, x + w - TRIM_W - 2, curY, NATIVE_W - TRIM_W - 2, 20, TRIM_W + 2, sliceH, 256, 256);
                curY += sliceH;
                remaining -= sliceH;
            }
            gui.fill(x + TRIM_W, bodyTop, x + w - TRIM_W, bodyBot, 0xFF424242);
            gui.fill(x + TRIM_W + 1, bodyTop + 1, x + w - TRIM_W - 1, bodyBot - 1, COL_SLATE_BG);

            gui.blit(CREATE_DISPLAY_LINK_TEX, x, bodyBot, 0, 136, leftW, FOOTER_H, 256, 256);
            gui.blit(CREATE_DISPLAY_LINK_TEX, x + leftW, bodyBot, midW, FOOTER_H, 32, 136, 100, FOOTER_H, 256, 256);
            gui.blit(CREATE_DISPLAY_LINK_TEX, x + w - rightW, bodyBot, NATIVE_W - rightW, 136, rightW + 9, FOOTER_H, 256, 256);
        }

        // 2. 居中标题文字
        int tw = font.width(title);
        gui.drawString(font, title, x + (w - tw) / 2, y + 4, COL_HEADER_TEXT, false);

        // 3. 左侧导管连接节点（覆盖在原生银灰导管上）
        int pipeX = x + 6;
        if (topNodeY > 0) {
            drawPipeNode(gui, pipeX, y + topNodeY, true);
        }
        if (botNodeY > 0) {
            drawPipeNode(gui, pipeX, y + botNodeY, false);
        }

        // 4. 上下分区线与向下三角箭头
        if (dividerRelY > HEADER_H && dividerRelY < h - FOOTER_H) {
            int innerL = x + TRIM_W + 1;
            int innerR = x + w - TRIM_W - 1;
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

        // 5. 确认「✓」按钮高亮与勾号（对齐原生 display_link.png 右下角按钮槽）
        int cx = getConfirmBtnX(x, w);
        int cy = getConfirmBtnY(y, h);
        boolean hov = isMouseOverConfirm(x, y, w, h, mouseX, mouseY);
        gui.fill(cx - 1, cy - 1, cx + 19, cy + 19, 0xFF3A3A3A);
        gui.fill(cx, cy, cx + 18, cy + 18, hov ? 0xFFAFAFAF : 0xFF989898);
        gui.fill(cx, cy, cx + 18, cy + 1, 0xFFE5E5E5);
        gui.fill(cx, cy, cx + 1, cy + 18, 0xFFE5E5E5);
        gui.fill(cx, cy + 17, cx + 18, cy + 18, 0xFF5A5A5A);
        gui.fill(cx + 17, cy, cx + 18, cy + 18, 0xFF5A5A5A);
        drawCheckmark(gui, cx + 4, cy + 5, hov ? 0xFFFFFFFF : 0xFFF2F2F2);

        // 6. 右下角 3D 方块预览
        if (previewStack != null && !previewStack.isEmpty()) {
            PoseStack pose = gui.pose();
            pose.pushPose();
            pose.translate(x + w + 14, y + h - 22, 100);
            pose.scale(2.4F, 2.4F, 2.4F);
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

    private static void drawPipeNode(GuiGraphics gui, int x, int y, boolean funnel) {
        gui.fill(x - 1, y - 1, x + 7, y + 7, 0xFF2B2016);
        gui.fill(x, y, x + 6, y + 6, 0xFFAFAFAF);
        gui.fill(x, y, x + 6, y + 1, 0xFFEAEAEA);
        gui.fill(x + 1, y + 2, x + 5, y + 4, funnel ? 0xFF7A7A7A : 0xFF8C8C8C);
    }

    private static void drawCheckmark(GuiGraphics gui, int x, int y, int color) {
        drawCheckPixels(gui, x + 1, y + 1, 0x66000000);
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
     * 绘制带白色边框的方块图标槽（20×20）。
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
        gui.fill(x, y, x + w, y + 1, 0xFF6A6A6A);
        gui.fill(x, y, x + 1, y + h, 0xFF6A6A6A);
        gui.fill(x, y + h - 1, x + w, y + h, 0xFFEAEAEA);
        gui.fill(x + w - 1, y, x + w, y + h, 0xFFEAEAEA);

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
        list.add(Component.literal("§8§o滚动选择"));
        return list;
    }
}
