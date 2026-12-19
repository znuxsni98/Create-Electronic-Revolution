package com.minecart.create_electronic_revolution.client.render;

import com.minecart.create_electronic_revolution.init.block.custom.base.AbstractRackBlock;
import com.minecart.create_electronic_revolution.init.blockentity.rack.StorageRackBlockEntity;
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
 * 储存器架 3D 立体储存盘渲染器：在 4 层内凹抽屉中绘制带工业铁外壳、黄铜拉手与状态灯的真 3D 储存盘模块。
 */
public class StorageRackRenderer implements BlockEntityRenderer<StorageRackBlockEntity> {

    public StorageRackRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public void render(StorageRackBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof AbstractRackBlock)) {
            return;
        }
        Direction facing = state.getValue(AbstractRackBlock.FACING);
        boolean active = state.getValue(AbstractRackBlock.ACTIVE);

        int ambientLight = (be.getLevel() != null)
                ? LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().relative(facing))
                : packedLight;
        int ledLight = active ? LightTexture.FULL_BRIGHT : ambientLight;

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

        // 4 层抽屉中心 Y（匹配 storage_rack.json 的 4 格内凹槽位）
        float[] rowY = {0.32F, 0.105F, -0.105F, -0.32F};
        VertexConsumer solid = Rack3DPrimitives.solidConsumer(buffer);

        for (int slot = 0; slot < StorageRackBlockEntity.SLOT_COUNT; slot++) {
            ItemStack stack = be.getInventory().getStackInSlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            float cy = rowY[slot];

            // 1. 储存盘主体（12×2.1×3.0 px，严丝合缝滑入内凹隔舱）
            Rack3DPrimitives.drawBox(solid, poseStack,
                    -0.36F, cy - 0.065F, 0.05F,
                    0.36F, cy + 0.065F, 0.49F,
                    0.30F, 0.32F, 0.37F, 1.0F, ambientLight, packedOverlay);

            // 2. 前方凸出黄铜拉手条（6.4×0.7×0.6 px）
            Rack3DPrimitives.drawBox(solid, poseStack,
                    -0.20F, cy - 0.022F, 0.49F,
                    0.20F, cy + 0.022F, 0.53F,
                    0.82F, 0.65F, 0.30F, 1.0F, ambientLight, packedOverlay);

            // 3. 右侧发光读写状态灯（1.2×0.9×0.3 px）
            float lr = active ? 0.32F : 0.25F;
            float lg = active ? 0.96F : 0.52F;
            float lb = active ? 0.72F : 0.46F;
            Rack3DPrimitives.drawBox(solid, poseStack,
                    0.26F, cy - 0.028F, 0.49F,
                    0.33F, cy + 0.028F, 0.51F,
                    lr, lg, lb, 1.0F, ledLight, packedOverlay);
        }

        poseStack.popPose();
    }
}
