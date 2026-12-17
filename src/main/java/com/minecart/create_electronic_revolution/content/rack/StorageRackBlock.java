package com.minecart.create_electronic_revolution.content.rack;

import com.minecart.create_electronic_revolution.Config;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * 储存器架方块：扩展大型机可常驻运行的程序数、信道上限与持久变量存储槽位。
 */
public class StorageRackBlock extends AbstractRackBlock {

    public StorageRackBlock(Properties properties) {
        super(properties);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new StorageRackBlockEntity(pos, state);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide) {
            player.displayClientMessage(Component.translatable(
                    "message.create_electronic_revolution.storage_rack.status",
                    Config.PROGRAMS_PER_STORAGE_RACK.get(),
                    Config.CHANNELS_PER_STORAGE_RACK.get(),
                    Config.MEMORY_SLOTS_PER_STORAGE_RACK.get()), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
