package com.minecart.create_electronic_revolution.init.blockentity.frontend;

import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 独立薄屏幕方块实体：完全复刻工业显示器的频道监听、FE 供电与多方块拼接逻辑。
 */
public class ThinDisplayMonitorBlockEntity extends DisplayMonitorBlockEntity {

    public ThinDisplayMonitorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.THIN_DISPLAY_MONITOR.get(), pos, state);
    }
}
