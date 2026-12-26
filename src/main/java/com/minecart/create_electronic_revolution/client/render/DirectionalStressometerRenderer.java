package com.minecart.create_electronic_revolution.client.render;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.minecart.create_electronic_revolution.init.block.custom.frontend.DirectionalStressometerBlock;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.DirectionalStressometerBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.kinetics.base.ShaftRenderer;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.SuperByteBuffer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 单向应力表 3D 双面表渲染器：
 * <ul>
 *   <li>继承机械动力官方 {@link ShaftRenderer}，贯穿传动轴相位与位置 100% 同步；</li>
 *   <li>严格遵循机械动力官方 {@code GaugeRenderer.rotateBufferTowards} 旋转公式，将两块官方 {@code GAUGE_HEAD_STRESS}
 *       表盘与 {@code GAUGE_DIAL} 指针精准挂载在垂直于传动轴的正反两侧（绝不占用输入/输出轴端）；</li>
 *   <li>在未装表盘的顶/底面嵌入精致单向箭头标示下游统计方向。</li>
 * </ul>
 */
public class DirectionalStressometerRenderer extends ShaftRenderer<DirectionalStressometerBlockEntity> {

    private static final ResourceLocation ANDESITE_TEX =
            ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "textures/block/cer_andesite_plate.png");
    private static final ResourceLocation BRASS_TEX =
            ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "textures/block/cer_brass_plate.png");

    public DirectionalStressometerRenderer(BlockEntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    protected void renderSafe(DirectionalStressometerBlockEntity be, float partialTicks, PoseStack poseStack,
                              MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        // 1. 官方 ShaftRenderer 渲染贯穿传动轴
        super.renderSafe(be, partialTicks, poseStack, bufferSource, packedLight, packedOverlay);

        BlockState state = be.getBlockState();
        Direction facing = state.hasProperty(DirectionalStressometerBlock.FACING)
                ? state.getValue(DirectionalStressometerBlock.FACING)
                : Direction.NORTH;

        float sharePct = Mth.clamp(be.getDirectionalSharePercent(), 0.0F, 100.0F);
        float dialProgress = sharePct / 100.0F;

        // 2. 双面官方应力表盘：严格位于垂直于传动轴的两个相对侧面
        Direction faceA;
        Direction faceB;
        if (facing.getAxis() == Direction.Axis.X) {
            faceA = Direction.NORTH;
            faceB = Direction.SOUTH;
        } else if (facing.getAxis() == Direction.Axis.Z) {
            faceA = Direction.EAST;
            faceB = Direction.WEST;
        } else {
            faceA = Direction.NORTH;
            faceB = Direction.SOUTH;
        }

        VertexConsumer solidVb = bufferSource.getBuffer(RenderType.solid());
        float dialPivot = 5.75F / 16.0F;
        renderGaugeFace(state, faceA, dialProgress, dialPivot, poseStack, solidVb, packedLight);
        renderGaugeFace(state, faceB, dialProgress, dialPivot, poseStack, solidVb, packedLight);

        // 3. 紧致机壳与顶/底单向黄铜箭头标牌（局部 +Z 指向 FACING）
        poseStack.pushPose();
        poseStack.translate(0.5, 0.5, 0.5);
        orientLocalPlusZTo(poseStack, facing);

        VertexConsumer ironVc = Rack3DPrimitives.texturedSolidConsumer(bufferSource, ANDESITE_TEX);
        Rack3DPrimitives.drawTexturedBox(ironVc, poseStack,
                -0.372F, -0.372F, -0.372F, 0.372F, 0.372F, 0.372F,
                0F, 0F, 1F, 1F, 0.86F, 0.87F, 0.90F, 1.0F, packedLight, packedOverlay);

        VertexConsumer brassVc = Rack3DPrimitives.texturedSolidConsumer(bufferSource, BRASS_TEX);
        Rack3DPrimitives.drawTexturedBox(brassVc, poseStack,
                -0.388F, -0.388F, 0.285F, 0.388F, 0.388F, 0.390F,
                0F, 0F, 1F, 0.22F, 0.96F, 0.90F, 0.72F, 1.0F, packedLight, packedOverlay);
        Rack3DPrimitives.drawTexturedBox(brassVc, poseStack,
                -0.382F, -0.382F, -0.386F, 0.382F, 0.382F, -0.305F,
                0F, 0.78F, 1F, 1F, 0.82F, 0.78F, 0.66F, 1.0F, packedLight, packedOverlay);

        // 仅在未安装表盘的两个相对面绘制单向箭头（指向 +Z = FACING）
        float ar, ag, ab;
        if (sharePct >= 80.0F) {
            ar = 1.00F; ag = 0.28F; ab = 0.24F;
        } else if (sharePct >= 50.0F) {
            ar = 1.00F; ag = 0.78F; ab = 0.22F;
        } else {
            ar = 0.30F; ag = 0.92F; ab = 0.58F;
        }
        VertexConsumer glowVc = Rack3DPrimitives.solidConsumer(bufferSource);
        int fullLight = LightTexture.FULL_BRIGHT;
        int[] arrowAngles = (facing.getAxis() == Direction.Axis.Y) ? new int[]{0, 180} : new int[]{90, 270};
        for (int deg : arrowAngles) {
            poseStack.pushPose();
            poseStack.mulPose(Axis.ZP.rotationDegrees(deg));
            float surfX = 0.376F;
            Rack3DPrimitives.drawBox(glowVc, poseStack,
                    surfX - 0.002F, -0.14F, -0.21F, surfX + 0.004F, 0.14F, 0.21F,
                    0.12F, 0.13F, 0.16F, 1.0F, packedLight, packedOverlay);
            Rack3DPrimitives.drawBox(glowVc, poseStack,
                    surfX, -0.028F, -0.16F, surfX + 0.010F, 0.028F, 0.04F,
                    ar, ag, ab, 1.0F, fullLight, packedOverlay);
            Rack3DPrimitives.drawBox(glowVc, poseStack,
                    surfX, -0.095F, 0.02F, surfX + 0.010F, 0.095F, 0.080F,
                    ar, ag, ab, 1.0F, fullLight, packedOverlay);
            Rack3DPrimitives.drawBox(glowVc, poseStack,
                    surfX, -0.060F, 0.080F, surfX + 0.010F, 0.060F, 0.135F,
                    ar, ag, ab, 1.0F, fullLight, packedOverlay);
            Rack3DPrimitives.drawBox(glowVc, poseStack,
                    surfX, -0.026F, 0.135F, surfX + 0.010F, 0.026F, 0.182F,
                    ar, ag, ab, 1.0F, fullLight, packedOverlay);
            poseStack.popPose();
        }

        poseStack.popPose();
    }

    /** 严格复用机械动力官方 GaugeRenderer.rotateBufferTowards 的朝向公式 */
    private static void renderGaugeFace(BlockState state, Direction face, float dialProgress, float dialPivot,
                                        PoseStack poseStack, VertexConsumer solidVb, int packedLight) {
        SuperByteBuffer headBuf = CachedBuffers.partial(AllPartialModels.GAUGE_HEAD_STRESS, state);
        SuperByteBuffer dialBuf = CachedBuffers.partial(AllPartialModels.GAUGE_DIAL, state);
        float rad = (float) ((-face.toYRot() - 90.0F) * Mth.DEG_TO_RAD);

        poseStack.pushPose();
        headBuf.rotateCentered(rad, Direction.UP)
                .light(packedLight)
                .renderInto(poseStack, solidVb);
        dialBuf.rotateCentered(rad, Direction.UP)
                .translate(0, dialPivot, dialPivot)
                .rotate((float) (Math.PI / 2.0 * -dialProgress), Direction.EAST)
                .translate(0, -dialPivot, -dialPivot)
                .light(packedLight)
                .renderInto(poseStack, solidVb);
        poseStack.popPose();
    }

    private static void orientLocalPlusZTo(PoseStack ps, Direction dir) {
        switch (dir) {
            case SOUTH -> {}
            case NORTH -> ps.mulPose(Axis.YP.rotationDegrees(180.0F));
            case EAST -> ps.mulPose(Axis.YP.rotationDegrees(90.0F));
            case WEST -> ps.mulPose(Axis.YP.rotationDegrees(-90.0F));
            case UP -> ps.mulPose(Axis.XP.rotationDegrees(-90.0F));
            case DOWN -> ps.mulPose(Axis.XP.rotationDegrees(90.0F));
        }
    }
}
