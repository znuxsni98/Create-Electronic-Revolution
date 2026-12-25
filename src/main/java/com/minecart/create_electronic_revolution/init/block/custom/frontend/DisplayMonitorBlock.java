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
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.EntityBlock;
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
 * 工业显示器方块（6向朝向）：
 * - 支持上/下/东/南/西/北 6 个朝向放置，同朝向共面相邻自动无缝合并为大屏（最大 4×4）。
 * - 参照机械动力「动力合成器」连接逻辑：手持机械动力扳手右键两块相邻显示器的共享边缘即可切换连接/断开。
 * - 需通入 FE 电力才可点亮；配置由计算机「显示屏配置」节点集中下发，命名牌右键可快速绑定频道。
 */
public class DisplayMonitorBlock extends DirectionalBlock implements EntityBlock {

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
        Direction dir = context.getNearestLookingDirection().getOpposite();
        if (context.getPlayer() != null && context.getPlayer().isShiftKeyDown()) {
            dir = context.getClickedFace();
        }
        return this.defaultBlockState().setValue(FACING, dir);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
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

        // 1. 仿动力合成器：仅机械动力扳手右键共享边/相邻面 -> 切换与对应邻块的连通状态
        if (AllItems.WRENCH.isIn(held)) {
            if (!level.isClientSide) {
                Direction neighborDir = detectCrafterSeamDirection(facing, pos, hit);
                if (neighborDir != null) {
                    Boolean nowConnected = monitor.toggleCrafterConnection(neighborDir, facing);
                    if (nowConnected != null) {
                        level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.6F, nowConnected ? 1.3F : 0.8F);
                        player.displayClientMessage(Component.literal(
                                nowConnected ? "已接通与相邻显示器的拼接" : "已断开与相邻显示器的拼接")
                                .withStyle(nowConnected ? ChatFormatting.GREEN : ChatFormatting.GOLD), true);
                    } else {
                        player.displayClientMessage(Component.literal("该方向没有同朝向的相邻显示器")
                                .withStyle(ChatFormatting.GRAY), true);
                    }
                } else {
                    player.displayClientMessage(Component.literal("请用扳手右键两块显示器之间的共享边缘以切换连接")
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

        // 3. 仅空手点击屏幕正面时显示状态，其余情况放行以允许在侧面/背面/顶底正常放置方块、线缆或连接器
        if (!held.isEmpty() || hit.getDirection() != facing) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            DisplayMonitorBlockEntity ctrl = monitor.resolveController();
            String pwr = ctrl.isPowered()
                    ? ("已通电 " + ctrl.getEnergyStored() + "/" + ctrl.getMaxEnergyStored() + " FE")
                    : ("未通电 (" + ctrl.getEnergyStored() + " FE)");
            player.displayClientMessage(Component.literal(
                    "显示器 [" + ctrl.getMonitorChannel() + "] " + ctrl.getSpanW() + "×" + ctrl.getSpanH()
                            + " | " + pwr + " | 扳手右键边缘切换连接")
                    .withStyle(ctrl.isPowered() ? ChatFormatting.AQUA : ChatFormatting.RED), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /**
     * 仿机械动力动力合成器：根据点击位置返回共面 4 方向中最靠近的相邻方块方向。
     */
    @Nullable
    public static Direction detectCrafterSeamDirection(Direction facing, BlockPos pos, BlockHitResult hit) {
        Direction rightDir = DisplayMonitorBlockEntity.getRightDir(facing);
        Direction leftDir = rightDir.getOpposite();
        Direction upDir = DisplayMonitorBlockEntity.getUpDir(facing);
        Direction downDir = upDir.getOpposite();

        Direction hitDir = hit.getDirection();
        if (hitDir == upDir || hitDir == downDir || hitDir == leftDir || hitDir == rightDir) {
            return hitDir;
        }

        Vec3 loc = hit.getLocation();
        double lx = loc.x - pos.getX() - 0.5;
        double ly = loc.y - pos.getY() - 0.5;
        double lz = loc.z - pos.getZ() - 0.5;

        double projRight = lx * rightDir.getStepX() + ly * rightDir.getStepY() + lz * rightDir.getStepZ();
        double projUp = lx * upDir.getStepX() + ly * upDir.getStepY() + lz * upDir.getStepZ();

        double absR = Math.abs(projRight);
        double absU = Math.abs(projUp);
        if (Math.max(absR, absU) < 0.16) {
            return null;
        }
        if (absR >= absU) {
            return projRight >= 0 ? rightDir : leftDir;
        } else {
            return projUp >= 0 ? upDir : downDir;
        }
    }
}
