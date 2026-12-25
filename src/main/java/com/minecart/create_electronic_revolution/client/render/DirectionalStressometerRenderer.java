package com.minecart.create_electronic_revolution.client.render;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.minecart.create_electronic_revolution.init.block.custom.frontend.DirectionalStressometerBlock;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.DirectionalStressometerBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 单向应力表 3D 渲染器（[-<-]）：
 * - 仿机械动力原版应力表机壳（安山岩底壳 + 黄铜表框），内置沿 FACING 轴贯穿的旋转 Create 传动轴；
 * - 四个非轴侧面带有醒目发光方向箭头（指向 FACING）及实时偏转的消耗占比指针表盘。
 */
public class DirectionalStressometerRenderer implements BlockEntityRenderer<DirectionalStressometerBlockEntity> {

    private static final ResourceLocation ANDESITE_TEX =
            ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "textures/block/cer_andesite_plate.png");
    private static final ResourceLocation BRASS_TEX =
            ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "textures/block/cer_brass_plate.png");
    private static final ResourceLocation CREATE_AXIS_TEX =
            ResourceLocation.fromNamespaceAndPath("create", "textures/block/axis.png");

    public DirectionalStressometerRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public void render(DirectionalStressometerBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        BlockState state = be.getBlockState();
        Direction facing = state.hasProperty(DirectionalStressometerBlock.FACING)
                ? state.getValue(DirectionalStressometerBlock.FACING)
                : Direction.NORTH;

        float shaftAngle = be.getShaftAngle(partialTick);
        float dialFrac = be.getDialState(partialTick);

        poseStack.pushPose();
        poseStack.translate(0.5, 0.5, 0.5);

        // 将本地 +Z 对齐到 FACING（箭头指向 +Z，传动轴沿 Z 轴贯穿 -0.5..+0.5）
        switch (facing) {
            case SOUTH -> {}
            case NORTH -> poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
            case EAST -> poseStack.mulPose(Axis.YP.rotationDegrees(90.0F));
            case WEST -> poseStack.mulPose(Axis.YP.rotationDegrees(-90.0F));
            case UP -> poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
            case DOWN -> poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
        }

        // 1. 贯穿式旋转 Create 原版传动轴（沿 Z 轴 -0.50 .. +0.50）
        VertexConsumer shaftVc = Rack3DPrimitives.texturedSolidConsumer(bufferSource, CREATE_AXIS_TEX);
        poseStack.pushPose();
        poseStack.mulPose(Axis.ZP.rotationDegrees(shaftAngle));
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
        Rack3DPrimitives.drawTexturedBox(shaftVc, poseStack,
                -0.125F, -0.50F, -0.125F, 0.125F, 0.50F, 0.125F,
                6.0F / 16.0F, 0.0F, 10.0F / 16.0F, 1.0F,
                1.0F, 1.0F, 1.0F, 1.0F, packedLight, packedOverlay);
        poseStack.popPose();

        // 2. 安山岩核心表壳（居中 10×10×10 像素）
        VertexConsumer andesiteVc = Rack3DPrimitives.texturedSolidConsumer(bufferSource, ANDESITE_TEX);
        Rack3DPrimitives.drawTexturedBox(andesiteVc, poseStack,
                -0.3125F, -0.3125F, -0.3125F, 0.3125F, 0.3125F, 0.3125F,
                0.0F, 0.0F, 0.625F, 0.625F,
                0.86F, 0.88F, 0.92F, 1.0F, packedLight, packedOverlay);

        // 3. 前后端黄铜轴环压圈 + 机壳边角黄铜箍
        VertexConsumer brassVc = Rack3DPrimitives.texturedSolidConsumer(bufferSource, BRASS_TEX);
        Rack3DPrimitives.drawTexturedBox(brassVc, poseStack,
                -0.22F, -0.22F, -0.355F, 0.22F, 0.22F, -0.3125F,
                0.0F, 0.0F, 0.44F, 0.44F,
                0.96F, 0.90F, 0.78F, 1.0F, packedLight, packedOverlay);
        Rack3DPrimitives.drawTexturedBox(brassVc, poseStack,
                -0.22F, -0.22F, 0.3125F, 0.22F, 0.22F, 0.355F,
                0.0F, 0.0F, 0.44F, 0.44F,
                0.96F, 0.90F, 0.78F, 1.0F, packedLight, packedOverlay);

        // 4. 四个非轴向侧面：象牙色表盘 + 动态指针 + 醒目方向箭头（指向 +Z）
        VertexConsumer solid = Rack3DPrimitives.solidConsumer(bufferSource);
        float[] faceAngles = {0.0F, 90.0F, 180.0F, 270.0F};
        for (float roll : faceAngles) {
            poseStack.pushPose();
            poseStack.mulPose(Axis.ZP.rotationDegrees(roll));
            // 现在工作面为 +Y 面（y = 0.3125F），方向箭头指向 +Z
            float fy = 0.313F;

            // 黄铜表盘外框
            Rack3DPrimitives.drawBox(solid, poseStack,
                    -0.26F, fy, -0.26F, 0.26F, fy + 0.014F, 0.26F,
                    0.76F, 0.60F, 0.28F, 1.0F, packedLight, packedOverlay);
            // 象牙色表盘底面
            Rack3DPrimitives.drawBox(solid, poseStack,
                    -0.22F, fy + 0.014F, -0.22F, 0.22F, fy + 0.020F, 0.22F,
                    0.91F, 0.88F, 0.78F, 1.0F, packedLight, packedOverlay);

            // 醒目方向箭头（指向 +Z）：青金/琥珀高对比箭头，清晰标示单向测量方向
            float ay1 = fy + 0.021F;
            float ay2 = fy + 0.030F;
            // 箭杆（沿 Z 从 -0.17 到 +0.07）
            Rack3DPrimitives.drawBox(solid, poseStack,
                    -0.028F, ay1, -0.17F, 0.028F, ay2, 0.08F,
                    0.16F, 0.72F, 0.88F, 1.0F, LightTexture.FULL_BRIGHT, packedOverlay);
            // 箭头三级阶梯尖端（指向 +Z 尖锐）
            Rack3DPrimitives.drawBox(solid, poseStack,
                    -0.115F, ay1, 0.03F, 0.115F, ay2, 0.085F,
                    0.16F, 0.72F, 0.88F, 1.0F, LightTexture.FULL_BRIGHT, packedOverlay);
            Rack3DPrimitives.drawBox(solid, poseStack,
                    -0.078F, ay1, 0.085F, 0.078F, ay2, 0.135F,
                    0.22F, 0.84F, 0.96F, 1.0F, LightTexture.FULL_BRIGHT, packedOverlay);
            Rack3DPrimitives.drawBox(solid, poseStack,
                    -0.036F, ay1, 0.135F, 0.036F, ay2, 0.185F,
                    0.35F, 0.92F, 1.0F, 1.0F, LightTexture.FULL_BRIGHT, packedOverlay);

            // 顶部占比指针（从 -120° 偏转到 +120°，随消耗占比实时摆动）
            float needleDeg = -120.0F + dialFrac * 240.0F;
            poseStack.pushPose();
            poseStack.translate(0.0, fy + 0.031F, -0.02F);
            poseStack.mulPose(Axis.YP.rotationDegrees(-needleDeg));
            Rack3DPrimitives.drawBox(solid, poseStack,
                    -0.011F, 0.0F, -0.155F, 0.011F, 0.012F, 0.025F,
                    0.86F, 0.16F, 0.14F, 1.0F, LightTexture.FULL_BRIGHT, packedOverlay);
            Rack3DPrimitives.drawBox(solid, poseStack,
                    -0.026F, 0.0F, -0.026F, 0.026F, 0.016F, 0.026F,
                    0.78F, 0.60F, 0.24F, 1.0F, packedLight, packedOverlay);
            poseStack.popPose();

            poseStack.popPose();
        }

        poseStack.popPose();
    }
}
