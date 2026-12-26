package com.minecart.create_electronic_revolution.init.block.custom.wireless;

import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.minecart.create_electronic_revolution.init.blockentity.wireless.CableHubBlockEntity;
import com.minecart.create_electronic_revolution.init.item.ModItems;
import com.minecart.create_electronic_revolution.wireless.ICableEndpoint;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * 机械动力风格方块集线器（快插插座）：
 * <ul>
 *   <li>紧贴计算机机柜放置（或经实体线缆级联），将下游设备与线缆并入计算机网络；</li>
 *   <li>空手右键集线器可作为「快插插座」一键自动吸附并插接周围 6 格内未连接的接线柱 / 连接面板 / 集线器，同时立即刷新在线拓扑。</li>
 * </ul>
 */
public class CableHubBlock extends BaseEntityBlock {

    private static final int QUICK_PLUG_RADIUS = 6;

    public CableHubBlock(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        ItemStack held = player.getItemInHand(hand);
        // 手持线缆卷轴或放置方块时交由原物品逻辑处理
        if (held.is(ModItems.CABLE_SPOOL.get()) || held.getItem() instanceof BlockItem) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(level.getBlockEntity(pos) instanceof CableHubBlockEntity hub)) {
            return InteractionResult.PASS;
        }
        int newlyPlugged = 0;
        for (int dx = -QUICK_PLUG_RADIUS; dx <= QUICK_PLUG_RADIUS; dx++) {
            for (int dy = -QUICK_PLUG_RADIUS; dy <= QUICK_PLUG_RADIUS; dy++) {
                for (int dz = -QUICK_PLUG_RADIUS; dz <= QUICK_PLUG_RADIUS; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) continue;
                    BlockPos otherPos = pos.offset(dx, dy, dz);
                    if (!level.isLoaded(otherPos)) continue;
                    if (level.getBlockEntity(otherPos) instanceof ICableEndpoint otherEp) {
                        if (!hub.getWireLinks().contains(otherPos)) {
                            hub.addWireLink(otherPos);
                            otherEp.addWireLink(pos);
                            newlyPlugged++;
                        }
                    }
                }
            }
        }
        int boundCount = hub.forceScanNow();
        if (newlyPlugged > 0) {
            level.playSound(null, pos, SoundEvents.LEASH_KNOT_PLACE, SoundSource.PLAYERS, 0.9F, 1.25F);
            player.displayClientMessage(Component.literal("集线器快插完成：新接入 " + newlyPlugged
                    + " 个线缆端点，当前在线面板 " + boundCount + " 个").withStyle(ChatFormatting.GREEN), true);
        } else {
            level.playSound(null, pos, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.45F, 1.2F);
            player.displayClientMessage(Component.literal("集线器已刷新拓扑：悬空端点 " + hub.getWireLinks().size()
                    + " 个，在线面板 " + boundCount + " 个").withStyle(ChatFormatting.AQUA), true);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CableHubBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) return null;
        return createTickerHelper(type, ModBlockEntities.CABLE_HUB.get(), (lvl, p, st, be) -> be.serverTick());
    }
}
