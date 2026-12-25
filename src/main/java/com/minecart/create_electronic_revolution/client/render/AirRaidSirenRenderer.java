package com.minecart.create_electronic_revolution.client.render;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.minecart.create_electronic_revolution.init.block.custom.frontend.AirRaidSirenBlock;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.AirRaidSirenBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.SuperByteBuffer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 机械动力风格单风轮防空警报器 3D 渲染器：
 * - 全部采用机械动力像素风贴图（安山岩金属板、黄铜板、铜线圈），彻底告别纯色塑料感；
 * - 传动轴严格对齐 y = 0.50F (8/16) 机械动力标准轴心，且旋转方向与连接的 Create 传动杆完全一致；
 * - 前段正八边形开槽定子鼓室 + 内部高速旋转的铜质 8 叶风轮，中段安山岩机壳 + 黄铜箍 + 螺栓底座。
 */
public class AirRaidSirenRenderer extends KineticBlockEntityRenderer<AirRaidSirenBlockEntity> {

    private static final int OCTAGON = 8;
    private static final ResourceLocation ANDESITE_TEX =
            ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "textures/block/cer_andesite_plate.png");
    private static final ResourceLocation BRASS_TEX =
            ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "textures/block/cer_brass_plate.png");
    private static final ResourceLocation COPPER_TEX =
            ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "textures/block/cer_copper_coil.png");
    private static final ResourceLocation CREATE_AXIS_TEX =
            ResourceLocation.fromNamespaceAndPath("create", "textures/block/axis.png");

    public AirRaidSirenRenderer(BlockEntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    protected void renderSafe(AirRaidSirenBlockEntity be, float partialTick, PoseStack poseStack,
                              MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        BlockState state = be.getBlockState();
        Direction facing = state.hasProperty(AirRaidSirenBlock.HORIZONTAL_FACING)
                ? state.getValue(AirRaidSirenBlock.HORIZONTAL_FACING)
                : Direction.SOUTH;

        // 1. 直接调用机械动力官方半轴模型与标准旋转变换，确保与连接的 Create 传动杆零偏差无缝对齐
        SuperByteBuffer shaftBuf = CachedBuffers.partialFacing(AllPartialModels.SHAFT_HALF, state, facing.getOpposite());
        standardKineticRotationTransform(shaftBuf, be, packedLight)
                .renderInto(poseStack, bufferSource.getBuffer(RenderType.solid()));

        // 风轮采用机械动力官方角度同步，保持与传动轴完全一致的转向与相位
        float axisSign = (facing == Direction.NORTH || facing == Direction.WEST) ? -1.0F : 1.0F;
        float rotorAngle = (float) Math.toDegrees(getAngleForBe(be, be.getBlockPos(), facing.getAxis())) * axisSign;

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

        // 严格对齐机械动力标准水平传动轴中心 y = 0.50F (8/16)
        final float axisY = 0.50F;

        // ==================== Pass 1：安山岩铁壳与传动轴贴图 ====================
        VertexConsumer ironVc = Rack3DPrimitives.texturedSolidConsumer(bufferSource, ANDESITE_TEX);

        // 底座底板与立柱
        drawBoxPropUV(ironVc, poseStack, -0.26F, 0.0F, -0.24F, 0.26F, 0.0625F, 0.14F, 0.78F, 0.80F, 0.84F, packedLight, packedOverlay);
        drawBoxPropUV(ironVc, poseStack, -0.175F, 0.0625F, -0.18F, 0.175F, 0.26F, 0.08F, 0.84F, 0.86F, 0.90F, packedLight, packedOverlay);
        drawBoxPropUV(ironVc, poseStack, -0.20F, 0.24F, -0.19F, 0.20F, 0.31F, 0.09F, 0.72F, 0.74F, 0.78F, packedLight, packedOverlay);
        // 两侧工业接线盖板
        drawBoxPropUV(ironVc, poseStack, -0.225F, 0.30F, -0.13F, 0.225F, 0.46F, 0.03F, 0.88F, 0.90F, 0.94F, packedLight, packedOverlay);
        // 机身顶部吊环
        drawBoxPropUV(ironVc, poseStack, -0.025F, axisY + 0.205F, -0.085F, 0.025F, axisY + 0.275F, -0.040F, 0.82F, 0.84F, 0.88F, packedLight, packedOverlay);
        drawBoxPropUV(ironVc, poseStack, -0.055F, axisY + 0.260F, -0.080F, 0.055F, axisY + 0.305F, -0.045F, 0.90F, 0.92F, 0.95F, packedLight, packedOverlay);

        // 水平轴系（+Y -> +Z）
        poseStack.pushPose();
        poseStack.translate(0.0, axisY, 0.0);
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));

        // 电机主铁壳
        Rack3DPrimitives.drawCylinderY(ironVc, poseStack,
                0F, -0.22F, 0.10F, 0F,
                0.21F, 0.21F, OCTAGON, true,
                0.85F, 0.87F, 0.90F, 1.0F, packedLight, packedOverlay);
        // 后段端盖法兰
        Rack3DPrimitives.drawCylinderY(ironVc, poseStack,
                0F, -0.265F, -0.20F, 0F,
                0.25F, 0.24F, OCTAGON, true,
                0.76F, 0.78F, 0.82F, 1.0F, packedLight, packedOverlay);
        Rack3DPrimitives.drawCylinderY(ironVc, poseStack,
                0F, -0.335F, -0.265F, 0F,
                0.175F, 0.23F, OCTAGON, true,
                0.84F, 0.86F, 0.90F, 1.0F, packedLight, packedOverlay);

        // 传动轴已由上方 Create 官方 AllPartialModels.SHAFT_HALF 精准渲染

        // 前段鼓室后底盘 + 8 根开槽定子铁肋条
        Rack3DPrimitives.drawCylinderY(ironVc, poseStack,
                0F, 0.095F, 0.135F, 0F,
                0.33F, 0.33F, OCTAGON, true,
                0.68F, 0.70F, 0.74F, 1.0F, packedLight, packedOverlay);
        for (int i = 0; i < OCTAGON; i++) {
            float deg = i * 45.0F + 22.5F;
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(deg));
            drawBoxPropUV(ironVc, poseStack, -0.042F, 0.135F, 0.270F, 0.042F, 0.425F, 0.338F, 0.82F, 0.84F, 0.88F, packedLight, packedOverlay);
            drawBoxPropUV(ironVc, poseStack, -0.110F, 0.415F, 0.218F, 0.110F, 0.444F, 0.250F, 0.70F, 0.72F, 0.76F, packedLight, packedOverlay);
            poseStack.popPose();
        }
        poseStack.popPose();

        // ==================== Pass 2：机械动力黄铜镶边、加强箍、轴承领与螺栓 ====================
        VertexConsumer brassVc = Rack3DPrimitives.texturedSolidConsumer(bufferSource, BRASS_TEX);

        // 底座四角黄铜地脚螺栓
        float[][] boltPos = {{-0.20F, -0.18F}, {0.20F, -0.18F}, {-0.20F, 0.08F}, {0.20F, 0.08F}};
        for (float[] bp : boltPos) {
            drawBoxPropUV(brassVc, poseStack,
                    bp[0] - 0.032F, 0.0625F, bp[1] - 0.032F,
                    bp[0] + 0.032F, 0.095F, bp[1] + 0.032F,
                    1.0F, 0.96F, 0.88F, packedLight, packedOverlay);
        }

        poseStack.pushPose();
        poseStack.translate(0.0, axisY, 0.0);
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));

        // 中段两圈黄铜加强箍
        Rack3DPrimitives.drawCylinderY(brassVc, poseStack,
                0F, -0.145F, -0.115F, 0F,
                0.222F, 0.222F, OCTAGON, true,
                1.0F, 0.95F, 0.86F, 1.0F, packedLight, packedOverlay);
        Rack3DPrimitives.drawCylinderY(brassVc, poseStack,
                0F, 0.015F, 0.045F, 0F,
                0.222F, 0.222F, OCTAGON, true,
                1.0F, 0.95F, 0.86F, 1.0F, packedLight, packedOverlay);
        // 后置黄铜轴承领
        Rack3DPrimitives.drawCylinderY(brassVc, poseStack,
                0F, -0.390F, -0.325F, 0F,
                0.155F, 0.155F, OCTAGON, true,
                1.0F, 0.96F, 0.88F, 1.0F, packedLight, packedOverlay);
        // 鼓室后缘黄铜箍
        Rack3DPrimitives.drawCylinderY(brassVc, poseStack,
                0F, 0.105F, 0.145F, 0F,
                0.346F, 0.346F, OCTAGON, false,
                1.0F, 0.96F, 0.88F, 1.0F, packedLight, packedOverlay);
        // 前口正八边形黄铜框
        for (int i = 0; i < OCTAGON; i++) {
            float deg = i * 45.0F + 22.5F;
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(deg));
            drawBoxPropUV(brassVc, poseStack, -0.138F, 0.405F, 0.245F, 0.138F, 0.448F, 0.348F, 1.0F, 0.96F, 0.88F, packedLight, packedOverlay);
            poseStack.popPose();
        }
        poseStack.popPose();

        // ==================== Pass 3：内部高速旋转的铜质 8 叶风轮 ====================
        VertexConsumer copperVc = Rack3DPrimitives.texturedSolidConsumer(bufferSource, COPPER_TEX);
        poseStack.pushPose();
        poseStack.translate(0.0, axisY, 0.0);
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
        poseStack.mulPose(Axis.YP.rotationDegrees(rotorAngle));

        Rack3DPrimitives.drawCylinderY(copperVc, poseStack,
                0F, 0.135F, 0.365F, 0F,
                0.085F, 0.068F, OCTAGON, true,
                1.0F, 0.92F, 0.84F, 1.0F, packedLight, packedOverlay);

        for (int i = 0; i < OCTAGON; i++) {
            float deg = i * 45.0F;
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(deg));
            poseStack.translate(0.0, 0.265F, 0.165F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(22.0F));
            drawBoxPropUV(copperVc, poseStack, -0.016F, -0.115F, -0.092F, 0.016F, 0.115F, 0.092F, 1.0F, 0.92F, 0.84F, packedLight, packedOverlay);
            poseStack.popPose();
        }
        poseStack.popPose();

        poseStack.popPose();
    }

    /** 按物理尺寸等比映射贴图 UV（抗混叠，保持 16×16 机械动力像素密度一致） */
    private static void drawBoxPropUV(VertexConsumer vc, PoseStack poseStack,
                                      float x1, float y1, float z1,
                                      float x2, float y2, float z2,
                                      float r, float g, float b,
                                      int light, int overlay) {
        float uMax = Math.max(0.125F, Math.min(1.0F, Math.max(Math.abs(x2 - x1), Math.abs(z2 - z1))));
        float vMax = Math.max(0.125F, Math.min(1.0F, Math.max(Math.abs(y2 - y1), Math.abs(z2 - z1))));
        Rack3DPrimitives.drawTexturedBox(vc, poseStack, x1, y1, z1, x2, y2, z2,
                0.0F, 0.0F, uMax, vMax, r, g, b, 1.0F, light, overlay);
    }
}
