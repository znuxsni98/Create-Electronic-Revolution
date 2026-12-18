package com.minecart.create_electronic_revolution.client.renderer;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * 立体 3D 元件体积绘制工具：支持纯色基元与带自定义 UV 贴图区域的真 3D 体积绘制。
 */
public final class Rack3DPrimitives {

    private static final ResourceLocation WHITE_TEX =
            ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "textures/misc/white.png");

    private Rack3DPrimitives() {
    }

    public static VertexConsumer solidConsumer(MultiBufferSource buffer) {
        return buffer.getBuffer(RenderType.entitySolid(WHITE_TEX));
    }

    public static VertexConsumer translucentConsumer(MultiBufferSource buffer) {
        return buffer.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
    }

    public static VertexConsumer texturedSolidConsumer(MultiBufferSource buffer, ResourceLocation texture) {
        return buffer.getBuffer(RenderType.entityCutoutNoCull(texture));
    }

    public static VertexConsumer texturedTranslucentConsumer(MultiBufferSource buffer, ResourceLocation texture) {
        return buffer.getBuffer(RenderType.entityTranslucent(texture));
    }

    /**
     * 绘制纯色立体长方体（坐标单位：方块单位，1 像素 = 1/16F）。
     */
    public static void drawBox(VertexConsumer vc, PoseStack poseStack,
                               float x1, float y1, float z1,
                               float x2, float y2, float z2,
                               float r, float g, float b, float a,
                               int light, int overlay) {
        drawTexturedBox(vc, poseStack, x1, y1, z1, x2, y2, z2, 0F, 0F, 1F, 1F, r, g, b, a, light, overlay);
    }

    /**
     * 绘制带自定义贴图 UV 区域的立体长方体（u0,v0..u1,v1 为归一化纹理坐标）。
     */
    public static void drawTexturedBox(VertexConsumer vc, PoseStack poseStack,
                                       float x1, float y1, float z1,
                                       float x2, float y2, float z2,
                                       float u0, float v0, float u1, float v1,
                                       float r, float g, float b, float a,
                                       int light, int overlay) {
        Matrix4f mat = poseStack.last().pose();
        Matrix3f norm = poseStack.last().normal();

        // +Z (Front)
        quad(vc, mat, norm, x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2, u0, v0, u1, v1, 0, 0, 1, r, g, b, a, light, overlay);
        // -Z (Back)
        quad(vc, mat, norm, x2, y1, z1, x1, y1, z1, x1, y2, z1, x2, y2, z1, u0, v0, u1, v1, 0, 0, -1, r * 0.85f, g * 0.85f, b * 0.85f, a, light, overlay);
        // +Y (Top)
        quad(vc, mat, norm, x1, y2, z2, x2, y2, z2, x2, y2, z1, x1, y2, z1, u0, v0, u1, v1, 0, 1, 0, Math.min(1f, r * 1.06f), Math.min(1f, g * 1.06f), Math.min(1f, b * 1.06f), a, light, overlay);
        // -Y (Bottom)
        quad(vc, mat, norm, x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2, u0, v0, u1, v1, 0, -1, 0, r * 0.68f, g * 0.68f, b * 0.68f, a, light, overlay);
        // +X (Right)
        quad(vc, mat, norm, x2, y1, z2, x2, y1, z1, x2, y2, z1, x2, y2, z2, u0, v0, u1, v1, 1, 0, 0, r * 0.90f, g * 0.90f, b * 0.90f, a, light, overlay);
        // -X (Left)
        quad(vc, mat, norm, x1, y1, z1, x1, y1, z2, x1, y2, z2, x1, y2, z1, u0, v0, u1, v1, -1, 0, 0, r * 0.82f, g * 0.82f, b * 0.82f, a, light, overlay);
    }

    private static void quad(VertexConsumer vc, Matrix4f mat, Matrix3f norm,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3,
                             float x4, float y4, float z4,
                             float u0, float v0, float u1, float v1,
                             float nx, float ny, float nz,
                             float r, float g, float b, float a,
                             int light, int overlay) {
        vc.vertex(mat, x1, y1, z1).color(r, g, b, a).uv(u0, v1).overlayCoords(overlay).uv2(light).normal(norm, nx, ny, nz).endVertex();
        vc.vertex(mat, x2, y2, z2).color(r, g, b, a).uv(u1, v1).overlayCoords(overlay).uv2(light).normal(norm, nx, ny, nz).endVertex();
        vc.vertex(mat, x3, y3, z3).color(r, g, b, a).uv(u1, v0).overlayCoords(overlay).uv2(light).normal(norm, nx, ny, nz).endVertex();
        vc.vertex(mat, x4, y4, z4).color(r, g, b, a).uv(u0, v0).overlayCoords(overlay).uv2(light).normal(norm, nx, ny, nz).endVertex();
    }
}
