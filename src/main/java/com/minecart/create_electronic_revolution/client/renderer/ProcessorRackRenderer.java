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
        float[] rowBaseY = {0.082F, -0.356F};
        float centerZ = 0.33F; // 对齐深化后的 z=1.2..4.2 电子管底座槽位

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

            // 1. 铁质卡座（插在机柜底座槽位上方，总高 0.315F 严格贴合隔板净空）
            Rack3DPrimitives.drawBox(solid, poseStack,
                    cx - 0.088F, by, centerZ - 0.088F,
                    cx + 0.088F, by + 0.045F, centerZ + 0.088F,
                    0.26F, 0.28F, 0.32F, 1.0F, ambientLight, packedOverlay);

            // 2. 黄铜卡环
            Rack3DPrimitives.drawBox(solid, poseStack,
                    cx - 0.096F, by + 0.045F, centerZ - 0.096F,
                    cx + 0.096F, by + 0.075F, centerZ + 0.096F,
                    0.78F, 0.62F, 0.30F, 1.0F, ambientLight, packedOverlay);

            // 3. 内部发光灯丝芯
            float fr = isAmethyst ? (active ? 0.90F : 0.52F) : (active ? 1.00F : 0.62F);
            float fg = isAmethyst ? (active ? 0.45F : 0.24F) : (active ? 0.42F : 0.18F);
            float fb = isAmethyst ? (active ? 1.00F : 0.72F) : (active ? 0.56F : 0.28F);
            Rack3DPrimitives.drawBox(solid, poseStack,
                    cx - 0.034F, by + 0.075F, centerZ - 0.034F,
                    cx + 0.034F, by + 0.265F, centerZ + 0.034F,
                    fr, fg, fb, 1.0F, bulbLight, packedOverlay);

            // 4. 半透明玫瑰石英 / 紫水晶 3D 玻璃管罩
            float gr = isAmethyst ? 0.68F : 0.92F;
            float gg = isAmethyst ? 0.32F : 0.26F;
            float gb = isAmethyst ? 0.95F : 0.46F;
            Rack3DPrimitives.drawBox(glass, poseStack,
                    cx - 0.086F, by + 0.075F, centerZ - 0.086F,
                    cx + 0.086F, by + 0.292F, centerZ + 0.086F,
                    gr, gg, gb, active ? 0.72F : 0.58F, bulbLight, packedOverlay);

            // 5. 顶部金属封口帽
            Rack3DPrimitives.drawBox(solid, poseStack,
                    cx - 0.042F, by + 0.292F, centerZ - 0.042F,
                    cx + 0.042F, by + 0.314F, centerZ + 0.042F,
                    0.76F, 0.60F, 0.32F, 1.0F, ambientLight, packedOverlay);
        }

        poseStack.popPose();
    }
}
