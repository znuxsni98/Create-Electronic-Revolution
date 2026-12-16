package com.minecart.create_electronic_revolution.datagen;

import com.minecart.create_electronic_revolution.init.block.ModBlocks;
import net.minecraft.data.loot.BlockLootSubProvider;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.block.Block;

import java.util.Set;

/**
 * 方块战利品表生成器。
 *
 * <p>每新增一个方块都要在这里登记一次（{@code dropSelf} 表示掉落自身），
 * 否则 {@code runData} 的 knownBlocks 校验会因为「方块缺战利品表」直接失败。</p>
 */
public class ModBlockLootTablesProvider extends BlockLootSubProvider {

    public ModBlockLootTablesProvider() {
        super(Set.of(), FeatureFlags.REGISTRY.allFlags());
    }

    @Override
    protected void generate() {
        // TODO: dropSelf(ModBlocks.XXX.get());
    }

    @Override
    protected Iterable<Block> getKnownBlocks() {
        // 直接比对 RegistryObject 引用，不要在类加载期调用 .get()，否则会过早触发注册表检查
        return ModBlocks.BLOCKS.getEntries().stream()
                .map(net.minecraftforge.registries.RegistryObject::get)
                ::iterator;
    }
}
