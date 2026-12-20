package com.minecart.create_electronic_revolution.init.block.custom.frontend;

import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.DisplayMonitorBlockEntity;
import com.simibubi.create.AllItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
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
import org.jetbrains.annotations.Nullable;

/**
 * 工业显示器方块：
 * - 由渲染器统一绘制全六面无缝外壳与合并大屏（最大 4×4）。
 * - 需通入 FE 电力才可点亮；支持用机械动力扳手（或潜行右键边缘）仿动力合成器切换与相邻屏幕的连接/断开。
 * - 配置界面已移入计算机「显示/音频 -> 显示屏配置」节点，使用命名牌右键可快速修改该屏幕监听的频道名。
 */
public class DisplayMonitorBlock extends HorizontalDirectionalBlock implements EntityBlock {

    public DisplayMonitorBlock(Properties properties) {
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
        // 由控制器渲染器一次性绘制 W×H 全六面无缝外壳与发光屏幕，彻底消除六面拼接缝隙
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide && !state.is(oldState.getBlock())) {
            DisplayMonitorBlockEntity.rebuildMultiblockAround(level, pos, state.getValue(FACING));
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        super.onRemove(state, level, pos, newState, movedByPiston);
        if (!level.isClientSide && !state.is(newState.getBlock())) {
            DisplayMonitorBlockEntity.rebuildMultiblockAround(level, pos, state.getValue(FACING));
        }
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DisplayMonitorBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) {
            return null;
        }
        return type == ModBlockEntities.DISPLAY_MONITOR.get()
                ? (lvl, pos, st, be) -> ((DisplayMonitorBlockEntity) be).serverTick(lvl, pos, st)
                : null;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (!(level.getBlockEntity(pos) instanceof DisplayMonitorBlockEntity monitor)) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        Direction facing = state.getValue(FACING);

        // 1. 机械动力扳手（或潜行空手）右键边缘 -> 仿动力合成器切换与相邻屏幕的连接/断开
        boolean isWrench = AllItems.WRENCH.isIn(held);
        if (isWrench || (player.isShiftKeyDown() && held.isEmpty())) {
            if (!level.isClientSide) {
                int edgeBit = detectClickedEdge(facing, pos, hit);
                if (edgeBit != 0) {
                    boolean nowConnected = monitor.toggleEdgeConnection(edgeBit, facing);
                    level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.65F, nowConnected ? 1.25F : 0.85F);
                    player.displayClientMessage(Component.literal(
                            nowConnected ? "已连接该侧工业显示器" : "已断开该侧工业显示器连接")
                            .withStyle(nowConnected ? ChatFormatting.GREEN : ChatFormatting.GOLD), true);
                } else {
                    player.displayClientMessage(Component.literal("请用扳手右键屏幕边缘（上/下/左/右）以切换相邻连接")
                            .withStyle(ChatFormatting.YELLOW), true);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        // 2. 命名牌右键 -> 绑定屏幕监听频道名
        if (held.is(Items.NAME_TAG) && held.hasCustomHoverName()) {
            if (!level.isClientSide) {
                String ch = held.getHoverName().getString().trim();
                monitor.setMonitorChannel(ch);
                level.playSound(null, pos, SoundEvents.UI_BUTTON_CLICK.get(), SoundSource.BLOCKS, 0.7F, 1.2F);
                player.displayClientMessage(Component.literal("已将此显示器绑定至频道: " + ch)
                        .withStyle(ChatFormatting.AQUA), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        // 3. 普通右键 -> 显示状态（配置已移入计算机「显示屏配置」节点）
        if (!level.isClientSide) {
            DisplayMonitorBlockEntity ctrl = monitor.resolveController();
            String pwr = ctrl.isPowered()
                    ? ("已通电 " + ctrl.getEnergyStored() + "/" + ctrl.getMaxEnergyStored() + " FE")
                    : ("未通电 (" + ctrl.getEnergyStored() + " FE)");
            player.displayClientMessage(Component.literal(
                    "显示器 [" + ctrl.getMonitorChannel() + "] " + ctrl.getSpanW() + "×" + ctrl.getSpanH()
                            + " | " + pwr + " | 请在计算机「显示屏配置」节点中编辑")
                    .withStyle(ctrl.isPowered() ? ChatFormatting.AQUA : ChatFormatting.RED), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /**
     * 判断玩家点击位置偏向屏幕的哪一条边（上/下/左/右），仿机械动力动力合成器的边缘连接切换体验。
     */
    private static int detectClickedEdge(Direction facing, BlockPos pos, BlockHitResult hit) {
        Direction hitDir = hit.getDirection();
        Direction rightDir = facing.getCounterClockWise();
        if (hitDir == Direction.UP) return DisplayMonitorBlockEntity.EDGE_UP;
        if (hitDir == Direction.DOWN) return DisplayMonitorBlockEntity.EDGE_DOWN;
        if (hitDir == rightDir) return DisplayMonitorBlockEntity.EDGE_RIGHT;
        if (hitDir == rightDir.getOpposite()) return DisplayMonitorBlockEntity.EDGE_LEFT;

        // 点在正面或背面时，按点击坐标距离四边的远近决定方向
        Vec3 loc = hit.getLocation();
        double lx = loc.x - pos.getX();
        double ly = loc.y - pos.getY();
        double lz = loc.z - pos.getZ();
        double u = switch (facing) {
            case SOUTH -> lx;
            case NORTH -> 1.0 - lx;
            case EAST -> 1.0 - lz;
            case WEST -> lz;
            default -> lx;
        };
        double v = ly;
        double dLeft = u;
        double dRight = 1.0 - u;
        double dDown = v;
        double dUp = 1.0 - v;
        double minD = Math.min(Math.min(dLeft, dRight), Math.min(dDown, dUp));
        if (minD > 0.34) return 0; // 点在正中心区域
        if (minD == dUp) return DisplayMonitorBlockEntity.EDGE_UP;
        if (minD == dDown) return DisplayMonitorBlockEntity.EDGE_DOWN;
        if (minD == dRight) return DisplayMonitorBlockEntity.EDGE_RIGHT;
        return DisplayMonitorBlockEntity.EDGE_LEFT;
    }
}
