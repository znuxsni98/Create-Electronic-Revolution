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
 * 旋转警报灯 3D 工业圆顶渲染器：
 * <ul>
 *   <li>八边形铸铁法兰底座 + 4 颗黄铜安装耳栓 + 阶梯黄铜卡圈；</li>
 *   <li>12 棱圆筒穹顶玻璃灯罩 + 4 根黄铜防护笼筋 + 顶部金属压帽；</li>
 *   <li>内部旋转抛物面反光碗 + 炽热卤素灯芯 + 双层体积感扫描光束。</li>
 * </ul>
 */
public class WarningBeaconRenderer implements BlockEntityRenderer<WarningBeaconBlockEntity> {

    private static final float PX = 1.0F / 16.0F;
    private static final ResourceLocation ANDESITE_TEX =
            ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "textures/block/cer_andesite_plate.png");
    private static final ResourceLocation BRASS_TEX =
            ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "textures/block/cer_brass_plate.png");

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
                case 0 -> {
                    long m = gt % 80L;
                    yield m < 10L || (m >= 20L && m < 30L) || (m >= 40L && m < 50L);
                }
                case 5 -> {
                    long m = gt % 64L;
                    yield m < 19L || (m >= 25L && m < 45L);
                }
                case 6 -> ((gt / 2L) % 2L) == 0L;
                case 7 -> {
                    long m = gt % 36L;
                    yield m < 10L || (m >= 14L && m < 24L);
                }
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

        VertexConsumer solid = Rack3DPrimitives.solidConsumer(bufferSource);

        // ==================== Pass 1：八边形铸铁法兰底座 + 阶梯黄铜压环 ====================
        Rack3DPrimitives.drawCylinderY(solid, poseStack,
                0F, 0.0F, 1.35F * PX, 0F,
                4.95F * PX, 4.65F * PX, 8, true,
                0.24F, 0.25F, 0.28F, 1.0F, packedLight, packedOverlay);
        Rack3DPrimitives.drawCylinderY(solid, poseStack,
                0F, 1.35F * PX, 2.35F * PX, 0F,
                4.25F * PX, 4.05F * PX, 12, true,
                0.30F, 0.32F, 0.35F, 1.0F, packedLight, packedOverlay);
        // 黄铜卡口环
        Rack3DPrimitives.drawCylinderY(solid, poseStack,
                0F, 2.35F * PX, 2.95F * PX, 0F,
                4.15F * PX, 3.95F * PX, 12, true,
                0.82F, 0.66F, 0.30F, 1.0F, packedLight, packedOverlay);

        // 4 个外扩安装耳与黄铜六角螺栓
        VertexConsumer ironVc = Rack3DPrimitives.texturedSolidConsumer(bufferSource, ANDESITE_TEX);
        VertexConsumer brassVc = Rack3DPrimitives.texturedSolidConsumer(bufferSource, BRASS_TEX);
        for (int i = 0; i < 4; i++) {
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(45.0F + i * 90.0F));
            Rack3DPrimitives.drawTexturedBox(ironVc, poseStack,
                    -0.85F * PX, 0.0F, 3.8F * PX,
                    0.85F * PX, 1.05F * PX, 5.45F * PX,
                    0.2F, 0.2F, 0.6F, 0.6F,
                    0.68F, 0.70F, 0.74F, 1.0F, packedLight, packedOverlay);
            Rack3DPrimitives.drawTexturedBox(brassVc, poseStack,
                    -0.45F * PX, 1.05F * PX, 4.35F * PX,
                    0.45F * PX, 1.48F * PX, 5.20F * PX,
                    0.2F, 0.2F, 0.6F, 0.6F,
                    1.0F, 0.94F, 0.78F, 1.0F, packedLight, packedOverlay);
            // 竖直黄铜防撞护笼筋
            Rack3DPrimitives.drawTexturedBox(brassVc, poseStack,
                    -0.28F * PX, 2.8F * PX, 3.75F * PX,
                    0.28F * PX, 8.9F * PX, 4.18F * PX,
                    0.0F, 0.0F, 0.2F, 0.8F,
                    0.88F, 0.76F, 0.44F, 1.0F, packedLight, packedOverlay);
            // 顶部收拢护笼斜筋
            Rack3DPrimitives.drawTexturedBox(brassVc, poseStack,
                    -0.25F * PX, 8.9F * PX, 1.65F * PX,
                    0.25F * PX, 9.35F * PX, 4.05F * PX,
                    0.0F, 0.0F, 0.2F, 0.6F,
                    0.88F, 0.76F, 0.44F, 1.0F, packedLight, packedOverlay);
            poseStack.popPose();
        }

        // 中腰防护金属细圈 + 顶部黄铜收口压帽
        Rack3DPrimitives.drawCylinderY(solid, poseStack,
                0F, 5.85F * PX, 6.25F * PX, 0F,
                4.02F * PX, 4.02F * PX, 12, false,
                0.76F, 0.62F, 0.30F, 1.0F, packedLight, packedOverlay);
        Rack3DPrimitives.drawCylinderY(solid, poseStack,
                0F, 9.55F * PX, 10.35F * PX, 0F,
                1.95F * PX, 1.45F * PX, 12, true,
                0.82F, 0.66F, 0.30F, 1.0F, packedLight, packedOverlay);

        // ==================== Pass 2：内部旋转反光碗、卤素灯芯与双层体积光束 ====================
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(spinAngle));
        int coreLight = flashOn ? LightTexture.FULL_BRIGHT : packedLight;

        // 中心发光卤素灯芯柱
        Rack3DPrimitives.drawCylinderY(solid, poseStack,
                0F, 3.0F * PX, 7.6F * PX, 0F,
                1.05F * PX, 0.85F * PX, 10, true,
                flashOn ? Math.min(1F, cr + 0.55F) : cr * 0.32F,
                flashOn ? Math.min(1F, cg + 0.55F) : cg * 0.32F,
                flashOn ? Math.min(1F, cb + 0.55F) : cb * 0.32F,
                1.0F, coreLight, packedOverlay);

        // 背面银灰抛物面金属反光碗（左右侧翼 + 背板）
        Rack3DPrimitives.drawBox(solid, poseStack,
                -1.65F * PX, 3.3F * PX, -1.75F * PX,
                1.65F * PX, 7.5F * PX, -1.25F * PX,
                0.84F, 0.86F, 0.90F, 1.0F, packedLight, packedOverlay);
        Rack3DPrimitives.drawBox(solid, poseStack,
                -1.85F * PX, 3.5F * PX, -1.55F * PX,
                -1.35F * PX, 7.3F * PX, 0.15F * PX,
                0.76F, 0.78F, 0.82F, 1.0F, packedLight, packedOverlay);
        Rack3DPrimitives.drawBox(solid, poseStack,
                1.35F * PX, 3.5F * PX, -1.55F * PX,
                1.85F * PX, 7.3F * PX, 0.15F * PX,
                0.76F, 0.78F, 0.82F, 1.0F, packedLight, packedOverlay);

        // 激活时双层旋转体积光束（内芯高亮 + 外层柔光晕）
        if (flashOn) {
            VertexConsumer beamTrans = Rack3DPrimitives.translucentConsumer(bufferSource);
            poseStack.pushPose();
            poseStack.translate(0.0, 5.4F * PX, 0.0);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            Rack3DPrimitives.drawCylinderY(beamTrans, poseStack,
                    0F, 1.4F * PX, 13.5F * PX, 0F,
                    0.95F * PX, 3.1F * PX, 10, false,
                    Math.min(1F, cr + 0.35F), Math.min(1F, cg + 0.35F), Math.min(1F, cb + 0.35F),
                    0.34F, LightTexture.FULL_BRIGHT, packedOverlay);
            Rack3DPrimitives.drawCylinderY(beamTrans, poseStack,
                    0F, 1.8F * PX, 17.5F * PX, 0F,
                    1.55F * PX, 5.4F * PX, 10, false,
                    cr, cg, cb,
                    0.16F, LightTexture.FULL_BRIGHT, packedOverlay);
            poseStack.popPose();
        }
        poseStack.popPose();

        // ==================== Pass 3：12 棱圆筒穹顶半透明着色玻璃罩 ====================
        VertexConsumer glassTrans = Rack3DPrimitives.translucentConsumer(bufferSource);
        float domeAlpha = flashOn ? 0.56F : 0.42F;
        int domeLight = flashOn ? LightTexture.FULL_BRIGHT : packedLight;
        // 下直筒段
        Rack3DPrimitives.drawCylinderY(glassTrans, poseStack,
                0F, 2.95F * PX, 8.15F * PX, 0F,
                3.55F * PX, 3.45F * PX, 12, false,
                cr, cg, cb, domeAlpha, domeLight, packedOverlay);
        // 上圆穹过渡段
        Rack3DPrimitives.drawCylinderY(glassTrans, poseStack,
                0F, 8.15F * PX, 9.65F * PX, 0F,
                3.45F * PX, 1.95F * PX, 12, true,
                cr, cg, cb, domeAlpha, domeLight, packedOverlay);

        poseStack.popPose();
    }
}
