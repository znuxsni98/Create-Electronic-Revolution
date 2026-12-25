package com.minecart.create_electronic_revolution.client.render;

import com.minecart.create_electronic_revolution.init.block.custom.frontend.DisplayMonitorBlock;
import com.minecart.create_electronic_revolution.init.block.custom.frontend.ThinDisplayMonitorBlock;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.DisplayMonitorBlockEntity;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.simibubi.create.AllItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.joml.Matrix4f;

/**
 * 仿机械动力「动力合成器」扳手拼接提示覆盖层：
 * 手持机械动力扳手对准两块同朝向相邻工业显示器的共享接缝时，
 * 在接缝处绘制 Create 风格白色四角括号 [ ] 并在屏幕下方显示「单击以合并/拆分拼接」提示。
 */
public final class DisplayMonitorSeamOverlay {

    private DisplayMonitorSeamOverlay() {}

    private record SeamTarget(BlockPos posA, BlockPos posB, Direction facing, Direction seamDir,
                              Direction hitFace, boolean connected, boolean thin, int thinPx) {}

    private static SeamTarget findSeamTarget() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.screen != null) return null;
        if (!AllItems.WRENCH.isIn(mc.player.getMainHandItem()) && !AllItems.WRENCH.isIn(mc.player.getOffhandItem())) {
            return null;
        }
        if (!(mc.hitResult instanceof BlockHitResult bhr) || bhr.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        BlockPos pos = bhr.getBlockPos();
        BlockState st = mc.level.getBlockState(pos);
        if (!(st.getBlock() instanceof DisplayMonitorBlock)) return null;
        if (!(mc.level.getBlockEntity(pos) instanceof DisplayMonitorBlockEntity beA)) return null;

        Direction facing = st.getValue(DisplayMonitorBlock.FACING);
        Direction seamDir = DisplayMonitorBlock.detectCrafterSeamDirection(facing, pos, bhr);
        if (seamDir == null) return null;

        BlockPos nbPos = pos.relative(seamDir);
        BlockState nbSt = mc.level.getBlockState(nbPos);
        if (nbSt.getBlock() != st.getBlock()) return null;
        if (nbSt.getValue(DisplayMonitorBlock.FACING) != facing) return null;
        if (st.getBlock() instanceof ThinDisplayMonitorBlock) {
            if (!st.getValue(ThinDisplayMonitorBlock.THICKNESS).equals(nbSt.getValue(ThinDisplayMonitorBlock.THICKNESS))) {
                return null;
            }
        }
        if (!(mc.level.getBlockEntity(nbPos) instanceof DisplayMonitorBlockEntity beB)) return null;

        boolean connected = !beA.isEdgeSevered(seamDir) && !beB.isEdgeSevered(seamDir.getOpposite());
        boolean thin = st.getBlock() instanceof ThinDisplayMonitorBlock;
        int thinPx = thin ? ThinDisplayMonitorBlock.getThicknessPixels(st) : 16;
        return new SeamTarget(pos, nbPos, facing, seamDir, bhr.getDirection(), connected, thin, thinPx);
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        SeamTarget t = findSeamTarget();
        if (t == null) return;

        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();

        // 计算接缝中点位于被观察的表面上（稍微外偏 0.008 防止 Z-fighting）
        Direction surfaceDir = (t.hitFace == t.facing || t.hitFace == t.facing.getOpposite()) ? t.hitFace : t.facing;
        double faceOffset = 0.508;
        if (t.thin && surfaceDir == t.facing) {
            faceOffset = -0.5 + (t.thinPx / 16.0) + 0.008;
        }

        double cx = (t.posA.getX() + t.posB.getX()) * 0.5 + 0.5 + surfaceDir.getStepX() * faceOffset - cam.x;
        double cy = (t.posA.getY() + t.posB.getY()) * 0.5 + 0.5 + surfaceDir.getStepY() * faceOffset - cam.y;
        double cz = (t.posA.getZ() + t.posB.getZ()) * 0.5 + 0.5 + surfaceDir.getStepZ() * faceOffset - cam.z;

        // 表面切向基向量：u 沿接缝跨越方向（seamDir），v 垂直于 surfaceDir 与 seamDir
        Vec3 u = new Vec3(t.seamDir.getStepX(), t.seamDir.getStepY(), t.seamDir.getStepZ());
        Vec3 n = new Vec3(surfaceDir.getStepX(), surfaceDir.getStepY(), surfaceDir.getStepZ());
        Vec3 v = n.cross(u).normalize();

        pose.pushPose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Matrix4f mat = pose.last().pose();
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        // 绘制 Create 动力合成器同款白色四角 L 形括号 [ ]
        float halfU = 0.16F;
        float halfV = 0.16F;
        float arm = 0.075F;
        float thick = 0.032F;
        float r = t.connected ? 0.96F : 1.00F;
        float g = t.connected ? 0.96F : 0.88F;
        float b = t.connected ? 0.96F : 0.48F;
        float a = 0.95F;

        for (int su : new int[]{-1, 1}) {
            for (int sv : new int[]{-1, 1}) {
                // 沿 u 方向的横臂
                float u0 = su < 0 ? -halfU : halfU - arm;
                float u1 = su < 0 ? -halfU + arm : halfU;
                float v0 = sv < 0 ? -halfV : halfV - thick;
                float v1 = sv < 0 ? -halfV + thick : halfV;
                emitQuadUV(buf, mat, cx, cy, cz, u, v, u0, v0, u1, v1, r, g, b, a);

                // 沿 v 方向的竖臂
                float vu0 = su < 0 ? -halfU : halfU - thick;
                float vu1 = su < 0 ? -halfU + thick : halfU;
                float vv0 = sv < 0 ? -halfV : halfV - arm;
                float vv1 = sv < 0 ? -halfV + arm : halfV;
                emitQuadUV(buf, mat, cx, cy, cz, u, v, vu0, vv0, vu1, vv1, r, g, b, a);
            }
        }

        tess.end();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        pose.popPose();
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiOverlayEvent.Post event) {
        if (event.getOverlay() != VanillaGuiOverlay.HOTBAR.type()) return;
        SeamTarget t = findSeamTarget();
        if (t == null) return;

        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        GuiGraphics gui = event.getGuiGraphics();
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();

        String line1 = t.connected ? "已连接的工业显示器" : "已拆分的工业显示器";
        String line2 = t.connected ? "单击以拆分拼接" : "单击以合并拼接";
        int y = sh - 62;
        gui.drawCenteredString(font, line1, sw / 2, y, 0xFFFFD866);
        gui.drawCenteredString(font, line2, sw / 2, y + 11, 0xFFEAEAEA);
    }

    private static void emitQuadUV(BufferBuilder buf, Matrix4f mat,
                                   double cx, double cy, double cz, Vec3 u, Vec3 v,
                                   float u0, float v0, float u1, float v1,
                                   float r, float g, float b, float a) {
        emitVert(buf, mat, cx, cy, cz, u, v, u0, v0, r, g, b, a);
        emitVert(buf, mat, cx, cy, cz, u, v, u1, v0, r, g, b, a);
        emitVert(buf, mat, cx, cy, cz, u, v, u1, v1, r, g, b, a);
        emitVert(buf, mat, cx, cy, cz, u, v, u0, v1, r, g, b, a);
    }

    private static void emitVert(BufferBuilder buf, Matrix4f mat,
                                 double cx, double cy, double cz, Vec3 u, Vec3 v,
                                 float du, float dv, float r, float g, float b, float a) {
        float x = (float) (cx + u.x * du + v.x * dv);
        float y = (float) (cy + u.y * du + v.y * dv);
        float z = (float) (cz + u.z * du + v.z * dv);
        buf.vertex(mat, x, y, z).color(r, g, b, a).endVertex();
    }
}
