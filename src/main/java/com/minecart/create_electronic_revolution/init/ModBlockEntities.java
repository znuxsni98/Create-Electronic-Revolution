package com.minecart.create_electronic_revolution.init;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 方块实体注册中心。
 *
 * <p>注册格式：
 * {@code BLOCK_ENTITIES.register("xxx", () -> BlockEntityType.Builder.of(XxxBlockEntity::new, ModBlocks.XXX.get()).build(null))}。
 * 注意 {@code build(null)} 的 null 是给数据修复器（DataFixer）留的，1.20.1 允许传 null。</p>
 */
public class ModBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, CreateElectronicRevolution.MOD_ID);

    public static void register(IEventBus eventBus) {
        BLOCK_ENTITIES.register(eventBus);
    }
}
