package com.minecart.create_electronic_revolution.init.entity;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 实体注册中心。
 *
 * <p>注册格式：
 * {@code ENTITIES.register("xxx", () -> EntityType.Builder.of(XxxEntity::new, MobCategory.MISC).sized(0.5F, 0.5F).build("xxx"))}。
 * 注册完记得在 {@code client/ClientSetup} 里绑定渲染器，否则实体一出现在屏幕上就会崩客户端。</p>
 */
public class ModEntities {

    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, CreateElectronicRevolution.MOD_ID);

    public static void register(IEventBus eventBus) {
        ENTITIES.register(eventBus);
    }
}
