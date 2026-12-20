package com.minecart.create_electronic_revolution.client.render;

import com.minecart.create_electronic_revolution.init.block.custom.frontend.SpeakerBlock;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.SpeakerBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * 工业音响 3D 渲染器：播放音频时扬声器振膜产生律动脉冲，顶部状态灯高亮。
 */
public class SpeakerRenderer implements BlockEntityRenderer<SpeakerBlockEntity> {

    private static final ResourceLocation WHITE_TEX =
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/misc/white.png");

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

        VertexConsumer vc = bufferSource.getBuffer(RenderType.entitySolid(WHITE_TEX));
        boolean active = be.isActivePlaying() || be.getClientPulseTicks() > 0;
        float pulse = 0.0F;
        if (active && be.getLevel() != null) {
            float t = (be.getLevel().getGameTime() + partialTick) * 0.9F;
            pulse = (float) Math.abs(Math.sin(t)) * 0.025F;
        }

        // 前面板深色振膜盆
        float zFront = 0.062F - pulse;
        drawBox(poseStack, vc, 0.22F, 0.18F, zFront, 0.78F, 0.74F, 0.095F, 0.14F, 0.16F, 0.19F, packedLight);
        // 中心铜色防尘帽
        drawBox(poseStack, vc, 0.39F, 0.35F, zFront - 0.012F - pulse * 0.5F,
                0.61F, 0.57F, zFront + 0.005F, 0.78F, 0.58F, 0.24F, packedLight);

        // 右上角工作状态指示灯
        int ledLight = active ? LightTexture.FULL_BRIGHT : packedLight;
        float lr = active ? 0.22F : 0.18F;
        float lg = active ? 0.96F : 0.24F;
        float lb = active ? 0.48F : 0.22F;
        drawBox(poseStack, vc, 0.76F, 0.80F, 0.052F, 0.86F, 0.88F, 0.085F, lr, lg, lb, ledLight);

        poseStack.popPose();
    }

    private static void drawBox(PoseStack ps, VertexConsumer vc,
                                float x1, float y1, float z1,
                                float x2, float y2, float z2,
                                float r, float g, float b, int light) {
        PoseStack.Pose last = ps.last();
        Matrix4f m = last.pose();
        Matrix3f n = last.normal();
        // Front (-Z)
        quad(vc, m, n, x2, y1, z1, x1, y1, z1, x1, y2, z1, x2, y2, z1, 0, 0, -1, r, g, b, light);
        // Back (+Z)
        quad(vc, m, n, x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2, 0, 0, 1, r * 0.8F, g * 0.8F, b * 0.8F, light);
        // Top (+Y)
        quad(vc, m, n, x1, y2, z2, x2, y2, z2, x2, y2, z1, x1, y2, z1, 0, 1, 0, r * 1.05F, g * 1.05F, b * 1.05F, light);
        // Bottom (-Y)
        quad(vc, m, n, x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2, 0, -1, 0, r * 0.7F, g * 0.7F, b * 0.7F, light);
        // Left (-X)
        quad(vc, m, n, x1, y1, z2, x1, y1, z1, x1, y2, z1, x1, y2, z2, -1, 0, 0, r * 0.85F, g * 0.85F, b * 0.85F, light);
        // Right (+X)
        quad(vc, m, n, x2, y1, z1, x2, y1, z2, x2, y2, z2, x2, y2, z1, 1, 0, 0, r * 0.85F, g * 0.85F, b * 0.85F, light);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, Matrix3f n,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3,
                             float x4, float y4, float z4,
                             float nx, float ny, float nz,
                             float r, float g, float b, int light) {
        float cr = Math.min(1.0F, r);
        float cg = Math.min(1.0F, g);
        float cb = Math.min(1.0F, b);
        vc.vertex(m, x1, y1, z1).color(cr, cg, cb, 1.0F).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
        vc.vertex(m, x2, y2, z2).color(cr, cg, cb, 1.0F).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
        vc.vertex(m, x3, y3, z3).color(cr, cg, cb, 1.0F).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
        vc.vertex(m, x4, y4, z4).color(cr, cg, cb, 1.0F).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
    }
}
