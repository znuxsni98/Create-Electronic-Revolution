package com.minecart.create_electronic_revolution.init.item.custom;

import com.minecart.create_electronic_revolution.wireless.ICableEndpoint;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 节点线缆卷轴（参考 CC&A 电线卷轴）：
 * 依次右键两个集线器 / 接线柱 / 连接面板即可拉起最长 16 格的悬空节点线缆；再次连接已连端点可拆除线缆。
 */
public class CableSpoolItem extends Item {

    private static final String TAG_PENDING = "PendingEndpoint";

    public CableSpoolItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        Player player = ctx.getPlayer();
        ItemStack stack = ctx.getItemInHand();
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof ICableEndpoint targetEp)) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        CompoundTag tag = stack.getOrCreateTag();
        if (!tag.contains(TAG_PENDING)) {
            tag.putLong(TAG_PENDING, pos.asLong());
            level.playSound(null, pos, SoundEvents.LEASH_KNOT_PLACE, SoundSource.PLAYERS, 0.8F, 1.2F);
            if (player != null) {
                player.displayClientMessage(Component.literal("已选定线缆起点 (" + pos.getX() + "," + pos.getY() + "," + pos.getZ() + ")，请右键 16 格内的另一端点")
                        .withStyle(ChatFormatting.AQUA), true);
            }
            return InteractionResult.CONSUME;
        }
        BlockPos startPos = BlockPos.of(tag.getLong(TAG_PENDING));
        tag.remove(TAG_PENDING);
        if (startPos.equals(pos)) {
            if (player != null) {
                player.displayClientMessage(Component.literal("已取消选定线缆起点").withStyle(ChatFormatting.GRAY), true);
            }
            return InteractionResult.CONSUME;
        }
        double dist = Math.sqrt(startPos.distSqr(pos));
        if (dist > ICableEndpoint.MAX_WIRE_SPAN) {
            if (player != null) {
                player.displayClientMessage(Component.literal(String.format("距离过远（%.1f 格），悬空节点线缆最长支持 %d 格", dist, ICableEndpoint.MAX_WIRE_SPAN))
                        .withStyle(ChatFormatting.RED), true);
            }
            return InteractionResult.CONSUME;
        }
        if (!(level.getBlockEntity(startPos) instanceof ICableEndpoint startEp)) {
            if (player != null) {
                player.displayClientMessage(Component.literal("起点端点已失效").withStyle(ChatFormatting.RED), true);
            }
            return InteractionResult.CONSUME;
        }
        if (startEp.getWireLinks().contains(pos)) {
            startEp.removeWireLink(pos);
            targetEp.removeWireLink(startPos);
            level.playSound(null, pos, SoundEvents.LEASH_KNOT_BREAK, SoundSource.PLAYERS, 0.8F, 1.0F);
            if (player != null) {
                player.displayClientMessage(Component.literal("已断开两点间的悬空节点线缆").withStyle(ChatFormatting.YELLOW), true);
            }
        } else {
            startEp.addWireLink(pos);
            targetEp.addWireLink(startPos);
            level.playSound(null, pos, SoundEvents.LEASH_KNOT_PLACE, SoundSource.PLAYERS, 0.9F, 1.0F);
            if (player != null) {
                player.displayClientMessage(Component.literal(String.format("已连接悬空节点线缆（%.1f 格）", dist))
                        .withStyle(ChatFormatting.GREEN), true);
            }
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("连接集线器 / 接线柱 / 连接面板（最长 16 格）").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("可与实体数据线缆混用").withStyle(ChatFormatting.DARK_AQUA));
        CompoundTag tag = stack.getTag();
        if (tag != null && tag.contains(TAG_PENDING)) {
            BlockPos p = BlockPos.of(tag.getLong(TAG_PENDING));
            tooltip.add(Component.literal("当前起点: " + p.getX() + ", " + p.getY() + ", " + p.getZ()).withStyle(ChatFormatting.YELLOW));
        }
    }
}
