package com.minecart.create_electronic_revolution.client.render;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.minecart.create_electronic_revolution.init.block.custom.frontend.ArticulatedMountBlock;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.ArticulatedMountBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.DisplayMonitorBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * 万向控制台 / 万向屏幕 3D 渲染器：
 * 底盘 -> 旋转轴 -> 多节可调长度黄铜/安山岩连杆 -> 末端单格可调长宽控制台/显示屏（支持画面拆分切片）。
 */
public class ArticulatedMountRenderer implements BlockEntityRenderer<ArticulatedMountBlockEntity> {

    private static final ResourceLocation TEX_BRASS =
            ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "textures/block/aero_brass_trim.png");
    private static final ResourceLocation TEX_ANDESITE =
            ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "textures/block/aero_forged_iron.png");
    private static final ResourceLocation TEX_COPPER =
            ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "textures/block/aero_copper_braid.png");

    private final Font font;

    public ArticulatedMountRenderer(BlockEntityRendererProvider.Context ctx) {
        this.font = ctx.getFont();
    }

    @Override
    public boolean shouldRenderOffScreen(ArticulatedMountBlockEntity be) {
        return true;
    }

    @Override
    public void render(ArticulatedMountBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof ArticulatedMountBlock block)) return;
        Direction facing = state.getValue(ArticulatedMountBlock.FACING);

        poseStack.pushPose();
        poseStack.translate(0.5, 0.5, 0.5);
        // 旋转局部 +Y 轴对齐安装面法线 facing
        switch (facing) {
            case UP -> {}
            case DOWN -> poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));
            case NORTH -> poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
            case SOUTH -> poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            case EAST -> poseStack.mulPose(Axis.ZP.rotationDegrees(-90.0F));
            case WEST -> poseStack.mulPose(Axis.ZP.rotationDegrees(90.0F));
        }
        // 将原点落到底盘贴面处（local Y = -0.5）
        poseStack.translate(0.0, -0.5, 0.0);

        VertexConsumer brassVc = Rack3DPrimitives.texturedSolidConsumer(buffer, TEX_BRASS);
        VertexConsumer andesiteVc = Rack3DPrimitives.texturedSolidConsumer(buffer, TEX_ANDESITE);
        VertexConsumer copperVc = Rack3DPrimitives.texturedSolidConsumer(buffer, TEX_COPPER);
        VertexConsumer solidVc = Rack3DPrimitives.solidConsumer(buffer);

        // 1. 航空工业底盘（铆接锻铁法兰 + 4 颗黄铜地脚螺栓 + 阶梯黄铜旋转座）
        Rack3DPrimitives.drawTexturedBox(andesiteVc, poseStack,
                -0.38F, 0.00F, -0.38F, 0.38F, 0.11F, 0.38F,
                0F, 0F, 1F, 1F, 0.95F, 0.95F, 0.97F, 1.0F, packedLight, packedOverlay);
        for (float bx : new float[]{-0.30F, 0.24F}) {
            for (float bz : new float[]{-0.30F, 0.24F}) {
                Rack3DPrimitives.drawTexturedBox(brassVc, poseStack,
                        bx, 0.11F, bz, bx + 0.06F, 0.15F, bz + 0.06F,
                        0F, 0F, 1F, 1F, 1.0F, 0.96F, 0.88F, 1.0F, packedLight, packedOverlay);
            }
        }
        Rack3DPrimitives.drawTexturedBox(brassVc, poseStack,
                -0.23F, 0.11F, -0.23F, 0.23F, 0.21F, 0.23F,
                0F, 0F, 1F, 1F, 0.98F, 0.95F, 0.90F, 1.0F, packedLight, packedOverlay);
        Rack3DPrimitives.drawTexturedBox(andesiteVc, poseStack,
                -0.16F, 0.21F, -0.16F, 0.16F, 0.26F, 0.16F,
                0F, 0F, 1F, 1F, 0.92F, 0.94F, 0.96F, 1.0F, packedLight, packedOverlay);
        poseStack.translate(0.0, 0.24, 0.0);

        // 2. 逐节渲染旋转轴与伸缩连杆
        List<ArticulatedMountBlockEntity.ArmSegment> segs = be.getSegments();
        for (int i = 0; i < segs.size(); i++) {
            ArticulatedMountBlockEntity.ArmSegment seg = segs.get(i);
            float yaw = Mth.lerp(partialTick, seg.prevYaw, seg.currentYaw);
            float pitch = Mth.lerp(partialTick, seg.prevPitch, seg.currentPitch);

            poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(pitch));

            // 关节轴承球/套筒
            Rack3DPrimitives.drawTexturedBox(brassVc, poseStack,
                    -0.11F, -0.09F, -0.11F, 0.11F, 0.11F, 0.11F,
                    0F, 0F, 1F, 1F, 1.0F, 0.95F, 0.88F, 1.0F, packedLight, packedOverlay);

            // 连杆主体（沿局部 +Y 延伸 seg.length）
            float r = Math.max(0.045F, 0.075F - i * 0.008F);
            float len = Math.max(0.25F, seg.length);
            Rack3DPrimitives.drawTexturedBox(andesiteVc, poseStack,
                    -r, 0.05F, -r, r, len, r,
                    0F, 0F, 1F, 1F, 0.88F, 0.90F, 0.92F, 1.0F, packedLight, packedOverlay);
            // 连杆中段黄铜加固箍 + 侧挂铜编织随动线缆与液压稳杆
            Rack3DPrimitives.drawTexturedBox(brassVc, poseStack,
                    -(r + 0.018F), len * 0.44F, -(r + 0.018F),
                    (r + 0.018F), len * 0.56F, (r + 0.018F),
                    0F, 0F, 1F, 1F, 1.0F, 0.94F, 0.82F, 1.0F, packedLight, packedOverlay);
            Rack3DPrimitives.drawTexturedBox(copperVc, poseStack,
                    r + 0.008F, 0.08F, -0.022F,
                    r + 0.042F, len - 0.06F, 0.022F,
                    0F, 0F, 1F, 1F, 0.98F, 0.92F, 0.86F, 1.0F, packedLight, packedOverlay);
            Rack3DPrimitives.drawTexturedBox(brassVc, poseStack,
                    -(r + 0.036F), 0.10F, -0.018F,
                    -(r + 0.010F), len * 0.65F, 0.018F,
                    0F, 0F, 1F, 1F, 1.0F, 0.95F, 0.84F, 1.0F, packedLight, packedOverlay);

            poseStack.translate(0.0, len, 0.0);
        }

        // 3. 末端万向云台关节 + 可调尺寸控制台/屏幕
        float hYaw = Mth.lerp(partialTick, be.getHeadPrevYaw(), be.getHeadCurrentYaw());
        float hPitch = Mth.lerp(partialTick, be.getHeadPrevPitch(), be.getHeadCurrentPitch());
        poseStack.mulPose(Axis.YP.rotationDegrees(hYaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(hPitch));

        Rack3DPrimitives.drawTexturedBox(brassVc, poseStack,
                -0.10F, -0.08F, -0.10F, 0.10F, 0.08F, 0.10F,
                0F, 0F, 1F, 1F, 1.0F, 0.95F, 0.85F, 1.0F, packedLight, packedOverlay);

        float pw = be.getPanelWidth();
        float ph = be.getPanelHeight();
        float halfW = pw * 0.5F;
        float halfH = ph * 0.5F;
        float depth = block.isDisplay() ? 0.10F : 0.16F;

        // 末端面板外壳（锻铁主壳 + 四周黄铜铆接包边）
        Rack3DPrimitives.drawTexturedBox(andesiteVc, poseStack,
                -halfW, -halfH, 0.04F, halfW, halfH, 0.04F + depth,
                0F, 0F, 1F, 1F, 0.94F, 0.94F, 0.96F, 1.0F, packedLight, packedOverlay);
        float bezel = 0.045F;
        Rack3DPrimitives.drawTexturedBox(brassVc, poseStack,
                -halfW - 0.01F, halfH - bezel, 0.035F, halfW + 0.01F, halfH + 0.01F, 0.05F + depth,
                0F, 0F, 1F, 1F, 1.0F, 0.95F, 0.86F, 1.0F, packedLight, packedOverlay);
        Rack3DPrimitives.drawTexturedBox(brassVc, poseStack,
                -halfW - 0.01F, -halfH - 0.01F, 0.035F, halfW + 0.01F, -halfH + bezel, 0.05F + depth,
                0F, 0F, 1F, 1F, 1.0F, 0.95F, 0.86F, 1.0F, packedLight, packedOverlay);

        float frontZ = 0.04F + depth + 0.005F;
        float rim = 0.055F;

        if (block.isDisplay()) {
            // 万向屏幕面板（支持画面拆分输出）
            int themeColor = DisplayMonitorBlockEntity.THEME_COLORS[
                    Math.floorMod(be.getDisplayTheme(), DisplayMonitorBlockEntity.THEME_COLORS.length)];
            float tr = ((themeColor >> 16) & 0xFF) / 255.0F;
            float tg = ((themeColor >> 8) & 0xFF) / 255.0F;
            float tb = (themeColor & 0xFF) / 255.0F;

            Rack3DPrimitives.drawBox(solidVc, poseStack,
                    -halfW + rim, -halfH + rim, frontZ - 0.004F,
                    halfW - rim, halfH - rim, frontZ,
                    0.05F, 0.07F, 0.08F, 1.0F, LightTexture.FULL_BRIGHT, packedOverlay);
            // 顶部细亮条
            Rack3DPrimitives.drawBox(solidVc, poseStack,
                    -halfW + rim + 0.02F, halfH - rim - 0.09F, frontZ,
                    halfW - rim - 0.02F, halfH - rim - 0.078F, frontZ + 0.003F,
                    tr, tg, tb, 1.0F, LightTexture.FULL_BRIGHT, packedOverlay);

            // 文字层（根据 splitCols / splitRows / splitIndex 裁剪对应的内容片）
            poseStack.pushPose();
            poseStack.translate(0.0, 0.0, frontZ + 0.008F);
            float scale = 0.0062F * Math.min(pw, ph);
            poseStack.scale(scale, -scale, scale);

            int cols = Math.max(1, be.getSplitCols());
            int rows = Math.max(1, be.getSplitRows());
            int idx = Math.max(0, Math.min(cols * rows - 1, be.getSplitIndex()));
            int tileRow = idx / cols;
            int tileCol = idx % cols;

            String title = be.getDisplayTitle();
            if (cols > 1 || rows > 1) {
                title = title + " [" + (tileCol + 1) + "," + (tileRow + 1) + "/" + cols + "×" + rows + "]";
            }
            float topY = -(halfH - rim - 0.025F) / scale;
            font.drawInBatch(title, -font.width(title) / 2.0F, topY, themeColor, false,
                    poseStack.last().pose(), buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);

            List<String> allLines = be.getDisplayLines();
            int totalLines = allLines.size();
            int linesPerRow = Math.max(1, (int) Math.ceil(totalLines / (double) rows));
            int startLine = tileRow * linesPerRow;
            int endLine = Math.min(totalLines, startLine + linesPerRow);
            float lineLeftX = -(halfW - rim - 0.03F) / scale;
            float lineY = -(halfH - rim - 0.14F) / scale;
            for (int li = startLine; li < endLine; li++) {
                String txt = allLines.get(li);
                if (cols > 1 && txt.length() > 1) {
                    int segLen = Math.max(1, (int) Math.ceil(txt.length() / (double) cols));
                    int cStart = Math.min(txt.length(), tileCol * segLen);
                    int cEnd = Math.min(txt.length(), cStart + segLen);
                    txt = txt.substring(cStart, cEnd);
                }
                font.drawInBatch(txt, lineLeftX, lineY, 0xFFE6F4EE, false,
                        poseStack.last().pose(), buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
                lineY += 12.0F;
            }
            poseStack.popPose();
        } else {
            // 万向控制台面板（带状态灯 + 工业按键排）
            boolean active = be.isConsoleActive();
            Rack3DPrimitives.drawBox(solidVc, poseStack,
                    -halfW + rim, -halfH + rim, frontZ - 0.004F,
                    halfW - rim, halfH - rim, frontZ,
                    0.12F, 0.13F, 0.15F, 1.0F, packedLight, packedOverlay);
            // 中央主触发键
            Rack3DPrimitives.drawBox(solidVc, poseStack,
                    -halfW * 0.45F, -halfH * 0.25F, frontZ,
                    halfW * 0.45F, halfH * 0.25F, frontZ + 0.035F,
                    active ? 0.22F : 0.72F, active ? 0.88F : 0.24F, active ? 0.42F : 0.22F,
                    1.0F, LightTexture.FULL_BRIGHT, packedOverlay);

            poseStack.pushPose();
            poseStack.translate(0.0, 0.0, frontZ + 0.042F);
            float scale = 0.006F * Math.min(pw, ph);
            poseStack.scale(scale, -scale, scale);
            String label = be.getContentChannel() + (active ? " [ON]" : " [OFF]");
            font.drawInBatch(label, -font.width(label) / 2.0F, -(halfH - rim - 0.08F) / scale,
                    active ? 0xFF55FF99 : 0xFFFFB86C, false,
                    poseStack.last().pose(), buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
            poseStack.popPose();
        }

        poseStack.popPose();
    }
}
