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
 * 机械动力「显示链接器」原生贴图 GUI 公共绘制辅助类：
 * 1:1 原样复用机械动力原生 {@code create:textures/gui/display_link.png}（227×162，含右侧尖角尾翼 236×162），
 * 不再用纯色矩形覆盖中部原生凹槽，直接将图标、滚轮文本与输入框对齐到原版像素凹槽上。
 */
public final class CreateDisplayLinkGuiHelper {

    public static final ResourceLocation CREATE_DISPLAY_LINK_TEX =
            ResourceLocation.fromNamespaceAndPath("create", "textures/gui/display_link.png");

    public static final int NATIVE_W = 227;
    public static final int NATIVE_H = 162;
    public static final int NATIVE_BLIT_W = 236;
    public static final int HEADER_H = 16;
    public static final int FOOTER_H = 26;
    public static final int TRIM_W = 16;

    // 精确测量自 create:textures/gui/display_link.png (256x256) 的原生凹槽坐标
    public static final int SLOT_ICON_X = 36;
    public static final int SLOT_ICON_SIZE = 18;
    public static final int SLOT_BAR_X = 60;
    public static final int SLOT_BAR_W = 137;
    public static final int SLOT_BAR_H = 18;
    public static final int SLOT_ROW1_Y = 25;
    public static final int SLOT_ROW2_Y = 46;
    public static final int SLOT_ROW3_Y = 67;
    public static final int SLOT_BOT_Y = 104;

    public static final int CONFIRM_REL_X = 202;
    public static final int CONFIRM_REL_Y = 138;
    public static final int CONFIRM_SIZE = 18;

    public static final int COL_HEADER_TEXT = 0xFF3E2614;
    public static final int COL_SLATE_BG = 0xFF5C5C5C;
    public static final int COL_SLATE_DIVIDER = 0xFF464646;

    private CreateDisplayLinkGuiHelper() {
    }

    /**
     * 1:1 原样绘制机械动力原生 {@code display_link.png}（无纯色覆盖，完全保留原版凹槽、高光、分割线与确认按钮）。
     */
    public static void drawNativeDisplayLink(GuiGraphics gui, Font font, int x, int y,
                                             String title, int mouseX, int mouseY, ItemStack previewStack) {
        gui.blit(CREATE_DISPLAY_LINK_TEX, x, y, 0, 0, NATIVE_BLIT_W, NATIVE_H, 256, 256);

        // 居中标题文字
        int tw = font.width(title);
        gui.drawString(font, title, x + (NATIVE_W - tw) / 2, y + 4, COL_HEADER_TEXT, false);

        // 悬停时在原生确认按钮上叠一层轻微高光
        if (isMouseOverNativeConfirm(x, y, mouseX, mouseY)) {
            int cx = x + CONFIRM_REL_X;
            int cy = y + CONFIRM_REL_Y;
            gui.fill(cx, cy, cx + CONFIRM_SIZE, cy + CONFIRM_SIZE, 0x33FFFFFF);
        }

        // 右下角 3D 方块预览
        if (previewStack != null && !previewStack.isEmpty()) {
            PoseStack pose = gui.pose();
            pose.pushPose();
            pose.translate(x + NATIVE_BLIT_W + 4, y + NATIVE_H - 22, 100);
            pose.scale(2.4F, 2.4F, 2.4F);
            gui.renderItem(previewStack, 0, 0);
            pose.popPose();
        }
    }

    /**
     * 在原生 {@code display_link.png} 的 18×18 凹槽内绘制物品图标（不重绘槽位边框）。
     */
    public static void drawNativeSlotItem(GuiGraphics gui, int slotX, int slotY, ItemStack stack) {
        if (stack != null && !stack.isEmpty()) {
            gui.renderItem(stack, slotX + 1, slotY + 1);
        }
    }

    /**
     * 在原生 {@code display_link.png} 的 137×18 凹槽条内绘制文字与悬停高光（不重绘边框）。
     */
    public static void drawNativeSlotText(GuiGraphics gui, Font font, int barX, int barY, int barW, int barH,
                                          String text, boolean hovered, boolean enabled) {
        if (hovered && enabled) {
            gui.fill(barX + 1, barY + 1, barX + barW - 1, barY + barH - 1, 0x22FFFFFF);
        }
        String clipped = font.plainSubstrByWidth(text, Math.max(8, barW - 12));
        int col = enabled ? 0xFFF2F2F2 : 0xFFC2C2C2;
        gui.drawString(font, clipped, barX + 5, barY + (barH - 8) / 2, col, true);
    }

    public static boolean isMouseOverNativeConfirm(int x, int y, double mx, double my) {
        int cx = x + CONFIRM_REL_X;
        int cy = y + CONFIRM_REL_Y;
        return mx >= cx && mx <= cx + CONFIRM_SIZE && my >= cy && my <= cy + CONFIRM_SIZE;
    }

    /**
     * 兼容旧接口：绘制可拉伸的显示链接器风格窗体框架。
     */
    public static void drawDisplayLinkFrame(GuiGraphics gui, Font font, int x, int y, int w, int h,
                                            String title, int dividerRelY, int topNodeY, int botNodeY,
                                            int mouseX, int mouseY, ItemStack previewStack) {
        if (w == NATIVE_W && h == NATIVE_H) {
            drawNativeDisplayLink(gui, font, x, y, title, mouseX, mouseY, previewStack);
            return;
        }
        int bodyTop = y + HEADER_H;
        int bodyBot = y + h - FOOTER_H;
        int bodyH = Math.max(20, bodyBot - bodyTop);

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

        int tw = font.width(title);
        gui.drawString(font, title, x + (w - tw) / 2, y + 4, COL_HEADER_TEXT, false);

        if (isMouseOverConfirm(x, y, w, h, mouseX, mouseY)) {
            int cx = getConfirmBtnX(x, w);
            int cy = getConfirmBtnY(y, h);
            gui.fill(cx, cy, cx + 18, cy + 18, 0x33FFFFFF);
        }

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
        return y + h - FOOTER_H + 2;
    }

    public static boolean isMouseOverConfirm(int x, int y, int w, int h, double mx, double my) {
        if (w == NATIVE_W && h == NATIVE_H) {
            return isMouseOverNativeConfirm(x, y, mx, my);
        }
        int cx = getConfirmBtnX(x, w);
        int cy = getConfirmBtnY(y, h);
        return mx >= cx && mx <= cx + 18 && my >= cy && my <= cy + 18;
    }

    public static void drawIconSlot(GuiGraphics gui, int x, int y, ItemStack stack) {
        gui.fill(x - 1, y - 1, x + 21, y + 21, 0xFF3E3E3E);
        gui.fill(x, y, x + 20, y + 20, 0xFFEDEDED);
        gui.fill(x + 1, y + 1, x + 19, y + 19, 0xFF707070);
        gui.fill(x + 1, y + 1, x + 19, y + 2, 0xFF555555);
        if (stack != null && !stack.isEmpty()) {
            gui.renderItem(stack, x + 2, y + 2);
        }
    }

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
