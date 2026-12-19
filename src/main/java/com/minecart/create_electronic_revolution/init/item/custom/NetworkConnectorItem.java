package com.minecart.create_electronic_revolution.init.item.custom;

import com.minecart.create_electronic_revolution.init.blockentity.wireless.NetworkConnectorBlockEntity;

import com.minecart.create_electronic_revolution.init.blockentity.rack.ControlTerminalBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 网络连接器方块物品（类似机械动力的显示连接器）：
 * <ul>
 *   <li>右键控制终端：记录目标主机坐标；</li>
 *   <li>右键已放置的中继站 / 无线终端 / 连接器：将其绑定到记录的控制终端；</li>
 *   <li>右键任意其他设备方块：将网络连接器贴附放置在该方块表面，并自动写入绑定的控制终端坐标。</li>
 * </ul>
 */
public class NetworkConnectorItem extends BlockItem {

    private static final String TAG_BOUND = "BoundTerminal";
    private static final String TAG_DIM = "BoundDim";

    public NetworkConnectorItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        Player player = ctx.getPlayer();
        ItemStack stack = ctx.getItemInHand();

        BlockEntity be = level.getBlockEntity(pos);

        // 1. 右键控制终端 -> 记录目标主机坐标（不放置方块）
        if (be instanceof ControlTerminalBlockEntity terminal) {
            if (!level.isClientSide) {
                BlockPos primaryPos = terminal.resolvePrimaryTerminal().getBlockPos();
                CompoundTag tag = stack.getOrCreateTag();
                tag.putLong(TAG_BOUND, primaryPos.asLong());
                tag.putString(TAG_DIM, level.dimension().location().toString());
                if (player != null) {
                    player.displayClientMessage(Component.translatable(
                            "item.create_electronic_revolution.network_connector.bound_terminal",
                            primaryPos.getX(), primaryPos.getY(), primaryPos.getZ())
                            .withStyle(ChatFormatting.GOLD), true);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        // 2. 右键中继站 / 无线终端 / 已放置的网络连接器 -> 直接绑定主机坐标（不重复放置）
        if (be instanceof IWirelessBindable bindable) {
            if (!level.isClientSide) {
                CompoundTag tag = stack.getTag();
                if (tag == null || !tag.contains(TAG_BOUND)) {
                    if (player != null) {
                        player.displayClientMessage(Component.translatable(
                                "item.create_electronic_revolution.network_connector.no_terminal")
                                .withStyle(ChatFormatting.RED), true);
                    }
                    return InteractionResult.CONSUME;
                }
                String dim = tag.getString(TAG_DIM);
                if (!level.dimension().location().toString().equals(dim)) {
                    if (player != null) {
                        player.displayClientMessage(Component.translatable(
                                "item.create_electronic_revolution.network_connector.wrong_dim")
                                .withStyle(ChatFormatting.RED), true);
                    }
                    return InteractionResult.CONSUME;
                }
                BlockPos terminalPos = BlockPos.of(tag.getLong(TAG_BOUND));
                bindable.bindToTerminal(terminalPos);
                double dist = Math.sqrt(terminalPos.distSqr(pos));
                if (player != null) {
                    player.displayClientMessage(Component.translatable(
                            "item.create_electronic_revolution.network_connector.linked",
                            terminalPos.getX(), terminalPos.getY(), terminalPos.getZ(), String.format("%.1f", dist))
                            .withStyle(ChatFormatting.GREEN), true);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        // 3. 右键其他任意设备方块 -> 贴附放置网络连接器方块（类似显示连接器）
        return super.useOn(ctx);
    }

    @Override
    protected boolean updateCustomBlockEntityTag(BlockPos pos, Level level, @Nullable Player player,
                                                 ItemStack stack, BlockState state) {
        boolean result = super.updateCustomBlockEntityTag(pos, level, player, stack, state);
        if (!level.isClientSide) {
            BlockEntity placedBe = level.getBlockEntity(pos);
            if (placedBe instanceof NetworkConnectorBlockEntity placedConnector) {
                placedConnector.autoSelectDefaultMode();
            }
            CompoundTag tag = stack.getTag();
            if (tag != null && tag.contains(TAG_BOUND)) {
                String dim = tag.getString(TAG_DIM);
                if (level.dimension().location().toString().equals(dim)) {
                    if (placedBe instanceof NetworkConnectorBlockEntity connector) {
                        BlockPos terminalPos = BlockPos.of(tag.getLong(TAG_BOUND));
                        connector.bindToTerminal(terminalPos);
                        if (player != null) {
                            double dist = Math.sqrt(terminalPos.distSqr(pos));
                            player.displayClientMessage(Component.translatable(
                                    "item.create_electronic_revolution.network_connector.placed_linked",
                                    terminalPos.getX(), terminalPos.getY(), terminalPos.getZ(), String.format("%.1f", dist))
                                    .withStyle(ChatFormatting.GREEN), true);
                        }
                    }
                }
            }
        }
        return result;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide) {
                stack.removeTagKey(TAG_BOUND);
                stack.removeTagKey(TAG_DIM);
                player.displayClientMessage(Component.translatable(
                        "item.create_electronic_revolution.network_connector.cleared")
                        .withStyle(ChatFormatting.YELLOW), true);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        return super.use(level, player, hand);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        CompoundTag tag = stack.getTag();
        if (tag != null && tag.contains(TAG_BOUND)) {
            BlockPos pos = BlockPos.of(tag.getLong(TAG_BOUND));
            tooltip.add(Component.translatable(
                    "item.create_electronic_revolution.network_connector.tooltip_bound",
                    pos.getX(), pos.getY(), pos.getZ()).withStyle(ChatFormatting.GOLD));
        } else {
            tooltip.add(Component.translatable("item.create_electronic_revolution.network_connector.tooltip_empty")
                    .withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(Component.translatable("item.create_electronic_revolution.network_connector.tooltip_usage")
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    public interface IWirelessBindable {
        void bindToTerminal(BlockPos terminalPos);
    }
}
