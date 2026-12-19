package com.minecart.create_electronic_revolution.init.block.custom.rack;

import com.minecart.create_electronic_revolution.init.block.custom.base.AbstractRackBlock;
import com.minecart.create_electronic_revolution.init.blockentity.rack.ProcessorRackBlockEntity;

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
 * 处理器架方块：无容器 GUI，采用类似原版雕文书架的正面 3×2 槽位直插交互。
 *
 * <p>对着正面 6 个槽位之一右键即可将手中的电子管或紫水晶晶体管直接插入该格，
 * 对着已插槽位右键即可取出对应元件，并在世界中 3D 可视化渲染。</p>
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
        if (!(level.getBlockEntity(pos) instanceof ProcessorRackBlockEntity rack)) {
            return InteractionResult.PASS;
        }
        Direction facing = state.getValue(FACING);
        int slot = getHitSlot(facing, pos, hit);
        if (slot < 0) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable(
                        "message.create_electronic_revolution.processor_rack.status",
                        rack.countElectronTubes(), rack.countAmethystTransistors()), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        ItemStack held = player.getItemInHand(hand);
        ItemStack existing = rack.getInventory().getStackInSlot(slot);

        // 槽位为空且手持合法电子管/紫水晶晶体管 -> 插入
        if (existing.isEmpty()) {
            if (ProcessorRackBlockEntity.isValidTube(held)) {
                if (!level.isClientSide) {
                    ItemStack toInsert = held.copyWithCount(1);
                    rack.getInventory().setStackInSlot(slot, toInsert);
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

        // 槽位已有元件 -> 取出（空手或潜行均可直接取出，方便快速更换）
        if (held.isEmpty() || player.isShiftKeyDown()) {
            if (!level.isClientSide) {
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
