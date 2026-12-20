package com.minecart.create_electronic_revolution.client.render;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * 立体 3D 元件体积绘制工具：支持纯色基元、贴图长方体以及正八边形圆柱/圆台绘制。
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
        return buffer.getBuffer(RenderType.entityTranslucentCull(WHITE_TEX));
    }

    public static VertexConsumer texturedSolidConsumer(MultiBufferSource buffer, ResourceLocation texture) {
        return buffer.getBuffer(RenderType.entitySolid(texture));
    }

    public static VertexConsumer texturedTranslucentConsumer(MultiBufferSource buffer, ResourceLocation texture) {
        return buffer.getBuffer(RenderType.entityTranslucentCull(texture));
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
     * 绘制沿 Y 轴的正 N 边形圆柱或圆台（默认推荐 segments = 8 正八边形）。
     * capEnds 控制是否绘制上下底面封口。
     */
    public static void drawCylinderY(VertexConsumer vc, PoseStack poseStack,
                                     float cx, float y1, float y2, float cz,
                                     float rBottom, float rTop, int segments,
                                     boolean capEnds,
                                     float r, float g, float b, float a,
                                     int light, int overlay) {
        Matrix4f mat = poseStack.last().pose();
        Matrix3f norm = poseStack.last().normal();
        int segs = Math.max(3, segments);
        double step = (Math.PI * 2.0) / segs;

        for (int i = 0; i < segs; i++) {
            double a0 = i * step + step * 0.5;
            double a1 = (i + 1) * step + step * 0.5;
            float cos0 = (float) Math.cos(a0);
            float sin0 = (float) Math.sin(a0);
            float cos1 = (float) Math.cos(a1);
            float sin1 = (float) Math.sin(a1);

            float bx0 = cx + cos0 * rBottom;
            float bz0 = cz + sin0 * rBottom;
            float bx1 = cx + cos1 * rBottom;
            float bz1 = cz + sin1 * rBottom;

            float tx0 = cx + cos0 * rTop;
            float tz0 = cz + sin0 * rTop;
            float tx1 = cx + cos1 * rTop;
            float tz1 = cz + sin1 * rTop;

            float nx = (cos0 + cos1) * 0.5F;
            float nz = (sin0 + sin1) * 0.5F;
            float nLen = (float) Math.sqrt(nx * nx + nz * nz);
            if (nLen > 1e-4F) {
                nx /= nLen;
                nz /= nLen;
            }
            float shade = 0.80F + 0.20F * Math.abs(nx);
            float sr = Math.min(1.0F, r * shade);
            float sg = Math.min(1.0F, g * shade);
            float sb = Math.min(1.0F, b * shade);

            // 侧面四边形（逆时针外法线）
            quad(vc, mat, norm,
                    bx1, y1, bz1,
                    bx0, y1, bz0,
                    tx0, y2, tz0,
                    tx1, y2, tz1,
                    0F, 0F, 1F, 1F,
                    nx, 0F, nz,
                    sr, sg, sb, a, light, overlay);

            if (capEnds) {
                if (rTop > 0.0005F) {
                    float tr = Math.min(1.0F, r * 1.06F);
                    float tg = Math.min(1.0F, g * 1.06F);
                    float tb = Math.min(1.0F, b * 1.06F);
                    quad(vc, mat, norm,
                            cx, y2, cz,
                            tx1, y2, tz1,
                            tx0, y2, tz0,
                            cx, y2, cz,
                            0F, 0F, 1F, 1F,
                            0F, 1F, 0F,
                            tr, tg, tb, a, light, overlay);
                }
                if (rBottom > 0.0005F) {
                    float br = r * 0.70F;
                    float bg = g * 0.70F;
                    float bb = b * 0.70F;
                    quad(vc, mat, norm,
                            cx, y1, cz,
                            bx0, y1, bz0,
                            bx1, y1, bz1,
                            cx, y1, cz,
                            0F, 0F, 1F, 1F,
                            0F, -1F, 0F,
                            br, bg, bb, a, light, overlay);
                }
            }
        }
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
