package com.minecart.create_electronic_revolution.client.ct;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.minecart.create_electronic_revolution.content.rack.AbstractRackBlock;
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
 *   <li>正面功能面板不合并；</li>
 *   <li>按连续段每 5 格为一组无缝（例如 XXXXX ZZZZZ DD FFF，遇到空气或不同朝向重新从 0 计数）。</li>
 * </ul>
 */
public class RackCTBehaviour extends ConnectedTextureBehaviour.Base {

    private static final int GROUP_SIZE = 5;
    private static final int MAX_WALK = 128;

    private static final ResourceLocation RACK_TOP_LOC =
            new ResourceLocation(CreateElectronicRevolution.MOD_ID, "block/rack_top");
    private static final ResourceLocation RACK_SIDE_LOC =
            new ResourceLocation(CreateElectronicRevolution.MOD_ID, "block/rack_side");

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
        if (other.getValue(AbstractRackBlock.FACING) != facing) {
            return false;
        }
        // 正面功能面板保持独立，顶面、底面、背面与侧面全部启用 5 格分组无缝
        if (face == facing) {
            return false;
        }

        if (pos.getX() != otherPos.getX()
                && runGroup(reader, pos, facing, Direction.WEST) != runGroup(reader, otherPos, facing, Direction.WEST)) {
            return false;
        }
        if (pos.getY() != otherPos.getY()
                && runGroup(reader, pos, facing, Direction.DOWN) != runGroup(reader, otherPos, facing, Direction.DOWN)) {
            return false;
        }
        if (pos.getZ() != otherPos.getZ()
                && runGroup(reader, pos, facing, Direction.NORTH) != runGroup(reader, otherPos, facing, Direction.NORTH)) {
            return false;
        }
        return true;
    }

    private static int runGroup(BlockAndTintGetter reader, BlockPos pos, Direction facing, Direction stepBack) {
        int index = 0;
        BlockPos.MutableBlockPos cursor = pos.mutable();
        for (int i = 0; i < MAX_WALK; i++) {
            cursor.move(stepBack);
            BlockState s = reader.getBlockState(cursor);
            if (s.getBlock() instanceof AbstractRackBlock && s.getValue(AbstractRackBlock.FACING) == facing) {
                index++;
            } else {
                break;
            }
        }
        return index / GROUP_SIZE;
    }
}
