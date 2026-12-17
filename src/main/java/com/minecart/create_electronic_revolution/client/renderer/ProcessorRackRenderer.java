package com.minecart.create_electronic_revolution.client.renderer;

import com.minecart.create_electronic_revolution.content.rack.AbstractRackBlock;
import com.minecart.create_electronic_revolution.content.rack.ProcessorRackBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 处理器架 3D 渲染器：在正面 3×2 槽位中实体渲染已插入的电子管与紫水晶晶体管，
 * 主机运行（ACTIVE）时以全亮发光显示，呈现机械动力式的可视化作业质感。
 */
public class ProcessorRackRenderer implements BlockEntityRenderer<ProcessorRackBlockEntity> {

    private final ItemRenderer itemRenderer;

    public ProcessorRackRenderer(BlockEntityRendererProvider.Context ctx) {
        this.itemRenderer = Minecraft.getInstance().getItemRenderer();
    }

    @Override
    public void render(ProcessorRackBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        BlockState state = be.getBlockState();
        Direction facing = state.getValue(AbstractRackBlock.FACING);
        boolean active = state.getValue(AbstractRackBlock.ACTIVE);
        int light = active ? LightTexture.FULL_BRIGHT : packedLight;

        poseStack.pushPose();
        // 移至方块中心并按朝向旋转，使本地 +Z 指向方块正面
        poseStack.translate(0.5, 0.5, 0.5);
        float yRot = switch (facing) {
            case NORTH -> 180.0F;
            case SOUTH -> 0.0F;
            case WEST -> -90.0F;
            case EAST -> 90.0F;
            default -> 0.0F;
        };
        poseStack.mulPose(Axis.YP.rotationDegrees(yRot));

        // 正面 3 列 × 2 行网格（与 ProcessorRackBlock.getHitSlot 一一对应）
        float[] colX = {-0.26F, 0.0F, 0.26F};
        float[] rowY = {0.20F, -0.20F};

        for (int slot = 0; slot < ProcessorRackBlockEntity.SLOT_COUNT; slot++) {
            ItemStack stack = be.getInventory().getStackInSlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            int col = slot % 3;
            int row = slot / 3;

            poseStack.pushPose();
            poseStack.translate(colX[col], rowY[row], 0.49F);
            poseStack.scale(0.28F, 0.28F, 0.28F);
            itemRenderer.renderStatic(stack, ItemDisplayContext.FIXED, light, packedOverlay,
                    poseStack, buffer, be.getLevel(), 0);
            poseStack.popPose();
        }

        poseStack.popPose();
    }
}
