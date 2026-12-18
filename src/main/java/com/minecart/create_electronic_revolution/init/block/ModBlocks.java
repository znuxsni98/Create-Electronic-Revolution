package com.minecart.create_electronic_revolution.init.block;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.minecart.create_electronic_revolution.content.rack.AbstractRackBlock;
import com.minecart.create_electronic_revolution.content.rack.ControlTerminalBlock;
import com.minecart.create_electronic_revolution.content.rack.DiskWriterBlock;
import com.minecart.create_electronic_revolution.content.rack.PowerSupplyBlock;
import com.minecart.create_electronic_revolution.content.rack.ProcessorRackBlock;
import com.minecart.create_electronic_revolution.content.rack.StorageRackBlock;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.function.Supplier;

/**
 * 方块注册中心。
 */
public class ModBlocks {

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, CreateElectronicRevolution.MOD_ID);

    public static final RegistryObject<Block> CONTROL_TERMINAL = registryBlock(
            "control_terminal",
            () -> new ControlTerminalBlock(rackProperties(7, false)));

    public static final RegistryObject<Block> POWER_SUPPLY = registryBlock(
            "power_supply",
            () -> new PowerSupplyBlock(rackProperties(6, false)));

    public static final RegistryObject<Block> PROCESSOR_RACK = registryBlock(
            "processor_rack",
            () -> new ProcessorRackBlock(rackProperties(8, true)));

    public static final RegistryObject<Block> STORAGE_RACK = registryBlock(
            "storage_rack",
            () -> new StorageRackBlock(rackProperties(4, false)));

    public static final RegistryObject<Block> DISK_WRITER = registryBlock(
            "disk_writer",
            () -> new DiskWriterBlock(rackProperties(5, true)));

    private static BlockBehaviour.Properties rackProperties(int activeLightLevel, boolean recessed) {
        BlockBehaviour.Properties props = BlockBehaviour.Properties.of()
                .mapColor(MapColor.METAL)
                .strength(3.5F, 6.0F)
                .sound(SoundType.METAL)
                .requiresCorrectToolForDrops()
                .lightLevel(state -> state.hasProperty(AbstractRackBlock.ACTIVE)
                        && state.getValue(AbstractRackBlock.ACTIVE) ? activeLightLevel : 0);
        if (recessed) {
            props.noOcclusion();
        }
        return props;
    }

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
