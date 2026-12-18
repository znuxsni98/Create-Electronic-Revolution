package com.minecart.create_electronic_revolution.client.ct;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.simibubi.create.foundation.block.connected.AllCTTypes;
import com.simibubi.create.foundation.block.connected.CTSpriteShiftEntry;
import com.simibubi.create.foundation.block.connected.CTSpriteShifter;
import net.minecraft.resources.ResourceLocation;

/**
 * 机械动力原生无缝贴图（CTM）精灵图集注册表。
 */
public final class ModSpriteShifts {

    public static final CTSpriteShiftEntry RACK_TOP = omni("rack_top");
    public static final CTSpriteShiftEntry RACK_SIDE = omni("rack_side");

    private ModSpriteShifts() {
    }

    private static CTSpriteShiftEntry omni(String name) {
        return CTSpriteShifter.getCT(
                AllCTTypes.OMNIDIRECTIONAL,
                ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "block/" + name),
                ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "block/" + name + "_connected")
        );
    }

    public static void init() {
        // 触发静态字段加载，确保在贴图拼接前注册
    }
}
