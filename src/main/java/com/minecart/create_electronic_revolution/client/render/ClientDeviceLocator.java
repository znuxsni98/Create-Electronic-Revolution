package com.minecart.create_electronic_revolution.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.joml.Matrix4f;

/**
 * 世界内设备定位透视高亮渲染器：
 * 在设备详情中点击「定位」后，于目标方块处绘制可穿透方块与方块实体的高亮线框与脉冲信标柱（持续 15 秒）。
 */
public final class ClientDeviceLocator {

    private static final long DURATION_MS = 15_000L;

    private static BlockPos targetPos = null;
    private static String targetLabel = "";
    private static ResourceKey<Level> targetDim = null;
    private static long expireTimeMs = 0L;

    private ClientDeviceLocator() {}

    public static void locate(BlockPos pos, String label) {
        Minecraft mc = Minecraft.getInstance();
        if (pos == null || mc.level == null) return;
        targetPos = pos.immutable();
        targetLabel = (label == null || label.isBlank()) ? "目标设备" : label.trim();
        targetDim = mc.level.dimension();
        expireTimeMs = System.currentTimeMillis() + DURATION_MS;
    }

    public static void clear() {
        targetPos = null;
        targetLabel = "";
        targetDim = null;
        expireTimeMs = 0L;
    }

    public static boolean isActive() {
        if (targetPos == null || targetDim == null) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !mc.level.dimension().equals(targetDim)) return false;
        if (System.currentTimeMillis() > expireTimeMs) {
            clear();
            return false;
        }
        return true;
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) return;
        if (!isActive()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        // 玩家走到目标 1.8 格内自动结束定位
        if (mc.player.blockPosition().distSqr(targetPos) <= 4.0) {
            clear();
            return;
        }

        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();

        double x0 = targetPos.getX() - cam.x - 0.02;
        double y0 = targetPos.getY() - cam.y - 0.02;
        double z0 = targetPos.getZ() - cam.z - 0.02;
        double x1 = x0 + 1.04;
        double y1 = y0 + 1.04;
        double z1 = z0 + 1.04;

        float pulse = 0.65F + 0.35F * (float) Math.sin(System.currentTimeMillis() * 0.008);
        float r = 0.25F;
        float g = 0.92F;
        float b = 1.00F;
        float a = 0.70F + 0.30F * pulse;

        pose.pushPose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Matrix4f mat = pose.last().pose();
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();

        // 1. 半透明透视填充面（微弱青光，隔墙立即可见）
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float fa = 0.14F + 0.08F * pulse;
        emitBoxQuads(buf, mat, (float) x0, (float) y0, (float) z0, (float) x1, (float) y1, (float) z1, r, g, b, fa);
        tess.end();

        // 2. 粗高亮边框线 + 向上延伸的定位信标光线（穿透一切方块/实体）
        RenderSystem.lineWidth(3.0F);
        buf.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
        emitBoxEdges(buf, mat, (float) x0, (float) y0, (float) z0, (float) x1, (float) y1, (float) z1, 1.0F, 0.92F, 0.32F, a);
        float cx = (float) ((x0 + x1) * 0.5);
        float cz = (float) ((z0 + z1) * 0.5);
        emitLine(buf, mat, cx, (float) y1, cz, cx, (float) (y1 + 12.0), cz, r, g, b, a * 0.85F);
        tess.end();
        RenderSystem.lineWidth(1.0F);

        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
        pose.popPose();
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiOverlayEvent.Post event) {
        if (event.getOverlay() != VanillaGuiOverlay.CROSSHAIR.type()) return;
        if (!isActive()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) return;

        double dist = Math.sqrt(mc.player.blockPosition().distSqr(targetPos));
        long remSec = Math.max(1L, (expireTimeMs - System.currentTimeMillis() + 999L) / 1000L);
        String msg = String.format("定位中: %s (%d, %d, %d)  %.1fm  [%ds]",
                targetLabel, targetPos.getX(), targetPos.getY(), targetPos.getZ(), dist, remSec);
        Font font = mc.font;
        GuiGraphics gui = event.getGuiGraphics();
        int sw = mc.getWindow().getGuiScaledWidth();
        int tw = font.width(msg);
        int x = (sw - tw) / 2;
        int y = 12;
        gui.fill(x - 6, y - 3, x + tw + 6, y + 11, 0xB818222B);
        gui.renderOutline(x - 6, y - 3, tw + 12, 14, 0xFF4CE6FF);
        gui.drawString(font, msg, x, y, 0xFF9DF2FF, true);
    }

    private static void emitLine(BufferBuilder buf, Matrix4f mat,
                                 float x1, float y1, float z1, float x2, float y2, float z2,
                                 float r, float g, float b, float a) {
        buf.vertex(mat, x1, y1, z1).color(r, g, b, a).endVertex();
        buf.vertex(mat, x2, y2, z2).color(r, g, b, a).endVertex();
    }

    private static void emitBoxEdges(BufferBuilder buf, Matrix4f mat,
                                     float x0, float y0, float z0, float x1, float y1, float z1,
                                     float r, float g, float b, float a) {
        // bottom
        emitLine(buf, mat, x0, y0, z0, x1, y0, z0, r, g, b, a);
        emitLine(buf, mat, x1, y0, z0, x1, y0, z1, r, g, b, a);
        emitLine(buf, mat, x1, y0, z1, x0, y0, z1, r, g, b, a);
        emitLine(buf, mat, x0, y0, z1, x0, y0, z0, r, g, b, a);
        // top
        emitLine(buf, mat, x0, y1, z0, x1, y1, z0, r, g, b, a);
        emitLine(buf, mat, x1, y1, z0, x1, y1, z1, r, g, b, a);
        emitLine(buf, mat, x1, y1, z1, x0, y1, z1, r, g, b, a);
        emitLine(buf, mat, x0, y1, z1, x0, y1, z0, r, g, b, a);
        // verticals
        emitLine(buf, mat, x0, y0, z0, x0, y1, z0, r, g, b, a);
        emitLine(buf, mat, x1, y0, z0, x1, y1, z0, r, g, b, a);
        emitLine(buf, mat, x1, y0, z1, x1, y1, z1, r, g, b, a);
        emitLine(buf, mat, x0, y0, z1, x0, y1, z1, r, g, b, a);
    }

    private static void emitBoxQuads(BufferBuilder buf, Matrix4f mat,
                                     float x0, float y0, float z0, float x1, float y1, float z1,
                                     float r, float g, float b, float a) {
        // -Y
        buf.vertex(mat, x0, y0, z0).color(r, g, b, a).endVertex();
        buf.vertex(mat, x1, y0, z0).color(r, g, b, a).endVertex();
        buf.vertex(mat, x1, y0, z1).color(r, g, b, a).endVertex();
        buf.vertex(mat, x0, y0, z1).color(r, g, b, a).endVertex();
        // +Y
        buf.vertex(mat, x0, y1, z1).color(r, g, b, a).endVertex();
        buf.vertex(mat, x1, y1, z1).color(r, g, b, a).endVertex();
        buf.vertex(mat, x1, y1, z0).color(r, g, b, a).endVertex();
        buf.vertex(mat, x0, y1, z0).color(r, g, b, a).endVertex();
        // -Z
        buf.vertex(mat, x0, y0, z0).color(r, g, b, a).endVertex();
        buf.vertex(mat, x0, y1, z0).color(r, g, b, a).endVertex();
        buf.vertex(mat, x1, y1, z0).color(r, g, b, a).endVertex();
        buf.vertex(mat, x1, y0, z0).color(r, g, b, a).endVertex();
        // +Z
        buf.vertex(mat, x1, y0, z1).color(r, g, b, a).endVertex();
        buf.vertex(mat, x1, y1, z1).color(r, g, b, a).endVertex();
        buf.vertex(mat, x0, y1, z1).color(r, g, b, a).endVertex();
        buf.vertex(mat, x0, y0, z1).color(r, g, b, a).endVertex();
        // -X
        buf.vertex(mat, x0, y0, z1).color(r, g, b, a).endVertex();
        buf.vertex(mat, x0, y1, z1).color(r, g, b, a).endVertex();
        buf.vertex(mat, x0, y1, z0).color(r, g, b, a).endVertex();
        buf.vertex(mat, x0, y0, z0).color(r, g, b, a).endVertex();
        // +X
        buf.vertex(mat, x1, y0, z0).color(r, g, b, a).endVertex();
        buf.vertex(mat, x1, y1, z0).color(r, g, b, a).endVertex();
        buf.vertex(mat, x1, y1, z1).color(r, g, b, a).endVertex();
        buf.vertex(mat, x1, y0, z1).color(r, g, b, a).endVertex();
    }
}
