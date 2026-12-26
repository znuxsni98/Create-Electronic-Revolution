package com.minecart.create_electronic_revolution.init.block.custom.rack;

import com.minecart.create_electronic_revolution.init.block.custom.base.AbstractRackBlock;
import com.minecart.create_electronic_revolution.init.block.custom.wireless.RadioHubBlock;
import com.minecart.create_electronic_revolution.init.blockentity.rack.ControlTerminalBlockEntity;
import com.minecart.create_electronic_revolution.init.item.custom.NetworkConnectorItem;

import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import java.util.List;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.network.NetworkHooks;
import org.jetbrains.annotations.Nullable;

/**
 * 控制终端方块：
 * - 右键打开机械动力蓝图风格的可视化节点图编辑器；
 * - 潜行空手右键快速开关机（无需打开界面）；
 * - 手持网络连接器时直接透传以绑定主机；手持机柜方块点击非正面时透传以顺畅拼装大型机；
 * - 支持节点图直接输出红石信号（0~15），并支持红石上升沿开机与比较器状态输出。
 */
public class ControlTerminalBlock extends AbstractRackBlock {

    public ControlTerminalBlock(Properties properties) {
        super(properties);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ControlTerminalBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) {
            return null;
        }
        return type == ModBlockEntities.CONTROL_TERMINAL.get()
                ? (lvl, pos, st, be) -> ((ControlTerminalBlockEntity) be).serverTick(lvl, pos, st)
                : null;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        ItemStack held = player.getItemInHand(hand);
        if (held.getItem() instanceof NetworkConnectorItem) {
            return InteractionResult.PASS;
        }
        // 手持机柜/电波中枢方块点击非正面时，直接放行以便无缝搭建多方块大型机
        Block heldBlock = Block.byItem(held.getItem());
        if ((heldBlock instanceof AbstractRackBlock || heldBlock instanceof RadioHubBlock)
                && hit.getDirection() != state.getValue(FACING)) {
            return InteractionResult.PASS;
        }

        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof ControlTerminalBlockEntity terminal) {
            ControlTerminalBlockEntity primary = terminal.resolvePrimaryTerminal();
            primary.forceRescanNow();

            // 潜行空手右键：世界中直接切换开机/关机
            if (player.isShiftKeyDown() && held.isEmpty()) {
                if (primary.getComputerState().isActive()) {
                    primary.requestShutdown();
                    level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.8F, 0.7F);
                } else {
                    primary.requestBoot();
                    level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.8F, 1.2F);
                }
                player.displayClientMessage(Component.translatable("gui.create_electronic_revolution.label.state")
                        .append(": ")
                        .append(Component.translatable(primary.getComputerState().getTranslationKey())), true);
                return InteractionResult.SUCCESS;
            }

            NetworkHooks.openScreen(serverPlayer, primary, buf -> {
                buf.writeBlockPos(primary.getBlockPos());
                primary.writeSyncData(buf);
            });
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock,
                                BlockPos neighborPos, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ControlTerminalBlockEntity terminal) {
            boolean powered = level.hasNeighborSignal(pos);
            terminal.onRedstoneSignalChanged(powered);
        }
    }

    @Override
    public boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        if (level.getBlockEntity(pos) instanceof ControlTerminalBlockEntity terminal) {
            return terminal.getRedstoneOutputSignal();
        }
        return 0;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        CompoundTag beTag = BlockItem.getBlockEntityData(stack);
        if (beTag != null && beTag.contains("NodeGraph", CompoundTag.TAG_COMPOUND)) {
            CompoundTag graphTag = beTag.getCompound("NodeGraph");
            int nodeCount = graphTag.getList("Nodes", CompoundTag.TAG_COMPOUND).size();
            int fileCount = graphTag.getList("Files", CompoundTag.TAG_COMPOUND).size();
            if (nodeCount > 0 || fileCount > 0) {
                tooltip.add(Component.literal("已保存程序: " + Math.max(1, fileCount) + " 个文件 / " + nodeCount + " 个节点")
                        .withStyle(ChatFormatting.AQUA));
            }
        }
    }

    @Override
    public boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof ControlTerminalBlockEntity terminal) {
            // 只读查询：绝不能在这里触发拓扑重扫/发包，否则会在方块更新传播中递归重入。
            return terminal.getComparatorSignal();
        }
        return 0;
    }
}
