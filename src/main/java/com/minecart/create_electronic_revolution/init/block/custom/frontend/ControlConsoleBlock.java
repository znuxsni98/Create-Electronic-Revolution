package com.minecart.create_electronic_revolution.init.block.custom.frontend;

import com.minecart.create_electronic_revolution.gui.container.screen.ControlConsoleScreen;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.ControlConsoleBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import org.jetbrains.annotations.Nullable;

/**
 * 模块化自定义控制台方块：
 * - 同朝向相邻放置时自动无缝连接合并为大尺寸矩形控制台（每格 32×32 网格）。
 * - 世界中直接点击按钮/拉杆/开关/滑杆/旋钮操作，潜行右键或点空白区域进入俯视编辑器。
 */
public class ControlConsoleBlock extends HorizontalDirectionalBlock implements EntityBlock {

    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 12, 16);

    public ControlConsoleBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide && !state.is(oldState.getBlock())) {
            ControlConsoleBlockEntity.rebuildMultiblockAround(level, pos, state.getValue(FACING));
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!level.isClientSide && !state.is(newState.getBlock())) {
            Direction facing = state.getValue(FACING);
            boolean hasNeighbor = false;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockState ns = level.getBlockState(pos.relative(d));
                if (ns.getBlock() instanceof ControlConsoleBlock && ns.getValue(FACING) == facing) {
                    hasNeighbor = true;
                    break;
                }
            }
            if (!hasNeighbor && level.getBlockEntity(pos) instanceof ControlConsoleBlockEntity be && be.isController()) {
                be.dropAllWidgetItems(level, pos);
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
        if (!level.isClientSide && !state.is(newState.getBlock())) {
            ControlConsoleBlockEntity.rebuildMultiblockAround(level, pos, state.getValue(FACING));
        }
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ControlConsoleBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) {
            return null;
        }
        return type == ModBlockEntities.CONTROL_CONSOLE.get()
                ? (lvl, pos, st, be) -> ((ControlConsoleBlockEntity) be).serverTick(lvl, pos, st)
                : null;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (!(level.getBlockEntity(pos) instanceof ControlConsoleBlockEntity be)) {
            return InteractionResult.PASS;
        }
        ControlConsoleBlockEntity ctrl = be.resolveController();
        Direction facing = state.getValue(FACING);

        double[] gridPos = hitToGrid(facing, ctrl.getBlockPos(), hit);
        if (gridPos != null) {
            ControlConsoleBlockEntity.ConsoleWidget hitWidget = ctrl.findWidgetAt(gridPos[0], gridPos[1]);
            if (hitWidget != null) {
                boolean isInteractive = hitWidget.type == ControlConsoleBlockEntity.TYPE_BUTTON
                        || hitWidget.type == ControlConsoleBlockEntity.TYPE_LEVER
                        || hitWidget.type == ControlConsoleBlockEntity.TYPE_SWITCH
                        || hitWidget.type == ControlConsoleBlockEntity.TYPE_SLIDER
                        || hitWidget.type == ControlConsoleBlockEntity.TYPE_DIAL;
                if (isInteractive && (!player.isShiftKeyDown() || hitWidget.type == ControlConsoleBlockEntity.TYPE_DIAL)) {
                    if (!level.isClientSide) {
                        ctrl.interactAtGrid(gridPos[0], gridPos[1], player, player.isShiftKeyDown());
                    }
                    return InteractionResult.sidedSuccess(level.isClientSide);
                }
            }
        }

        // 潜行右键或点击空白处 -> 俯视打开 32×32 自定义控制台面板编辑器
        if (level.isClientSide) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ControlConsoleScreen.open(ctrl, facing));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /**
     * 将顶面点击坐标转换为合并控制器的 (gx, gy) 32×32 精细网格坐标。
     */
    @Nullable
    public static double[] hitToGrid(Direction facing, BlockPos ctrlPos, BlockHitResult hit) {
        if (hit.getDirection() != Direction.UP) {
            return null;
        }
        Vec3 loc = hit.getLocation();
        double dx = loc.x - ctrlPos.getX();
        double dz = loc.z - ctrlPos.getZ();
        double u;
        double v;
        switch (facing) {
            case NORTH -> {
                u = 1.0 - dx;
                v = 1.0 - dz;
            }
            case SOUTH -> {
                u = dx;
                v = dz;
            }
            case EAST -> {
                u = 1.0 - dz;
                v = dx;
            }
            case WEST -> {
                u = dz;
                v = 1.0 - dx;
            }
            default -> {
                u = dx;
                v = dz;
            }
        }
        return new double[]{u * ControlConsoleBlockEntity.GRID_PER_BLOCK, v * ControlConsoleBlockEntity.GRID_PER_BLOCK};
    }
}
