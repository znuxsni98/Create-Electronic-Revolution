package com.minecart.create_electronic_revolution.init.block.custom.rack;

import com.minecart.create_electronic_revolution.init.block.custom.base.AbstractRackBlock;
import com.minecart.create_electronic_revolution.init.blockentity.rack.StorageRackBlockEntity;
import com.minecart.create_electronic_revolution.init.item.custom.NetworkConnectorItem;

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
        ItemStack held = player.getItemInHand(hand);
        if (held.getItem() instanceof NetworkConnectorItem) {
            return InteractionResult.PASS;
        }
        if (!(level.getBlockEntity(pos) instanceof StorageRackBlockEntity rack)) {
            return InteractionResult.PASS;
        }
        Direction facing = state.getValue(FACING);
        int slot = getHitSlot(facing, pos, hit);

        // 1. 手持储存盘 -> 优先插入所点槽位，否则顺位填入首个空槽
        if (StorageRackBlockEntity.isValidDrive(held)) {
            int targetSlot = -1;
            if (slot >= 0 && rack.getInventory().getStackInSlot(slot).isEmpty()) {
                targetSlot = slot;
            } else {
                for (int i = 0; i < StorageRackBlockEntity.SLOT_COUNT; i++) {
                    if (rack.getInventory().getStackInSlot(i).isEmpty()) {
                        targetSlot = i;
                        break;
                    }
                }
            }
            if (targetSlot >= 0) {
                ItemStack toInsert = held.copyWithCount(1);
                if (level.isClientSide) {
                    // 客户端立即预测写入槽位，首帧即显示新插入的储存盘（随后由服务端数据包权威覆盖）
                    rack.getInventory().setStackInSlot(targetSlot, toInsert);
                } else {
                    rack.getInventory().setStackInSlot(targetSlot, toInsert);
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

        // 2. 点击正面且已有储存盘 -> 空手或潜行取出
        if (slot >= 0) {
            ItemStack existing = rack.getInventory().getStackInSlot(slot);
            if (!existing.isEmpty() && (held.isEmpty() || player.isShiftKeyDown())) {
                if (level.isClientSide) {
                    rack.getInventory().extractItem(slot, 1, false);
                } else {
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
        }

        // 3. 仅空手时显示状态；手持其他方块/物品时放行
        if (held.isEmpty()) {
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
