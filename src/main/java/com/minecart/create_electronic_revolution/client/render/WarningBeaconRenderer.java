package com.minecart.create_electronic_revolution.client.render;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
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
import net.minecraft.resources.ResourceLocation;

/**
 * 旋转警报灯 3D 渲染器（参考 FIB-mod 阶梯方形警报灯模型 + 机械动力像素贴图质感）：
 * - 安山岩金属底座 + 黄铜压环/四角螺栓/顶帽 + 四角工业护栏筋；
 * - 内部 4×5.3×4 旋转发光灯芯 + 金属反光罩 + 360° 扫描光束；
 * - 外层采用机械动力展示玻璃贴图着色的 7×7×7 半透明玻璃罩 + 5×1×5 阶梯顶盖。
 */
public class WarningBeaconRenderer implements BlockEntityRenderer<WarningBeaconBlockEntity> {

    private static final float PX = 1.0F / 16.0F;
    private static final ResourceLocation ANDESITE_TEX =
            ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "textures/block/cer_andesite_plate.png");
    private static final ResourceLocation BRASS_TEX =
            ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "textures/block/cer_brass_plate.png");
    private static final ResourceLocation GLASS_TEX =
            ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "textures/block/create_showcase_glass.png");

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
            long gt = be.getLevel().getGameTime();
            int preset = be.getPresetIndex();
            flashOn = switch (preset) {
                // 0: NFPA T3 三连闪烁 + 停顿（4 秒周期 = 80t）
                case 0 -> {
                    long m = gt % 80L;
                    yield m < 10L || (m >= 20L && m < 30L) || (m >= 40L && m < 50L);
                }
                // 5: 收容失效重型长脉冲（64t 周期两段长亮）
                case 5 -> {
                    long m = gt % 64L;
                    yield m < 19L || (m >= 25L && m < 45L);
                }
                // 6: 反应堆核心熔毁急促高频爆闪
                case 6 -> ((gt / 2L) % 2L) == 0L;
                // 7: 舰桥红色警戒双连闪 + 间隔（36t 周期）
                case 7 -> {
                    long m = gt % 36L;
                    yield m < 10L || (m >= 14L && m < 24L);
                }
                // 8: 安保雷达双连短闪（20t 周期）
                case 8 -> {
                    long m = gt % 20L;
                    yield m < 4L || (m >= 6L && m < 10L);
                }
                default -> ((gt / 4L) % 2L) == 0L;
            };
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

        // ==================== Pass 1：安山岩底座与四角护栏 ====================
        VertexConsumer ironVc = Rack3DPrimitives.texturedSolidConsumer(bufferSource, ANDESITE_TEX);
        // 8×2.1×8 px 方形安山岩工业底座
        Rack3DPrimitives.drawTexturedBox(ironVc, poseStack,
                -4.0F * PX, 0.0F, -4.0F * PX,
                4.0F * PX, 2.1F * PX, 4.0F * PX,
                0.25F, 0.25F, 0.75F, 0.75F,
                0.78F, 0.80F, 0.84F, 1.0F, packedLight, packedOverlay);

        // 四角细金属防护栏筋
        float[][] guardCorners = {{-3.55F, -3.55F}, {3.55F, -3.55F}, {-3.55F, 3.55F}, {3.55F, 3.55F}};
        for (float[] gc : guardCorners) {
            Rack3DPrimitives.drawTexturedBox(ironVc, poseStack,
                    (gc[0] - 0.28F) * PX, 2.6F * PX, (gc[1] - 0.28F) * PX,
                    (gc[0] + 0.28F) * PX, 9.4F * PX, (gc[1] + 0.28F) * PX,
                    0.0F, 0.0F, 0.125F, 0.5F,
                    0.76F, 0.78F, 0.82F, 1.0F, packedLight, packedOverlay);
        }

        // ==================== Pass 2：机械动力黄铜卡环、四角螺栓与顶帽 ====================
        VertexConsumer brassVc = Rack3DPrimitives.texturedSolidConsumer(bufferSource, BRASS_TEX);
        Rack3DPrimitives.drawTexturedBox(brassVc, poseStack,
                -3.8F * PX, 2.1F * PX, -3.8F * PX,
                3.8F * PX, 2.6F * PX, 3.8F * PX,
                0.25F, 0.25F, 0.75F, 0.75F,
                1.0F, 0.96F, 0.88F, 1.0F, packedLight, packedOverlay);

        float[][] corners = {{-3.3F, -3.3F}, {3.3F, -3.3F}, {-3.3F, 3.3F}, {3.3F, 3.3F}};
        for (float[] c : corners) {
            Rack3DPrimitives.drawTexturedBox(brassVc, poseStack,
                    (c[0] - 0.45F) * PX, 0.4F * PX, (c[1] - 0.45F) * PX,
                    (c[0] + 0.45F) * PX, 2.25F * PX, (c[1] + 0.45F) * PX,
                    0.0F, 0.0F, 0.125F, 0.25F,
                    1.0F, 0.96F, 0.88F, 1.0F, packedLight, packedOverlay);
        }

        // 顶部黄铜压帽
        Rack3DPrimitives.drawTexturedBox(brassVc, poseStack,
                -1.6F * PX, 10.45F * PX, -1.6F * PX,
                1.6F * PX, 10.95F * PX, 1.6F * PX,
                0.35F, 0.35F, 0.65F, 0.65F,
                1.0F, 0.96F, 0.88F, 1.0F, packedLight, packedOverlay);

        // ==================== Pass 3：内部旋转灯芯与反光罩 ====================
        VertexConsumer solid = Rack3DPrimitives.solidConsumer(bufferSource);
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(spinAngle));
        int coreLight = flashOn ? LightTexture.FULL_BRIGHT : packedLight;
        Rack3DPrimitives.drawBox(solid, poseStack,
                -1.85F * PX, 2.65F * PX, -1.85F * PX,
                1.85F * PX, 8.0F * PX, 1.85F * PX,
                flashOn ? Math.min(1F, cr + 0.30F) : cr * 0.35F,
                flashOn ? Math.min(1F, cg + 0.30F) : cg * 0.35F,
                flashOn ? Math.min(1F, cb + 0.30F) : cb * 0.35F,
                1.0F, coreLight, packedOverlay);
        // 背面金属反光罩
        Rack3DPrimitives.drawBox(solid, poseStack,
                -2.05F * PX, 2.75F * PX, -2.25F * PX,
                2.05F * PX, 7.95F * PX, -1.85F * PX,
                0.80F, 0.82F, 0.86F, 1.0F, packedLight, packedOverlay);

        // 激活时半透明扫描光束锥
        if (flashOn) {
            VertexConsumer beamTrans = Rack3DPrimitives.translucentConsumer(bufferSource);
            poseStack.pushPose();
            poseStack.translate(0.0, 5.4F * PX, 0.0);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            Rack3DPrimitives.drawCylinderY(beamTrans, poseStack,
                    0F, 2.2F * PX, 14.5F * PX, 0F,
                    1.2F * PX, 4.4F * PX, 8, false,
                    cr, cg, cb, 0.30F, LightTexture.FULL_BRIGHT, packedOverlay);
            poseStack.popPose();
        }
        poseStack.popPose();

        // ==================== Pass 4：机械动力玻璃贴图有色灯罩 + 阶梯顶盖 ====================
        VertexConsumer glassVc = Rack3DPrimitives.texturedTranslucentConsumer(bufferSource, GLASS_TEX);
        float domeAlpha = flashOn ? 0.66F : 0.50F;
        int domeLight = flashOn ? LightTexture.FULL_BRIGHT : packedLight;
        Rack3DPrimitives.drawTexturedBox(glassVc, poseStack,
                -3.5F * PX, 2.6F * PX, -3.5F * PX,
                3.5F * PX, 9.5F * PX, 3.5F * PX,
                0.0F, 0.0F, 1.0F, 1.0F,
                cr, cg, cb, domeAlpha, domeLight, packedOverlay);
        Rack3DPrimitives.drawTexturedBox(glassVc, poseStack,
                -2.5F * PX, 9.5F * PX, -2.5F * PX,
                2.5F * PX, 10.5F * PX, 2.5F * PX,
                0.15F, 0.15F, 0.85F, 0.85F,
                cr, cg, cb, domeAlpha, domeLight, packedOverlay);

        poseStack.popPose();
    }
}
