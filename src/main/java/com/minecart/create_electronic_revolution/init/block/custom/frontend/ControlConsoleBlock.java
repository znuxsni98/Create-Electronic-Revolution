package com.minecart.create_electronic_revolution.init.block.custom.frontend;

import com.minecart.create_electronic_revolution.gui.container.screen.ControlConsoleScreen;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.ControlConsoleBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import com.minecart.create_electronic_revolution.init.item.custom.NetworkConnectorItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
 * - 普通右键直接操作按钮/拉杆/开关/滑杆/旋钮/数字输入盘；潜行右键打开编辑界面。
 * - 支持蜜脾涂蜡锁定（不可修改布局），使用斧头右键可除蜡解锁。
 */
public class ControlConsoleBlock extends HorizontalDirectionalBlock implements EntityBlock {

    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 12, 16);

    public ControlConsoleBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    public boolean isVertical() {
        return false;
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
            ControlConsoleBlockEntity.rebuildMultiblockAround(level, pos, state.getValue(FACING), isVertical());
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!level.isClientSide && !state.is(newState.getBlock())) {
            Direction facing = state.getValue(FACING);
            boolean hasNeighbor = false;
            Direction[] dirs = isVertical()
                    ? new Direction[]{facing.getCounterClockWise(), facing.getClockWise(), Direction.UP, Direction.DOWN}
                    : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
            for (Direction d : dirs) {
                BlockState ns = level.getBlockState(pos.relative(d));
                if (ns.getBlock() instanceof ControlConsoleBlock cb
                        && cb.isVertical() == isVertical()
                        && ns.getValue(FACING) == facing) {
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
            ControlConsoleBlockEntity.rebuildMultiblockAround(level, pos, state.getValue(FACING), isVertical());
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
        ItemStack held = player.getItemInHand(hand);

        // 0. 机械动力扳手：按共享边断开/重连相邻控制台（仿动力合成器）
        if (held.is(com.simibubi.create.AllItems.WRENCH.get())) {
            Direction edgeDir = pickNearestSharedEdge(facing, isVertical(), pos, hit);
            if (edgeDir != null) {
                if (!level.isClientSide) {
                    ControlConsoleBlockEntity.toggleCrafterConnection(level, pos, edgeDir, player);
                }
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
        }

        // 1. 蜜脾涂蜡锁定
        if (held.is(Items.HONEYCOMB)) {
            if (!ctrl.isWaxed()) {
                if (!level.isClientSide) {
                    ctrl.setWaxed(true);
                    if (!player.isCreative()) {
                        held.shrink(1);
                    }
                    level.playSound(null, pos, SoundEvents.HONEYCOMB_WAX_ON, SoundSource.BLOCKS, 1.0F, 1.0F);
                    level.levelEvent(null, 3003, pos, 0);
                    player.displayClientMessage(Component.literal("控制台已涂蜡锁定（使用斧头可除蜡）")
                            .withStyle(ChatFormatting.GOLD), true);
                }
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
            return InteractionResult.PASS;
        }

        // 2. 斧头除蜡解锁
        if (held.getItem() instanceof AxeItem && ctrl.isWaxed()) {
            if (!level.isClientSide) {
                ctrl.setWaxed(false);
                if (!player.isCreative()) {
                    held.hurtAndBreak(1, player, p -> p.broadcastBreakEvent(hand));
                }
                level.playSound(null, pos, SoundEvents.AXE_WAX_OFF, SoundSource.BLOCKS, 1.0F, 1.0F);
                level.levelEvent(null, 3004, pos, 0);
                player.displayClientMessage(Component.literal("已清除控制台涂蜡，潜行右键可重新编辑")
                        .withStyle(ChatFormatting.GREEN), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        // 2.5 持有网络连接器物品右键：交由物品本身绑定控制台到目标主机
        if (held.getItem() instanceof NetworkConnectorItem) {
            return InteractionResult.PASS;
        }

        // 3. 潜行右键：若手持方块则放行以支持潜行放置方块；否则打开编辑器（涂蜡后禁止修改）
        if (player.isShiftKeyDown()) {
            if (held.getItem() instanceof BlockItem) {
                return InteractionResult.PASS;
            }
            if (ctrl.isWaxed()) {
                if (!level.isClientSide) {
                    player.displayClientMessage(Component.literal("控制台已涂蜡锁定，请先使用斧头除蜡")
                            .withStyle(ChatFormatting.RED), true);
                }
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
            if (level.isClientSide) {
                Direction openFacing = ctrl.getBlockState().hasProperty(FACING) ? ctrl.getBlockState().getValue(FACING) : facing;
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ControlConsoleScreen.open(ctrl, openFacing));
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        // 4. 非潜行右键：操作面板上的 3D 控件（按钮/拉杆/开关/滑杆/旋钮/数字输入盘）
        double[] gridPos = isVertical()
                ? VerticalControlConsoleBlock.hitToVerticalGrid(facing, ctrl.getBlockPos(), ctrl.getSpanD(), hit)
                : hitToGrid(facing, ctrl.getBlockPos(), hit);
        if (gridPos != null) {
            ControlConsoleBlockEntity.ConsoleWidget hitWidget = ctrl.findWidgetAt(gridPos[0], gridPos[1]);
            if (hitWidget != null) {
                boolean isInteractive = hitWidget.type == ControlConsoleBlockEntity.TYPE_BUTTON
                        || hitWidget.type == ControlConsoleBlockEntity.TYPE_LEVER
                        || hitWidget.type == ControlConsoleBlockEntity.TYPE_SWITCH
                        || hitWidget.type == ControlConsoleBlockEntity.TYPE_SLIDER
                        || hitWidget.type == ControlConsoleBlockEntity.TYPE_DIAL
                        || hitWidget.type == ControlConsoleBlockEntity.TYPE_KEYPAD;
                if (isInteractive) {
                    if (!level.isClientSide) {
                        ctrl.interactAtGrid(gridPos[0], gridPos[1], player, false);
                    }
                    return InteractionResult.sidedSuccess(level.isClientSide);
                }
            }
        }

        // 未命中交互控件且手持物品/方块时，交还给方块放置或物品交互逻辑
        if (!held.isEmpty()) {
            return InteractionResult.PASS;
        }

        if (!level.isClientSide) {
            player.displayClientMessage(Component.literal(ctrl.isWaxed()
                    ? "控制台已涂蜡锁定（斧头右键除蜡）"
                    : "潜行 + 右键打开控制台编辑界面").withStyle(ChatFormatting.GRAY), true);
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

    @Nullable
    private static Direction pickNearestSharedEdge(Direction facing, boolean vertical, BlockPos pos, BlockHitResult hit) {
        Vec3 loc = hit.getLocation();
        double lx = loc.x - pos.getX() - 0.5;
        double ly = loc.y - pos.getY() - 0.5;
        double lz = loc.z - pos.getZ() - 0.5;
        Direction right = ControlConsoleBlockEntity.rightDirection(facing);
        if (vertical) {
            double u = lx * right.getStepX() + lz * right.getStepZ();
            double v = ly;
            if (Math.abs(u) >= Math.abs(v)) {
                return u >= 0 ? right : right.getOpposite();
            }
            return v >= 0 ? Direction.UP : Direction.DOWN;
        } else {
            if (Math.abs(lx) >= Math.abs(lz)) {
                return lx >= 0 ? Direction.EAST : Direction.WEST;
            }
            return lz >= 0 ? Direction.SOUTH : Direction.NORTH;
        }
    }

    @net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid = com.minecart.create_electronic_revolution.CreateElectronicRevolution.MOD_ID)
    public static class ConsoleInteractFix {
        @net.minecraftforge.eventbus.api.SubscribeEvent
        public static void onSneakRightClick(net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) {
            if (!event.getEntity().isShiftKeyDown()) return;
            if (event.getHand() != InteractionHand.MAIN_HAND) return;
            BlockState st = event.getLevel().getBlockState(event.getPos());
            if (st.getBlock() instanceof ControlConsoleBlock) {
                if (event.getItemStack().getItem() instanceof BlockItem) {
                    return;
                }
                event.setUseBlock(net.minecraftforge.eventbus.api.Event.Result.ALLOW);
            }
        }
    }
}
