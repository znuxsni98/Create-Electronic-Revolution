package com.minecart.create_electronic_revolution.client.ct;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.minecart.create_electronic_revolution.init.block.custom.base.AbstractRackBlock;
import com.simibubi.create.foundation.block.connected.CTSpriteShiftEntry;
import com.simibubi.create.foundation.block.connected.ConnectedTextureBehaviour;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 机柜无缝连接规则（仿机械动力全向无缝）：
 * <ul>
 *   <li>顶面、底面使用 {@link ModSpriteShifts#RACK_TOP}，背面与侧面使用 {@link ModSpriteShifts#RACK_SIDE}；</li>
 *   <li>支持同向与背对背机柜无缝连接，仅保留各方块正面功能面板独立；</li>
 *   <li>按连续段每 5 格为一组无缝（遇到空气或非机柜重新从 0 计数，第 6 格起开启新组）。</li>
 * </ul>
 */
public class RackCTBehaviour extends ConnectedTextureBehaviour.Base {

    private static final int GROUP_SIZE = 5;
    private static final int MAX_WALK = 128;

    private static final ResourceLocation RACK_TOP_LOC =
            ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "block/rack_top");
    private static final ResourceLocation RACK_SIDE_LOC =
            ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "block/rack_side");

    @Nullable
    @Override
    public CTSpriteShiftEntry getShift(BlockState state, Direction direction, @Nullable TextureAtlasSprite sprite) {
        if (direction == Direction.UP || direction == Direction.DOWN) {
            if (sprite == null || RACK_TOP_LOC.equals(sprite.contents().name())) {
                return ModSpriteShifts.RACK_TOP;
            }
            return null;
        }
        if (state.getBlock() instanceof AbstractRackBlock && direction == state.getValue(AbstractRackBlock.FACING)) {
            return null;
        }
        if (sprite == null || RACK_SIDE_LOC.equals(sprite.contents().name())) {
            return ModSpriteShifts.RACK_SIDE;
        }
        return null;
    }

    @Override
    public boolean connectsTo(BlockState state, BlockState other, BlockAndTintGetter reader,
                              BlockPos pos, BlockPos otherPos, Direction face) {
        if (!(state.getBlock() instanceof AbstractRackBlock) || !(other.getBlock() instanceof AbstractRackBlock)) {
            return false;
        }
        Direction facing = state.getValue(AbstractRackBlock.FACING);
        Direction otherFacing = other.getValue(AbstractRackBlock.FACING);

        // 只要当前渲染面不是任意一方的正面功能面板，同向与背对背均可无缝连接
        if (face == facing || face == otherFacing) {
            return false;
        }

        // X 轴从东向西计数（面向北从左往右摆放时 1..5 为第 0 组，第 6 个自然分出新组）
        if (pos.getX() != otherPos.getX()
                && runGroup(reader, pos, face, Direction.EAST) != runGroup(reader, otherPos, face, Direction.EAST)) {
            return false;
        }
        if (pos.getY() != otherPos.getY()
                && runGroup(reader, pos, face, Direction.DOWN) != runGroup(reader, otherPos, face, Direction.DOWN)) {
            return false;
        }
        // Z 轴从南向北计数（面向西从左往右摆放时 1..5 为第 0 组，第 6 个分出新组）
        if (pos.getZ() != otherPos.getZ()
                && runGroup(reader, pos, face, Direction.SOUTH) != runGroup(reader, otherPos, face, Direction.SOUTH)) {
            return false;
        }
        return true;
    }

    private static int runGroup(BlockAndTintGetter reader, BlockPos pos, Direction face, Direction stepBack) {
        int index = 0;
        BlockPos.MutableBlockPos cursor = pos.mutable();
        for (int i = 0; i < MAX_WALK; i++) {
            cursor.move(stepBack);
            BlockState s = reader.getBlockState(cursor);
            if (s.getBlock() instanceof AbstractRackBlock && s.getValue(AbstractRackBlock.FACING) != face) {
                index++;
            } else {
                break;
            }
        }
        return index / GROUP_SIZE;
    }
}
