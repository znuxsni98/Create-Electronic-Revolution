package com.minecart.create_electronic_revolution.client.renderer;

import com.minecart.create_electronic_revolution.content.rack.AbstractRackBlock;
import com.minecart.create_electronic_revolution.content.rack.DiskWriterBlockEntity;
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
 * 磁盘写入器 3D 渲染器：当插入程序磁盘时，在正面内凹驱动器口渲染平插微露的实体磁盘。
 */
public class DiskWriterRenderer implements BlockEntityRenderer<DiskWriterBlockEntity> {

    private final ItemRenderer itemRenderer;

    public DiskWriterRenderer(BlockEntityRendererProvider.Context ctx) {
        this.itemRenderer = Minecraft.getInstance().getItemRenderer();
    }

    @Override
    public void render(DiskWriterBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        ItemStack disk = be.getDisk();
        if (disk.isEmpty()) {
            return;
        }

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
        poseStack.translate(0.5, 0.5, 0.5);
        float yRot = switch (facing) {
            case NORTH -> 180.0F;
            case SOUTH -> 0.0F;
            case WEST -> -90.0F;
            case EAST -> 90.0F;
            default -> 0.0F;
        };
        poseStack.mulPose(Axis.YP.rotationDegrees(yRot));

        // 对齐 3D 内凹驱动器槽口（y=7..9 -> 中心 y=8/16 - 0.5 = 0.0），平插微露出
        poseStack.translate(0.0, 0.03, 0.50);
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
        poseStack.scale(0.45F, 0.45F, 0.45F);
        itemRenderer.renderStatic(disk, ItemDisplayContext.FIXED, light, packedOverlay,
                poseStack, buffer, be.getLevel(), 0);

        poseStack.popPose();
    }
}
