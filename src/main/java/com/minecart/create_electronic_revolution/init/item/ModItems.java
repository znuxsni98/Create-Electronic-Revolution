package com.minecart.create_electronic_revolution.init.item;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 物品注册中心。
 *
 * <p>用法：在类里按 {@code public static final RegistryObject<Item> XXX = ITEMS.register("xxx", ...)}
 * 的格式添加，不需要额外的静态注册表刷新。</p>
 */
public class ModItems {

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, CreateElectronicRevolution.MOD_ID);

    // TODO: 在这里注册物品，例如：
    // public static final RegistryObject<Item> EXAMPLE =
    //         ITEMS.register("example", () -> new Item(new Item.Properties()));

    public static void register(IEventBus eventBus) {
        ITEMS.register(eventBus);
    }
}
