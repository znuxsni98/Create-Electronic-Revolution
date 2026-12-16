package com.minecart.create_electronic_revolution.init.recipe;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 自定义配方类型与序列化器注册中心。
 *
 * <p>一个自定义配方通常要成对注册：{@link RecipeType}（给 {@code RecipeManager} 分类）
 * 与 {@link RecipeSerializer}（负责 JSON 读写）。新增自定义机器配方时从这里开始。</p>
 */
public class ModRecipes {

    public static final DeferredRegister<RecipeType<?>> RECIPE_TYPES =
            DeferredRegister.create(ForgeRegistries.RECIPE_TYPES, CreateElectronicRevolution.MOD_ID);

    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, CreateElectronicRevolution.MOD_ID);

    public static void register(IEventBus eventBus) {
        RECIPE_TYPES.register(eventBus);
        RECIPE_SERIALIZERS.register(eventBus);
    }
}
