package com.minecart.create_electronic_revolution.client.render;

import com.minecart.create_electronic_revolution.init.blockentity.frontend.AirRaidSirenBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * 旋转防空警报器 3D 渲染器：
 * 渲染现实防空警报器的旋转双号角警报头（主定子鼓 + 双侧渐变扩张喇叭口 + 顶部警示闪灯），
 * 随底部通入的机械动力转速持续 360° 扫描旋转。
 */
public class AirRaidSirenRenderer implements BlockEntityRenderer<AirRaidSirenBlockEntity> {

    private static final ResourceLocation WHITE_TEX =
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/misc/white.png");

    public AirRaidSirenRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public void render(AirRaidSirenBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entitySolid(WHITE_TEX));
        float angle = be.getRotorAngle(partialTick);
        boolean sounding = be.isSounding();

        poseStack.pushPose();
        poseStack.translate(0.5, 0.0, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(angle));

        // 中心旋转驱动轴颈
        drawBox(poseStack, vc, -0.09F, 0.44F, -0.09F, 0.09F, 0.64F, 0.09F, 0.52F, 0.54F, 0.58F, packedLight);

        // 中央圆柱/八角定子鼓外壳（橄榄灰铁色）
        drawBox(poseStack, vc, -0.17F, 0.62F, -0.17F, 0.17F, 0.90F, 0.17F, 0.30F, 0.34F, 0.36F, packedLight);
        // 上下黄铜固定箍
        drawBox(poseStack, vc, -0.19F, 0.60F, -0.19F, 0.19F, 0.64F, 0.19F, 0.78F, 0.60F, 0.25F, packedLight);
        drawBox(poseStack, vc, -0.19F, 0.88F, -0.19F, 0.19F, 0.92F, 0.19F, 0.78F, 0.60F, 0.25F, packedLight);

        // 左侧扩张式防空喇叭（沿 -X 方向三级张口）
        drawHorn(poseStack, vc, -1.0F, packedLight);
        // 右侧对称扩张式防空喇叭（沿 +X 方向三级张口）
        drawHorn(poseStack, vc, 1.0F, packedLight);

        // 顶部红色警示灯罩（鸣响时闪烁高亮）
        boolean blinkOn = false;
        if (sounding && be.getLevel() != null) {
            blinkOn = ((be.getLevel().getGameTime() / 5) % 2) == 0;
        }
        int beaconLight = blinkOn ? LightTexture.FULL_BRIGHT : packedLight;
        float br = blinkOn ? 1.0F : 0.45F;
        float bg = blinkOn ? 0.16F : 0.10F;
        float bb = blinkOn ? 0.12F : 0.10F;
        drawBox(poseStack, vc, -0.07F, 0.92F, -0.07F, 0.07F, 1.02F, 0.07F, br, bg, bb, beaconLight);

        poseStack.popPose();
    }

    private static void drawHorn(PoseStack ps, VertexConsumer vc, float dir, int light) {
        // 1. 喇叭颈部
        float xA1 = dir > 0 ? 0.16F : -0.28F;
        float xA2 = dir > 0 ? 0.28F : -0.16F;
        drawBox(ps, vc, xA1, 0.69F, -0.09F, xA2, 0.83F, 0.09F, 0.42F, 0.45F, 0.48F, light);

        // 2. 喇叭中段扩张
        float xB1 = dir > 0 ? 0.28F : -0.40F;
        float xB2 = dir > 0 ? 0.40F : -0.28F;
        drawBox(ps, vc, xB1, 0.64F, -0.14F, xB2, 0.88F, 0.14F, 0.56F, 0.24F, 0.20F, light);

        // 3. 喇叭外口（宽大警报红/黄铜包边）
        float xC1 = dir > 0 ? 0.40F : -0.49F;
        float xC2 = dir > 0 ? 0.49F : -0.40F;
        drawBox(ps, vc, xC1, 0.59F, -0.19F, xC2, 0.93F, 0.19F, 0.68F, 0.22F, 0.18F, light);

        // 4. 喇叭口内腔深色格栅
        float xD1 = dir > 0 ? 0.485F : -0.50F;
        float xD2 = dir > 0 ? 0.50F : -0.485F;
        drawBox(ps, vc, xD1, 0.63F, -0.15F, xD2, 0.89F, 0.15F, 0.10F, 0.11F, 0.13F, light);
    }

    private static void drawBox(PoseStack ps, VertexConsumer vc,
                                float x1, float y1, float z1,
                                float x2, float y2, float z2,
                                float r, float g, float b, int light) {
        PoseStack.Pose last = ps.last();
        Matrix4f m = last.pose();
        Matrix3f n = last.normal();
        quad(vc, m, n, x2, y1, z1, x1, y1, z1, x1, y2, z1, x2, y2, z1, 0, 0, -1, r, g, b, light);
        quad(vc, m, n, x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2, 0, 0, 1, r * 0.85F, g * 0.85F, b * 0.85F, light);
        quad(vc, m, n, x1, y2, z2, x2, y2, z2, x2, y2, z1, x1, y2, z1, 0, 1, 0, r * 1.08F, g * 1.08F, b * 1.08F, light);
        quad(vc, m, n, x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2, 0, -1, 0, r * 0.72F, g * 0.72F, b * 0.72F, light);
        quad(vc, m, n, x1, y1, z2, x1, y1, z1, x1, y2, z1, x1, y2, z2, -1, 0, 0, r * 0.9F, g * 0.9F, b * 0.9F, light);
        quad(vc, m, n, x2, y1, z1, x2, y1, z2, x2, y2, z2, x2, y2, z1, 1, 0, 0, r * 0.9F, g * 0.9F, b * 0.9F, light);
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
