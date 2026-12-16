package com.minecart.create_electronic_revolution.datagen;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import net.minecraft.data.PackOutput;
import net.minecraftforge.client.model.generators.ItemModelProvider;
import net.minecraftforge.common.data.ExistingFileHelper;

/**
 * 物品模型生成器。
 *
 * <p>{@code basicItem(item)} 会自动生成
 * {@code parent: item/generated} + {@code layer0: <modid>:item/<注册名>} 的模型，
 * 前提是对应贴图已经放在 {@code textures/item/} 下。</p>
 */
public class ModItemModelsProvider extends ItemModelProvider {

    public ModItemModelsProvider(PackOutput output, ExistingFileHelper existingFileHelper) {
        super(output, CreateElectronicRevolution.MOD_ID, existingFileHelper);
    }

    @Override
    protected void registerModels() {
        // TODO: basicItem(ModItems.XXX.get());
    }
}
