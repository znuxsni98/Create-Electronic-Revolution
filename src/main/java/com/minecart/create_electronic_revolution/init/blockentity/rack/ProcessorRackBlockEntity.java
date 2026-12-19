package com.minecart.create_electronic_revolution.init.blockentity.rack;

import com.minecart.create_electronic_revolution.computer.RackClusterHelper;
import com.minecart.create_electronic_revolution.init.block.custom.base.IRackInventoryDropper;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.minecart.create_electronic_revolution.init.item.ModItems;
import com.simibubi.create.AllItems;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 处理器架方块实体：无容器界面，6 格槽位支持世界中直接插拔与 3D 渲染，并支持机械动力工程师护目镜信息。
 */
public class ProcessorRackBlockEntity extends BlockEntity implements IRackInventoryDropper, IHaveGoggleInformation {

    public static final int SLOT_COUNT = 6;

    private final ItemStackHandler inventory = new ItemStackHandler(SLOT_COUNT) {
        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return isValidTube(stack);
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            if (level instanceof ServerLevel serverLevel) {
                RackClusterHelper.notifyClusterDirty(serverLevel, worldPosition);
                // 仅同步方块实体数据给追踪该区块的客户端，避免 sendBlockUpdated(..., 3) 触发多余的方块状态重发、
                // 区块网格重建闪烁以及短暂打断玩家破坏进度/产生二次破坏问题。
                Packet<ClientGamePacketListener> packet = getUpdatePacket();
                if (packet != null) {
                    serverLevel.getChunkSource().chunkMap
                            .getPlayers(new ChunkPos(worldPosition), false)
                            .forEach(player -> player.connection.send(packet));
                }
            }
        }
    };

    private LazyOptional<IItemHandler> itemCap = LazyOptional.of(() -> inventory);

    public ProcessorRackBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PROCESSOR_RACK.get(), pos, state);
    }

    public static boolean isValidTube(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        return AllItems.ELECTRON_TUBE.isIn(stack) || stack.is(ModItems.AMETHYST_TRANSISTOR.get());
    }

    public ItemStackHandler getInventory() {
        return inventory;
    }

    public int countElectronTubes() {
        int count = 0;
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (!stack.isEmpty() && AllItems.ELECTRON_TUBE.isIn(stack)) {
                count++;
            }
        }
        return count;
    }

    public int countAmethystTransistors() {
        int count = 0;
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (!stack.isEmpty() && stack.is(ModItems.AMETHYST_TRANSISTOR.get())) {
                count++;
            }
        }
        return count;
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        int tubes = countElectronTubes();
        int transistors = countAmethystTransistors();
        int nodes = tubes * Config.NODES_PER_ELECTRON_TUBE.get()
                + transistors * Config.NODES_PER_AMETHYST_TRANSISTOR.get();
        int fe = tubes * Config.ENERGY_PER_ELECTRON_TUBE.get()
                + transistors * Config.ENERGY_PER_AMETHYST_TRANSISTOR.get();

        tooltip.add(Component.literal("    ").append(
                Component.translatable("block.create_electronic_revolution.processor_rack")
                        .withStyle(ChatFormatting.GOLD)));
        tooltip.add(Component.literal("    ").append(
                Component.translatable("gui.create_electronic_revolution.label.tubes", tubes, transistors)
                        .withStyle(ChatFormatting.GRAY)));
        tooltip.add(Component.literal("    ").append(
                Component.translatable("gui.create_electronic_revolution.processor_rack.stats", nodes, fe)
                        .withStyle(ChatFormatting.GREEN)));
        return true;
    }

    @Override
    public void dropContents(Level level, BlockPos pos) {
        SimpleContainer container = new SimpleContainer(SLOT_COUNT);
        for (int i = 0; i < SLOT_COUNT; i++) {
            container.setItem(i, inventory.getStackInSlot(i));
        }
        Containers.dropContents(level, pos, container);
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ITEM_HANDLER) {
            return itemCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        itemCap.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        itemCap = LazyOptional.of(() -> inventory);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put("Inventory", inventory.serializeNBT());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("Inventory")) {
            inventory.deserializeNBT(tag.getCompound("Inventory"));
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
