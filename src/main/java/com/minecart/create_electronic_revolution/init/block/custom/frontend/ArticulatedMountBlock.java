package com.minecart.create_electronic_revolution.init.block.custom.frontend;

import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.ArticulatedMountBlockEntity;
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
import net.minecraft.world.level.BlockGetter;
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
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import org.jetbrains.annotations.Nullable;

/**
 * 万向控制台 / 万向屏幕方块（6向底盘安装）：
 * - 潜行右键（或机械动力扳手右键）打开万向支架设置界面（修改连杆长度、增删连杆、调整末端面板长宽与画面拆分、管理预制动作）。
 * - 命名牌右键快速绑定内容频道；普通右键控制台模式可切换信号输出。
 */
public class ArticulatedMountBlock extends DirectionalBlock implements EntityBlock {

    private final boolean display;

    public ArticulatedMountBlock(Properties properties, boolean display) {
        super(properties);
        this.display = display;
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.UP));
    }

    public boolean isDisplay() {
        return display;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return this.defaultBlockState().setValue(FACING, ctx.getClickedFace());
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return switch (state.getValue(FACING)) {
            case UP -> Block.box(2, 0, 2, 14, 5, 14);
            case DOWN -> Block.box(2, 11, 2, 14, 16, 14);
            case NORTH -> Block.box(2, 2, 11, 14, 14, 16);
            case SOUTH -> Block.box(2, 2, 0, 14, 14, 5);
            case WEST -> Block.box(11, 2, 2, 16, 14, 14);
            case EAST -> Block.box(0, 2, 2, 5, 14, 14);
        };
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ArticulatedMountBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != ModBlockEntities.ARTICULATED_MOUNT.get()) return null;
        if (level.isClientSide) {
            return (lvl, p, st, be) -> ((ArticulatedMountBlockEntity) be).clientTick();
        }
        return (lvl, p, st, be) -> ((ArticulatedMountBlockEntity) be).serverTick(lvl, p, st);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (!(level.getBlockEntity(pos) instanceof ArticulatedMountBlockEntity be)) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);

        // 1. 命名牌绑定内容频道
        if (held.is(Items.NAME_TAG) && held.hasCustomHoverName()) {
            if (!level.isClientSide) {
                String ch = held.getHoverName().getString().trim();
                be.setContentChannel(ch);
                level.playSound(null, pos, SoundEvents.UI_BUTTON_CLICK.get(), SoundSource.BLOCKS, 0.7F, 1.2F);
                player.displayClientMessage(Component.literal("已绑定频道: " + ch)
                        .withStyle(ChatFormatting.AQUA), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        // 2. 潜行右键或扳手右键 -> 打开万向支架设置界面
        if (player.isShiftKeyDown() || AllItems.WRENCH.isIn(held)) {
            if (level.isClientSide) {
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                        com.minecart.create_electronic_revolution.gui.container.screen.ArticulatedMountScreen.open(be));
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        // 3. 普通右键
        if (!level.isClientSide) {
            if (!display) {
                boolean on = be.toggleConsoleOutput();
                level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.7F, on ? 1.3F : 0.85F);
                player.displayClientMessage(Component.literal(
                        "万向控制台 [" + be.getContentChannel() + "] 输出: " + (on ? "ON (1)" : "OFF (0)") + " | 潜行右键配置支架")
                        .withStyle(on ? ChatFormatting.GREEN : ChatFormatting.GRAY), true);
            } else {
                player.displayClientMessage(Component.literal(
                        "万向屏幕 [" + be.getContentChannel() + "] 动作频道:" + be.getMountChannel()
                                + " 拆分:" + be.getSplitCols() + "×" + be.getSplitRows() + "#" + (be.getSplitIndex() + 1)
                                + " | 潜行右键配置")
                        .withStyle(ChatFormatting.AQUA), true);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
