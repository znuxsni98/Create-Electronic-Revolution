package com.minecart.create_electronic_revolution.compat.jei;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import net.minecraft.resources.ResourceLocation;

/**
 * JEI 插件入口（空壳）。
 *
 * <p><b>本类只能由 JEI 通过 {@code @JeiPlugin} 注解扫描发现，
 * 绝不能被 {@code ClientSetup} / 主类这类必然加载的类引用。</b>
 * 因为 JEI 在 {@code build.gradle} 里是 {@code compileOnly}，
 * 正式环境没装 JEI 时主动引用会直接 {@code NoClassDefFoundError} 崩启动。
 * 注解扫描用 ASM 读注解、不加载类，正好满足这个约束。</p>
 */
@JeiPlugin
public class ModJeiPlugin implements IModPlugin {

    @Override
    public ResourceLocation getPluginUid() {
        // ResourceLocation(String,String) 在 1.20.1 已标记待删除，改用静态工厂
        return ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "jei_plugin");
    }

    // TODO: 需要时重写 registerCategories / registerRecipes / registerRecipeCatalysts
}
