package com.minecart.create_electronic_revolution.client.render;

import com.minecart.create_electronic_revolution.init.blockentity.frontend.AirRaidSirenBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;

/**
 * 旋转防空警报器 3D 渲染器（正八边形圆柱造型 + 底部旋转应力杆）：
 * - 底部渲染与机械动力传动轴对齐的竖向旋转应力杆与轴承座；
 * - 主体采用正八边形圆柱电机定子鼓 + 顶部旋转正八边形双号角发声头与警示闪灯。
 */
public class AirRaidSirenRenderer implements BlockEntityRenderer<AirRaidSirenBlockEntity> {

    private static final int OCTAGON = 8;

    public AirRaidSirenRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public void render(AirRaidSirenBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        VertexConsumer vc = Rack3DPrimitives.solidConsumer(bufferSource);
        float rotorAngle = be.getRotorAngle(partialTick);
        float shaftAngle = be.getShaftAngle(partialTick);
        boolean sounding = be.isSounding();

        poseStack.pushPose();
        poseStack.translate(0.5, 0.0, 0.5);

        // 1. 底部竖向旋转应力杆（与 Create 传动轴 4×4 像素尺寸吻合，延伸至 y=0 底部接入）
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(shaftAngle));
        // 应力杆本体（安山合金灰）
        Rack3DPrimitives.drawBox(vc, poseStack,
                -0.125F, 0.0F, -0.125F,
                0.125F, 0.46F, 0.125F,
                0.56F, 0.59F, 0.62F, 1.0F, packedLight, packedOverlay);
        // 应力杆四条棱线高光，转动时视觉非常清晰
        Rack3DPrimitives.drawBox(vc, poseStack,
                -0.138F, 0.04F, -0.04F,
                0.138F, 0.24F, 0.04F,
                0.38F, 0.40F, 0.44F, 1.0F, packedLight, packedOverlay);
        Rack3DPrimitives.drawBox(vc, poseStack,
                -0.04F, 0.04F, -0.138F,
                0.04F, 0.24F, 0.138F,
                0.38F, 0.40F, 0.44F, 1.0F, packedLight, packedOverlay);
        poseStack.popPose();

        // 2. 静态正八边形圆柱轴承法兰与机座（留出底部 0..0.18 暴露旋转应力杆）
        Rack3DPrimitives.drawCylinderY(vc, poseStack,
                0F, 0.16F, 0.24F, 0F,
                0.28F, 0.28F, OCTAGON, true,
                0.76F, 0.58F, 0.24F, 1.0F, packedLight, packedOverlay);
        Rack3DPrimitives.drawCylinderY(vc, poseStack,
                0F, 0.24F, 0.46F, 0F,
                0.23F, 0.21F, OCTAGON, true,
                0.28F, 0.31F, 0.34F, 1.0F, packedLight, packedOverlay);

        // 3. 顶部 360° 旋转的正八边形圆柱防空警报头
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(rotorAngle));

        // 旋转轴颈
        Rack3DPrimitives.drawCylinderY(vc, poseStack,
                0F, 0.46F, 0.56F, 0F,
                0.13F, 0.13F, OCTAGON, true,
                0.62F, 0.65F, 0.68F, 1.0F, packedLight, packedOverlay);

        // 主圆柱定子鼓（正八边形深灰铁色 + 上下黄铜箍）
        Rack3DPrimitives.drawCylinderY(vc, poseStack,
                0F, 0.55F, 0.59F, 0F,
                0.25F, 0.25F, OCTAGON, true,
                0.80F, 0.62F, 0.26F, 1.0F, packedLight, packedOverlay);
        Rack3DPrimitives.drawCylinderY(vc, poseStack,
                0F, 0.59F, 0.87F, 0F,
                0.23F, 0.23F, OCTAGON, true,
                0.32F, 0.35F, 0.38F, 1.0F, packedLight, packedOverlay);
        Rack3DPrimitives.drawCylinderY(vc, poseStack,
                0F, 0.87F, 0.91F, 0F,
                0.25F, 0.25F, OCTAGON, true,
                0.80F, 0.62F, 0.26F, 1.0F, packedLight, packedOverlay);

        // 双侧对称的正八边形扩张圆柱喇叭口（沿 +X 与 -X 水平伸出）
        drawOctagonalHorn(vc, poseStack, 1.0F, packedLight, packedOverlay);
        drawOctagonalHorn(vc, poseStack, -1.0F, packedLight, packedOverlay);

        // 顶部正八边形红色警示灯罩（鸣响时高频闪烁）
        boolean blinkOn = sounding && be.getLevel() != null && ((be.getLevel().getGameTime() / 5) % 2) == 0;
        int beaconLight = blinkOn ? LightTexture.FULL_BRIGHT : packedLight;
        Rack3DPrimitives.drawCylinderY(vc, poseStack,
                0F, 0.91F, 1.02F, 0F,
                0.09F, 0.075F, OCTAGON, true,
                blinkOn ? 1.0F : 0.45F,
                blinkOn ? 0.16F : 0.10F,
                blinkOn ? 0.12F : 0.10F,
                1.0F, beaconLight, packedOverlay);

        poseStack.popPose();
        poseStack.popPose();
    }

    private static void drawOctagonalHorn(VertexConsumer vc, PoseStack poseStack, float dir,
                                          int packedLight, int packedOverlay) {
        poseStack.pushPose();
        poseStack.translate(0.0, 0.73, 0.0);
        // 将局部 +Y 旋转到 +X 或 -X 方向，绘制正八边形扩张号角圆台
        poseStack.mulPose(Axis.ZP.rotationDegrees(dir > 0 ? -90.0F : 90.0F));

        // 喉部圆柱
        Rack3DPrimitives.drawCylinderY(vc, poseStack,
                0F, 0.20F, 0.31F, 0F,
                0.095F, 0.125F, OCTAGON, false,
                0.42F, 0.45F, 0.48F, 1.0F, packedLight, packedOverlay);
        // 扩张喇叭口（警报红）
        Rack3DPrimitives.drawCylinderY(vc, poseStack,
                0F, 0.31F, 0.48F, 0F,
                0.125F, 0.21F, OCTAGON, false,
                0.68F, 0.22F, 0.18F, 1.0F, packedLight, packedOverlay);
        // 喇叭口内腔暗底
        Rack3DPrimitives.drawCylinderY(vc, poseStack,
                0F, 0.46F, 0.482F, 0F,
                0.18F, 0.18F, OCTAGON, true,
                0.08F, 0.09F, 0.11F, 1.0F, packedLight, packedOverlay);

        poseStack.popPose();
    }
}
