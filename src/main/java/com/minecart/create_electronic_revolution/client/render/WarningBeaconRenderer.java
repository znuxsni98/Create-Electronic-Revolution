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
 * 旋转警报灯 3D 渲染器（参考 FIB-mod 阶梯方形警报灯模型并融入机械动力细节）：
 * - 8×2.5×8 像素深色安山岩方形工业底座 + 4 颗黄铜地脚铆钉 + 黄铜安装卡环；
 * - 4×5.5×4 像素内部旋转发光灯芯 + 金属旋转反光挡板 + 360° 扫描光束锥；
 * - 7×7×7 像素半透明有色玻璃方罩 + 5×1×5 像素阶梯顶盖 + 四角细金属防护栏筋。
 */
public class WarningBeaconRenderer implements BlockEntityRenderer<WarningBeaconBlockEntity> {

    private static final float PX = 1.0F / 16.0F;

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

        // ==================== 1. 方形工业底座（参考 FIB-mod 4..12, y=0..2.5） ====================
        // 深色安山岩铁质底座 (8×2.1×8 px)
        Rack3DPrimitives.drawBox(solid, poseStack,
                -4.0F * PX, 0.0F, -4.0F * PX,
                4.0F * PX, 2.1F * PX, 4.0F * PX,
                0.23F, 0.25F, 0.28F, 1.0F, packedLight, packedOverlay);
        // 顶部黄铜压边卡环 (7.6×0.5×7.6 px, y=2.1..2.6)
        Rack3DPrimitives.drawBox(solid, poseStack,
                -3.8F * PX, 2.1F * PX, -3.8F * PX,
                3.8F * PX, 2.6F * PX, 3.8F * PX,
                0.78F, 0.61F, 0.26F, 1.0F, packedLight, packedOverlay);
        // 4 角黄铜螺栓头
        float[][] corners = {{-3.3F, -3.3F}, {3.3F, -3.3F}, {-3.3F, 3.3F}, {3.3F, 3.3F}};
        for (float[] c : corners) {
            Rack3DPrimitives.drawBox(solid, poseStack,
                    (c[0] - 0.45F) * PX, 0.4F * PX, (c[1] - 0.45F) * PX,
                    (c[0] + 0.45F) * PX, 2.25F * PX, (c[1] + 0.45F) * PX,
                    0.82F, 0.66F, 0.30F, 1.0F, packedLight, packedOverlay);
        }

        // 四角细工业防护栏筋（Create 风格微调，紧贴 7×7 玻璃灯罩外角）
        float[][] guardCorners = {{-3.55F, -3.55F}, {3.55F, -3.55F}, {-3.55F, 3.55F}, {3.55F, 3.55F}};
        for (float[] gc : guardCorners) {
            Rack3DPrimitives.drawBox(solid, poseStack,
                    (gc[0] - 0.28F) * PX, 2.6F * PX, (gc[1] - 0.28F) * PX,
                    (gc[0] + 0.28F) * PX, 9.4F * PX, (gc[1] + 0.28F) * PX,
                    0.28F, 0.30F, 0.34F, 1.0F, packedLight, packedOverlay);
        }
        // 顶部小黄铜压帽环（位于阶梯顶盖正中）
        Rack3DPrimitives.drawBox(solid, poseStack,
                -1.6F * PX, 10.45F * PX, -1.6F * PX,
                1.6F * PX, 10.95F * PX, 1.6F * PX,
                0.78F, 0.61F, 0.26F, 1.0F, packedLight, packedOverlay);

        // ==================== 2. 内部旋转灯芯与反光罩（参考 FIB-mod 6..10, y=2.5..8.0） ====================
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(spinAngle));
        int coreLight = flashOn ? LightTexture.FULL_BRIGHT : packedLight;
        // 4×5.3×4 px 方形发光灯芯
        Rack3DPrimitives.drawBox(solid, poseStack,
                -1.85F * PX, 2.65F * PX, -1.85F * PX,
                1.85F * PX, 8.0F * PX, 1.85F * PX,
                flashOn ? Math.min(1F, cr + 0.30F) : cr * 0.35F,
                flashOn ? Math.min(1F, cg + 0.30F) : cg * 0.35F,
                flashOn ? Math.min(1F, cb + 0.30F) : cb * 0.35F,
                1.0F, coreLight, packedOverlay);
        // 背面金属旋转反光挡板（强化 360° 扫光对比）
        Rack3DPrimitives.drawBox(solid, poseStack,
                -2.05F * PX, 2.75F * PX, -2.25F * PX,
                2.05F * PX, 7.95F * PX, -1.85F * PX,
                0.78F, 0.80F, 0.84F, 1.0F, packedLight, packedOverlay);

        // 3. 激活时渲染半透明旋转扫描光束锥
        VertexConsumer trans = Rack3DPrimitives.translucentConsumer(bufferSource);
        if (flashOn) {
            poseStack.pushPose();
            poseStack.translate(0.0, 5.4F * PX, 0.0);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            Rack3DPrimitives.drawCylinderY(trans, poseStack,
                    0F, 2.2F * PX, 14.5F * PX, 0F,
                    1.2F * PX, 4.4F * PX, 8, false,
                    cr, cg, cb, 0.30F, LightTexture.FULL_BRIGHT, packedOverlay);
            poseStack.popPose();
        }
        poseStack.popPose();

        // ==================== 4. 外层半透明有色方形玻璃灯罩 + 阶梯顶盖（参考 FIB-mod 4.5..11.5 & 5.5..10.5） ====================
        float domeAlpha = flashOn ? 0.56F : 0.40F;
        int domeLight = flashOn ? LightTexture.FULL_BRIGHT : packedLight;
        // 主玻璃罩 (7×7×7 px, y=2.6..9.5)
        Rack3DPrimitives.drawBox(trans, poseStack,
                -3.5F * PX, 2.6F * PX, -3.5F * PX,
                3.5F * PX, 9.5F * PX, 3.5F * PX,
                cr, cg, cb, domeAlpha, domeLight, packedOverlay);
        // 阶梯玻璃顶盖 (5×1×5 px, y=9.5..10.5)
        Rack3DPrimitives.drawBox(trans, poseStack,
                -2.5F * PX, 9.5F * PX, -2.5F * PX,
                2.5F * PX, 10.5F * PX, 2.5F * PX,
                cr, cg, cb, domeAlpha, domeLight, packedOverlay);

        poseStack.popPose();
    }
}
