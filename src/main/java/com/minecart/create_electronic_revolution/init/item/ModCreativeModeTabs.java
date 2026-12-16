package com.minecart.create_electronic_revolution.init.item;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * 创造模式物品栏标签页注册。
 *
 * <p>标签标题的翻译键遵循惯例：{@code itemGroup.<标签注册名>}，
 * 记得同步补到 {@code assets/create_electronic_revolution/lang/*.json}。</p>
 */
public class ModCreativeModeTabs {

    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, CreateElectronicRevolution.MOD_ID);

    /** 本模组的主标签页。图标暂时用原版物品占位，等到有标志性物品时再替换。 */
    public static final RegistryObject<CreativeModeTab> MAIN_TAB =
            CREATIVE_MODE_TABS.register("main_tab", () -> CreativeModeTab.builder()
                    .icon(() -> new ItemStack(Items.REDSTONE))
                    .title(Component.translatable("itemGroup.create_electronic_revolution.main_tab"))
                    .displayItems((parameters, output) -> {
                        // TODO: 用 output.accept(ModItems.XXX.get()) 逐个添加物品。
                        // 本模组采用手动收录方式，注册了物品不会自动出现在标签页里。
                    })
                    .build());

    public static void register(IEventBus eventBus) {
        CREATIVE_MODE_TABS.register(eventBus);
    }
}
