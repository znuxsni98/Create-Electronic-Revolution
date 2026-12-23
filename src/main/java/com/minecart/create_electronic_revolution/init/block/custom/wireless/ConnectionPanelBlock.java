package com.minecart.create_electronic_revolution.init.block.custom.wireless;

import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.minecart.create_electronic_revolution.init.blockentity.wireless.ConnectionPanelBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 有线连接面板（线缆版网络连接器）：
 * 贴附在设备表面（应力表、转速控制器、过应力耦合器、动力电池等），通过实体线缆或悬空节点线缆接入集线器。
 */
public class ConnectionPanelBlock extends NetworkConnectorBlock {

    public ConnectionPanelBlock(Properties properties) {
        super(properties);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ConnectionPanelBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) return null;
        return type == ModBlockEntities.CONNECTION_PANEL.get() ? (lvl, p, st, be) -> ((ConnectionPanelBlockEntity) be).serverTick(lvl, p, st) : null;
    }
}
