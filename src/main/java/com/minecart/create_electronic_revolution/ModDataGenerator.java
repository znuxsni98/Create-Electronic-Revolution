package com.minecart.create_electronic_revolution;

import com.minecart.create_electronic_revolution.datagen.ModBlockLootTablesProvider;
import com.minecart.create_electronic_revolution.datagen.ModBlockStateProvider;
import com.minecart.create_electronic_revolution.datagen.ModBlockTagsProvider;
import com.minecart.create_electronic_revolution.datagen.ModItemModelsProvider;
import com.minecart.create_electronic_revolution.datagen.ModItemTagsProvider;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.DataGenerator;
import net.minecraft.data.PackOutput;
import net.minecraft.data.loot.LootTableProvider;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraftforge.common.data.BlockTagsProvider;
import net.minecraftforge.common.data.ExistingFileHelper;
import net.minecraftforge.data.event.GatherDataEvent;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Forge 数据生成器入口（Data Generation Entry）。
 *
 * <p>运行 {@code gradlew runData} 时触发，把代码里描述的资源批量输出到
 * {@code src/generated/resources/}。这样做的好处是方块状态、物品模型、战利品表
 * 都由 Java 代码统一管理，不会出现手写 JSON 与注册名对不上的问题。</p>
 *
 * <p>注意：{@code src/generated/resources} 已经通过 {@code build.gradle} 里的
 * {@code sourceSets.main.resources { srcDir 'src/generated/resources' }} 挂进主资源集。</p>
 */
public class ModDataGenerator {

    public static void gatherData(GatherDataEvent event) {
        DataGenerator generator = event.getGenerator();
        PackOutput packOutput = generator.getPackOutput();
        ExistingFileHelper existingFileHelper = event.getExistingFileHelper();
        CompletableFuture<HolderLookup.Provider> lookupProvider = event.getLookupProvider();

        // 1. 服务端数据：战利品表
        generator.addProvider(event.includeServer(), new LootTableProvider(packOutput, Set.of(), List.of(
                new LootTableProvider.SubProviderEntry(ModBlockLootTablesProvider::new, LootContextParamSets.BLOCK)
        )));

        // 2. 服务端数据：方块标签与物品标签
        BlockTagsProvider blockTagsProvider = generator.addProvider(event.includeServer(),
                new ModBlockTagsProvider(packOutput, lookupProvider, existingFileHelper));
        generator.addProvider(event.includeServer(),
                new ModItemTagsProvider(packOutput, lookupProvider, blockTagsProvider.contentsGetter(), existingFileHelper));

        // 3. 客户端数据：方块状态与物品模型
        generator.addProvider(event.includeClient(), new ModBlockStateProvider(packOutput, existingFileHelper));
        generator.addProvider(event.includeClient(), new ModItemModelsProvider(packOutput, existingFileHelper));
    }
}
