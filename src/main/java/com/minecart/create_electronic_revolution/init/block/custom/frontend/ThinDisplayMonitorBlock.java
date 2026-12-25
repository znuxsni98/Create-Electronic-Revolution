package com.minecart.create_electronic_revolution.init.block.custom.frontend;

import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.DisplayMonitorBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.ThinDisplayMonitorBlockEntity;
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
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * 独立薄屏幕方块：
 * - 代码交互、频道绑定、FE 供电、同厚度相邻拼接均与普通显示器一致。
 * - 初始厚度 2px（层数 1），手持同款薄屏幕右键可像伪装板一样逐级加厚（2/4/6/8/12/16px，共 6 级）。
 * - 蜜脾右键涂蜡锁定厚度与拼接状态，斧头右键除蜡。
 * - 破坏时按叠加层数返还额外薄屏幕。
 */
public class ThinDisplayMonitorBlock extends DisplayMonitorBlock {

    public static final int[] THICKNESS_PX = {2, 4, 6, 8, 12, 16};
    public static final IntegerProperty THICKNESS = IntegerProperty.create("thickness", 1, 6);
    public static final BooleanProperty WAXED = BooleanProperty.create("waxed");

    public ThinDisplayMonitorBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(THICKNESS, 1)
                .setValue(WAXED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(THICKNESS, WAXED);
    }

    public static int getThicknessPixels(BlockState state) {
        if (!state.hasProperty(THICKNESS)) return 2;
        int lvl = Math.max(1, Math.min(THICKNESS_PX.length, state.getValue(THICKNESS)));
        return THICKNESS_PX[lvl - 1];
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        int px = getThicknessPixels(state);
        Direction facing = state.getValue(FACING);
        // 屏幕朝向 facing，背板贴合 facing.getOpposite() 一侧
        return switch (facing) {
            case NORTH -> Block.box(0, 0, 16 - px, 16, 16, 16);
            case SOUTH -> Block.box(0, 0, 0, 16, 16, px);
            case WEST -> Block.box(16 - px, 0, 0, 16, 16, 16);
            case EAST -> Block.box(0, 0, 0, px, 16, 16);
            case UP -> Block.box(0, 0, 0, 16, px, 16);
            case DOWN -> Block.box(0, 16 - px, 0, 16, 16, 16);
        };
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ThinDisplayMonitorBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) return null;
        return type == ModBlockEntities.THIN_DISPLAY_MONITOR.get()
                ? (lvl, pos, st, be) -> ((DisplayMonitorBlockEntity) be).serverTick(lvl, pos, st)
                : null;
    }

    @Override
    public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state,
                              @Nullable BlockEntity blockEntity, ItemStack tool) {
        super.playerDestroy(level, player, pos, state, blockEntity, tool);
        if (!level.isClientSide && !player.isCreative()) {
            int extra = state.getValue(THICKNESS) - 1;
            if (extra > 0) {
                popResource(level, pos, new ItemStack(this, extra));
            }
        }
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        ItemStack held = player.getItemInHand(hand);
        boolean waxed = state.getValue(WAXED);

        // 1. 蜜脾涂蜡
        if (held.is(Items.HONEYCOMB)) {
            if (!level.isClientSide) {
                if (waxed) {
                    player.displayClientMessage(Component.literal("薄屏幕已涂蜡固定")
                            .withStyle(ChatFormatting.YELLOW), true);
                } else {
                    level.setBlock(pos, state.setValue(WAXED, true), 3);
                    if (!player.isCreative()) held.shrink(1);
                    level.playSound(null, pos, SoundEvents.HONEYCOMB_WAX_ON, SoundSource.BLOCKS, 0.8F, 1.0F);
                    level.levelEvent(null, 3003, pos, 0);
                    player.displayClientMessage(Component.literal("已为薄屏幕涂蜡固定（斧头可除蜡）")
                            .withStyle(ChatFormatting.GOLD), true);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        // 2. 斧头除蜡
        if (held.getItem() instanceof AxeItem && waxed) {
            if (!level.isClientSide) {
                level.setBlock(pos, state.setValue(WAXED, false), 3);
                level.playSound(null, pos, SoundEvents.AXE_WAX_OFF, SoundSource.BLOCKS, 0.8F, 1.0F);
                level.levelEvent(null, 3004, pos, 0);
                player.displayClientMessage(Component.literal("已为薄屏幕除蜡，可继续加厚或调整拼接")
                        .withStyle(ChatFormatting.GREEN), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        // 3. 仅手持同款薄屏幕右键屏幕正面时加厚，点击侧面则正常放置相邻薄屏幕
        if (held.is(this.asItem()) && hit.getDirection() == state.getValue(FACING)) {
            if (!level.isClientSide) {
                if (waxed) {
                    player.displayClientMessage(Component.literal("薄屏幕已涂蜡固定，请先用斧头除蜡")
                            .withStyle(ChatFormatting.GOLD), true);
                } else {
                    int cur = state.getValue(THICKNESS);
                    if (cur < THICKNESS_PX.length) {
                        int next = cur + 1;
                        level.setBlock(pos, state.setValue(THICKNESS, next), 3);
                        if (!player.isCreative()) held.shrink(1);
                        DisplayMonitorBlockEntity.rebuildMultiblockAround(level, pos, state.getValue(FACING));
                        level.playSound(null, pos, SoundEvents.METAL_PLACE, SoundSource.BLOCKS, 0.7F, 1.0F + next * 0.08F);
                        player.displayClientMessage(Component.literal("薄屏幕厚度已增至 " + THICKNESS_PX[next - 1] + "px")
                                .withStyle(ChatFormatting.AQUA), true);
                    } else {
                        player.displayClientMessage(Component.literal("已达到最大厚度 16px")
                                .withStyle(ChatFormatting.GRAY), true);
                    }
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        // 4. 涂蜡后禁止扳手修改拼接
        if (AllItems.WRENCH.isIn(held) && waxed) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.literal("薄屏幕已涂蜡固定，请先用斧头除蜡")
                        .withStyle(ChatFormatting.GOLD), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        return super.use(state, level, pos, player, hand, hit);
    }
}
