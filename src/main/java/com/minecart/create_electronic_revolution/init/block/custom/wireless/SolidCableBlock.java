package com.minecart.create_electronic_revolution.init.block.custom.wireless;

import com.minecart.create_electronic_revolution.init.blockentity.rack.ControlTerminalBlockEntity;
import com.minecart.create_electronic_revolution.wireless.ICableEndpoint;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 实体数据线缆（参考 CC:Tweaked 有线线缆）：
 * 6 向自动连接集线器、连接面板、接线柱与同类实体线缆，可与节点悬空线缆无缝混用。
 */
public class SolidCableBlock extends Block {

    public static final BooleanProperty NORTH = BlockStateProperties.NORTH;
    public static final BooleanProperty SOUTH = BlockStateProperties.SOUTH;
    public static final BooleanProperty EAST = BlockStateProperties.EAST;
    public static final BooleanProperty WEST = BlockStateProperties.WEST;
    public static final BooleanProperty UP = BlockStateProperties.UP;
    public static final BooleanProperty DOWN = BlockStateProperties.DOWN;

    private static final VoxelShape CORE = Block.box(6, 6, 6, 10, 10, 10);
    private static final VoxelShape ARM_N = Block.box(6, 6, 0, 10, 10, 6);
    private static final VoxelShape ARM_S = Block.box(6, 6, 10, 10, 10, 16);
    private static final VoxelShape ARM_W = Block.box(0, 6, 6, 6, 10, 10);
    private static final VoxelShape ARM_E = Block.box(10, 6, 6, 16, 10, 10);
    private static final VoxelShape ARM_U = Block.box(6, 10, 6, 10, 16, 10);
    private static final VoxelShape ARM_D = Block.box(6, 0, 6, 10, 6, 10);

    public SolidCableBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(NORTH, false).setValue(SOUTH, false)
                .setValue(EAST, false).setValue(WEST, false)
                .setValue(UP, false).setValue(DOWN, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, SOUTH, EAST, WEST, UP, DOWN);
    }

    private boolean canConnect(BlockGetter level, BlockPos nbPos) {
        BlockState ns = level.getBlockState(nbPos);
        if (ns.getBlock() instanceof SolidCableBlock || ns.getBlock() instanceof CableHubBlock
                || ns.getBlock() instanceof NodeCablePostBlock || ns.getBlock() instanceof ConnectionPanelBlock) {
            return true;
        }
        var be = level.getBlockEntity(nbPos);
        return be instanceof ICableEndpoint || be instanceof ControlTerminalBlockEntity;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Level lvl = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        return defaultBlockState()
                .setValue(NORTH, canConnect(lvl, pos.north()))
                .setValue(SOUTH, canConnect(lvl, pos.south()))
                .setValue(EAST, canConnect(lvl, pos.east()))
                .setValue(WEST, canConnect(lvl, pos.west()))
                .setValue(UP, canConnect(lvl, pos.above()))
                .setValue(DOWN, canConnect(lvl, pos.below()));
    }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState neighborState,
                                  LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        BooleanProperty prop = switch (dir) {
            case NORTH -> NORTH;
            case SOUTH -> SOUTH;
            case EAST -> EAST;
            case WEST -> WEST;
            case UP -> UP;
            case DOWN -> DOWN;
        };
        return state.setValue(prop, canConnect(level, neighborPos));
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        VoxelShape shape = CORE;
        if (state.getValue(NORTH)) shape = Shapes.or(shape, ARM_N);
        if (state.getValue(SOUTH)) shape = Shapes.or(shape, ARM_S);
        if (state.getValue(WEST)) shape = Shapes.or(shape, ARM_W);
        if (state.getValue(EAST)) shape = Shapes.or(shape, ARM_E);
        if (state.getValue(UP)) shape = Shapes.or(shape, ARM_U);
        if (state.getValue(DOWN)) shape = Shapes.or(shape, ARM_D);
        return shape;
    }
}
