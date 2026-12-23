package com.minecart.create_electronic_revolution.client.render;

import com.minecart.create_electronic_revolution.wireless.ICableEndpoint;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.joml.Matrix4f;

/**
 * 悬空节点线缆（CC&A 风格）3D 垂度悬链线渲染器。
 */
public class NodeCableRenderer<T extends BlockEntity & ICableEndpoint> implements BlockEntityRenderer<T> {

    public NodeCableRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(T be, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay) {
        BlockPos from = be.getBlockPos();
        if (be.getWireLinks().isEmpty()) return;
        VertexConsumer vc = buffer.getBuffer(RenderType.lines());
        Matrix4f mat = poseStack.last().pose();
        for (BlockPos to : be.getWireLinks()) {
            // 每条线仅由坐标较小的一端绘制，避免重复渲染
            if (from.asLong() > to.asLong()) continue;
            float dx = to.getX() - from.getX();
            float dy = to.getY() - from.getY();
            float dz = to.getZ() - from.getZ();
            float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            float sag = Math.min(1.2F, 0.15F + dist * 0.045F);
            int segs = 12;
            float prevX = 0.5F, prevY = 0.5F, prevZ = 0.5F;
            for (int i = 1; i <= segs; i++) {
                float t = (float) i / segs;
                float x = 0.5F + dx * t;
                float y = 0.5F + dy * t - (float) Math.sin(t * Math.PI) * sag;
                float z = 0.5F + dz * t;
                vc.vertex(mat, prevX, prevY, prevZ).color(196, 128, 72, 255).normal(0, 1, 0).endVertex();
                vc.vertex(mat, x, y, z).color(196, 128, 72, 255).normal(0, 1, 0).endVertex();
                prevX = x;
                prevY = y;
                prevZ = z;
            }
        }
    }

    @Override
    public boolean shouldRenderOffScreen(T be) {
        return !be.getWireLinks().isEmpty();
    }
}
