package com.minecart.create_electronic_revolution.init.block.custom.base;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * 标记方块被破坏时需要掉落内部物品栏的机柜方块实体。
 */
public interface IRackInventoryDropper {
    void dropContents(Level level, BlockPos pos);
}
