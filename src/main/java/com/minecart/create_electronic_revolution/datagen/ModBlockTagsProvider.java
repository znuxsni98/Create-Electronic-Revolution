package com.minecart.create_electronic_revolution.datagen;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.minecart.create_electronic_revolution.init.block.ModBlocks;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.tags.BlockTags;
import net.minecraftforge.common.data.BlockTagsProvider;
import net.minecraftforge.common.data.ExistingFileHelper;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.CompletableFuture;

/**
 * 方块标签生成器（挖掘等级、可被什么工具破坏等）。
 */
public class ModBlockTagsProvider extends BlockTagsProvider {

    public ModBlockTagsProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookupProvider,
                                @Nullable ExistingFileHelper existingFileHelper) {
        super(output, lookupProvider, CreateElectronicRevolution.MOD_ID, existingFileHelper);
    }

    @Override
    protected void addTags(HolderLookup.@NotNull Provider provider) {
        this.tag(BlockTags.MINEABLE_WITH_PICKAXE).add(
                ModBlocks.CONTROL_TERMINAL.get(),
                ModBlocks.POWER_SUPPLY.get(),
                ModBlocks.PROCESSOR_RACK.get(),
                ModBlocks.STORAGE_RACK.get(),
                ModBlocks.DISK_WRITER.get()
        );
        this.tag(BlockTags.NEEDS_STONE_TOOL).add(
                ModBlocks.CONTROL_TERMINAL.get(),
                ModBlocks.POWER_SUPPLY.get(),
                ModBlocks.PROCESSOR_RACK.get(),
                ModBlocks.STORAGE_RACK.get(),
                ModBlocks.DISK_WRITER.get()
        );
    }
}
