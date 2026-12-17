package com.minecart.create_electronic_revolution.init;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.minecart.create_electronic_revolution.content.rack.ControlTerminalBlockEntity;
import com.minecart.create_electronic_revolution.content.rack.DiskWriterBlockEntity;
import com.minecart.create_electronic_revolution.content.rack.PowerSupplyBlockEntity;
import com.minecart.create_electronic_revolution.content.rack.ProcessorRackBlockEntity;
import com.minecart.create_electronic_revolution.content.rack.StorageRackBlockEntity;
import com.minecart.create_electronic_revolution.init.block.ModBlocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 方块实体注册中心。
 */
public class ModBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, CreateElectronicRevolution.MOD_ID);

    public static final RegistryObject<BlockEntityType<ControlTerminalBlockEntity>> CONTROL_TERMINAL =
            BLOCK_ENTITIES.register("control_terminal", () -> BlockEntityType.Builder
                    .of(ControlTerminalBlockEntity::new, ModBlocks.CONTROL_TERMINAL.get()).build(null));

    public static final RegistryObject<BlockEntityType<PowerSupplyBlockEntity>> POWER_SUPPLY =
            BLOCK_ENTITIES.register("power_supply", () -> BlockEntityType.Builder
                    .of(PowerSupplyBlockEntity::new, ModBlocks.POWER_SUPPLY.get()).build(null));

    public static final RegistryObject<BlockEntityType<ProcessorRackBlockEntity>> PROCESSOR_RACK =
            BLOCK_ENTITIES.register("processor_rack", () -> BlockEntityType.Builder
                    .of(ProcessorRackBlockEntity::new, ModBlocks.PROCESSOR_RACK.get()).build(null));

    public static final RegistryObject<BlockEntityType<StorageRackBlockEntity>> STORAGE_RACK =
            BLOCK_ENTITIES.register("storage_rack", () -> BlockEntityType.Builder
                    .of(StorageRackBlockEntity::new, ModBlocks.STORAGE_RACK.get()).build(null));

    public static final RegistryObject<BlockEntityType<DiskWriterBlockEntity>> DISK_WRITER =
            BLOCK_ENTITIES.register("disk_writer", () -> BlockEntityType.Builder
                    .of(DiskWriterBlockEntity::new, ModBlocks.DISK_WRITER.get()).build(null));

    public static void register(IEventBus eventBus) {
        BLOCK_ENTITIES.register(eventBus);
    }
}
