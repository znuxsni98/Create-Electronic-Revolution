package com.minecart.create_electronic_revolution.client.renderer;

import com.minecart.create_electronic_revolution.content.rack.AbstractRackBlock;
import com.minecart.create_electronic_revolution.content.rack.ProcessorRackBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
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
 * 处理器架 3D 渲染器：在内凹 3×2 黄铜插槽中实体渲染已插入的电子管与紫水晶晶体管。
 * 未开机时采样正面空气格光照，主机运行（ACTIVE）时以全亮发光显示。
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

        int light;
        if (active) {
            light = LightTexture.FULL_BRIGHT;
        } else if (be.getLevel() != null) {
            light = LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().relative(facing));
        } else {
            light = packedLight;
        }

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

        // 对齐 3D 内凹机柜正面 3 列 × 2 行隔舱中心（与 ProcessorRackBlock.getHitSlot 一一对应）
        float[] colX = {-0.2625F, 0.0F, 0.2625F};
        float[] rowY = {0.203F, -0.203F};

        for (int slot = 0; slot < ProcessorRackBlockEntity.SLOT_COUNT; slot++) {
            ItemStack stack = be.getInventory().getStackInSlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            int col = slot % 3;
            int row = slot / 3;

            poseStack.pushPose();
            // 内凹背板位于 z=0.3125，前框位于 z=0.50，元件置于 z=0.43 使其清晰立于插槽中且绝不穿模
            poseStack.translate(colX[col], rowY[row], 0.43F);
            poseStack.scale(0.36F, 0.36F, 0.36F);
            itemRenderer.renderStatic(stack, ItemDisplayContext.FIXED, light, packedOverlay,
                    poseStack, buffer, be.getLevel(), 0);
            poseStack.popPose();
        }

        poseStack.popPose();
    }
}
