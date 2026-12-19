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
 *   <li>按（不透明/半透明 × 贴图）合批绘制，避免混插电子管与晶体管时中途刷新 MultiBufferSource；</li>
 *   <li>消除玻璃罩/卡环/顶帽/灯丝横梁共面 Z-fighting，并启用背面剔除保持透明玻璃通透清晰。</li>
 * </ul>
 */
public class ProcessorRackRenderer implements BlockEntityRenderer<ProcessorRackBlockEntity> {

    private static final ResourceLocation TEX_ELECTRON =
            ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "textures/block/tube_electron_3d.png");
    private static final ResourceLocation TEX_AMETHYST =
            ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "textures/block/tube_amethyst_3d.png");

    // 3×2 隔舱底座槽位坐标（精准落位在 processor_rack.json 6 个实体底座之上，预留 0.00125 防共面闪烁）
    private static final float[] COL_X = {-0.265F, 0.0F, 0.265F};
    private static final float[] ROW_BASE_Y = {0.0825F, -0.3555F};
    private static final float CZ = 0.33F;

    public ProcessorRackRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public void render(ProcessorRackBlockEntity be, float partialTick, PoseStack poseStack,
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
        int coreLight = active ? LightTexture.FULL_BRIGHT : ambientLight;
        float coreShade = active ? 1.0F : 0.72F;

        // 预扫描 6 槽位类型：0=空，1=电子管，2=紫水晶晶体管
        int[] slotTypes = new int[ProcessorRackBlockEntity.SLOT_COUNT];
        boolean hasElectron = false;
        boolean hasAmethyst = false;
        for (int slot = 0; slot < ProcessorRackBlockEntity.SLOT_COUNT; slot++) {
            ItemStack stack = be.getInventory().getStackInSlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            if (stack.is(ModItems.AMETHYST_TRANSISTOR.get())) {
                slotTypes[slot] = 2;
                hasAmethyst = true;
            } else {
                slotTypes[slot] = 1;
                hasElectron = true;
            }
        }
        if (!hasElectron && !hasAmethyst) {
            return;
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

        // 第一遍：按贴图合批绘制全部不透明部件
        if (hasElectron) {
            VertexConsumer solid = Rack3DPrimitives.texturedSolidConsumer(buffer, TEX_ELECTRON);
            renderSolidBatch(solid, poseStack, slotTypes, 1, coreShade, ambientLight, coreLight, packedOverlay);
        }
        if (hasAmethyst) {
            VertexConsumer solid = Rack3DPrimitives.texturedSolidConsumer(buffer, TEX_AMETHYST);
            renderSolidBatch(solid, poseStack, slotTypes, 2, coreShade, ambientLight, coreLight, packedOverlay);
        }

        // 第二遍：按贴图合批绘制半透明玻璃罩（背面剔除，无内部自遮挡）
        if (hasElectron) {
            VertexConsumer glass = Rack3DPrimitives.texturedTranslucentConsumer(buffer, TEX_ELECTRON);
            renderGlassBatch(glass, poseStack, slotTypes, 1, ambientLight, packedOverlay);
        }
        if (hasAmethyst) {
            VertexConsumer glass = Rack3DPrimitives.texturedTranslucentConsumer(buffer, TEX_AMETHYST);
            renderGlassBatch(glass, poseStack, slotTypes, 2, ambientLight, packedOverlay);
        }

        poseStack.popPose();
    }

    private static void renderSolidBatch(VertexConsumer solid, PoseStack poseStack, int[] slotTypes, int targetType,
                                         float coreShade, int ambientLight, int coreLight, int packedOverlay) {
        for (int slot = 0; slot < slotTypes.length; slot++) {
            if (slotTypes[slot] != targetType) {
                continue;
            }
            float cx = COL_X[slot % 3];
            float by = ROW_BASE_Y[slot / 3];

            // 1. 工业铁质底座（UV: 0.0..0.5, 0.0..0.25）
            Rack3DPrimitives.drawTexturedBox(solid, poseStack,
                    cx - 0.088F, by, CZ - 0.088F,
                    cx + 0.088F, by + 0.042F, CZ + 0.088F,
                    0.0F, 0.0F, 0.5F, 0.25F,
                    1.0F, 1.0F, 1.0F, 1.0F, ambientLight, packedOverlay);

            // 2. 铆钉黄铜卡环（UV: 0.5..1.0, 0.0..0.25）
            Rack3DPrimitives.drawTexturedBox(solid, poseStack,
                    cx - 0.096F, by + 0.042F, CZ - 0.096F,
                    cx + 0.096F, by + 0.072F, CZ + 0.096F,
                    0.5F, 0.0F, 1.0F, 0.25F,
                    1.0F, 1.0F, 1.0F, 1.0F, ambientLight, packedOverlay);

            // 3. 内部黄铜晶座托台（承托石英/紫水晶棱柱）
            Rack3DPrimitives.drawTexturedBox(solid, poseStack,
                    cx - 0.048F, by + 0.0725F, CZ - 0.048F,
                    cx + 0.048F, by + 0.094F, CZ + 0.048F,
                    0.0F, 0.25F, 0.5F, 0.5F,
                    1.0F, 1.0F, 1.0F, 1.0F, ambientLight, packedOverlay);

            // 4. 晶体棱柱核心（下尖端 + 中段棱柱 + 上尖端，UV: 0.0..0.5, 0.5..1.0）
            Rack3DPrimitives.drawTexturedBox(solid, poseStack,
                    cx - 0.028F, by + 0.0945F, CZ - 0.028F,
                    cx + 0.028F, by + 0.118F, CZ + 0.028F,
                    0.0F, 0.5F, 0.5F, 1.0F,
                    coreShade, coreShade, coreShade, 1.0F, coreLight, packedOverlay);
            Rack3DPrimitives.drawTexturedBox(solid, poseStack,
                    cx - 0.044F, by + 0.1185F, CZ - 0.044F,
                    cx + 0.044F, by + 0.228F, CZ + 0.044F,
                    0.0F, 0.5F, 0.5F, 1.0F,
                    coreShade, coreShade, coreShade, 1.0F, coreLight, packedOverlay);
            Rack3DPrimitives.drawTexturedBox(solid, poseStack,
                    cx - 0.026F, by + 0.2285F, CZ - 0.026F,
                    cx + 0.026F, by + 0.253F, CZ + 0.026F,
                    0.0F, 0.5F, 0.5F, 1.0F,
                    coreShade, coreShade, coreShade, 1.0F, coreLight, packedOverlay);

            // 5. 两侧双灯丝/电极谐振杆（止于横梁底部避免共面重合，UV: 0.5..1.0, 0.25..0.5）
            Rack3DPrimitives.drawTexturedBox(solid, poseStack,
                    cx - 0.062F, by + 0.080F, CZ - 0.010F,
                    cx - 0.048F, by + 0.254F, CZ + 0.010F,
                    0.5F, 0.25F, 1.0F, 0.5F,
                    coreShade, coreShade, coreShade, 1.0F, coreLight, packedOverlay);
            Rack3DPrimitives.drawTexturedBox(solid, poseStack,
                    cx + 0.048F, by + 0.080F, CZ - 0.010F,
                    cx + 0.062F, by + 0.254F, CZ + 0.010F,
                    0.5F, 0.25F, 1.0F, 0.5F,
                    coreShade, coreShade, coreShade, 1.0F, coreLight, packedOverlay);
            // 顶部灯丝横梁（Z 略宽 0.001F 包覆电极杆顶端，避免共面 Z-fighting）
            Rack3DPrimitives.drawTexturedBox(solid, poseStack,
                    cx - 0.062F, by + 0.254F, CZ - 0.011F,
                    cx + 0.062F, by + 0.266F, CZ + 0.011F,
                    0.5F, 0.25F, 1.0F, 0.5F,
                    coreShade, coreShade, coreShade, 1.0F, coreLight, packedOverlay);

            // 6. 阶梯黄铜封口顶帽 + 尖端引脚（UV: 0.0..0.5, 0.25..0.5）
            Rack3DPrimitives.drawTexturedBox(solid, poseStack,
                    cx - 0.056F, by + 0.278F, CZ - 0.056F,
                    cx + 0.056F, by + 0.296F, CZ + 0.056F,
                    0.0F, 0.25F, 0.5F, 0.5F,
                    1.0F, 1.0F, 1.0F, 1.0F, ambientLight, packedOverlay);
            Rack3DPrimitives.drawTexturedBox(solid, poseStack,
                    cx - 0.028F, by + 0.2965F, CZ - 0.028F,
                    cx + 0.028F, by + 0.310F, CZ + 0.028F,
                    0.0F, 0.25F, 0.5F, 0.5F,
                    1.0F, 1.0F, 1.0F, 1.0F, ambientLight, packedOverlay);
            Rack3DPrimitives.drawTexturedBox(solid, poseStack,
                    cx - 0.012F, by + 0.3105F, CZ - 0.012F,
                    cx + 0.012F, by + 0.320F, CZ + 0.012F,
                    0.0F, 0.25F, 0.5F, 0.5F,
                    1.0F, 1.0F, 1.0F, 1.0F, ambientLight, packedOverlay);
        }
    }

    private static void renderGlassBatch(VertexConsumer glass, PoseStack poseStack, int[] slotTypes, int targetType,
                                         int ambientLight, int packedOverlay) {
        for (int slot = 0; slot < slotTypes.length; slot++) {
            if (slotTypes[slot] != targetType) {
                continue;
            }
            float cx = COL_X[slot % 3];
            float by = ROW_BASE_Y[slot / 3];

            // 7. 透明玻璃管罩（上下预留 0.001F 避开卡环与顶帽共面 Z-fighting，UV: 0.5..1.0, 0.5..1.0）
            Rack3DPrimitives.drawTexturedBox(glass, poseStack,
                    cx - 0.086F, by + 0.073F, CZ - 0.086F,
                    cx + 0.086F, by + 0.277F, CZ + 0.086F,
                    0.5F, 0.5F, 1.0F, 1.0F,
                    1.0F, 1.0F, 1.0F, 1.0F, ambientLight, packedOverlay);
        }
    }
}
