package com.minecart.create_electronic_revolution.datagen;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import net.minecraft.data.PackOutput;
import net.minecraftforge.client.model.generators.BlockStateProvider;
import net.minecraftforge.common.data.ExistingFileHelper;

/**
 * 方块状态与方块模型生成器。
 *
 * <p>模型文件放在 {@code assets/<modid>/models/block/} 下，本类只负责写 blockstates
 * 里「哪个状态用哪个模型」的映射关系。</p>
 */
public class ModBlockStateProvider extends BlockStateProvider {

    public ModBlockStateProvider(PackOutput output, ExistingFileHelper exFileHelper) {
        super(output, CreateElectronicRevolution.MOD_ID, exFileHelper);
    }

    @Override
    protected void registerStatesAndModels() {
        // TODO: simpleBlock(ModBlocks.XXX.get(), models().getExistingFile(modLoc("block/xxx")));
    }
}
