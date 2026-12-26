package com.minecart.create_electronic_revolution.client.render;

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
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 单向应力表 3D 双面表渲染器：
 * <ul>
 *   <li>机身与前后输入/输出轴孔面直接复用机械动力原版应力表（{@code create:block/gauge}）方块模型；</li>
 *   <li>继承 {@link ShaftRenderer} 渲染贯穿传动轴，并在垂直于轴线的双侧挂载官方 {@code GAUGE_HEAD_STRESS} 与 {@code GAUGE_DIAL}；</li>
 *   <li>在机身顶面绘制发光单向箭头，直观标示 {@code FACING} 监测方向。</li>
 * </ul>
 */
public class DirectionalStressometerRenderer extends ShaftRenderer<DirectionalStressometerBlockEntity> {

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

        // 2. 双面官方应力表盘：严格位于垂直于传动轴且避开底座/顶面的两个相对侧面
        Direction faceA;
        Direction faceB;
        if (facing.getAxis() == Direction.Axis.X) {
            faceA = Direction.NORTH;
            faceB = Direction.SOUTH;
        } else {
            // Z 轴与 Y 轴时（blockstate X 旋转后底座在北/南），东/西两侧始终是无底座的裸露侧面
            faceA = Direction.EAST;
            faceB = Direction.WEST;
        }

        VertexConsumer solidVb = bufferSource.getBuffer(RenderType.solid());
        float dialPivot = 5.75F / 16.0F;
        renderGaugeFace(state, faceA, dialProgress, dialPivot, poseStack, solidVb, packedLight);
        renderGaugeFace(state, faceB, dialProgress, dialPivot, poseStack, solidVb, packedLight);

        // 3. 在 GaugeBody 顶面（远离底座的一侧）绘制单向箭头（局部 +Z 指向 FACING，局部 +Y 指向顶面）
        poseStack.pushPose();
        poseStack.translate(0.5, 0.5, 0.5);
        orientLocalPlusZTo(poseStack, facing);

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
        // GaugeBody 顶面位于 y = 14.05/16 - 0.5 = 0.378125F
        float topY = 0.379F;
        Rack3DPrimitives.drawBox(glowVc, poseStack,
                -0.14F, topY - 0.002F, -0.21F, 0.14F, topY + 0.004F, 0.21F,
                0.12F, 0.13F, 0.16F, 1.0F, packedLight, packedOverlay);
        Rack3DPrimitives.drawBox(glowVc, poseStack,
                -0.028F, topY, -0.16F, 0.028F, topY + 0.010F, 0.04F,
                ar, ag, ab, 1.0F, fullLight, packedOverlay);
        Rack3DPrimitives.drawBox(glowVc, poseStack,
                -0.095F, topY, 0.02F, 0.095F, topY + 0.010F, 0.080F,
                ar, ag, ab, 1.0F, fullLight, packedOverlay);
        Rack3DPrimitives.drawBox(glowVc, poseStack,
                -0.060F, topY, 0.080F, 0.060F, topY + 0.010F, 0.135F,
                ar, ag, ab, 1.0F, fullLight, packedOverlay);
        Rack3DPrimitives.drawBox(glowVc, poseStack,
                -0.026F, topY, 0.135F, 0.026F, topY + 0.010F, 0.182F,
                ar, ag, ab, 1.0F, fullLight, packedOverlay);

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
