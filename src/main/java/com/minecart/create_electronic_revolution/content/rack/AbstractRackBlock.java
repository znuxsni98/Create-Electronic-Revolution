package com.minecart.create_electronic_revolution.content.rack;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import org.jetbrains.annotations.Nullable;

/**
 * 所有模块化计算机机柜方块的公共基类。
 *
 * <p>提供水平朝向、运行指示状态 {@link #ACTIVE}、同朝向横向无缝连接状态
 * （{@link #CONNECT_LEFT} / {@link #CONNECT_RIGHT}），以及方块放置/破坏时
 * 自动通知相邻机柜集群重新扫描拓扑的机制。</p>
 */
public abstract class AbstractRackBlock extends HorizontalDirectionalBlock implements EntityBlock {

    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");
    public static final BooleanProperty CONNECT_LEFT = BooleanProperty.create("left");
    public static final BooleanProperty CONNECT_RIGHT = BooleanProperty.create("right");

    protected AbstractRackBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(ACTIVE, false)
                .setValue(CONNECT_LEFT, false)
                .setValue(CONNECT_RIGHT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, ACTIVE, CONNECT_LEFT, CONNECT_RIGHT);
    }

    /**
     * 以模型正面（facing）为基准计算左右相邻格是否可无缝连接（仅同朝向机柜相连）。
     */
    protected boolean canConnectTo(LevelAccessor level, BlockPos neighborPos, Direction facing) {
        BlockState neighbor = level.getBlockState(neighborPos);
        return neighbor.getBlock() instanceof AbstractRackBlock
                && neighbor.hasProperty(FACING)
                && neighbor.getValue(FACING) == facing;
    }

    protected BlockState withConnections(BlockState state, LevelAccessor level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        // 面向正面观察时的左侧 = facing.getClockWise()，右侧 = facing.getCounterClockWise()
        Direction leftDir = facing.getClockWise();
        Direction rightDir = facing.getCounterClockWise();
        return state
                .setValue(CONNECT_LEFT, canConnectTo(level, pos.relative(leftDir), facing))
                .setValue(CONNECT_RIGHT, canConnectTo(level, pos.relative(rightDir), facing));
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection().getOpposite();
        BlockState state = this.defaultBlockState()
                .setValue(FACING, facing)
                .setValue(ACTIVE, false);
        return withConnections(state, context.getLevel(), context.getClickedPos());
    }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState neighborState,
                                  LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (dir.getAxis().isHorizontal()) {
            return withConnections(state, level, pos);
        }
        return super.updateShape(state, dir, neighborState, level, pos, neighborPos);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide && !state.is(oldState.getBlock())) {
            RackClusterHelper.notifyClusterDirty(level, pos);
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            if (!level.isClientSide) {
                BlockEntity be = level.getBlockEntity(pos);
                if (be instanceof IRackInventoryDropper dropper) {
                    dropper.dropContents(level, pos);
                }
            }
            super.onRemove(state, level, pos, newState, movedByPiston);
            if (!level.isClientSide) {
                RackClusterHelper.notifyClusterDirty(level, pos);
            }
        } else {
            super.onRemove(state, level, pos, newState, movedByPiston);
        }
    }
}
