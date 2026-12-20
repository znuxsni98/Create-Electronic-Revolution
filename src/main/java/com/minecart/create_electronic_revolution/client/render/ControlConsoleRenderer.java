package com.minecart.create_electronic_revolution.client.render;

import com.minecart.create_electronic_revolution.init.block.custom.frontend.ControlConsoleBlock;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.ControlConsoleBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.DisplayMonitorBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 模块化控制台 3D 渲染器：在顶面 4×3 面板槽位上实时绘制真 3D 按钮、拉杆开关、旋转旋钮、发光指示灯与微型显示屏。
 */
public class ControlConsoleRenderer implements BlockEntityRenderer<ControlConsoleBlockEntity> {

    private final Font font;

    public ControlConsoleRenderer(BlockEntityRendererProvider.Context ctx) {
        this.font = ctx.getFont();
    }

    @Override
    public void render(ControlConsoleBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof ControlConsoleBlock)) {
            return;
        }
        Direction facing = state.getValue(ControlConsoleBlock.FACING);

        int ambientLight = (be.getLevel() != null)
                ? LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().above())
                : packedLight;

        poseStack.pushPose();
        poseStack.translate(0.5, 0.5, 0.5);
        float yRot = switch (facing) {
            case NORTH -> 180.0F;
            case SOUTH -> 0.0F;
            case WEST -> -90.0F;
            case EAST -> 90.0F;
            default -> 0.0F;
        };
        poseStack.mulPose(Axis.YP.rotationDegrees(yRot));

        // 顶面面板基准高度：y = 12/16 = 0.75 -> 相对方块中心为 +0.25F
        float deckY = 0.25F;
        float panelHalf = 7.0F / 16.0F; // 0.4375F
        float cellW = (panelHalf * 2.0F) / ControlConsoleBlockEntity.COLS;
        float cellD = (panelHalf * 2.0F) / ControlConsoleBlockEntity.ROWS;

        VertexConsumer solid = Rack3DPrimitives.solidConsumer(buffer);

        for (int row = 0; row < ControlConsoleBlockEntity.ROWS; row++) {
            for (int col = 0; col < ControlConsoleBlockEntity.COLS; col++) {
                int slot = row * ControlConsoleBlockEntity.COLS + col;
                ControlConsoleBlockEntity.ConsoleWidget w = be.getWidget(slot);
                float cx = -panelHalf + (col + 0.5F) * cellW;
                float cz = -panelHalf + (row + 0.5F) * cellD;

                if (w.type == ControlConsoleBlockEntity.TYPE_NONE) {
                    // 空位微弱凹槽定位点
                    Rack3DPrimitives.drawBox(solid, poseStack,
                            cx - 0.075F, deckY, cz - 0.085F,
                            cx + 0.075F, deckY + 0.004F, cz + 0.085F,
                            0.14F, 0.15F, 0.17F, 1.0F, ambientLight, packedOverlay);
                    continue;
                }

                int rgb = w.getColorRgb();
                float cr = ((rgb >> 16) & 0xFF) / 255.0F;
                float cg = ((rgb >> 8) & 0xFF) / 255.0F;
                float cb = (rgb & 0xFF) / 255.0F;

                // 公共金属模块底座
                Rack3DPrimitives.drawBox(solid, poseStack,
                        cx - 0.092F, deckY, cz - 0.115F,
                        cx + 0.092F, deckY + 0.016F, cz + 0.115F,
                        0.22F, 0.24F, 0.28F, 1.0F, ambientLight, packedOverlay);

                switch (w.type) {
                    case ControlConsoleBlockEntity.TYPE_BUTTON -> {
                        boolean pressed = w.pulseTicks > 0;
                        float capTop = pressed ? (deckY + 0.026F) : (deckY + 0.052F);
                        int capLight = pressed ? LightTexture.FULL_BRIGHT : ambientLight;
                        Rack3DPrimitives.drawBox(solid, poseStack,
                                cx - 0.062F, deckY + 0.016F, cz - 0.068F,
                                cx + 0.062F, capTop, cz + 0.056F,
                                cr, cg, cb, 1.0F, capLight, packedOverlay);
                    }
                    case ControlConsoleBlockEntity.TYPE_LEVER -> {
                        boolean isOn = Math.abs(w.currentValue - w.maxValue) < 1e-4;
                        // 开关滑槽
                        Rack3DPrimitives.drawBox(solid, poseStack,
                                cx - 0.026F, deckY + 0.016F, cz - 0.072F,
                                cx + 0.026F, deckY + 0.024F, cz + 0.052F,
                                0.10F, 0.11F, 0.13F, 1.0F, ambientLight, packedOverlay);
                        // 状态指示小灯
                        Rack3DPrimitives.drawBox(solid, poseStack,
                                cx + 0.042F, deckY + 0.016F, cz - 0.062F,
                                cx + 0.072F, deckY + 0.028F, cz - 0.032F,
                                isOn ? cr : 0.25F, isOn ? cg : 0.20F, isOn ? cb : 0.20F,
                                1.0F, isOn ? LightTexture.FULL_BRIGHT : ambientLight, packedOverlay);
                        // 3D 倾斜拉杆柄
                        poseStack.pushPose();
                        poseStack.translate(cx, deckY + 0.022F, cz - 0.010F);
                        poseStack.mulPose(Axis.XP.rotationDegrees(isOn ? -28.0F : 28.0F));
                        Rack3DPrimitives.drawBox(solid, poseStack,
                                -0.012F, 0.0F, -0.012F,
                                0.012F, 0.078F, 0.012F,
                                0.78F, 0.62F, 0.30F, 1.0F, ambientLight, packedOverlay);
                        Rack3DPrimitives.drawBox(solid, poseStack,
                                -0.024F, 0.068F, -0.024F,
                                0.024F, 0.098F, 0.024F,
                                cr, cg, cb, 1.0F, isOn ? LightTexture.FULL_BRIGHT : ambientLight, packedOverlay);
                        poseStack.popPose();
                    }
                    case ControlConsoleBlockEntity.TYPE_DIAL -> {
                        double lo = Math.min(w.minValue, w.maxValue);
                        double hi = Math.max(w.minValue, w.maxValue);
                        float frac = (hi > lo + 1e-6) ? (float) ((w.currentValue - lo) / (hi - lo)) : 0.0F;
                        float angle = -135.0F + frac * 270.0F;
                        poseStack.pushPose();
                        poseStack.translate(cx, deckY + 0.016F, cz - 0.012F);
                        poseStack.mulPose(Axis.YP.rotationDegrees(-angle));
                        // 黄铜旋钮本体
                        Rack3DPrimitives.drawBox(solid, poseStack,
                                -0.052F, 0.0F, -0.052F,
                                0.052F, 0.042F, 0.052F,
                                0.76F, 0.58F, 0.26F, 1.0F, ambientLight, packedOverlay);
                        // 发光刻度指针
                        Rack3DPrimitives.drawBox(solid, poseStack,
                                -0.010F, 0.042F, -0.048F,
                                0.010F, 0.052F, 0.004F,
                                cr, cg, cb, 1.0F, LightTexture.FULL_BRIGHT, packedOverlay);
                        poseStack.popPose();
                    }
                    case ControlConsoleBlockEntity.TYPE_LAMP -> {
                        boolean lit = w.currentValue > 0.5;
                        Rack3DPrimitives.drawBox(solid, poseStack,
                                cx - 0.058F, deckY + 0.016F, cz - 0.064F,
                                cx + 0.058F, deckY + 0.044F, cz + 0.048F,
                                lit ? cr : cr * 0.24F,
                                lit ? cg : cg * 0.24F,
                                lit ? cb : cb * 0.24F,
                                1.0F, lit ? LightTexture.FULL_BRIGHT : ambientLight, packedOverlay);
                    }
                    case ControlConsoleBlockEntity.TYPE_MINI_DISPLAY -> {
                        // 微型暗色屏幕底板
                        Rack3DPrimitives.drawBox(solid, poseStack,
                                cx - 0.080F, deckY + 0.016F, cz - 0.092F,
                                cx + 0.080F, deckY + 0.024F, cz + 0.052F,
                                0.04F, 0.06F, 0.07F, 1.0F, LightTexture.FULL_BRIGHT, packedOverlay);
                    }
                    default -> {}
                }

                // 在面板槽位表面绘制迷你文字标签 / 微型屏数值
                poseStack.pushPose();
                poseStack.translate(cx, deckY + 0.026F, cz);
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
                float textScale = 0.0046F;
                poseStack.scale(textScale, textScale, textScale);

                if (w.type == ControlConsoleBlockEntity.TYPE_MINI_DISPLAY) {
                    String valText = DisplayMonitorBlockEntity.formatNum(w.currentValue);
                    int vw = font.width(valText);
                    font.drawInBatch(valText, -vw / 2.0F, -11.0F, rgb, false,
                            poseStack.last().pose(), buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
                }

                String label = (w.label == null || w.label.isBlank()) ? ControlConsoleBlockEntity.TYPE_NAMES[w.type] : w.label;
                if (label.length() > 5) label = label.substring(0, 5);
                int lw = font.width(label);
                font.drawInBatch(label, -lw / 2.0F, 13.0F, 0xFFEAE2D0, false,
                        poseStack.last().pose(), buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);

                poseStack.popPose();
            }
        }

        poseStack.popPose();
    }
}
