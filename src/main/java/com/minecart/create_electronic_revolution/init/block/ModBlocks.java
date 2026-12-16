package com.minecart.create_electronic_revolution.init.block;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.function.Supplier;

/**
 * 方块注册中心。
 *
 * <p>推荐统一走 {@link #registryBlock(String, Supplier)}：它会同时帮你注册同名的
 * {@link BlockItem}，避免「方块注册了但物品栏里拿不到」这种常见疏漏。</p>
 */
public class ModBlocks {

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, CreateElectronicRevolution.MOD_ID);

    // TODO: 在这里注册方块，例如：
    // public static final RegistryObject<Block> EXAMPLE =
    //         registryBlock("example", () -> new Block(BlockBehaviour.Properties.of()));

    /**
     * 注册方块，并自动注册对应的 BlockItem。
     */
    private static <T extends Block> RegistryObject<T> registryBlock(String name, Supplier<T> block) {
        RegistryObject<T> registered = BLOCKS.register(name, block);
        com.minecart.create_electronic_revolution.init.item.ModItems.ITEMS.register(
                name, () -> new BlockItem(registered.get(), new Item.Properties()));
        return registered;
    }

    public static void register(IEventBus eventBus) {
        BLOCKS.register(eventBus);
    }
}
