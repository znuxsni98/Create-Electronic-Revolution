package com.minecart.create_electronic_revolution.init.block.custom.frontend;

import com.minecart.create_electronic_revolution.gui.container.screen.WarningBeaconScreen;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.WarningBeaconBlockEntity;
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
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import org.jetbrains.annotations.Nullable;

/**
 * 旋转警报灯方块（预制设施警报）：
 * 参考 FIB-mod 阶梯方形工业警报灯比例并融入机械动力黄铜/铁框细节，
 * 支持地面、天花板与四面墙壁 6 方向贴附安装，激活时旋转扫光、发光并播放设施警报声。
 */
public class WarningBeaconBlock extends Block implements EntityBlock {

    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");

    private static final VoxelShape SHAPE_UP = box(4, 0, 4, 12, 10.5, 12);
    private static final VoxelShape SHAPE_DOWN = box(4, 5.5, 4, 12, 16, 12);
    private static final VoxelShape SHAPE_NORTH = box(4, 4, 5.5, 12, 12, 16);
    private static final VoxelShape SHAPE_SOUTH = box(4, 4, 0, 12, 12, 10.5);
    private static final VoxelShape SHAPE_WEST = box(5.5, 4, 4, 16, 12, 12);
    private static final VoxelShape SHAPE_EAST = box(0, 4, 4, 10.5, 12, 12);

    public WarningBeaconBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
                .setValue(FACING, Direction.UP)
                .setValue(ACTIVE, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, ACTIVE);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getClickedFace());
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case DOWN -> SHAPE_DOWN;
            case NORTH -> SHAPE_NORTH;
            case SOUTH -> SHAPE_SOUTH;
            case WEST -> SHAPE_WEST;
            case EAST -> SHAPE_EAST;
            default -> SHAPE_UP;
        };
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WarningBeaconBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != ModBlockEntities.WARNING_BEACON.get()) return null;
        return level.isClientSide
                ? (lvl, pos, st, be) -> WarningBeaconBlockEntity.clientTick(lvl, pos, st, (WarningBeaconBlockEntity) be)
                : (lvl, pos, st, be) -> WarningBeaconBlockEntity.serverTick(lvl, pos, st, (WarningBeaconBlockEntity) be);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (hand == InteractionHand.MAIN_HAND) {
            if (level.isClientSide) {
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> WarningBeaconScreen.open(pos));
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }
}
