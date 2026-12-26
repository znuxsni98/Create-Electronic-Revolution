package com.minecart.create_electronic_revolution.client.render;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.minecart.create_electronic_revolution.client.media.MediaAssetManager;
import com.minecart.create_electronic_revolution.computer.graph.SimpleChannelBus;
import com.minecart.create_electronic_revolution.init.block.custom.frontend.DisplayMonitorBlock;
import com.minecart.create_electronic_revolution.init.block.custom.frontend.ThinDisplayMonitorBlock;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.DisplayMonitorBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * 工业显示器 3D 全六面无缝渲染器：
 * <ul>
 *   <li>仅由左下角控制器一次性绘制完整 W×H×1 的无缝工业外壳与屏幕玻璃；</li>
 *   <li>必须通过网络连接器接入（通电且已连接）才会点亮；无内容时默认纯黑空白屏幕，不显示占位文字；</li>
 *   <li>支持传统行式仪表数据（数值 / 进度条 / 状态灯 / 文本）与 CC 风格自由图形图层（像素、矩形、线段、文本、导入图片）。</li>
 * </ul>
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

        // ==================== Pass 0：按单格 1:1 平铺的工业机壳 + 暗铁边框 + 细黄铜收边 ====================
        VertexConsumer casingVc = Rack3DPrimitives.texturedSolidConsumer(buffer, TEX_BODY);
        float zSpan = Math.max(0.05F, bodyFrontZ - (-0.50F));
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

        if (!isThin && zSpan > 0.2F) {
            VertexConsumer trimVc = Rack3DPrimitives.texturedSolidConsumer(buffer, TEX_TRIM);
            float trimT = 0.018F;
            float trimZ0 = bodyFrontZ - 0.045F;
            float trimZ1 = bodyFrontZ + 0.004F;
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

        // ==================== Pass 1：屏幕底板 + 电源指示灯 ====================
        VertexConsumer solid = Rack3DPrimitives.solidConsumer(buffer);
        Rack3DPrimitives.drawBox(solid, poseStack,
                screenMinX, screenMinY, baseZ,
                screenMaxX, screenMaxY, frontZ,
                litScreen ? 0.04F : 0.022F,
                litScreen ? 0.055F : 0.024F,
                litScreen ? 0.065F : 0.028F,
                1.0F, litScreen ? LightTexture.FULL_BRIGHT : packedLight, packedOverlay);

        // 右下角微小电源指示灯（通电且已由连接器接入：绿；未接入或断电：红）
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

        List<DisplayMonitorBlockEntity.MonitorRow> rows = be.getRows();
        List<SimpleChannelBus.GfxDrawCmd> gfxCmds = be.getGfxCmds();
        String title = be.getTitle();
        boolean defaultTitleOnly = rows.isEmpty() && !gfxCmds.isEmpty() && "系统监控".equals(title);
        boolean hasRowUi = !rows.isEmpty() || (title != null && !title.isBlank() && !defaultTitleOnly);

        // 默认无标题、无行且无图形指令时保持纯空白屏幕
        if (!hasRowUi && gfxCmds.isEmpty()) {
            poseStack.popPose();
            return;
        }

        // ==================== Pass 2：行式监控界面（仅在配置了标题或行数据时绘制） ====================
        if (hasRowUi) {
            float headerH = (title != null && !title.isBlank()) ? Math.min(0.24F, screenH * 0.16F) : 0.02F;
            float dividerY = screenMaxY - headerH;

            if (title != null && !title.isBlank()) {
                Rack3DPrimitives.drawBox(solid, poseStack,
                        screenMinX + 0.02F, dividerY - 0.010F, frontZ,
                        screenMaxX - 0.02F, dividerY, frontZ + 0.004F,
                        tr * 0.85F, tg * 0.85F, tb * 0.85F, 1.0F, LightTexture.FULL_BRIGHT, packedOverlay);
            }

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

            poseStack.pushPose();
            poseStack.translate(cx, 0.0, frontZ + 0.010F);
            float baseScale = 0.0068F * Math.min(1.85F, 1.0F + 0.32F * (Math.min(spanW, spanH) - 1));
            float rowScale = Math.min(baseScale, (rowPitch * 0.65F) / 9.0F);
            poseStack.scale(rowScale, -rowScale, rowScale);

            float halfW = ((screenW * 0.5F) - 0.03F) / rowScale;
            float titleY = -(screenMaxY - headerH * 0.22F) / rowScale;

            if (title != null && !title.isBlank()) {
                int tw = font.width(title);
                font.drawInBatch(title, -tw / 2.0F, titleY, theme, false,
                        poseStack.last().pose(), buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
            }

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
        }

        // ==================== Pass 3：CC 风格基础图形原语图层（0..100 归一化画布坐标） ====================
        if (!gfxCmds.isEmpty()) {
            renderGfxLayer(gfxCmds, poseStack, buffer, screenMinX, screenMinY, screenW, screenH,
                    frontZ + 0.005F, spanW, spanH, packedOverlay);
        }

        poseStack.popPose();
    }

    private void renderGfxLayer(List<SimpleChannelBus.GfxDrawCmd> cmds, PoseStack poseStack,
                                MultiBufferSource buffer, float sx0, float sy0, float sw, float sh,
                                float baseZ, int spanW, int spanH, int packedOverlay) {
        int fullBright = LightTexture.FULL_BRIGHT;
        float syTop = sy0 + sh;
        int layerIdx = 0;

        for (SimpleChannelBus.GfxDrawCmd cmd : cmds) {
            float z = baseZ + (layerIdx++) * 0.00045F;
            float r = ((cmd.color() >> 16) & 0xFF) / 255.0F;
            float g = ((cmd.color() >> 8) & 0xFF) / 255.0F;
            float b = (cmd.color() & 0xFF) / 255.0F;

            if (cmd.kind() == SimpleChannelBus.GfxDrawCmd.KIND_PIXEL
                    || cmd.kind() == SimpleChannelBus.GfxDrawCmd.KIND_RECT) {
                float nx = Mth.clamp(cmd.x(), 0F, 100F) / 100.0F;
                float ny = Mth.clamp(cmd.y(), 0F, 100F) / 100.0F;
                float nw = Mth.clamp(cmd.x2(), 0.5F, 100F) / 100.0F;
                float nh = Mth.clamp(cmd.y2(), 0.5F, 100F) / 100.0F;
                float x1 = sx0 + nx * sw;
                float x2 = Math.min(sx0 + sw, x1 + nw * sw);
                float y2 = syTop - ny * sh;
                float y1 = Math.max(sy0, y2 - nh * sh);
                if (x2 > x1 && y2 > y1) {
                    VertexConsumer solid = Rack3DPrimitives.solidConsumer(buffer);
                    Rack3DPrimitives.drawBox(solid, poseStack, x1, y1, z, x2, y2, z + 0.0025F,
                            r, g, b, 1.0F, fullBright, packedOverlay);
                }
            } else if (cmd.kind() == SimpleChannelBus.GfxDrawCmd.KIND_LINE) {
                float x1 = sx0 + (Mth.clamp(cmd.x(), 0F, 100F) / 100.0F) * sw;
                float y1 = syTop - (Mth.clamp(cmd.y(), 0F, 100F) / 100.0F) * sh;
                float x2 = sx0 + (Mth.clamp(cmd.x2(), 0F, 100F) / 100.0F) * sw;
                float y2 = syTop - (Mth.clamp(cmd.y2(), 0F, 100F) / 100.0F) * sh;
                float dx = x2 - x1;
                float dy = y2 - y1;
                float len = (float) Math.hypot(dx, dy);
                if (len > 0.001F) {
                    float angleDeg = (float) Math.toDegrees(Math.atan2(dy, dx));
                    float halfThick = Math.max(0.006F, Math.min(sw, sh) * 0.009F);
                    poseStack.pushPose();
                    poseStack.translate(x1, y1, z);
                    poseStack.mulPose(Axis.ZP.rotationDegrees(angleDeg));
                    VertexConsumer solid = Rack3DPrimitives.solidConsumer(buffer);
                    Rack3DPrimitives.drawBox(solid, poseStack, 0F, -halfThick, 0F, len, halfThick, 0.0025F,
                            r, g, b, 1.0F, fullBright, packedOverlay);
                    poseStack.popPose();
                }
            } else if (cmd.kind() == SimpleChannelBus.GfxDrawCmd.KIND_IMAGE) {
                ResourceLocation tex = MediaAssetManager.getOrLoadImage(cmd.text());
                if (tex != null) {
                    float nx = Mth.clamp(cmd.x(), 0F, 100F) / 100.0F;
                    float ny = Mth.clamp(cmd.y(), 0F, 100F) / 100.0F;
                    float nw = Mth.clamp(cmd.x2(), 1F, 100F) / 100.0F;
                    float nh = Mth.clamp(cmd.y2(), 1F, 100F) / 100.0F;
                    float x1 = sx0 + nx * sw;
                    float x2 = Math.min(sx0 + sw, x1 + nw * sw);
                    float y2 = syTop - ny * sh;
                    float y1 = Math.max(sy0, y2 - nh * sh);
                    if (x2 > x1 && y2 > y1) {
                        VertexConsumer imgVc = buffer.getBuffer(RenderType.entityTranslucent(tex));
                        PoseStack.Pose pose = poseStack.last();
                        imgVc.vertex(pose.pose(), x1, y1, z + 0.002F).color(255, 255, 255, 255)
                                .uv(0F, 1F).overlayCoords(packedOverlay).uv2(fullBright).normal(pose.normal(), 0, 0, 1).endVertex();
                        imgVc.vertex(pose.pose(), x2, y1, z + 0.002F).color(255, 255, 255, 255)
                                .uv(1F, 1F).overlayCoords(packedOverlay).uv2(fullBright).normal(pose.normal(), 0, 0, 1).endVertex();
                        imgVc.vertex(pose.pose(), x2, y2, z + 0.002F).color(255, 255, 255, 255)
                                .uv(1F, 0F).overlayCoords(packedOverlay).uv2(fullBright).normal(pose.normal(), 0, 0, 1).endVertex();
                        imgVc.vertex(pose.pose(), x1, y2, z + 0.002F).color(255, 255, 255, 255)
                                .uv(0F, 0F).overlayCoords(packedOverlay).uv2(fullBright).normal(pose.normal(), 0, 0, 1).endVertex();
                    }
                }
            } else if (cmd.kind() == SimpleChannelBus.GfxDrawCmd.KIND_TEXT) {
                String txt = cmd.text();
                if (txt != null && !txt.isEmpty()) {
                    float px = sx0 + (Mth.clamp(cmd.x(), 0F, 100F) / 100.0F) * sw;
                    float py = syTop - (Mth.clamp(cmd.y(), 0F, 100F) / 100.0F) * sh;
                    float textScale = 0.0068F * Math.min(2.0F, 1.0F + 0.35F * (Math.min(spanW, spanH) - 1));
                    poseStack.pushPose();
                    poseStack.translate(px, py, z + 0.004F);
                    poseStack.scale(textScale, -textScale, textScale);
                    font.drawInBatch(txt, 0F, 0F, cmd.color() | 0xFF000000, false,
                            poseStack.last().pose(), buffer, Font.DisplayMode.NORMAL, 0, fullBright);
                    poseStack.popPose();
                }
            }
        }
    }
}
