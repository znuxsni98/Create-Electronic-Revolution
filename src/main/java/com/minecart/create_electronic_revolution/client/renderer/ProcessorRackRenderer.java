package com.minecart.create_electronic_revolution.client.renderer;

import com.minecart.create_electronic_revolution.content.rack.AbstractRackBlock;
import com.minecart.create_electronic_revolution.content.rack.ProcessorRackBlockEntity;
import com.minecart.create_electronic_revolution.init.item.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 处理器架 3D 立体电子管渲染器：参考 Blockbench 电子管阵列比例，
 * 在 3×2 内凹插槽中绘制真 3D 体积电子管（铁底座 + 黄铜环 + 发光灯丝 + 玻璃罩），不再使用扁平 2D 物品贴图。
 */
public class ProcessorRackRenderer implements BlockEntityRenderer<ProcessorRackBlockEntity> {

    public ProcessorRackRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public void render(ProcessorRackBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        BlockState state = be.getBlockState();
        Direction facing = state.getValue(AbstractRackBlock.FACING);
        boolean active = state.getValue(AbstractRackBlock.ACTIVE);

        int ambientLight = (be.getLevel() != null)
                ? LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().relative(facing))
                : packedLight;
        int bulbLight = active ? LightTexture.FULL_BRIGHT : ambientLight;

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

        // 3×2 隔舱底座位置（每根电子管立在隔舱底板上）
        float[] colX = {-0.265F, 0.0F, 0.265F};
        float[] rowBaseY = {0.032F, -0.405F};
        float centerZ = 0.365F; // 处于内凹舱 z=0.25..0.50 中央

        VertexConsumer solid = Rack3DPrimitives.solidConsumer(buffer);
        VertexConsumer glass = Rack3DPrimitives.translucentConsumer(buffer);

        for (int slot = 0; slot < ProcessorRackBlockEntity.SLOT_COUNT; slot++) {
            ItemStack stack = be.getInventory().getStackInSlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            boolean isAmethyst = stack.is(ModItems.AMETHYST_TRANSISTOR.get());
            int col = slot % 3;
            int row = slot / 3;
            float cx = colX[col];
            float by = rowBaseY[row];

            // 1. 铁质底座（3.2×1.3×3.2 px）
            Rack3DPrimitives.drawBox(solid, poseStack,
                    cx - 0.10F, by, centerZ - 0.10F,
                    cx + 0.10F, by + 0.08F, centerZ + 0.10F,
                    0.26F, 0.28F, 0.32F, 1.0F, ambientLight, packedOverlay);

            // 2. 黄铜卡环（3.4×0.6×3.4 px）
            Rack3DPrimitives.drawBox(solid, poseStack,
                    cx - 0.106F, by + 0.08F, centerZ - 0.106F,
                    cx + 0.106F, by + 0.115F, centerZ + 0.106F,
                    0.78F, 0.62F, 0.30F, 1.0F, ambientLight, packedOverlay);

            // 3. 内部发光灯丝芯（1.2×3.6×1.2 px）
            float fr = isAmethyst ? (active ? 0.90F : 0.52F) : (active ? 1.00F : 0.62F);
            float fg = isAmethyst ? (active ? 0.45F : 0.24F) : (active ? 0.42F : 0.18F);
            float fb = isAmethyst ? (active ? 1.00F : 0.72F) : (active ? 0.56F : 0.28F);
            Rack3DPrimitives.drawBox(solid, poseStack,
                    cx - 0.036F, by + 0.115F, centerZ - 0.036F,
                    cx + 0.036F, by + 0.33F, centerZ + 0.036F,
                    fr, fg, fb, 1.0F, bulbLight, packedOverlay);

            // 4. 半透明玫瑰石英 / 紫水晶 3D 玻璃管罩（3.0×4.3×3.0 px，参考电子管阵列.bbmodel 比例）
            float gr = isAmethyst ? 0.68F : 0.92F;
            float gg = isAmethyst ? 0.32F : 0.26F;
            float gb = isAmethyst ? 0.95F : 0.46F;
            Rack3DPrimitives.drawBox(glass, poseStack,
                    cx - 0.092F, by + 0.115F, centerZ - 0.092F,
                    cx + 0.092F, by + 0.365F, centerZ + 0.092F,
                    gr, gg, gb, active ? 0.72F : 0.58F, bulbLight, packedOverlay);

            // 5. 顶部金属封口帽（1.4×0.4×1.4 px）
            Rack3DPrimitives.drawBox(solid, poseStack,
                    cx - 0.045F, by + 0.365F, centerZ - 0.045F,
                    cx + 0.045F, by + 0.39F, centerZ + 0.045F,
                    0.76F, 0.60F, 0.32F, 1.0F, ambientLight, packedOverlay);
        }

        poseStack.popPose();
    }
}
