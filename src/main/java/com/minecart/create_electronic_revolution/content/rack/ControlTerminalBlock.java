package com.minecart.create_electronic_revolution.content.rack;

import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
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
 * 控制终端方块：独立放置时为迷你核心计算机；连接机柜集群后作为大型机的引导、监控与编程终端。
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
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof ControlTerminalBlockEntity terminal) {
            ControlTerminalBlockEntity primary = terminal.resolvePrimaryTerminal();
            primary.forceRescanNow();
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
    public boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof ControlTerminalBlockEntity terminal) {
            ControlTerminalBlockEntity primary = terminal.resolvePrimaryTerminal();
            return switch (primary.getComputerState()) {
                case RUNNING -> 15;
                case BOOTING -> 7;
                default -> 0;
            };
        }
        return 0;
    }
}
