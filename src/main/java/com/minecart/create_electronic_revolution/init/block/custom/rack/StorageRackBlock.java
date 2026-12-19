package com.minecart.create_electronic_revolution.init.block.custom.rack;

import com.minecart.create_electronic_revolution.init.block.custom.base.AbstractRackBlock;
import com.minecart.create_electronic_revolution.init.blockentity.rack.StorageRackBlockEntity;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.init.item.custom.StorageDriveItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 储存器架方块：无容器 GUI，正面 4 层抽屉槽位支持直接右键插拔储存盘，
 * 扩展大型机的程序槽、无线频段上限与持久变量存储槽位。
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
        if (!(level.getBlockEntity(pos) instanceof StorageRackBlockEntity rack)) {
            return InteractionResult.PASS;
        }
        Direction facing = state.getValue(FACING);
        int slot = getHitSlot(facing, pos, hit);
        if (slot < 0) {
            if (!level.isClientSide) {
                int drives = rack.countInstalledDrives();
                player.displayClientMessage(Component.translatable(
                        "message.create_electronic_revolution.storage_rack.status",
                        Config.PROGRAMS_PER_STORAGE_RACK.get() + drives * StorageDriveItem.BONUS_PROGRAMS,
                        Config.CHANNELS_PER_STORAGE_RACK.get() + drives * StorageDriveItem.BONUS_FREQUENCIES,
                        Config.MEMORY_SLOTS_PER_STORAGE_RACK.get() + drives * StorageDriveItem.BONUS_MEMORY_SLOTS), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        ItemStack held = player.getItemInHand(hand);
        ItemStack existing = rack.getInventory().getStackInSlot(slot);

        // 空槽位且手持储存盘 -> 插入
        if (existing.isEmpty()) {
            if (StorageRackBlockEntity.isValidDrive(held)) {
                if (!level.isClientSide) {
                    rack.getInventory().setStackInSlot(slot, held.copyWithCount(1));
                    if (!player.getAbilities().instabuild) {
                        held.shrink(1);
                    }
                    level.playSound(null, pos, SoundEvents.CHISELED_BOOKSHELF_INSERT,
                            SoundSource.BLOCKS, 0.9F, 0.95F);
                }
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
            return InteractionResult.PASS;
        }

        // 已有储存盘 -> 空手或潜行取出
        if (held.isEmpty() || player.isShiftKeyDown()) {
            if (!level.isClientSide) {
                ItemStack extracted = rack.getInventory().extractItem(slot, 1, false);
                if (!extracted.isEmpty()) {
                    if (!player.getInventory().add(extracted)) {
                        player.drop(extracted, false);
                    }
                    level.playSound(null, pos, SoundEvents.CHISELED_BOOKSHELF_PICKUP,
                            SoundSource.BLOCKS, 0.9F, 0.9F);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        return InteractionResult.PASS;
    }

    /**
     * 正面 4 层水平槽位映射（从上到下为 0..3）。
     */
    public static int getHitSlot(Direction facing, BlockPos pos, BlockHitResult hit) {
        if (hit.getDirection() != facing) {
            return -1;
        }
        Vec3 loc = hit.getLocation();
        double dy = loc.y - pos.getY();
        if (dy < 0.08 || dy > 0.92) {
            return -1;
        }
        if (dy >= 0.72) {
            return 0;
        } else if (dy >= 0.50) {
            return 1;
        } else if (dy >= 0.28) {
            return 2;
        }
        return 3;
    }
}
