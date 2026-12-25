package com.minecart.create_electronic_revolution.client.render;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.minecart.create_electronic_revolution.init.block.custom.frontend.DirectionalStressometerBlock;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.DirectionalStressometerBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.kinetics.base.ShaftRenderer;
import net.createmod.catnip.math.AngleHelper;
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
 * 单向应力表 3D 渲染器（[-<-]）：
 * <ul>
 *   <li>继承机械动力官方 {@link ShaftRenderer}，直接渲染原生同步的传动轴（零相位/位置偏差）；</li>
 *   <li>机壳融合「机械动力应力表」与「过应力离合器」黄铜/安山岩工业结构，并挂载原生 {@code GAUGE_HEAD_STRESS} 与 {@code GAUGE_DIAL} 指针；</li>
 *   <li>机身四侧带有指向 {@code FACING} 方向的高对比发光箭头（[-<-]），直观标示下游应力统计方向。</li>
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
        // 1. 直接使用机械动力官方 ShaftRenderer 渲染贯穿传动轴（与相邻 Create 传动杆相位与位置 100% 对齐）
        super.renderSafe(be, partialTicks, poseStack, bufferSource, packedLight, packedOverlay);

        BlockState state = be.getBlockState();
        Direction facing = state.hasProperty(DirectionalStressometerBlock.FACING)
                ? state.getValue(DirectionalStressometerBlock.FACING)
                : Direction.NORTH;

        float sharePct = Mth.clamp(be.getDirectionalSharePercent(), 0.0F, 100.0F);
        float dialProgress = sharePct / 100.0F;

        // 2. 挂载机械动力官方应力表表头（GAUGE_HEAD_STRESS）与联动指针（GAUGE_DIAL）
        Direction headFace = (facing.getAxis() == Direction.Axis.Y) ? Direction.NORTH : Direction.UP;
        VertexConsumer solidVb = bufferSource.getBuffer(RenderType.solid());
        SuperByteBuffer headBuf = CachedBuffers.partial(AllPartialModels.GAUGE_HEAD_STRESS, state);
        SuperByteBuffer dialBuf = CachedBuffers.partial(AllPartialModels.GAUGE_DIAL, state);

        float dialPivot = 5.75F / 16.0F;
        poseStack.pushPose();
        rotateGaugeFace(headBuf, headFace).light(packedLight).renderInto(poseStack, solidVb);
        rotateGaugeFace(dialBuf, headFace)
                .translate(0, dialPivot, dialPivot)
                .rotate(Direction.Axis.X, (float) (Math.PI / 2.0 * -dialProgress))
                .translate(0, -dialPivot, -dialPivot)
                .light(packedLight)
                .renderInto(poseStack, solidVb);
        poseStack.popPose();

        // 3. 融合过应力离合器风格的黄铜箍 + 安山岩中段壳体 + 四向方向箭头 [-<-]（局部 +Z 指向 FACING）
        poseStack.pushPose();
        poseStack.translate(0.5, 0.5, 0.5);
        orientLocalPlusZTo(poseStack, facing);

        // 暗铁主体核心块（紧贴官方应力表尺寸，不遮挡传动轴端面）
        VertexConsumer ironVc = Rack3DPrimitives.texturedSolidConsumer(bufferSource, ANDESITE_TEX);
        Rack3DPrimitives.drawTexturedBox(ironVc, poseStack,
                -0.375F, -0.375F, -0.375F, 0.375F, 0.375F, 0.375F,
                0F, 0F, 1F, 1F, 0.84F, 0.86F, 0.90F, 1.0F, packedLight, packedOverlay);

        // 过应力离合器风双黄铜端箍（进端与出端，出端略厚以区分方向）
        VertexConsumer brassVc = Rack3DPrimitives.texturedSolidConsumer(bufferSource, BRASS_TEX);
        Rack3DPrimitives.drawTexturedBox(brassVc, poseStack,
                -0.415F, -0.415F, 0.24F, 0.415F, 0.415F, 0.395F,
                0F, 0F, 1F, 0.28F, 0.96F, 0.90F, 0.74F, 1.0F, packedLight, packedOverlay);
        Rack3DPrimitives.drawTexturedBox(brassVc, poseStack,
                -0.405F, -0.405F, -0.395F, 0.405F, 0.405F, -0.27F,
                0F, 0.72F, 1F, 1F, 0.86F, 0.80F, 0.66F, 1.0F, packedLight, packedOverlay);

        // 4 个侧面上的单向发光指示箭头（指向 +Z = FACING，颜色随方向消耗占比绿→黄→红变化）
        float ar, ag, ab;
        if (sharePct >= 80.0F) {
            ar = 1.00F; ag = 0.28F; ab = 0.24F;
        } else if (sharePct >= 50.0F) {
            ar = 1.00F; ag = 0.78F; ab = 0.22F;
        } else {
            ar = 0.28F; ag = 0.94F; ab = 0.60F;
        }
        VertexConsumer glowVc = Rack3DPrimitives.solidConsumer(bufferSource);
        int fullLight = LightTexture.FULL_BRIGHT;
        for (int i = 0; i < 4; i++) {
            poseStack.pushPose();
            poseStack.mulPose(Axis.ZP.rotationDegrees(i * 90.0F));
            float surfX = 0.382F;
            // 暗色凹槽衬底
            Rack3DPrimitives.drawBox(glowVc, poseStack,
                    surfX - 0.004F, -0.15F, -0.22F, surfX + 0.004F, 0.15F, 0.22F,
                    0.12F, 0.14F, 0.17F, 1.0F, packedLight, packedOverlay);
            // 发光箭尾杆 + 三阶锐利箭头（指向 +Z）
            Rack3DPrimitives.drawBox(glowVc, poseStack,
                    surfX, -0.032F, -0.17F, surfX + 0.012F, 0.032F, 0.05F,
                    ar, ag, ab, 1.0F, fullLight, packedOverlay);
            Rack3DPrimitives.drawBox(glowVc, poseStack,
                    surfX, -0.105F, 0.02F, surfX + 0.012F, 0.105F, 0.085F,
                    ar, ag, ab, 1.0F, fullLight, packedOverlay);
            Rack3DPrimitives.drawBox(glowVc, poseStack,
                    surfX, -0.068F, 0.085F, surfX + 0.012F, 0.068F, 0.140F,
                    ar, ag, ab, 1.0F, fullLight, packedOverlay);
            Rack3DPrimitives.drawBox(glowVc, poseStack,
                    surfX, -0.030F, 0.140F, surfX + 0.012F, 0.030F, 0.188F,
                    ar, ag, ab, 1.0F, fullLight, packedOverlay);
            poseStack.popPose();
        }

        poseStack.popPose();
    }

    private static SuperByteBuffer rotateGaugeFace(SuperByteBuffer buffer, Direction face) {
        if (face == Direction.UP) {
            return buffer.center()
                    .rotateZDegrees(-90.0F)
                    .uncenter();
        }
        return buffer.center()
                .rotateYDegrees(AngleHelper.horizontalAngle(face))
                .uncenter();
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
