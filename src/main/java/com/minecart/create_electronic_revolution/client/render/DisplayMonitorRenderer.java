package com.minecart.create_electronic_revolution.client.render;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.minecart.create_electronic_revolution.init.block.custom.frontend.DisplayMonitorBlock;
import com.minecart.create_electronic_revolution.init.block.custom.frontend.ThinDisplayMonitorBlock;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * 工业显示器 3D 全六面无缝渲染器：
 * 仅由左下角控制器一次性绘制完整 W×H×1 的无缝工业外壳（前、后、上、下、左、右六面均无内部拼接缝）、
 * 统一凹陷屏幕外框，以及通电后的自发光磷光监控界面（断电或息屏时呈暗黑熄灭状态）。
 */
public class DisplayMonitorRenderer implements BlockEntityRenderer<DisplayMonitorBlockEntity> {

    private static final ResourceLocation TEX_BODY =
            ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "textures/block/cer_andesite_plate.png");
    private static final ResourceLocation TEX_TRIM =
            ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "textures/block/cer_brass_plate.png");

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

        int spanW = be.getSpanW();
        int spanH = be.getSpanH();
        boolean litScreen = be.isPowered() && !be.isDisplayCleared();

        int theme = be.getThemeColor();
        float tr = ((theme >> 16) & 0xFF) / 255.0F;
        float tg = ((theme >> 8) & 0xFF) / 255.0F;
        float tb = (theme & 0xFF) / 255.0F;

        poseStack.pushPose();
        poseStack.translate(0.5, 0.5, 0.5);
        if (facing == Direction.UP) {
            poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
        } else if (facing == Direction.DOWN) {
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
        } else {
            float yRot = switch (facing) {
                case NORTH -> 180.0F;
                case SOUTH -> 0.0F;
                case WEST -> -90.0F;
                case EAST -> 90.0F;
                default -> 0.0F;
            };
            poseStack.mulPose(Axis.YP.rotationDegrees(yRot));
        }

        // 控制器本地坐标系：X ∈ [-0.5, -0.5 + spanW]，Y ∈ [-0.5, -0.5 + spanH]，Z ∈ [-0.5, +0.5]
        float minX = -0.5F;
        float maxX = -0.5F + spanW;
        float minY = -0.5F;
        float maxY = -0.5F + spanH;
        float cx = (minX + maxX) * 0.5F;

        boolean isThin = state.getBlock() instanceof ThinDisplayMonitorBlock;
        float maxZ = isThin ? (-0.50F + ThinDisplayMonitorBlock.getThicknessPixels(state) / 16.0F) : 0.50F;
        float rimDepth = isThin ? Math.min(0.035F, (maxZ + 0.50F) * 0.35F) : 0.10F;
        float bodyFrontZ = Math.max(-0.495F, maxZ - rimDepth);

        // ==================== Pass 0：按单格 1:1 平铺的工业机壳（无拉伸变形）+ 精致黄铜/暗铁外圈 ====================
        VertexConsumer casingVc = Rack3DPrimitives.texturedSolidConsumer(buffer, TEX_BODY);
        float zSpan = Math.max(0.05F, bodyFrontZ - (-0.50F));
        // 逐格平铺主箱体，保证大屏合并后左右侧面、顶面、底面与背面像素密度 1:1 清晰不拉伸
        for (int tx = 0; tx < spanW; tx++) {
            float bx0 = minX + tx;
            float bx1 = bx0 + 1.0F;
            for (int ty = 0; ty < spanH; ty++) {
                float by0 = minY + ty;
                float by1 = by0 + 1.0F;
                Rack3DPrimitives.drawTexturedBox(casingVc, poseStack,
                        bx0, by0, -0.50F,
                        bx1, by1, bodyFrontZ,
                        0F, 0F, 1F, 1F,
                        0.82F, 0.84F, 0.87F, 1.0F, packedLight, packedOverlay);
            }
        }

        // 外圈前凸暗铁主边框（逐格按比例映射 UV，杜绝拉伸）
        float rim = isThin ? 0.055F : 0.075F;
        for (int tx = 0; tx < spanW; tx++) {
            float bx0 = minX + tx;
            float bx1 = bx0 + 1.0F;
            Rack3DPrimitives.drawTexturedBox(casingVc, poseStack, bx0, maxY - rim, bodyFrontZ, bx1, maxY, maxZ,
                    0F, 0F, 1F, 0.12F, 0.90F, 0.91F, 0.94F, 1.0F, packedLight, packedOverlay);
            Rack3DPrimitives.drawTexturedBox(casingVc, poseStack, bx0, minY, bodyFrontZ, bx1, minY + rim, maxZ,
                    0F, 0.88F, 1F, 1F, 0.90F, 0.91F, 0.94F, 1.0F, packedLight, packedOverlay);
        }
        for (int ty = 0; ty < spanH; ty++) {
            float by0 = (ty == 0) ? (minY + rim) : (minY + ty);
            float by1 = (ty == spanH - 1) ? (maxY - rim) : (minY + ty + 1.0F);
            if (by1 > by0) {
                Rack3DPrimitives.drawTexturedBox(casingVc, poseStack, minX, by0, bodyFrontZ, minX + rim, by1, maxZ,
                        0F, 0.12F, 0.12F, 0.88F, 0.90F, 0.91F, 0.94F, 1.0F, packedLight, packedOverlay);
                Rack3DPrimitives.drawTexturedBox(casingVc, poseStack, maxX - rim, by0, bodyFrontZ, maxX, by1, maxZ,
                        0.88F, 0.12F, 1F, 0.88F, 0.90F, 0.91F, 0.94F, 1.0F, packedLight, packedOverlay);
            }
        }

        // 侧面与背缘收边黄铜压条（仅 0.018 厚，提升大屏侧面工业质感）
        if (!isThin && zSpan > 0.2F) {
            VertexConsumer trimVc = Rack3DPrimitives.texturedSolidConsumer(buffer, TEX_TRIM);
            float trimT = 0.018F;
            float trimZ0 = bodyFrontZ - 0.045F;
            float trimZ1 = bodyFrontZ + 0.004F;
            // 上下左右四边一圈紧贴机壳的细黄铜装饰边
            Rack3DPrimitives.drawTexturedBox(trimVc, poseStack, minX - 0.002F, maxY - trimT, trimZ0, maxX + 0.002F, maxY + 0.002F, trimZ1,
                    0F, 0F, 1F, 0.15F, 0.92F, 0.86F, 0.72F, 1.0F, packedLight, packedOverlay);
            Rack3DPrimitives.drawTexturedBox(trimVc, poseStack, minX - 0.002F, minY - 0.002F, trimZ0, maxX + 0.002F, minY + trimT, trimZ1,
                    0F, 0.85F, 1F, 1F, 0.92F, 0.86F, 0.72F, 1.0F, packedLight, packedOverlay);
            Rack3DPrimitives.drawTexturedBox(trimVc, poseStack, minX - 0.002F, minY, trimZ0, minX + trimT, maxY, trimZ1,
                    0F, 0F, 0.15F, 1F, 0.92F, 0.86F, 0.72F, 1.0F, packedLight, packedOverlay);
            Rack3DPrimitives.drawTexturedBox(trimVc, poseStack, maxX - trimT, minY, trimZ0, maxX + 0.002F, maxY, trimZ1,
                    0.85F, 0F, 1F, 1F, 0.92F, 0.86F, 0.72F, 1.0F, packedLight, packedOverlay);
        }

        float screenMinX = minX + rim;
        float screenMaxX = maxX - rim;
        float screenMinY = minY + rim;
        float screenMaxY = maxY - rim;
        float screenW = screenMaxX - screenMinX;
        float screenH = screenMaxY - screenMinY;

        float baseZ = bodyFrontZ + 0.004F;
        float frontZ = bodyFrontZ + 0.012F;

        // ==================== Pass 1：屏幕底板 + 进度条/状态灯 ====================
        VertexConsumer solid = Rack3DPrimitives.solidConsumer(buffer);

        // 屏幕玻璃底板（断电时暗黑无自发光，通电时深绿磷光微亮）
        Rack3DPrimitives.drawBox(solid, poseStack,
                screenMinX, screenMinY, baseZ,
                screenMaxX, screenMaxY, frontZ,
                litScreen ? 0.05F : 0.025F,
                litScreen ? 0.07F : 0.028F,
                litScreen ? 0.08F : 0.032F,
                1.0F, litScreen ? LightTexture.FULL_BRIGHT : packedLight, packedOverlay);

        // 右下角微小电源指示灯（通电绿 / 断电红）
        Rack3DPrimitives.drawBox(solid, poseStack,
                maxX - rim * 0.72F, minY + rim * 0.28F, maxZ - 0.005F,
                maxX - rim * 0.28F, minY + rim * 0.72F, maxZ + 0.006F,
                be.isPowered() ? 0.22F : 0.75F,
                be.isPowered() ? 0.95F : 0.16F,
                be.isPowered() ? 0.42F : 0.16F,
                1.0F, LightTexture.FULL_BRIGHT, packedOverlay);

        if (!litScreen) {
            poseStack.popPose();
            return;
        }

        float headerH = Math.min(0.24F, screenH * 0.16F);
        float dividerY = screenMaxY - headerH;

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

        String title = be.getTitle();
        int tw = font.width(title);
        font.drawInBatch(title, -tw / 2.0F, titleY, theme, false,
                poseStack.last().pose(), buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);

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
