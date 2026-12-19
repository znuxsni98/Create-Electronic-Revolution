package com.minecart.create_electronic_revolution.client.render;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.minecart.create_electronic_revolution.init.block.custom.base.AbstractRackBlock;
import com.minecart.create_electronic_revolution.init.blockentity.rack.ProcessorRackBlockEntity;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 处理器架 3D 电子管/紫水晶晶体管渲染器（方案 A 复古黄铜灯丝管 + 方案 C 晶体棱柱核心融合版）：
 * <ul>
 *   <li>使用专属 32×32 机械动力像素贴图图集（铁底座、铆钉黄铜卡环、阶梯黄铜顶帽、带斜向反光的透明玻璃罩）；</li>
 *   <li>内部核心为悬浮式玫瑰石英 / 紫水晶棱柱晶芯 + 两侧发光灯丝电极杆，通电高亮、停机柔和暗淡。</li>
 * </ul>
 */
public class ProcessorRackRenderer implements BlockEntityRenderer<ProcessorRackBlockEntity> {

    private static final ResourceLocation TEX_ELECTRON =
            ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "textures/block/tube_electron_3d.png");
    private static final ResourceLocation TEX_AMETHYST =
            ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "textures/block/tube_amethyst_3d.png");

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
        int coreLight = active ? LightTexture.FULL_BRIGHT : ambientLight;
        float coreShade = active ? 1.0F : 0.72F;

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

        // 3×2 隔舱底座槽位坐标（精准落位在 processor_rack.json 6 个实体底座之上）
        float[] colX = {-0.265F, 0.0F, 0.265F};
        float[] rowBaseY = {0.082F, -0.356F};
        float cz = 0.33F;

        // 两遍渲染：先画全部不透明部件（铁座、黄铜环、晶柱芯、灯丝、顶帽），最后统一画半透明玻璃罩避免遮挡排序错误
        for (int pass = 0; pass < 2; pass++) {
            for (int slot = 0; slot < ProcessorRackBlockEntity.SLOT_COUNT; slot++) {
                ItemStack stack = be.getInventory().getStackInSlot(slot);
                if (stack.isEmpty()) {
                    continue;
                }
                boolean isAmethyst = stack.is(ModItems.AMETHYST_TRANSISTOR.get());
                ResourceLocation tex = isAmethyst ? TEX_AMETHYST : TEX_ELECTRON;

                int col = slot % 3;
                int row = slot / 3;
                float cx = colX[col];
                float by = rowBaseY[row];

                if (pass == 0) {
                    VertexConsumer solid = Rack3DPrimitives.texturedSolidConsumer(buffer, tex);

                    // 1. 工业铁质底座（UV: 0.0..0.5, 0.0..0.25）
                    Rack3DPrimitives.drawTexturedBox(solid, poseStack,
                            cx - 0.088F, by, cz - 0.088F,
                            cx + 0.088F, by + 0.042F, cz + 0.088F,
                            0.0F, 0.0F, 0.5F, 0.25F,
                            1.0F, 1.0F, 1.0F, 1.0F, ambientLight, packedOverlay);

                    // 2. 铆钉黄铜卡环（UV: 0.5..1.0, 0.0..0.25）
                    Rack3DPrimitives.drawTexturedBox(solid, poseStack,
                            cx - 0.096F, by + 0.042F, cz - 0.096F,
                            cx + 0.096F, by + 0.072F, cz + 0.096F,
                            0.5F, 0.0F, 1.0F, 0.25F,
                            1.0F, 1.0F, 1.0F, 1.0F, ambientLight, packedOverlay);

                    // 3. 内部黄铜晶座托台（承托石英/紫水晶棱柱）
                    Rack3DPrimitives.drawTexturedBox(solid, poseStack,
                            cx - 0.048F, by + 0.072F, cz - 0.048F,
                            cx + 0.048F, by + 0.094F, cz + 0.048F,
                            0.0F, 0.25F, 0.5F, 0.5F,
                            1.0F, 1.0F, 1.0F, 1.0F, ambientLight, packedOverlay);

                    // 4. 方案 C 晶体棱柱核心（下尖端 + 中段棱柱 + 上尖端，UV: 0.0..0.5, 0.5..1.0）
                    Rack3DPrimitives.drawTexturedBox(solid, poseStack,
                            cx - 0.028F, by + 0.094F, cz - 0.028F,
                            cx + 0.028F, by + 0.118F, cz + 0.028F,
                            0.0F, 0.5F, 0.5F, 1.0F,
                            coreShade, coreShade, coreShade, 1.0F, coreLight, packedOverlay);
                    Rack3DPrimitives.drawTexturedBox(solid, poseStack,
                            cx - 0.044F, by + 0.118F, cz - 0.044F,
                            cx + 0.044F, by + 0.228F, cz + 0.044F,
                            0.0F, 0.5F, 0.5F, 1.0F,
                            coreShade, coreShade, coreShade, 1.0F, coreLight, packedOverlay);
                    Rack3DPrimitives.drawTexturedBox(solid, poseStack,
                            cx - 0.026F, by + 0.228F, cz - 0.026F,
                            cx + 0.026F, by + 0.254F, cz + 0.026F,
                            0.0F, 0.5F, 0.5F, 1.0F,
                            coreShade, coreShade, coreShade, 1.0F, coreLight, packedOverlay);

                    // 5. 方案 A 两侧双灯丝/电极谐振杆（UV: 0.5..1.0, 0.25..0.5）
                    Rack3DPrimitives.drawTexturedBox(solid, poseStack,
                            cx - 0.062F, by + 0.080F, cz - 0.010F,
                            cx - 0.048F, by + 0.258F, cz + 0.010F,
                            0.5F, 0.25F, 1.0F, 0.5F,
                            coreShade, coreShade, coreShade, 1.0F, coreLight, packedOverlay);
                    Rack3DPrimitives.drawTexturedBox(solid, poseStack,
                            cx + 0.048F, by + 0.080F, cz - 0.010F,
                            cx + 0.062F, by + 0.258F, cz + 0.010F,
                            0.5F, 0.25F, 1.0F, 0.5F,
                            coreShade, coreShade, coreShade, 1.0F, coreLight, packedOverlay);
                    // 顶部灯丝横梁
                    Rack3DPrimitives.drawTexturedBox(solid, poseStack,
                            cx - 0.056F, by + 0.254F, cz - 0.010F,
                            cx + 0.056F, by + 0.266F, cz + 0.010F,
                            0.5F, 0.25F, 1.0F, 0.5F,
                            coreShade, coreShade, coreShade, 1.0F, coreLight, packedOverlay);

                    // 6. 阶梯黄铜封口顶帽 + 尖端引脚（方案 A+C，UV: 0.0..0.5, 0.25..0.5）
                    Rack3DPrimitives.drawTexturedBox(solid, poseStack,
                            cx - 0.056F, by + 0.278F, cz - 0.056F,
                            cx + 0.056F, by + 0.296F, cz + 0.056F,
                            0.0F, 0.25F, 0.5F, 0.5F,
                            1.0F, 1.0F, 1.0F, 1.0F, ambientLight, packedOverlay);
                    Rack3DPrimitives.drawTexturedBox(solid, poseStack,
                            cx - 0.028F, by + 0.296F, cz - 0.028F,
                            cx + 0.028F, by + 0.310F, cz + 0.028F,
                            0.0F, 0.25F, 0.5F, 0.5F,
                            1.0F, 1.0F, 1.0F, 1.0F, ambientLight, packedOverlay);
                    Rack3DPrimitives.drawTexturedBox(solid, poseStack,
                            cx - 0.012F, by + 0.310F, cz - 0.012F,
                            cx + 0.012F, by + 0.320F, cz + 0.012F,
                            0.0F, 0.25F, 0.5F, 0.5F,
                            1.0F, 1.0F, 1.0F, 1.0F, ambientLight, packedOverlay);
                } else {
                    // 7. 方案 A 透明带像素斜向反光的玻璃管罩（UV: 0.5..1.0, 0.5..1.0）
                    VertexConsumer glass = Rack3DPrimitives.texturedTranslucentConsumer(buffer, tex);
                    Rack3DPrimitives.drawTexturedBox(glass, poseStack,
                            cx - 0.086F, by + 0.072F, cz - 0.086F,
                            cx + 0.086F, by + 0.278F, cz + 0.086F,
                            0.5F, 0.5F, 1.0F, 1.0F,
                            1.0F, 1.0F, 1.0F, 1.0F, ambientLight, packedOverlay);
                }
            }
        }

        poseStack.popPose();
    }
}
