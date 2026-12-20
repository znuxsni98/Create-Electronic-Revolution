package com.minecart.create_electronic_revolution.gui.widget;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * 机械动力（Create 6.0）物流风格贴图 GUI 绘制工具：
 * 使用像素艺术贴图 {@code textures/gui/logistics_panel.png}（256×256）进行九宫格/平铺拼接，
 * 复刻工厂仪表、红石请求器与仓储管理员的蓝钢铆钉顶栏、横纹木板主体、金属灰尖尾底栏、
 * 凹陷暗木槽、麻绳纸质挂签以及右下角 3D 方块预览。
 */
public final class CreateLogisticsGuiHelper {

    public static final ResourceLocation LOGISTICS_TEX =
            ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "textures/gui/logistics_panel.png");

    public static final int HEADER_H = 22;
    public static final int FOOTER_H = 28;
    public static final int TAG_H = 22;

    private CreateLogisticsGuiHelper() {
    }

    /**
     * 绘制完整机械动力物流风格窗口（顶栏 + 横纹木板主体 + 金属尖尾底栏 + 可选右下角 3D 方块预览）。
     */
    public static void drawLogisticsWindow(GuiGraphics gui, Font font, int x, int y, int w, int h,
                                           String title, @Nullable ItemStack previewStack,
                                           boolean useParchmentHeader) {
        // 1. 顶栏（蓝钢铆钉栏 或 羊皮纸缎带栏）
        if (useParchmentHeader) {
            drawParchmentBanner(gui, x - 4, y, w + 8);
        } else {
            drawSteelHeader(gui, x, y, w);
        }

        // 2. 横纹木板主体（精确平铺，不拉伸木纹）
        int bodyTop = y + HEADER_H;
        int bodyBot = y + h - FOOTER_H;
        if (bodyBot > bodyTop) {
            drawWoodPlankBody(gui, x, bodyTop, w, bodyBot - bodyTop);
        }

        // 3. 底部金属灰确认栏（含机械动力标志性右侧尖角尾翼）
        drawMetallicFooter(gui, x, y + h - FOOTER_H, w);

        // 4. 顶栏标题文字
        if (title != null && !title.isEmpty()) {
            int tw = font.width(title);
            int tx = x + Math.max(12, (w - tw) / 2);
            int textCol = useParchmentHeader ? 0xFF3E2614 : 0xFFF4F7FA;
            gui.drawString(font, title, tx, y + 7, textCol, !useParchmentHeader);
        }

        // 5. 右下角 3D 方块预览（复用 Create 物流窗口经典装饰）
        if (previewStack != null && !previewStack.isEmpty()) {
            PoseStack pose = gui.pose();
            pose.pushPose();
            pose.translate(x + w + 12, y + h - 34, 100);
            pose.scale(2.3F, 2.3F, 2.3F);
            gui.renderItem(previewStack, 0, 0);
            pose.popPose();
        }
    }

    /** 蓝钢铆钉顶栏（u=0..128, v=0..22，左帽 12px + 平铺中段 + 右帽 12px） */
    public static void drawSteelHeader(GuiGraphics gui, int x, int y, int w) {
        int cap = 12;
        gui.blit(LOGISTICS_TEX, x, y, 0, 0, cap, HEADER_H, 256, 256);
        int curX = x + cap;
        int endX = x + w - cap;
        while (curX < endX) {
            int seg = Math.min(104, endX - curX);
            gui.blit(LOGISTICS_TEX, curX, y, 12, 0, seg, HEADER_H, 256, 256);
            curX += seg;
        }
        gui.blit(LOGISTICS_TEX, x + w - cap, y, 116, 0, cap, HEADER_H, 256, 256);
    }

    /** 羊皮纸燕尾缎带顶栏（u=0..128, v=196..218） */
    public static void drawParchmentBanner(GuiGraphics gui, int x, int y, int w) {
        int cap = 14;
        gui.blit(LOGISTICS_TEX, x, y, 0, 196, cap, HEADER_H, 256, 256);
        int curX = x + cap;
        int endX = x + w - cap;
        while (curX < endX) {
            int seg = Math.min(100, endX - curX);
            gui.blit(LOGISTICS_TEX, curX, y, 14, 196, seg, HEADER_H, 256, 256);
            curX += seg;
        }
        gui.blit(LOGISTICS_TEX, x + w - cap, y, 114, 196, cap, HEADER_H, 256, 256);
    }

    /** 横纹木板主体（u=0..128, v=24..88，按 112×64 原生像素平铺） */
    public static void drawWoodPlankBody(GuiGraphics gui, int x, int y, int w, int h) {
        int edge = 8;
        int curY = y;
        int endY = y + h;
        while (curY < endY) {
            int segH = Math.min(64, endY - curY);
            gui.blit(LOGISTICS_TEX, x, curY, 0, 24, edge, segH, 256, 256);
            int curX = x + edge;
            int endX = x + w - edge;
            while (curX < endX) {
                int segW = Math.min(112, endX - curX);
                gui.blit(LOGISTICS_TEX, curX, curY, 8, 24, segW, segH, 256, 256);
                curX += segW;
            }
            gui.blit(LOGISTICS_TEX, x + w - edge, curY, 120, 24, edge, segH, 256, 256);
            curY += segH;
        }
    }

    /** 底部金属灰栏（含右侧 8px 尖角尾翼，u=0..160, v=92..120） */
    public static void drawMetallicFooter(GuiGraphics gui, int x, int y, int w) {
        int leftCap = 12;
        int rightWingCore = 40; // x=112..152（含竖分割线）+ 8px 尖尾 = 48px
        gui.blit(LOGISTICS_TEX, x, y, 0, 92, leftCap, FOOTER_H, 256, 256);
        int curX = x + leftCap;
        int endX = x + w - rightWingCore;
        while (curX < endX) {
            int seg = Math.min(100, endX - curX);
            gui.blit(LOGISTICS_TEX, curX, y, 12, 92, seg, FOOTER_H, 256, 256);
            curX += seg;
        }
        gui.blit(LOGISTICS_TEX, x + w - rightWingCore, y, 112, 92, 48, FOOTER_H, 256, 256);
    }

    /** 凹陷暗木槽九宫格（u=0..64, v=124..188，角块 8px） */
    public static void drawRecessedTray(GuiGraphics gui, int x, int y, int w, int h) {
        if (w < 16 || h < 16) {
            gui.fill(x, y, x + w, y + h, 0xFF382A22);
            return;
        }
        int c = 8;
        int innerW = w - c * 2;
        int innerH = h - c * 2;
        // 四角
        gui.blit(LOGISTICS_TEX, x, y, 0, 124, c, c, 256, 256);
        gui.blit(LOGISTICS_TEX, x + w - c, y, 56, 124, c, c, 256, 256);
        gui.blit(LOGISTICS_TEX, x, y + h - c, 0, 180, c, c, 256, 256);
        gui.blit(LOGISTICS_TEX, x + w - c, y + h - c, 56, 180, c, c, 256, 256);
        // 上下边
        int cx = x + c;
        while (cx < x + w - c) {
            int seg = Math.min(48, x + w - c - cx);
            gui.blit(LOGISTICS_TEX, cx, y, 8, 124, seg, c, 256, 256);
            gui.blit(LOGISTICS_TEX, cx, y + h - c, 8, 180, seg, c, 256, 256);
            cx += seg;
        }
        // 左右边
        int cy = y + c;
        while (cy < y + h - c) {
            int seg = Math.min(48, y + h - c - cy);
            gui.blit(LOGISTICS_TEX, x, cy, 0, 132, c, seg, 256, 256);
            gui.blit(LOGISTICS_TEX, x + w - c, cy, 56, 132, c, seg, 256, 256);
            cy += seg;
        }
        // 中心填充
        if (innerW > 0 && innerH > 0) {
            gui.fill(x + c, y + c, x + w - c, y + h - c, 0xFF382A22);
        }
    }

    /** 机械动力物流标志性麻绳纸质挂签（u=68..228, v=124..146，高度固定 22px） */
    public static void drawShippingTag(GuiGraphics gui, int x, int y, int w) {
        int leftW = 24;
        int rightW = 16;
        gui.blit(LOGISTICS_TEX, x, y, 68, 124, leftW, TAG_H, 256, 256);
        int curX = x + leftW;
        int endX = x + w - rightW;
        while (curX < endX) {
            int seg = Math.min(120, endX - curX);
            gui.blit(LOGISTICS_TEX, curX, y, 92, 124, seg, TAG_H, 256, 256);
            curX += seg;
        }
        gui.blit(LOGISTICS_TEX, x + w - rightW, y, 212, 124, rightW, TAG_H, 256, 256);
    }

    /** 18×18 确认勾选贴图按钮 */
    public static void drawConfirmIcon(GuiGraphics gui, int x, int y, boolean hovered) {
        gui.blit(LOGISTICS_TEX, x, y, hovered ? 88 : 68, 152, 18, 18, 256, 256);
    }

    /** 18×18 取消叉号贴图按钮 */
    public static void drawCancelIcon(GuiGraphics gui, int x, int y, boolean hovered) {
        gui.blit(LOGISTICS_TEX, x, y, hovered ? 128 : 108, 152, 18, 18, 256, 256);
    }
}
