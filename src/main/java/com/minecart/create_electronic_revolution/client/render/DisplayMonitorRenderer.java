package com.minecart.create_electronic_revolution.client.render;

import com.minecart.create_electronic_revolution.init.block.custom.frontend.DisplayMonitorBlock;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.DisplayMonitorBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * 工业显示器 3D 渲染器：
 * - 单格（1×1）在凹陷屏幕表面绘制自发光磷光监控界面。
 * - 多格合并（W×H，最大 4×4）仅由左下角控制器一次性绘制无缝大屏底板、统一外边框与自适应缩放的监控界面，彻底消除拼接缝隙。
 */
public class DisplayMonitorRenderer implements BlockEntityRenderer<DisplayMonitorBlockEntity> {

    private final Font font;

    public DisplayMonitorRenderer(BlockEntityRendererProvider.Context ctx) {
        this.font = ctx.getFont();
    }

    @Override
    public boolean shouldRenderOffScreen(DisplayMonitorBlockEntity be) {
        return be.isController() && (be.getSpanW() > 1 || be.getSpanH() > 1);
    }

    @Override
    public void render(DisplayMonitorBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        if (!be.isController()) {
            return;
        }
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof DisplayMonitorBlock)) {
            return;
        }
        Direction facing = state.getValue(DisplayMonitorBlock.FACING);

        int theme = be.getThemeColor();
        float tr = ((theme >> 16) & 0xFF) / 255.0F;
        float tg = ((theme >> 8) & 0xFF) / 255.0F;
        float tb = (theme & 0xFF) / 255.0F;

        int spanW = be.getSpanW();
        int spanH = be.getSpanH();
        boolean merged = spanW > 1 || spanH > 1;

        poseStack.pushPose();
        poseStack.translate(0.5, 0.5, 0.5);
        float yRot = switch (facing) {
            case NORTH -> 180.0F;
            case SOUTH -> 0.0F;
            case WEST -> -90.0F;
            case EAST -> 90.0F;
            default -> 0.0F;
        };
        poseStack.mulPose(Axis.YP.rotationDegrees(yRot));

        // 控制器本地坐标系：X ∈ [-0.5, -0.5 + spanW]，Y ∈ [-0.5, -0.5 + spanH]
        float minX = -0.5F;
        float maxX = -0.5F + spanW;
        float minY = -0.5F;
        float maxY = -0.5F + spanH;
        float cx = (minX + maxX) * 0.5F;

        float margin = merged ? 0.065F : 0.095F;
        float screenMinX = minX + margin;
        float screenMaxX = maxX - margin;
        float screenMinY = minY + margin;
        float screenMaxY = maxY - margin;
        float screenW = screenMaxX - screenMinX;
        float screenH = screenMaxY - screenMinY;

        // 单格保留凹陷感；合并大屏前移至 z = 0.502F 覆盖中间方块边框实现无缝拼接
        float baseZ = merged ? 0.502F : 0.372F;
        float frontZ = baseZ + 0.010F;

        // ==================== Pass 1：所有 3D 实心底板、边框与进度条 ====================
        VertexConsumer solid = Rack3DPrimitives.solidConsumer(buffer);

        if (merged) {
            // 统一无缝外框（深钢灰 + 黄铜内边）
            float rim = 0.065F;
            Rack3DPrimitives.drawBox(solid, poseStack, minX, maxY - rim, 0.498F, maxX, maxY, frontZ + 0.008F,
                    0.24F, 0.26F, 0.30F, 1.0F, packedLight, packedOverlay);
            Rack3DPrimitives.drawBox(solid, poseStack, minX, minY, 0.498F, maxX, minY + rim, frontZ + 0.008F,
                    0.24F, 0.26F, 0.30F, 1.0F, packedLight, packedOverlay);
            Rack3DPrimitives.drawBox(solid, poseStack, minX, minY + rim, 0.498F, minX + rim, maxY - rim, frontZ + 0.008F,
                    0.24F, 0.26F, 0.30F, 1.0F, packedLight, packedOverlay);
            Rack3DPrimitives.drawBox(solid, poseStack, maxX - rim, minY + rim, 0.498F, maxX, maxY - rim, frontZ + 0.008F,
                    0.24F, 0.26F, 0.30F, 1.0F, packedLight, packedOverlay);
        }

        // 连续暗色磷光屏幕底板
        Rack3DPrimitives.drawBox(solid, poseStack,
                screenMinX, screenMinY, baseZ,
                screenMaxX, screenMaxY, frontZ,
                0.05F, 0.07F, 0.08F, 1.0F, LightTexture.FULL_BRIGHT, packedOverlay);

        float headerH = Math.min(0.24F, screenH * 0.16F);
        float dividerY = screenMaxY - headerH;

        // 顶部主题分割线
        Rack3DPrimitives.drawBox(solid, poseStack,
                screenMinX + 0.02F, dividerY - 0.010F, frontZ,
                screenMaxX - 0.02F, dividerY, frontZ + 0.004F,
                tr * 0.85F, tg * 0.85F, tb * 0.85F, 1.0F, LightTexture.FULL_BRIGHT, packedOverlay);

        List<DisplayMonitorBlockEntity.MonitorRow> rows = be.getRows();
        int maxVisibleRows = Math.min(DisplayMonitorBlockEntity.MAX_ROWS, Math.max(6, spanH * 5));
        int rowCount = Math.min(maxVisibleRows, rows.size());

        float contentTopY = dividerY - 0.035F;
        float contentH = Math.max(0.1F, contentTopY - (screenMinY + 0.02F));
        float rowPitch = rowCount > 0 ? Math.min(0.22F, contentH / Math.max(4, rowCount)) : 0.12F;

        for (int i = 0; i < rowCount; i++) {
            DisplayMonitorBlockEntity.MonitorRow row = rows.get(i);
            float rowTopY = contentTopY - i * rowPitch;
            float rowMidH = rowPitch * 0.62F;
            if (row.mode == DisplayMonitorBlockEntity.MODE_BAR) {
                float frac = (float) Math.max(0.0, Math.min(1.0, row.liveValue / Math.max(1e-4, row.maxValue)));
                float barX1 = screenMinX + screenW * 0.44F;
                float barX2 = screenMaxX - 0.035F;
                float barY1 = rowTopY - rowMidH;
                float barY2 = rowTopY - rowPitch * 0.12F;
                Rack3DPrimitives.drawBox(solid, poseStack,
                        barX1, barY1, frontZ,
                        barX2, barY2, frontZ + 0.003F,
                        0.12F, 0.15F, 0.17F, 1.0F, LightTexture.FULL_BRIGHT, packedOverlay);
                if (frac > 0.005F) {
                    float fillX2 = barX1 + (barX2 - barX1) * frac;
                    float fr = frac > 0.88F ? 1.0F : tr;
                    float fg = frac > 0.88F ? 0.35F : tg;
                    float fb = frac > 0.88F ? 0.32F : tb;
                    Rack3DPrimitives.drawBox(solid, poseStack,
                            barX1 + 0.004F, barY1 + 0.004F, frontZ + 0.003F,
                            Math.max(barX1 + 0.012F, fillX2 - 0.004F), barY2 - 0.004F, frontZ + 0.007F,
                            fr, fg, fb, 1.0F, LightTexture.FULL_BRIGHT, packedOverlay);
                }
            } else if (row.mode == DisplayMonitorBlockEntity.MODE_STATUS) {
                boolean on = row.liveValue > 0.5;
                float ledSize = Math.min(0.095F, rowMidH);
                Rack3DPrimitives.drawBox(solid, poseStack,
                        screenMaxX - 0.035F - ledSize, rowTopY - rowMidH, frontZ + 0.001F,
                        screenMaxX - 0.035F, rowTopY - rowPitch * 0.10F, frontZ + 0.007F,
                        on ? 0.25F : 0.45F,
                        on ? 0.96F : 0.18F,
                        on ? 0.48F : 0.18F,
                        1.0F, LightTexture.FULL_BRIGHT, packedOverlay);
            }
        }

        // ==================== Pass 2：高清自发光文字 ====================
        poseStack.pushPose();
        poseStack.translate(cx, 0.0, frontZ + 0.010F);
        float baseScale = 0.0068F * Math.min(1.85F, 1.0F + 0.32F * (Math.min(spanW, spanH) - 1));
        float rowScale = Math.min(baseScale, (rowPitch * 0.65F) / 9.0F);
        poseStack.scale(rowScale, -rowScale, rowScale);

        float halfW = ((screenW * 0.5F) - 0.03F) / rowScale;
        float titleY = -(screenMaxY - headerH * 0.22F) / rowScale;

        // 标题居中
        String title = be.getTitle();
        int tw = font.width(title);
        font.drawInBatch(title, -tw / 2.0F, titleY, theme, false,
                poseStack.last().pose(), buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);

        // 监控行文字
        int maxLabelChars = Math.max(8, (int) (spanW * 12));
        for (int i = 0; i < rowCount; i++) {
            DisplayMonitorBlockEntity.MonitorRow row = rows.get(i);
            float y = -(contentTopY - i * rowPitch - rowPitch * 0.12F) / rowScale;
            if (row.mode == DisplayMonitorBlockEntity.MODE_TEXT) {
                String txt = (row.liveText != null && !row.liveText.isEmpty()) ? row.liveText : row.label;
                if (txt.length() > maxLabelChars * 2) {
                    txt = txt.substring(0, maxLabelChars * 2);
                }
                font.drawInBatch(txt, -halfW, y, theme, false,
                        poseStack.last().pose(), buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
                continue;
            }

            String lbl = row.label.length() > maxLabelChars ? row.label.substring(0, maxLabelChars) : row.label;
            font.drawInBatch(lbl, -halfW, y, 0xFFE2ECE8, false,
                    poseStack.last().pose(), buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);

            if (row.mode == DisplayMonitorBlockEntity.MODE_VALUE) {
                String valStr = DisplayMonitorBlockEntity.formatNum(row.liveValue)
                        + (row.unit.isEmpty() ? "" : " " + row.unit);
                int vw = font.width(valStr);
                font.drawInBatch(valStr, halfW - vw, y, theme, false,
                        poseStack.last().pose(), buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
            } else if (row.mode == DisplayMonitorBlockEntity.MODE_STATUS) {
                boolean on = row.liveValue > 0.5;
                String st = on ? "ON" : "OFF";
                int sw = font.width(st);
                font.drawInBatch(st, halfW - sw - 16.0F, y, on ? 0xFF55FF99 : 0xFFFF6B6B, false,
                        poseStack.last().pose(), buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
            }
        }

        poseStack.popPose();
        poseStack.popPose();
    }
}
