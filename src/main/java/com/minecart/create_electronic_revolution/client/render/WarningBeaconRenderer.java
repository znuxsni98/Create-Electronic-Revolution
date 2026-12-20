package com.minecart.create_electronic_revolution.client.render;

import com.minecart.create_electronic_revolution.init.block.custom.frontend.WarningBeaconBlock;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.WarningBeaconBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;

/**
 * 旋转警报灯 3D 渲染器：
 * 正八边形金属底座 + 半透明玻璃灯罩 + 内部旋转发光反光杯 + 360° 旋转扫描光束锥。
 */
public class WarningBeaconRenderer implements BlockEntityRenderer<WarningBeaconBlockEntity> {

    private static final int OCTAGON = 8;

    public WarningBeaconRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public void render(WarningBeaconBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        Direction facing = be.getBlockState().hasProperty(WarningBeaconBlock.FACING)
                ? be.getBlockState().getValue(WarningBeaconBlock.FACING)
                : Direction.UP;

        int rgb = be.getColorRgb();
        float cr = ((rgb >> 16) & 0xFF) / 255.0F;
        float cg = ((rgb >> 8) & 0xFF) / 255.0F;
        float cb = (rgb & 0xFF) / 255.0F;

        boolean active = be.isActive();
        boolean flashOn = active;
        if (active && be.isStrobe() && be.getLevel() != null) {
            flashOn = ((be.getLevel().getGameTime() / 4) % 2) == 0;
        }
        float spinAngle = be.getSpinAngle(partialTick);

        poseStack.pushPose();
        poseStack.translate(0.5, 0.5, 0.5);
        switch (facing) {
            case DOWN -> poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));
            case NORTH -> poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
            case SOUTH -> poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            case WEST -> poseStack.mulPose(Axis.ZP.rotationDegrees(90.0F));
            case EAST -> poseStack.mulPose(Axis.ZP.rotationDegrees(-90.0F));
            default -> {}
        }
        poseStack.translate(0.0, -0.5, 0.0);

        VertexConsumer solid = Rack3DPrimitives.solidConsumer(bufferSource);

        // 1. 正八边形工业底座与黄铜卡环
        Rack3DPrimitives.drawCylinderY(solid, poseStack,
                0F, 0.0F, 0.14F, 0F,
                0.26F, 0.24F, OCTAGON, true,
                0.24F, 0.26F, 0.29F, 1.0F, packedLight, packedOverlay);
        Rack3DPrimitives.drawCylinderY(solid, poseStack,
                0F, 0.14F, 0.18F, 0F,
                0.245F, 0.245F, OCTAGON, true,
                0.78F, 0.60F, 0.24F, 1.0F, packedLight, packedOverlay);

        // 2. 内部旋转灯芯与金属反光罩
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(spinAngle));
        int coreLight = flashOn ? LightTexture.FULL_BRIGHT : packedLight;
        // 发光核心
        Rack3DPrimitives.drawCylinderY(solid, poseStack,
                0F, 0.22F, 0.44F, 0F,
                0.085F, 0.075F, OCTAGON, true,
                flashOn ? Math.min(1F, cr + 0.25F) : cr * 0.35F,
                flashOn ? Math.min(1F, cg + 0.25F) : cg * 0.35F,
                flashOn ? Math.min(1F, cb + 0.25F) : cb * 0.35F,
                1.0F, coreLight, packedOverlay);
        // 侧边金属遮光反光挡板（随转速旋转，产生明显旋转扫光效果）
        Rack3DPrimitives.drawBox(solid, poseStack,
                -0.11F, 0.21F, -0.12F,
                0.11F, 0.45F, -0.085F,
                0.75F, 0.78F, 0.82F, 1.0F, packedLight, packedOverlay);

        // 3. 激活时渲染半透明旋转扫描光束锥
        VertexConsumer trans = Rack3DPrimitives.translucentConsumer(bufferSource);
        if (flashOn) {
            poseStack.pushPose();
            poseStack.translate(0.0, 0.33, 0.0);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            Rack3DPrimitives.drawCylinderY(trans, poseStack,
                    0F, 0.14F, 0.92F, 0F,
                    0.07F, 0.28F, OCTAGON, false,
                    cr, cg, cb, 0.32F, LightTexture.FULL_BRIGHT, packedOverlay);
            poseStack.popPose();
        }
        poseStack.popPose();

        // 4. 外层正八边形半透明有色玻璃灯罩
        float domeAlpha = flashOn ? 0.58F : 0.42F;
        int domeLight = flashOn ? LightTexture.FULL_BRIGHT : packedLight;
        Rack3DPrimitives.drawCylinderY(trans, poseStack,
                0F, 0.18F, 0.52F, 0F,
                0.20F, 0.17F, OCTAGON, true,
                cr, cg, cb, domeAlpha, domeLight, packedOverlay);

        poseStack.popPose();
    }
}
