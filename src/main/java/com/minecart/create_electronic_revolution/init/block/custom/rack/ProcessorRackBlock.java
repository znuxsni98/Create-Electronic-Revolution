package com.minecart.create_electronic_revolution.init.block.custom.rack;

import com.minecart.create_electronic_revolution.init.block.custom.base.AbstractRackBlock;
import com.minecart.create_electronic_revolution.init.blockentity.rack.ProcessorRackBlockEntity;
import com.minecart.create_electronic_revolution.init.item.custom.NetworkConnectorItem;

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
 * 处理器架方块：无容器 GUI，正面 3×2 槽位支持直插电子管或紫水晶晶体管。
 * <ul>
 *   <li>手持电子管/紫水晶晶体管右键：优先插入点击槽位，若该格已有元件或点击非正面则自动顺位填入首个空槽；</li>
 *   <li>空手或潜行右键正面已插槽位：取出对应元件；</li>
 *   <li>手持其他方块点击任意空槽或非正面：透传放行，不阻挡方块放置。</li>
 * </ul>
 */
public class ProcessorRackBlock extends AbstractRackBlock {

    public ProcessorRackBlock(Properties properties) {
        super(properties);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ProcessorRackBlockEntity(pos, state);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        ItemStack held = player.getItemInHand(hand);
        if (held.getItem() instanceof NetworkConnectorItem) {
            return InteractionResult.PASS;
        }
        if (!(level.getBlockEntity(pos) instanceof ProcessorRackBlockEntity rack)) {
            return InteractionResult.PASS;
        }
        Direction facing = state.getValue(FACING);
        int slot = getHitSlot(facing, pos, hit);

        // 1. 手持合法电子管/紫水晶晶体管 -> 优先插入所点槽位，否则自动顺位寻找首个空槽
        if (ProcessorRackBlockEntity.isValidTube(held)) {
            int targetSlot = -1;
            if (slot >= 0 && rack.getInventory().getStackInSlot(slot).isEmpty()) {
                targetSlot = slot;
            } else {
                for (int i = 0; i < ProcessorRackBlockEntity.SLOT_COUNT; i++) {
                    if (rack.getInventory().getStackInSlot(i).isEmpty()) {
                        targetSlot = i;
                        break;
                    }
                }
            }
            if (targetSlot >= 0) {
                ItemStack toInsert = held.copyWithCount(1);
                if (level.isClientSide) {
                    // 客户端立即预测写入槽位，首帧即显示新插入的电子管（随后由服务端数据包权威覆盖）
                    rack.getInventory().setStackInSlot(targetSlot, toInsert);
                } else {
                    rack.getInventory().setStackInSlot(targetSlot, toInsert);
                    if (!player.getAbilities().instabuild) {
                        held.shrink(1);
                    }
                    level.playSound(null, pos, SoundEvents.CHISELED_BOOKSHELF_INSERT,
                            SoundSource.BLOCKS, 0.9F, 1.15F);
                }
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
            return InteractionResult.PASS;
        }

        // 2. 点击正面且槽位已有元件 -> 空手或潜行取出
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
                                SoundSource.BLOCKS, 0.9F, 1.1F);
                    }
                }
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
        }

        // 3. 仅空手时显示处理器架状态；手持方块/物品时放行以便正常放置
        if (held.isEmpty()) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable(
                        "message.create_electronic_revolution.processor_rack.status",
                        rack.countElectronTubes(), rack.countAmethystTransistors()), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        return InteractionResult.PASS;
    }

    /**
     * 计算正面 3 列 × 2 行对应的槽位索引（0..5）；非正面点击返回 -1。
     */
    public static int getHitSlot(Direction facing, BlockPos pos, BlockHitResult hit) {
        if (hit.getDirection() != facing) {
            return -1;
        }
        Vec3 loc = hit.getLocation();
        double dx = loc.x - pos.getX();
        double dy = loc.y - pos.getY();
        double dz = loc.z - pos.getZ();

        double u = switch (facing) {
            case NORTH -> 1.0 - dx;
            case SOUTH -> dx;
            case WEST -> dz;
            case EAST -> 1.0 - dz;
            default -> 0.5;
        };

        int col = u < (1.0 / 3.0) ? 0 : (u < (2.0 / 3.0) ? 1 : 2);
        int row = dy >= 0.5 ? 0 : 1;
        return row * 3 + col;
    }
}
