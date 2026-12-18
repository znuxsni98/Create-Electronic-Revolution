package com.minecart.create_electronic_revolution.content.wireless;

import com.minecart.create_electronic_revolution.content.rack.ControlTerminalBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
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
 * 网络连接器：用于将中继站、无线网络终端与高级网络无线终端绑定到指定控制终端主机。
 */
public class NetworkConnectorItem extends Item {

    private static final String TAG_BOUND = "BoundTerminal";
    private static final String TAG_DIM = "BoundDim";

    public NetworkConnectorItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        Player player = ctx.getPlayer();
        ItemStack stack = ctx.getItemInHand();

        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }

        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof ControlTerminalBlockEntity terminal) {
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
            return InteractionResult.CONSUME;
        }

        if (be instanceof IWirelessBindable bindable) {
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
            return InteractionResult.CONSUME;
        }

        return InteractionResult.PASS;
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
