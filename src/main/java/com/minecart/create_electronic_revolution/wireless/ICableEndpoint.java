package com.minecart.create_electronic_revolution.wireless;

import net.minecraft.core.BlockPos;
import java.util.Set;

/**
 * 节点悬空线缆（CC&A 风格）端点接口：由方块集线器、线缆接线柱与连接面板共同实现。
 */
public interface ICableEndpoint {
    int MAX_WIRE_SPAN = 16;

    Set<BlockPos> getWireLinks();

    boolean addWireLink(BlockPos target);

    boolean removeWireLink(BlockPos target);
}
