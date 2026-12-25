package com.minecart.create_electronic_revolution.init.block.custom.frontend;

import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.DirectionalStressometerBlockEntity;
import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * 单向应力表方块（[-<-]）：
 * <ul>
 *   <li>传动轴沿 {@code FACING} 轴线贯穿两侧（-），表体带方向箭头指向 {@code FACING}（<-）；</li>
 *   <li>仅统计箭头指向那一侧连通支路的应力消耗量（SU），并实时计算「箭头方向消耗 / 全网总消耗 × 100%」；</li>
 *   <li>支持工程师护目镜、红石比较器（按消耗占比 0~15 输出）与网络连接器直接读取。</li>
 * </ul>
 */
public class DirectionalStressometerBlock extends DirectionalKineticBlock implements IBE<DirectionalStressometerBlockEntity> {

    private static final VoxelShape SHAPE_X = Shapes.or(box(2, 2, 2, 14, 14, 14), box(0, 6, 6, 16, 10, 10));
    private static final VoxelShape SHAPE_Y = Shapes.or(box(2, 2, 2, 14, 14, 14), box(6, 0, 6, 10, 16, 10));
    private static final VoxelShape SHAPE_Z = Shapes.or(box(2, 2, 2, 14, 14, 14), box(6, 6, 0, 10, 10, 16));

    public DirectionalStressometerBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction preferred = getPreferredFacing(context);
        boolean sneak = context.getPlayer() != null && context.getPlayer().isShiftKeyDown();
        if (preferred != null && !sneak) {
            return this.defaultBlockState().setValue(FACING, preferred.getOpposite());
        }
        Direction look = context.getNearestLookingDirection();
        return this.defaultBlockState().setValue(FACING, sneak ? look.getOpposite() : look);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING).getAxis()) {
            case X -> SHAPE_X;
            case Y -> SHAPE_Y;
            case Z -> SHAPE_Z;
        };
    }

    @Override
    public Direction.Axis getRotationAxis(BlockState state) {
        return state.getValue(FACING).getAxis();
    }

    @Override
    public boolean hasShaftTowards(LevelReader world, BlockPos pos, BlockState state, Direction face) {
        return face.getAxis() == state.getValue(FACING).getAxis();
    }

    @Override
    public boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof DirectionalStressometerBlockEntity be) {
            float pct = be.getDirectionalSharePercent();
            return Math.max(0, Math.min(15, Math.round(pct * 15.0F / 100.0F)));
        }
        return 0;
    }

    @Override
    public Class<DirectionalStressometerBlockEntity> getBlockEntityClass() {
        return DirectionalStressometerBlockEntity.class;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DirectionalStressometerBlockEntity(pos, state);
    }

    @Override
    public BlockEntityType<? extends DirectionalStressometerBlockEntity> getBlockEntityType() {
        return ModBlockEntities.DIRECTIONAL_STRESSOMETER.get();
    }
}
