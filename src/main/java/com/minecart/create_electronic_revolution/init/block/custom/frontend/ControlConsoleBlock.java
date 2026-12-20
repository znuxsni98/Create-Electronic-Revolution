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
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import org.jetbrains.annotations.Nullable;

/**
 * 模块化自定义控制台方块（类 AFN 控制台）：
 * 顶面提供 4×3 共 12 个自定义面板槽位，玩家可自由摆放按钮、拉杆开关、旋钮、指示灯与微型显示屏，
 * 直接在 3D 世界中点击操作，或潜行右键 / 点击空槽打开面板编辑器。
 */
public class ControlConsoleBlock extends HorizontalDirectionalBlock implements EntityBlock {

    private static final VoxelShape SHAPE = Shapes.or(
            Block.box(1, 0, 1, 15, 10, 15),
            Block.box(0, 10, 0, 16, 13, 16)
    );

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
        if (!(level.getBlockEntity(pos) instanceof ControlConsoleBlockEntity console)) {
            return InteractionResult.PASS;
        }

        int slot = getHitSlot(state.getValue(FACING), pos, hit);

        // 点击有效交互控件（按钮 / 拉杆 / 旋钮）时直接世界中触发；旋钮支持潜行减小步进
        if (slot >= 0) {
            ControlConsoleBlockEntity.ConsoleWidget w = console.getWidget(slot);
            boolean isInteractive = w.type == ControlConsoleBlockEntity.TYPE_BUTTON
                    || w.type == ControlConsoleBlockEntity.TYPE_LEVER
                    || w.type == ControlConsoleBlockEntity.TYPE_DIAL;
            if (isInteractive && (!player.isShiftKeyDown() || w.type == ControlConsoleBlockEntity.TYPE_DIAL)) {
                if (!level.isClientSide) {
                    console.interactSlot(slot, player, player.isShiftKeyDown());
                }
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
        }

        // 潜行右键或点击空槽/边缘/非交互控件 -> 打开自定义控制台面板编辑器
        if (level.isClientSide) {
            int initialSlot = slot >= 0 ? slot : 0;
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ControlConsoleScreen.open(console, initialSlot));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /**
     * 将顶面点击坐标映射到面向玩家的 4 列 × 3 行槽位索引（0..11，左上为 0，右下为 11）。
     */
    public static int getHitSlot(Direction facing, BlockPos pos, BlockHitResult hit) {
        if (hit.getDirection() != Direction.UP) {
            return -1;
        }
        Vec3 loc = hit.getLocation();
        double lx = loc.x - pos.getX(); // 0..1
        double lz = loc.z - pos.getZ(); // 0..1
        // 转换到玩家面对控制面板时的本地 UV（u: 左->右 0..1, v: 远/上->近/下 0..1）
        double u;
        double v;
        switch (facing) {
            case NORTH -> { // 玩家站在北侧面向南看：左=+X, 右=-X, 远=+Z, 近=-Z
                u = 1.0 - lx;
                v = 1.0 - lz;
            }
            case SOUTH -> { // 玩家站在南侧面向北看：左=-X, 右=+X, 远=-Z, 近=+Z
                u = lx;
                v = lz;
            }
            case EAST -> { // 玩家站在东侧面向西看：左=+Z, 右=-Z, 远=-X, 近=+X
                u = 1.0 - lz;
                v = lx;
            }
            case WEST -> { // 玩家站在西侧面向东看：左=-Z, 右=+Z, 远=+X, 近=-X
                u = lz;
                v = 1.0 - lx;
            }
            default -> {
                u = lx;
                v = lz;
            }
        }
        // 面板有效区域在边框内 [1/16, 15/16]
        double margin = 1.0 / 16.0;
        if (u < margin || u > 1.0 - margin || v < margin || v > 1.0 - margin) {
            return -1;
        }
        double nu = (u - margin) / (1.0 - 2.0 * margin);
        double nv = (v - margin) / (1.0 - 2.0 * margin);
        int col = Math.max(0, Math.min(ControlConsoleBlockEntity.COLS - 1, (int) (nu * ControlConsoleBlockEntity.COLS)));
        int row = Math.max(0, Math.min(ControlConsoleBlockEntity.ROWS - 1, (int) (nv * ControlConsoleBlockEntity.ROWS)));
        return row * ControlConsoleBlockEntity.COLS + col;
    }
}
