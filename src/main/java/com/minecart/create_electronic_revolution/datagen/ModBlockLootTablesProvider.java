package com.minecart.create_electronic_revolution.datagen;

import com.minecart.create_electronic_revolution.init.block.ModBlocks;
import net.minecraft.data.loot.BlockLootSubProvider;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.block.Block;

import java.util.Set;

/**
 * 方块战利品表生成器。
 */
public class ModBlockLootTablesProvider extends BlockLootSubProvider {

    public ModBlockLootTablesProvider() {
        super(Set.of(), FeatureFlags.REGISTRY.allFlags());
    }

    @Override
    protected void generate() {
        dropSelf(ModBlocks.CONTROL_TERMINAL.get());
        dropSelf(ModBlocks.POWER_SUPPLY.get());
        dropSelf(ModBlocks.PROCESSOR_RACK.get());
        dropSelf(ModBlocks.STORAGE_RACK.get());
        dropSelf(ModBlocks.DISK_WRITER.get());
    }

    @Override
    protected Iterable<Block> getKnownBlocks() {
        return ModBlocks.BLOCKS.getEntries().stream()
                .map(net.minecraftforge.registries.RegistryObject::get)
                ::iterator;
    }
}
