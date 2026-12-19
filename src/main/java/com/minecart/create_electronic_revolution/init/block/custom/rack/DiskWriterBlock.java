package com.minecart.create_electronic_revolution.init.block.custom.rack;

import com.minecart.create_electronic_revolution.init.block.custom.base.AbstractRackBlock;
import com.minecart.create_electronic_revolution.init.blockentity.rack.DiskWriterBlockEntity;
import com.minecart.create_electronic_revolution.init.item.custom.NetworkConnectorItem;

import com.minecart.create_electronic_revolution.init.item.custom.ProgramDiskItem;
import com.minecart.create_electronic_revolution.init.item.ModItems;
import net.minecraft.core.BlockPos;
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
import org.jetbrains.annotations.Nullable;

/**
 * 磁盘写入器方块：无容器 GUI，世界中直接插盘、退盘；潜行空手右键可切换引导盘状态。
 */
public class DiskWriterBlock extends AbstractRackBlock {

    public DiskWriterBlock(Properties properties) {
        super(properties);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DiskWriterBlockEntity(pos, state);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        ItemStack held = player.getItemInHand(hand);
        if (held.getItem() instanceof NetworkConnectorItem) {
            return InteractionResult.PASS;
        }
        if (!(level.getBlockEntity(pos) instanceof DiskWriterBlockEntity writer)) {
            return InteractionResult.PASS;
        }

        ItemStack existing = writer.getDisk();

        // 槽位为空且手持程序磁盘/老旧硬盘 -> 插入
        if (existing.isEmpty()) {
            if (held.is(ModItems.PROGRAM_DISK.get()) || held.is(ModItems.OLD_HARD_DRIVE.get())) {
                ItemStack toInsert = held.copyWithCount(1);
                if (level.isClientSide) {
                    writer.getInventory().setStackInSlot(0, toInsert);
                } else {
                    writer.getInventory().setStackInSlot(0, toInsert);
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

        // 潜行空手右键 -> 切换引导盘标记（老旧硬盘只读，跳过）
        if (player.isShiftKeyDown() && held.isEmpty() && !existing.is(ModItems.OLD_HARD_DRIVE.get())) {
            if (!level.isClientSide) {
                boolean nextBootable = !ProgramDiskItem.isBootable(existing);
                String name = ProgramDiskItem.getProgramName(existing);
                if (name.isEmpty() && existing.hasCustomHoverName()) {
                    name = existing.getHoverName().getString();
                }
                writer.updateDiskMetadata(name, nextBootable);
                level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.7F, nextBootable ? 1.2F : 0.8F);
                player.displayClientMessage(Component.translatable(nextBootable
                        ? "message.create_electronic_revolution.disk_writer.bootable_on"
                        : "message.create_electronic_revolution.disk_writer.bootable_off"), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        // 空手右键 -> 退盘
        if (held.isEmpty()) {
            if (level.isClientSide) {
                writer.getInventory().extractItem(0, 1, false);
            } else {
                ItemStack extracted = writer.getInventory().extractItem(0, 1, false);
                if (!extracted.isEmpty()) {
                    if (!player.getInventory().add(extracted)) {
                        player.drop(extracted, false);
                    }
                    level.playSound(null, pos, SoundEvents.CHISELED_BOOKSHELF_PICKUP,
                            SoundSource.BLOCKS, 0.9F, 0.95F);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        return InteractionResult.PASS;
    }
}
