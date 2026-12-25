package com.minecart.create_electronic_revolution.client.render;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.minecart.create_electronic_revolution.init.block.custom.frontend.ControlConsoleBlock;
import com.minecart.create_electronic_revolution.init.block.custom.frontend.VerticalControlConsoleBlock;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.ControlConsoleBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.DisplayMonitorBlockEntity;
import com.minecart.create_electronic_revolution.network.ModMessages;
import com.minecart.create_electronic_revolution.network.packet.ConsoleDialScrollPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * 模块化控制台 3D 渲染器：
 * - 水平控制台按 Blockbench 围边模型绘制 1px 后挡板、后半段直立侧墙与 -37.5° 前斜侧翼；
 * - 垂直控制台完全无围边，保持平整贴墙外观；
 * - 旋钮采用正八边形本体，2~8 段显示独立发光小灯，>8 段（最细 1%）切换为平滑弧形刻度表。
 */
public class ControlConsoleRenderer implements BlockEntityRenderer<ControlConsoleBlockEntity> {

    private static final ResourceLocation ANDESITE_TEX =
            ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "textures/block/aero_forged_iron.png");
    private static final ResourceLocation BRASS_TEX =
            ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "textures/block/cer_brass_plate.png");

    private final Font font;

    public ControlConsoleRenderer(BlockEntityRendererProvider.Context ctx) {
        this.font = ctx.getFont();
    }

    @Override
    public boolean shouldRenderOffScreen(ControlConsoleBlockEntity be) {
        return be.isController() && (be.getSpanW() > 1 || be.getSpanD() > 1);
    }

    @Override
    public void render(ControlConsoleBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        if (!be.isController()) {
            return;
        }
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof ControlConsoleBlock)) {
            return;
        }
        Direction facing = state.getValue(ControlConsoleBlock.FACING);

        int ambientLight = (be.getLevel() != null)
                ? LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().above())
                : packedLight;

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
        boolean vertical = be.isVertical();
        if (vertical) {
            poseStack.translate(0.0, be.getSpanD() - 1.0, -0.25);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
        }

        // 控制器本地坐标系：u ∈ [0, spanW] -> x = u - 0.5；v ∈ [0, spanD] -> z = v - 0.5
        // minZ (-0.5F) 为后侧，maxZ (-0.5F + spanD) 为面向玩家的前侧
        float deckY = 0.252F;
        float spanW = be.getSpanW();
        float spanD = be.getSpanD();
        float minX = -0.5F;
        float maxX = -0.5F + spanW;
        float minZ = -0.5F;
        float maxZ = -0.5F + spanD;

        List<ControlConsoleBlockEntity.ConsoleWidget> widgets = be.getWidgets();
        float unit = 1.0F / ControlConsoleBlockEntity.GRID_PER_BLOCK;

        // ==================== Pass 1A：水平控制台斜边围边（垂直控制台无围边） ====================
        if (!vertical) {
            VertexConsumer andesiteVc = Rack3DPrimitives.texturedSolidConsumer(buffer, ANDESITE_TEX);
            float wallThick = 0.0625F; // 1 像素厚围边（与 control_console.bbmodel 一致）
            float hoodTop = 0.50F;     // y = 16
            float slopePivotZ = maxZ - 0.5F; // 前半格起点（1×1 时恰为 z = 0，即模型 z = 8）

            // 1. 1px 后挡板（按方块分段绘制，内缩 1px 与左右侧墙严丝合缝）
            int widthBlocks = Math.max(1, be.getSpanW());
            for (int bx = 0; bx < widthBlocks; bx++) {
                float segX1 = (bx == 0) ? (minX + wallThick) : (minX + bx);
                float segX2 = (bx == widthBlocks - 1) ? (maxX - wallThick) : (minX + bx + 1.0F);
                drawBoxPropUV(andesiteVc, poseStack,
                        segX1, deckY, minZ,
                        segX2, hoodTop, minZ + wallThick,
                        0.82F, 0.85F, 0.90F, 1.0F, ambientLight, packedOverlay);
            }

            // 2. 左右后半段直立侧墙（从 minZ 到 slopePivotZ）
            float rearLen = Math.max(0.0625F, slopePivotZ - minZ);
            int rearSegs = Math.max(1, (int) Math.ceil(rearLen));
            float rearStep = rearLen / rearSegs;
            for (int i = 0; i < rearSegs; i++) {
                float sz1 = minZ + i * rearStep;
                float sz2 = sz1 + rearStep;
                drawBoxPropUV(andesiteVc, poseStack,
                        minX, deckY, sz1,
                        minX + wallThick, hoodTop, sz2,
                        0.78F, 0.81F, 0.86F, 1.0F, ambientLight, packedOverlay);
                drawBoxPropUV(andesiteVc, poseStack,
                        maxX - wallThick, deckY, sz1,
                        maxX, hoodTop, sz2,
                        0.78F, 0.81F, 0.86F, 1.0F, ambientLight, packedOverlay);
            }

            // 3. 左右前半段 -37.5° 平滑斜切侧翼（对齐 control_console.bbmodel 的 front_sloped_wing）
            float wingLen = 6.75F / 16.0F; // 6.75 像素长，旋转 37.5° 后前端恰落于台面 deckY
            // 左侧斜翼
            poseStack.pushPose();
            poseStack.translate(minX + wallThick * 0.5F, hoodTop, slopePivotZ);
            poseStack.mulPose(Axis.XP.rotationDegrees(37.5F));
            drawBoxPropUV(andesiteVc, poseStack,
                    -wallThick * 0.5F + 0.001F, -0.25F, 0.0F,
                    wallThick * 0.5F - 0.001F, 0.0F, wingLen,
                    0.76F, 0.79F, 0.84F, 1.0F, ambientLight, packedOverlay);
            poseStack.popPose();
            // 右侧斜翼
            poseStack.pushPose();
            poseStack.translate(maxX - wallThick * 0.5F, hoodTop, slopePivotZ);
            poseStack.mulPose(Axis.XP.rotationDegrees(37.5F));
            drawBoxPropUV(andesiteVc, poseStack,
                    -wallThick * 0.5F + 0.001F, -0.25F, 0.0F,
                    wallThick * 0.5F - 0.001F, 0.0F, wingLen,
                    0.76F, 0.79F, 0.84F, 1.0F, ambientLight, packedOverlay);
            poseStack.popPose();

            // 4. 前沿细黄铜压条
            float trim = 0.018F;
            VertexConsumer brassVc = Rack3DPrimitives.texturedSolidConsumer(buffer, BRASS_TEX);
            for (int bx = 0; bx < widthBlocks; bx++) {
                float segX1 = (bx == 0) ? (minX + wallThick) : (minX + bx);
                float segX2 = (bx == widthBlocks - 1) ? (maxX - wallThick) : (minX + bx + 1.0F);
                drawBoxPropUV(brassVc, poseStack,
                        segX1, deckY, maxZ - trim,
                        segX2, deckY + 0.012F, maxZ,
                        0.94F, 0.88F, 0.76F, 1.0F, ambientLight, packedOverlay);
            }
        }

        // ==================== Pass 1B：所有 3D 控件 ====================
        VertexConsumer solid = Rack3DPrimitives.solidConsumer(buffer);

        if (!vertical) {
            // 后挡板内侧细暗色阴影衬条
            Rack3DPrimitives.drawBox(solid, poseStack,
                    minX + 0.0625F, deckY, minZ + 0.0625F,
                    maxX - 0.0625F, 0.475F, minZ + 0.072F,
                    0.14F, 0.16F, 0.19F, 1.0F, ambientLight, packedOverlay);
        }

        for (ControlConsoleBlockEntity.ConsoleWidget w : widgets) {
            float x1 = minX + w.gx * unit + 0.008F;
            float z1 = minZ + w.gy * unit + 0.008F;
            float x2 = minX + (w.gx + w.gw) * unit - 0.008F;
            float z2 = minZ + (w.gy + w.gh) * unit - 0.008F;
            float cx = (x1 + x2) * 0.5F;
            float cz = (z1 + z2) * 0.5F;
            float ww = Math.max(0.05F, x2 - x1);
            float wd = Math.max(0.05F, z2 - z1);

            int rgb = w.getColorRgb();
            float cr = ((rgb >> 16) & 0xFF) / 255.0F;
            float cg = ((rgb >> 8) & 0xFF) / 255.0F;
            float cb = (rgb & 0xFF) / 255.0F;

            // 公共工业金属底座（抬高至 deckY + 0.018F）
            float baseTop = deckY + 0.018F;
            Rack3DPrimitives.drawBox(solid, poseStack, x1, deckY, z1, x2, baseTop, z2,
                    0.20F, 0.22F, 0.26F, 1.0F, ambientLight, packedOverlay);

            switch (w.type) {
                case ControlConsoleBlockEntity.TYPE_BUTTON -> {
                    boolean pressed = w.pulseTicks > 0;
                    float capTop = pressed ? (baseTop + 0.014F) : (baseTop + 0.042F);
                    Rack3DPrimitives.drawBox(solid, poseStack,
                            x1 + ww * 0.14F, baseTop + 0.001F, z1 + wd * 0.14F,
                            x2 - ww * 0.14F, capTop, z2 - wd * 0.14F,
                            cr, cg, cb, 1.0F, pressed ? LightTexture.FULL_BRIGHT : ambientLight, packedOverlay);
                }
                case ControlConsoleBlockEntity.TYPE_LEVER -> {
                    boolean isOn = Math.abs(w.currentValue - w.maxValue) < 1e-4;
                    Rack3DPrimitives.drawBox(solid, poseStack,
                            cx - ww * 0.16F, baseTop + 0.001F, z1 + wd * 0.14F,
                            cx + ww * 0.16F, baseTop + 0.012F, z2 - wd * 0.14F,
                            0.10F, 0.11F, 0.13F, 1.0F, ambientLight, packedOverlay);
                    poseStack.pushPose();
                    poseStack.translate(cx, baseTop + 0.008F, cz);
                    poseStack.mulPose(Axis.XP.rotationDegrees(isOn ? -28.0F : 28.0F));
                    float stickH = Math.min(0.11F, wd * 0.45F);
                    Rack3DPrimitives.drawBox(solid, poseStack, -0.012F, 0.0F, -0.012F, 0.012F, stickH, 0.012F,
                            0.78F, 0.62F, 0.30F, 1.0F, ambientLight, packedOverlay);
                    Rack3DPrimitives.drawBox(solid, poseStack, -0.024F, stickH - 0.01F, -0.024F, 0.024F, stickH + 0.022F, 0.024F,
                            cr, cg, cb, 1.0F, isOn ? LightTexture.FULL_BRIGHT : ambientLight, packedOverlay);
                    poseStack.popPose();
                }
                case ControlConsoleBlockEntity.TYPE_SWITCH -> {
                    boolean isOn = w.currentValue > 0.5;
                    poseStack.pushPose();
                    poseStack.translate(cx, baseTop + 0.008F, cz);
                    poseStack.mulPose(Axis.XP.rotationDegrees(isOn ? -16.0F : 16.0F));
                    Rack3DPrimitives.drawBox(solid, poseStack,
                            -ww * 0.32F, 0.0F, -wd * 0.34F,
                            ww * 0.32F, 0.028F, wd * 0.34F,
                            0.28F, 0.30F, 0.34F, 1.0F, ambientLight, packedOverlay);
                    Rack3DPrimitives.drawBox(solid, poseStack,
                            -ww * 0.22F, 0.029F, -wd * 0.26F,
                            ww * 0.22F, 0.036F, -wd * 0.08F,
                            isOn ? cr : 0.18F, isOn ? cg : 0.18F, isOn ? cb : 0.20F,
                            1.0F, isOn ? LightTexture.FULL_BRIGHT : ambientLight, packedOverlay);
                    poseStack.popPose();
                }
                case ControlConsoleBlockEntity.TYPE_SLIDER -> {
                    double lo = Math.min(w.minValue, w.maxValue);
                    double hi = Math.max(w.minValue, w.maxValue);
                    float frac = (hi > lo + 1e-6) ? (float) Math.max(0.0, Math.min(1.0, (w.currentValue - lo) / (hi - lo))) : 0.0F;
                    boolean horizontal = w.gw >= w.gh;
                    int segs = 10;
                    float segY1 = baseTop + 0.002F;
                    float segY2 = baseTop + 0.012F;
                    float knobY1 = segY2 + 0.001F;
                    float knobY2 = baseTop + 0.056F;
                    if (horizontal) {
                        float tx1 = x1 + 0.03F;
                        float tx2 = x2 - 0.03F;
                        float segW = (tx2 - tx1) / segs;
                        for (int s = 0; s < segs; s++) {
                            float f = (s + 0.5F) / segs;
                            int segCol = w.getScaleColorForFraction(f);
                            boolean lit = f <= frac + 0.02F;
                            float sr = ((segCol >> 16) & 0xFF) / 255.0F * (lit ? 1.0F : 0.30F);
                            float sg = ((segCol >> 8) & 0xFF) / 255.0F * (lit ? 1.0F : 0.30F);
                            float sb = (segCol & 0xFF) / 255.0F * (lit ? 1.0F : 0.30F);
                            Rack3DPrimitives.drawBox(solid, poseStack,
                                    tx1 + s * segW + 0.002F, segY1, cz - wd * 0.28F,
                                    tx1 + (s + 1) * segW - 0.002F, segY2, cz - wd * 0.08F,
                                    sr, sg, sb, 1.0F, lit ? LightTexture.FULL_BRIGHT : ambientLight, packedOverlay);
                        }
                        Rack3DPrimitives.drawBox(solid, poseStack, tx1, segY1, cz + wd * 0.02F, tx2, segY2, cz + wd * 0.16F,
                                0.08F, 0.09F, 0.10F, 1.0F, ambientLight, packedOverlay);
                        float kx = tx1 + (tx2 - tx1) * frac;
                        Rack3DPrimitives.drawBox(solid, poseStack, kx - 0.022F, knobY1, cz - wd * 0.06F, kx + 0.022F, knobY2, cz + wd * 0.24F,
                                0.80F, 0.64F, 0.30F, 1.0F, ambientLight, packedOverlay);
                    } else {
                        float tz1 = z1 + 0.03F;
                        float tz2 = z2 - 0.03F;
                        float segD = (tz2 - tz1) / segs;
                        for (int s = 0; s < segs; s++) {
                            float f = (s + 0.5F) / segs;
                            int segCol = w.getScaleColorForFraction(f);
                            boolean lit = f <= frac + 0.02F;
                            float sr = ((segCol >> 16) & 0xFF) / 255.0F * (lit ? 1.0F : 0.30F);
                            float sg = ((segCol >> 8) & 0xFF) / 255.0F * (lit ? 1.0F : 0.30F);
                            float sb = (segCol & 0xFF) / 255.0F * (lit ? 1.0F : 0.30F);
                            float szBottom = tz2 - s * segD;
                            float szTop = tz2 - (s + 1) * segD;
                            Rack3DPrimitives.drawBox(solid, poseStack,
                                    cx - ww * 0.30F, segY1, szTop + 0.002F,
                                    cx - ww * 0.10F, segY2, szBottom - 0.002F,
                                    sr, sg, sb, 1.0F, lit ? LightTexture.FULL_BRIGHT : ambientLight, packedOverlay);
                        }
                        Rack3DPrimitives.drawBox(solid, poseStack, cx + ww * 0.02F, segY1, tz1, cx + ww * 0.16F, segY2, tz2,
                                0.08F, 0.09F, 0.10F, 1.0F, ambientLight, packedOverlay);
                        float kz = tz2 - (tz2 - tz1) * frac;
                        Rack3DPrimitives.drawBox(solid, poseStack, cx - ww * 0.08F, knobY1, kz - 0.022F, cx + ww * 0.26F, knobY2, kz + 0.022F,
                                0.80F, 0.64F, 0.30F, 1.0F, ambientLight, packedOverlay);
                    }
                }
                case ControlConsoleBlockEntity.TYPE_DIAL -> {
                    double lo = Math.min(w.minValue, w.maxValue);
                    double hi = Math.max(w.minValue, w.maxValue);
                    float frac = (hi > lo + 1e-6) ? (float) Math.max(0.0, Math.min(1.0, (w.currentValue - lo) / (hi - lo))) : 0.0F;
                    float angle = -135.0F + frac * 270.0F;
                    float minDim = Math.min(ww, wd);
                    float rad = minDim * 0.26F;
                    float tickRad = minDim * 0.40F;
                    int segs = Math.max(2, Math.min(100, w.dialSegments));

                    if (segs <= 8) {
                        // 2~8 段模式：独立发光指示小灯
                        int activeIdx = Math.round(frac * (segs - 1));
                        for (int t = 0; t < segs; t++) {
                            float tf = t / (float) (segs - 1);
                            float tAngle = -135.0F + tf * 270.0F;
                            boolean lit = (t <= activeIdx);
                            int segCol = w.getScaleColorForFraction(tf);
                            float tr = ((segCol >> 16) & 0xFF) / 255.0F * (lit ? 1.0F : 0.25F);
                            float tg = ((segCol >> 8) & 0xFF) / 255.0F * (lit ? 1.0F : 0.25F);
                            float tb = (segCol & 0xFF) / 255.0F * (lit ? 1.0F : 0.25F);
                            float lampR = Math.max(0.009F, minDim * 0.042F);
                            poseStack.pushPose();
                            poseStack.translate(cx, baseTop + 0.002F, cz);
                            poseStack.mulPose(Axis.YP.rotationDegrees(-tAngle));
                            // 灯座
                            Rack3DPrimitives.drawBox(solid, poseStack,
                                    -lampR * 1.25F, 0.0F, -tickRad - lampR * 1.25F,
                                    lampR * 1.25F, 0.007F, -tickRad + lampR * 1.25F,
                                    0.12F, 0.14F, 0.17F, 1.0F, ambientLight, packedOverlay);
                            // 发光小灯珠
                            Rack3DPrimitives.drawBox(solid, poseStack,
                                    -lampR * 0.85F, 0.007F, -tickRad - lampR * 0.85F,
                                    lampR * 0.85F, 0.017F, -tickRad + lampR * 0.85F,
                                    tr, tg, tb, 1.0F, lit ? LightTexture.FULL_BRIGHT : ambientLight, packedOverlay);
                            poseStack.popPose();
                        }
                    } else {
                        // >8 段（最细 1%）：连续平滑弧形刻度表
                        int arcSegs = 32;
                        float halfArcW = (float) (tickRad * Math.tan(Math.toRadians(270.0 / (arcSegs * 2.0)))) + 0.0025F;
                        float arcThick = Math.max(0.012F, minDim * 0.055F);
                        for (int s = 0; s < arcSegs; s++) {
                            float tf = (s + 0.5F) / arcSegs;
                            float tAngle = -135.0F + tf * 270.0F;
                            boolean lit = tf <= frac + 0.008F;
                            int segCol = w.getScaleColorForFraction(tf);
                            float tr = lit ? (((segCol >> 16) & 0xFF) / 255.0F) : 0.14F;
                            float tg = lit ? (((segCol >> 8) & 0xFF) / 255.0F) : 0.16F;
                            float tb = lit ? ((segCol & 0xFF) / 255.0F) : 0.19F;
                            poseStack.pushPose();
                            poseStack.translate(cx, baseTop + 0.002F, cz);
                            poseStack.mulPose(Axis.YP.rotationDegrees(-tAngle));
                            Rack3DPrimitives.drawBox(solid, poseStack,
                                    -halfArcW, 0.0F, -tickRad - arcThick * 0.5F,
                                    halfArcW, lit ? 0.011F : 0.007F, -tickRad + arcThick * 0.5F,
                                    tr, tg, tb, 1.0F, lit ? LightTexture.FULL_BRIGHT : ambientLight, packedOverlay);
                            poseStack.popPose();
                        }
                    }

                    // 正八边形黄铜旋钮本体 + 顶面发光指针脊
                    poseStack.pushPose();
                    poseStack.translate(cx, baseTop + 0.002F, cz);
                    poseStack.mulPose(Axis.YP.rotationDegrees(-angle));
                    Rack3DPrimitives.drawCylinderY(solid, poseStack,
                            0.0F, 0.0F, 0.044F, 0.0F,
                            rad, rad * 0.92F, 8, true,
                            0.76F, 0.58F, 0.26F, 1.0F, ambientLight, packedOverlay);
                    Rack3DPrimitives.drawBox(solid, poseStack,
                            -0.007F, 0.044F, -rad * 0.88F,
                            0.007F, 0.055F, 0.004F,
                            cr, cg, cb, 1.0F, LightTexture.FULL_BRIGHT, packedOverlay);
                    poseStack.popPose();
                }
                case ControlConsoleBlockEntity.TYPE_GAUGE -> {
                    double lo = Math.min(w.minValue, w.maxValue);
                    double hi = Math.max(w.minValue, w.maxValue);
                    float frac = (hi > lo + 1e-6) ? (float) Math.max(0.0, Math.min(1.0, (w.currentValue - lo) / (hi - lo))) : 0.0F;
                    float rad = Math.min(ww, wd) * 0.42F;
                    Rack3DPrimitives.drawBox(solid, poseStack,
                            cx - rad, baseTop + 0.002F, cz - rad,
                            cx + rad, baseTop + 0.010F, cz + rad,
                            0.90F, 0.87F, 0.78F, 1.0F, ambientLight, packedOverlay);
                    int ticks = 12;
                    for (int t = 0; t <= ticks; t++) {
                        float tf = (float) t / ticks;
                        float deg = -135.0F + tf * 270.0F;
                        double radAng = Math.toRadians(deg);
                        float tx = cx + (float) Math.sin(radAng) * (rad * 0.78F);
                        float tz = cz - (float) Math.cos(radAng) * (rad * 0.78F);
                        int col = w.getScaleColorForFraction(tf);
                        float tr = ((col >> 16) & 0xFF) / 255.0F;
                        float tg = ((col >> 8) & 0xFF) / 255.0F;
                        float tb = (col & 0xFF) / 255.0F;
                        Rack3DPrimitives.drawBox(solid, poseStack,
                                tx - 0.012F, baseTop + 0.011F, tz - 0.012F,
                                tx + 0.012F, baseTop + 0.018F, tz + 0.012F,
                                tr, tg, tb, 1.0F, LightTexture.FULL_BRIGHT, packedOverlay);
                    }
                    float needleDeg = -135.0F + frac * 270.0F;
                    poseStack.pushPose();
                    poseStack.translate(cx, baseTop + 0.015F, cz);
                    poseStack.mulPose(Axis.YP.rotationDegrees(-needleDeg));
                    Rack3DPrimitives.drawBox(solid, poseStack, -0.008F, 0.0F, -rad * 0.72F, 0.008F, 0.012F, 0.018F,
                            0.85F, 0.16F, 0.14F, 1.0F, LightTexture.FULL_BRIGHT, packedOverlay);
                    Rack3DPrimitives.drawBox(solid, poseStack, -0.018F, 0.0F, -0.018F, 0.018F, 0.018F, 0.018F,
                            0.74F, 0.56F, 0.24F, 1.0F, ambientLight, packedOverlay);
                    poseStack.popPose();
                }
                case ControlConsoleBlockEntity.TYPE_LAMP -> {
                    boolean lit = w.currentValue > 0.5;
                    Rack3DPrimitives.drawBox(solid, poseStack,
                            x1 + ww * 0.15F, baseTop + 0.001F, z1 + wd * 0.15F,
                            x2 - ww * 0.15F, baseTop + 0.032F, z2 - wd * 0.15F,
                            lit ? cr : cr * 0.24F, lit ? cg : cg * 0.24F, lit ? cb : cb * 0.24F,
                            1.0F, lit ? LightTexture.FULL_BRIGHT : ambientLight, packedOverlay);
                }
                case ControlConsoleBlockEntity.TYPE_MINI_DISPLAY -> {
                    Rack3DPrimitives.drawBox(solid, poseStack,
                            x1 + 0.018F, baseTop + 0.001F, z1 + 0.018F,
                            x2 - 0.018F, baseTop + 0.012F, z2 - 0.018F,
                            0.04F, 0.06F, 0.07F, 1.0F, LightTexture.FULL_BRIGHT, packedOverlay);
                }
                case ControlConsoleBlockEntity.TYPE_KEYPAD -> {
                    float dispZ1 = z1 + wd * 0.05F;
                    float dispZ2 = z1 + wd * 0.23F;
                    Rack3DPrimitives.drawBox(solid, poseStack,
                            x1 + ww * 0.06F, baseTop + 0.002F, dispZ1,
                            x2 - ww * 0.06F, baseTop + 0.014F, dispZ2,
                            0.03F, 0.06F, 0.05F, 1.0F, LightTexture.FULL_BRIGHT, packedOverlay);
                    float padZ1 = z1 + wd * 0.27F;
                    float padZ2 = z2 - wd * 0.05F;
                    float cellW = (ww * 0.88F) / 3.0F;
                    float cellD = (padZ2 - padZ1) / 4.0F;
                    float padX1 = x1 + ww * 0.06F;
                    for (int row = 0; row < 4; row++) {
                        for (int col = 0; col < 3; col++) {
                            int idx = row * 3 + col;
                            float kx1 = padX1 + col * cellW + cellW * 0.09F;
                            float kx2 = padX1 + (col + 1) * cellW - cellW * 0.09F;
                            float kz1 = padZ1 + row * cellD + cellD * 0.09F;
                            float kz2 = padZ1 + (row + 1) * cellD - cellD * 0.09F;
                            float kr = 0.34F, kg = 0.37F, kb = 0.42F;
                            if (idx == 9) { kr = 0.72F; kg = 0.20F; kb = 0.20F; }
                            else if (idx == 11) { kr = 0.20F; kg = 0.68F; kb = 0.32F; }
                            Rack3DPrimitives.drawBox(solid, poseStack,
                                    kx1, baseTop + 0.002F, kz1,
                                    kx2, baseTop + 0.024F, kz2,
                                    kr, kg, kb, 1.0F, ambientLight, packedOverlay);
                        }
                    }
                }
                default -> {}
            }
        }

        // ==================== Pass 2：统一绘制所有控件文字与数值 ====================
        float baseTop = deckY + 0.018F;
        for (ControlConsoleBlockEntity.ConsoleWidget w : widgets) {
            float x1 = minX + w.gx * unit + 0.008F;
            float z1 = minZ + w.gy * unit + 0.008F;
            float x2 = minX + (w.gx + w.gw) * unit - 0.008F;
            float z2 = minZ + (w.gy + w.gh) * unit - 0.008F;
            float cx = (x1 + x2) * 0.5F;
            float cz = (z1 + z2) * 0.5F;
            float wd = Math.max(0.05F, z2 - z1);
            int rgb = w.getColorRgb();

            float textY = switch (w.type) {
                case ControlConsoleBlockEntity.TYPE_MINI_DISPLAY -> baseTop + 0.015F;
                case ControlConsoleBlockEntity.TYPE_GAUGE -> baseTop + 0.014F;
                default -> baseTop + 0.004F;
            };

            poseStack.pushPose();
            poseStack.translate(cx, textY, cz);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            float textScale = 0.0044F;
            poseStack.scale(textScale, textScale, textScale);

            if (w.type == ControlConsoleBlockEntity.TYPE_MINI_DISPLAY) {
                String valText = DisplayMonitorBlockEntity.formatNum(w.currentValue);
                int vw = font.width(valText);
                font.drawInBatch(valText, -vw / 2.0F, -8.0F, rgb, false,
                        poseStack.last().pose(), buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
            } else if (w.type == ControlConsoleBlockEntity.TYPE_GAUGE) {
                String valText = DisplayMonitorBlockEntity.formatNum(w.currentValue);
                int vw = font.width(valText);
                font.drawInBatch(valText, -vw / 2.0F, 8.0F, 0xFF2B2218, false,
                        poseStack.last().pose(), buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
            } else if (w.type == ControlConsoleBlockEntity.TYPE_KEYPAD) {
                String shown;
                if (w.inputBuffer != null && !w.inputBuffer.isEmpty()) {
                    shown = w.inputBuffer.length() > 6 ? w.inputBuffer.substring(w.inputBuffer.length() - 6) : w.inputBuffer;
                } else {
                    long iv = Math.round(w.currentValue);
                    shown = Long.toString(iv);
                    if (shown.length() > 6) shown = shown.substring(0, 6);
                }
                int sw = font.width(shown);
                float dispOffY = -(wd * 0.36F) / textScale;
                font.drawInBatch(shown, -sw / 2.0F, dispOffY, rgb, false,
                        poseStack.last().pose(), buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
            }

            if (w.label != null && !w.label.isBlank()) {
                String lbl = w.label.length() > 6 ? w.label.substring(0, 6) : w.label;
                int lw = font.width(lbl);
                float ly = (wd * 0.5F / textScale) - 9.0F;
                font.drawInBatch(lbl, -lw / 2.0F, ly, 0xFFEAE2D0, false,
                        poseStack.last().pose(), buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
            }
            poseStack.popPose();
        }

        poseStack.popPose();
    }

    /** 按 16x16 像素比例裁剪 UV，避免斜边与挡板出现贴图拉伸挤压。 */
    private static void drawBoxPropUV(VertexConsumer vc, PoseStack ps,
                                      float x1, float y1, float z1,
                                      float x2, float y2, float z2,
                                      float r, float g, float b, float a,
                                      int light, int overlay) {
        float dx = Math.min(1.0F, Math.max(0.0625F, Math.abs(x2 - x1)));
        float dy = Math.min(1.0F, Math.max(0.0625F, Math.abs(y2 - y1)));
        float dz = Math.min(1.0F, Math.max(0.0625F, Math.abs(z2 - z1)));
        float uMax = Math.max(dx, dz);
        float vMax = Math.max(dy, Math.min(dx, dz));
        Rack3DPrimitives.drawTexturedBox(vc, ps, x1, y1, z1, x2, y2, z2,
                0.0F, 0.0F, uMax, vMax,
                r, g, b, a, light, overlay);
    }

    /**
     * 客户端世界滚轮监听：瞄准控制台上的旋钮或滑杆时滚动鼠标滚轮，按当前精度（最细 1%）微调并取消切物品栏。
     */
    @Mod.EventBusSubscriber(modid = CreateElectronicRevolution.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class ClientScrollHandler {
        @SubscribeEvent
        public static void onMouseScroll(InputEvent.MouseScrollingEvent event) {
            double delta = event.getScrollDelta();
            if (Math.abs(delta) < 1e-4) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen != null || mc.player == null || mc.level == null) return;
            if (!(mc.hitResult instanceof BlockHitResult hit)) return;
            BlockState st = mc.level.getBlockState(hit.getBlockPos());
            if (!(st.getBlock() instanceof ControlConsoleBlock cb)) return;
            if (!(mc.level.getBlockEntity(hit.getBlockPos()) instanceof ControlConsoleBlockEntity be)) return;
            ControlConsoleBlockEntity ctrl = be.resolveController();
            Direction facing = st.getValue(ControlConsoleBlock.FACING);
            double[] gridPos = cb.isVertical()
                    ? VerticalControlConsoleBlock.hitToVerticalGrid(facing, ctrl.getBlockPos(), ctrl.getSpanD(), hit)
                    : ControlConsoleBlock.hitToGrid(facing, ctrl.getBlockPos(), hit);
            if (gridPos == null) return;
            ControlConsoleBlockEntity.ConsoleWidget w = ctrl.findWidgetAt(gridPos[0], gridPos[1]);
            if (w == null) return;
            if (w.type == ControlConsoleBlockEntity.TYPE_DIAL || w.type == ControlConsoleBlockEntity.TYPE_SLIDER) {
                event.setCanceled(true);
                ModMessages.sendToServer(new ConsoleDialScrollPacket(
                        ctrl.getBlockPos(), gridPos[0], gridPos[1], delta > 0 ? 1 : -1));
            }
        }
    }
}
