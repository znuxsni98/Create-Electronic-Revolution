package com.minecart.create_electronic_revolution.client.render;

import com.minecart.create_electronic_revolution.init.block.custom.frontend.SpeakerBlock;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.SpeakerBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;

/**
 * 工业音响 3D 渲染器（复用 Rack3DPrimitives 消除重复绘制代码）：
 * 播放音频时扬声器振膜产生律动脉冲，顶部状态灯高亮（缺电时呈红色警示）。
 */
public class SpeakerRenderer implements BlockEntityRenderer<SpeakerBlockEntity> {

    public SpeakerRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public void render(SpeakerBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        Direction facing = be.getBlockState().hasProperty(SpeakerBlock.FACING)
                ? be.getBlockState().getValue(SpeakerBlock.FACING)
                : Direction.NORTH;

        poseStack.pushPose();
        poseStack.translate(0.5, 0.0, 0.5);
        float yRot = switch (facing) {
            case SOUTH -> 180.0F;
            case WEST -> 90.0F;
            case EAST -> -90.0F;
            default -> 0.0F;
        };
        poseStack.mulPose(Axis.YP.rotationDegrees(yRot));
        poseStack.translate(-0.5, 0.0, -0.5);

        VertexConsumer vc = Rack3DPrimitives.solidConsumer(bufferSource);
        boolean active = be.isActivePlaying() || be.getClientPulseTicks() > 0;
        float pulse = 0.0F;
        if (active && be.getLevel() != null) {
            float t = (be.getLevel().getGameTime() + partialTick) * 0.9F;
            pulse = (float) Math.abs(Math.sin(t)) * 0.025F;
        }

        // 前面板深色振膜盆
        float zFront = 0.062F - pulse;
        Rack3DPrimitives.drawBox(vc, poseStack,
                0.22F, 0.18F, zFront, 0.78F, 0.74F, 0.095F,
                0.14F, 0.16F, 0.19F, 1.0F, packedLight, packedOverlay);
        // 中心铜色防尘帽
        Rack3DPrimitives.drawBox(vc, poseStack,
                0.39F, 0.35F, zFront - 0.012F - pulse * 0.5F,
                0.61F, 0.57F, zFront + 0.005F,
                0.78F, 0.58F, 0.24F, 1.0F, packedLight, packedOverlay);

        // 右上角工作状态指示灯（运行绿 / 缺电红 / 待机暗）
        int ledLight = (active || be.isLowPower()) ? LightTexture.FULL_BRIGHT : packedLight;
        float lr = be.isLowPower() ? 0.96F : (active ? 0.22F : 0.18F);
        float lg = be.isLowPower() ? 0.22F : (active ? 0.96F : 0.24F);
        float lb = be.isLowPower() ? 0.18F : (active ? 0.48F : 0.22F);
        Rack3DPrimitives.drawBox(vc, poseStack,
                0.76F, 0.80F, 0.052F, 0.86F, 0.88F, 0.085F,
                lr, lg, lb, 1.0F, ledLight, packedOverlay);

        poseStack.popPose();
    }
}
