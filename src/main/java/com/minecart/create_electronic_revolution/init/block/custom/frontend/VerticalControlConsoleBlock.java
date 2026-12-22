package com.minecart.create_electronic_revolution.init.block.custom.frontend;

import com.minecart.create_electronic_revolution.init.blockentity.frontend.ControlConsoleBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * 垂直模块化控制台方块：
 * - 竖立安装（面向玩家），同朝向在竖直平面内无缝合并为 W×H 大面板（每格 32×32 精细网格）。
 * - 完整支持数字输入盘、潜行编辑、蜜脾涂蜡锁定与斧头除蜡。
 */
public class VerticalControlConsoleBlock extends ControlConsoleBlock {

    private static final VoxelShape SHAPE_NORTH = Block.box(0, 0, 8, 16, 16, 16);
    private static final VoxelShape SHAPE_SOUTH = Block.box(0, 0, 0, 16, 16, 8);
    private static final VoxelShape SHAPE_WEST = Block.box(8, 0, 0, 16, 16, 16);
    private static final VoxelShape SHAPE_EAST = Block.box(0, 0, 0, 8, 16, 16);

    public VerticalControlConsoleBlock(Properties properties) {
        super(properties);
    }

    @Override
    public boolean isVertical() {
        return true;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case SOUTH -> SHAPE_SOUTH;
            case EAST -> SHAPE_EAST;
            case WEST -> SHAPE_WEST;
            default -> SHAPE_NORTH;
        };
    }

    /**
     * 将垂直控制台正面点击坐标转换为合并控制器的 (gx, gy) 32×32 精细网格坐标。
     * u 从左到右 [0, spanW]，v 从上到下 [0, spanD]。
     */
    @Nullable
    public static double[] hitToVerticalGrid(Direction facing, BlockPos ctrlPos, int spanH, BlockHitResult hit) {
        if (hit.getDirection() != facing) {
            return null;
        }
        Vec3 loc = hit.getLocation();
        double dx = loc.x - ctrlPos.getX();
        double dy = loc.y - ctrlPos.getY();
        double dz = loc.z - ctrlPos.getZ();
        double u = switch (facing) {
            case NORTH -> 1.0 - dx;
            case SOUTH -> dx;
            case EAST -> 1.0 - dz;
            case WEST -> dz;
            default -> dx;
        };
        double v = spanH - dy;
        return new double[]{u * ControlConsoleBlockEntity.GRID_PER_BLOCK, v * ControlConsoleBlockEntity.GRID_PER_BLOCK};
    }
}
