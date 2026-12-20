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
 * 工业显示器 3D 渲染器：在凹陷屏幕表面绘制自发光磷光监控界面（标题、数值、进度条、状态灯）。
 */
public class DisplayMonitorRenderer implements BlockEntityRenderer<DisplayMonitorBlockEntity> {

    private final Font font;

    public DisplayMonitorRenderer(BlockEntityRendererProvider.Context ctx) {
        this.font = ctx.getFont();
    }

    @Override
    public void render(DisplayMonitorBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof DisplayMonitorBlock)) {
            return;
        }
        Direction facing = state.getValue(DisplayMonitorBlock.FACING);

        int theme = be.getThemeColor();
        float tr = ((theme >> 16) & 0xFF) / 255.0F;
        float tg = ((theme >> 8) & 0xFF) / 255.0F;
        float tb = (theme & 0xFF) / 255.0F;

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

        // 1. 屏幕底板（凹陷于 z = 0.376，避免与外壳 Z-fighting）
        VertexConsumer solid = Rack3DPrimitives.solidConsumer(buffer);
        Rack3DPrimitives.drawBox(solid, poseStack,
                -0.405F, -0.405F, 0.372F,
                0.405F, 0.405F, 0.382F,
                0.05F, 0.07F, 0.08F, 1.0F, LightTexture.FULL_BRIGHT, packedOverlay);

        // 顶部主题分割线
        Rack3DPrimitives.drawBox(solid, poseStack,
                -0.385F, 0.275F, 0.382F,
                0.385F, 0.285F, 0.386F,
                tr * 0.8F, tg * 0.8F, tb * 0.8F, 1.0F, LightTexture.FULL_BRIGHT, packedOverlay);

        List<DisplayMonitorBlockEntity.MonitorRow> rows = be.getRows();
        int rowCount = Math.min(DisplayMonitorBlockEntity.MAX_ROWS, rows.size());

        // 2. 绘制进度条与状态灯 3D 发光块
        for (int i = 0; i < rowCount; i++) {
            DisplayMonitorBlockEntity.MonitorRow row = rows.get(i);
            float rowTopY = 0.235F - i * 0.106F;
            if (row.mode == DisplayMonitorBlockEntity.MODE_BAR) {
                float frac = (float) Math.max(0.0, Math.min(1.0, row.liveValue / Math.max(1e-4, row.maxValue)));
                float barX1 = -0.02F;
                float barX2 = 0.365F;
                float barY1 = rowTopY - 0.068F;
                float barY2 = rowTopY - 0.014F;
                // 进度条背景槽
                Rack3DPrimitives.drawBox(solid, poseStack,
                        barX1, barY1, 0.382F,
                        barX2, barY2, 0.385F,
                        0.12F, 0.15F, 0.17F, 1.0F, LightTexture.FULL_BRIGHT, packedOverlay);
                // 进度条填充
                if (frac > 0.005F) {
                    float fillX2 = barX1 + (barX2 - barX1) * frac;
                    float fr = frac > 0.88F ? 1.0F : tr;
                    float fg = frac > 0.88F ? 0.35F : tg;
                    float fb = frac > 0.88F ? 0.32F : tb;
                    Rack3DPrimitives.drawBox(solid, poseStack,
                            barX1 + 0.004F, barY1 + 0.004F, 0.385F,
                            Math.max(barX1 + 0.012F, fillX2 - 0.004F), barY2 - 0.004F, 0.389F,
                            fr, fg, fb, 1.0F, LightTexture.FULL_BRIGHT, packedOverlay);
                }
            } else if (row.mode == DisplayMonitorBlockEntity.MODE_STATUS) {
                boolean on = row.liveValue > 0.5;
                Rack3DPrimitives.drawBox(solid, poseStack,
                        0.295F, rowTopY - 0.065F, 0.383F,
                        0.365F, rowTopY - 0.012F, 0.389F,
                        on ? 0.25F : 0.45F,
                        on ? 0.96F : 0.18F,
                        on ? 0.48F : 0.18F,
                        1.0F, LightTexture.FULL_BRIGHT, packedOverlay);
            }
        }

        // 3. 在屏幕平面绘制高清发光文字（+X 向右，-Y 向下）
        poseStack.pushPose();
        poseStack.translate(0.0, 0.0, 0.391F);
        float scale = 0.0068F;
        poseStack.scale(scale, -scale, scale);

        int halfW = (int) (0.38F / scale);
        int topY = (int) (-0.385F / scale);

        // 标题居中
        String title = be.getTitle();
        int tw = font.width(title);
        font.drawInBatch(title, -tw / 2.0F, topY, theme, false,
                poseStack.last().pose(), buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);

        // 监控行文字
        for (int i = 0; i < rowCount; i++) {
            DisplayMonitorBlockEntity.MonitorRow row = rows.get(i);
            float y = (-0.235F + i * 0.106F) / scale + 2.0F;
            String lbl = row.label.length() > 8 ? row.label.substring(0, 8) : row.label;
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
                font.drawInBatch(st, halfW - sw - 14.0F, y, on ? 0xFF55FF99 : 0xFFFF6B6B, false,
                        poseStack.last().pose(), buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
            }
        }

        poseStack.popPose();
        poseStack.popPose();
    }
}
