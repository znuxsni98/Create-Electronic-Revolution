package com.minecart.create_electronic_revolution.client.render;

import com.minecart.create_electronic_revolution.init.item.custom.ProgramDiskItem;
import com.minecart.create_electronic_revolution.init.block.custom.base.AbstractRackBlock;
import com.minecart.create_electronic_revolution.init.blockentity.rack.DiskWriterBlockEntity;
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
 * 磁盘写入器 3D 立体磁盘渲染器：绘制真 3D 磁卡外壳 + 黄铜滑盖 + 引导盘状态灯。
 */
public class DiskWriterRenderer implements BlockEntityRenderer<DiskWriterBlockEntity> {

    public DiskWriterRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public void render(DiskWriterBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        ItemStack disk = be.getDisk();
        if (disk.isEmpty()) {
            return;
        }

        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof AbstractRackBlock)) {
            return;
        }
        Direction facing = state.getValue(AbstractRackBlock.FACING);
        boolean active = state.getValue(AbstractRackBlock.ACTIVE);
        boolean bootable = ProgramDiskItem.isBootable(disk);

        int ambientLight = (be.getLevel() != null)
                ? LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().relative(facing))
                : packedLight;
        int ledLight = (active || bootable) ? LightTexture.FULL_BRIGHT : ambientLight;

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

        VertexConsumer solid = Rack3DPrimitives.solidConsumer(buffer);

        // 1. 3D 磁盘本体（微露于驱动器槽口外）
        Rack3DPrimitives.drawBox(solid, poseStack,
                -0.28F, 0.00F, 0.06F,
                0.28F, 0.075F, 0.58F,
                0.24F, 0.27F, 0.32F, 1.0F, ambientLight, packedOverlay);

        // 2. 顶部米白纸质标签区
        Rack3DPrimitives.drawBox(solid, poseStack,
                -0.18F, 0.075F, 0.44F,
                0.18F, 0.085F, 0.56F,
                0.88F, 0.82F, 0.70F, 1.0F, ambientLight, packedOverlay);

        // 3. 前端黄铜抽拉沿 / 引导盘金色高亮标识
        Rack3DPrimitives.drawBox(solid, poseStack,
                -0.12F, 0.015F, 0.58F,
                0.12F, 0.06F, 0.605F,
                bootable ? 1.00F : 0.78F,
                bootable ? 0.80F : 0.62F,
                bootable ? 0.24F : 0.30F,
                1.0F, ledLight, packedOverlay);

        poseStack.popPose();
    }
}
