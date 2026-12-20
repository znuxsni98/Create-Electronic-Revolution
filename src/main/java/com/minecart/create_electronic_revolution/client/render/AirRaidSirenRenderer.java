package com.minecart.create_electronic_revolution.client.render;

import com.minecart.create_electronic_revolution.init.block.custom.frontend.AirRaidSirenBlock;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.AirRaidSirenBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 机械动力风格单风轮防空警报器 3D 渲染器：
 * - 前段（+Z）：单个正八边形开槽定子风轮鼓，黄铜铆钉镶边 + 内部高速旋转的做旧铜质 8 叶风轮；
 * - 中段：深色安山岩铁壳电机主体 + 黄铜铆钉箍 + 顶部吊环 + 螺栓固定工业底座；
 * - 后段（-Z）：铁质法兰端盖 + 抛光黄铜轴承领 + 水平伸出至方块后边缘的旋转应力传动杆。
 */
public class AirRaidSirenRenderer implements BlockEntityRenderer<AirRaidSirenBlockEntity> {

    private static final int OCTAGON = 8;

    public AirRaidSirenRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public void render(AirRaidSirenBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        BlockState state = be.getBlockState();
        Direction facing = state.hasProperty(AirRaidSirenBlock.HORIZONTAL_FACING)
                ? state.getValue(AirRaidSirenBlock.HORIZONTAL_FACING)
                : Direction.SOUTH;

        VertexConsumer vc = Rack3DPrimitives.solidConsumer(bufferSource);
        float rotorAngle = be.getRotorAngle(partialTick);
        float shaftAngle = be.getShaftAngle(partialTick);

        poseStack.pushPose();
        poseStack.translate(0.5, 0.0, 0.5);
        float yRot = switch (facing) {
            case NORTH -> 180.0F;
            case SOUTH -> 0.0F;
            case WEST -> -90.0F;
            case EAST -> 90.0F;
            default -> 0.0F;
        };
        poseStack.mulPose(Axis.YP.rotationDegrees(yRot));

        // 中心轴线高度 y = 0.54F，前风轮在 +Z，后传动轴在 -Z（伸到 -0.50F 与机械动力传动杆无缝对接）
        final float axisY = 0.54F;

        // ==================== 1. 螺栓固定工业底座 ====================
        // 底板
        Rack3DPrimitives.drawBox(vc, poseStack,
                -0.27F, 0.0F, -0.24F,
                0.27F, 0.06F, 0.14F,
                0.24F, 0.26F, 0.29F, 1.0F, packedLight, packedOverlay);
        // 4 颗黄铜地脚螺栓
        float[][] boltPos = {{-0.21F, -0.18F}, {0.21F, -0.18F}, {-0.21F, 0.08F}, {0.21F, 0.08F}};
        for (float[] bp : boltPos) {
            Rack3DPrimitives.drawBox(vc, poseStack,
                    bp[0] - 0.032F, 0.06F, bp[1] - 0.032F,
                    bp[0] + 0.032F, 0.092F, bp[1] + 0.032F,
                    0.78F, 0.62F, 0.28F, 1.0F, packedLight, packedOverlay);
        }
        // 梯形支座立柱
        Rack3DPrimitives.drawBox(vc, poseStack,
                -0.18F, 0.06F, -0.18F,
                0.18F, 0.28F, 0.08F,
                0.28F, 0.30F, 0.33F, 1.0F, packedLight, packedOverlay);
        // 底座上颈法兰与两侧接线盖板
        Rack3DPrimitives.drawBox(vc, poseStack,
                -0.21F, 0.26F, -0.19F,
                0.21F, 0.34F, 0.09F,
                0.22F, 0.24F, 0.27F, 1.0F, packedLight, packedOverlay);
        Rack3DPrimitives.drawBox(vc, poseStack,
                -0.235F, 0.32F, -0.13F,
                0.235F, 0.50F, 0.03F,
                0.32F, 0.34F, 0.37F, 1.0F, packedLight, packedOverlay);

        // ==================== 2. 中段深色安山岩铁壳电机主体（沿 Z 轴水平正八边形） ====================
        poseStack.pushPose();
        poseStack.translate(0.0, axisY, 0.0);
        // 将 CylinderY (+Y) 旋转到 +Z 轴
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));

        // 电机主铁壳 (z: -0.22 .. +0.10)
        Rack3DPrimitives.drawCylinderY(vc, poseStack,
                0F, -0.22F, 0.10F, 0F,
                0.215F, 0.215F, OCTAGON, true,
                0.31F, 0.33F, 0.36F, 1.0F, packedLight, packedOverlay);
        // 中段两圈黄铜铆钉加强箍
        Rack3DPrimitives.drawCylinderY(vc, poseStack,
                0F, -0.14F, -0.115F, 0F,
                0.226F, 0.226F, OCTAGON, true,
                0.76F, 0.60F, 0.26F, 1.0F, packedLight, packedOverlay);
        Rack3DPrimitives.drawCylinderY(vc, poseStack,
                0F, 0.015F, 0.040F, 0F,
                0.226F, 0.226F, OCTAGON, true,
                0.76F, 0.60F, 0.26F, 1.0F, packedLight, packedOverlay);

        // 后段重型铁质端盖法兰 (z: -0.32 .. -0.22)
        Rack3DPrimitives.drawCylinderY(vc, poseStack,
                0F, -0.26F, -0.20F, 0F,
                0.255F, 0.245F, OCTAGON, true,
                0.26F, 0.28F, 0.31F, 1.0F, packedLight, packedOverlay);
        Rack3DPrimitives.drawCylinderY(vc, poseStack,
                0F, -0.33F, -0.26F, 0F,
                0.175F, 0.235F, OCTAGON, true,
                0.30F, 0.32F, 0.35F, 1.0F, packedLight, packedOverlay);

        // 后置黄铜轴承领 (z: -0.38 .. -0.32)
        Rack3DPrimitives.drawCylinderY(vc, poseStack,
                0F, -0.385F, -0.32F, 0F,
                0.145F, 0.145F, OCTAGON, true,
                0.80F, 0.63F, 0.28F, 1.0F, packedLight, packedOverlay);

        // ==================== 3. 后段水平旋转应力传动杆 (z: -0.50 .. -0.36) ====================
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(shaftAngle));
        // Create 4×4 像素标准安山岩传动杆
        Rack3DPrimitives.drawBox(vc, poseStack,
                -0.115F, -0.50F, -0.115F,
                0.115F, -0.35F, 0.115F,
                0.55F, 0.58F, 0.62F, 1.0F, packedLight, packedOverlay);
        // 棱线深灰压槽，转动时视觉清晰
        Rack3DPrimitives.drawBox(vc, poseStack,
                -0.126F, -0.49F, -0.036F,
                0.126F, -0.36F, 0.036F,
                0.36F, 0.39F, 0.42F, 1.0F, packedLight, packedOverlay);
        Rack3DPrimitives.drawBox(vc, poseStack,
                -0.036F, -0.49F, -0.126F,
                0.036F, -0.36F, 0.126F,
                0.36F, 0.39F, 0.42F, 1.0F, packedLight, packedOverlay);
        poseStack.popPose();

        // ==================== 4. 前段单个正八边形开槽定子鼓室 (z: +0.10 .. +0.44) ====================
        // 鼓室后壁底盘
        Rack3DPrimitives.drawCylinderY(vc, poseStack,
                0F, 0.095F, 0.135F, 0F,
                0.335F, 0.335F, OCTAGON, true,
                0.22F, 0.24F, 0.27F, 1.0F, packedLight, packedOverlay);
        // 鼓室后缘黄铜铆钉外圈
        Rack3DPrimitives.drawCylinderY(vc, poseStack,
                0F, 0.105F, 0.145F, 0F,
                0.350F, 0.350F, OCTAGON, false,
                0.80F, 0.64F, 0.28F, 1.0F, packedLight, packedOverlay);

        // 8 根周向定子铁肋条 + 前缘正八边形黄铜框（中间留出 8 个大开槽排气窗，可直接看到内部铜叶）
        for (int i = 0; i < OCTAGON; i++) {
            float deg = i * 45.0F + 22.5F;
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(deg));
            // 外围铁肋柱（连接前后环，形成 8 个清晰矩形开槽口）
            Rack3DPrimitives.drawBox(vc, poseStack,
                    -0.042F, 0.135F, 0.275F,
                    0.042F, 0.425F, 0.342F,
                    0.29F, 0.31F, 0.35F, 1.0F, packedLight, packedOverlay);
            // 前口黄铜八边形镶边段（中空，露出中心进风口与内部风轮）
            Rack3DPrimitives.drawBox(vc, poseStack,
                    -0.138F, 0.405F, 0.245F,
                    0.138F, 0.448F, 0.352F,
                    0.82F, 0.66F, 0.30F, 1.0F, packedLight, packedOverlay);
            // 前框深色内衬边
            Rack3DPrimitives.drawBox(vc, poseStack,
                    -0.110F, 0.415F, 0.220F,
                    0.110F, 0.444F, 0.252F,
                    0.24F, 0.26F, 0.29F, 1.0F, packedLight, packedOverlay);
            poseStack.popPose();
        }

        // ==================== 5. 内部高速旋转的做旧铜质 8 叶风轮 ====================
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(rotorAngle));
        // 铜质中心轮毂与前轴螺母
        Rack3DPrimitives.drawCylinderY(vc, poseStack,
                0F, 0.135F, 0.365F, 0F,
                0.085F, 0.068F, OCTAGON, true,
                0.68F, 0.39F, 0.24F, 1.0F, packedLight, packedOverlay);
        Rack3DPrimitives.drawCylinderY(vc, poseStack,
                0F, 0.365F, 0.405F, 0F,
                0.042F, 0.038F, OCTAGON, true,
                0.28F, 0.30F, 0.32F, 1.0F, packedLight, packedOverlay);

        // 8 片倾斜铜质风轮叶片（带轻微铜绿氧化质感）
        for (int i = 0; i < OCTAGON; i++) {
            float deg = i * 45.0F;
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(deg));
            poseStack.translate(0.0, 0.265F, 0.165F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(22.0F));
            Rack3DPrimitives.drawBox(vc, poseStack,
                    -0.016F, -0.115F, -0.095F,
                    0.016F, 0.115F, 0.095F,
                    0.72F, 0.41F, 0.25F, 1.0F, packedLight, packedOverlay);
            // 叶片边缘轻微氧化铜绿高光条
            Rack3DPrimitives.drawBox(vc, poseStack,
                    -0.018F, -0.045F, 0.035F,
                    0.018F, 0.045F, 0.092F,
                    0.34F, 0.56F, 0.46F, 1.0F, packedLight, packedOverlay);
            poseStack.popPose();
        }
        poseStack.popPose();

        poseStack.popPose(); // 结束水平轴系变换

        // ==================== 6. 机身顶部工业吊环 ====================
        Rack3DPrimitives.drawBox(vc, poseStack,
                -0.025F, axisY + 0.205F, -0.09F,
                0.025F, axisY + 0.285F, -0.04F,
                0.36F, 0.38F, 0.42F, 1.0F, packedLight, packedOverlay);
        Rack3DPrimitives.drawBox(vc, poseStack,
                -0.055F, axisY + 0.265F, -0.085F,
                0.055F, axisY + 0.315F, -0.045F,
                0.42F, 0.44F, 0.48F, 1.0F, packedLight, packedOverlay);

        poseStack.popPose();
    }
}
