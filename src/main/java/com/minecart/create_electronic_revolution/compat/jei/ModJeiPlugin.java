package com.minecart.create_electronic_revolution.compat.jei;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.minecart.create_electronic_revolution.gui.container.screen.ControlTerminalScreen;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * JEI 插件入口（唯一 @JeiPlugin，同时通过 EMI 内置 JEI 桥接兼容 EMI）。
 * 支持直接从 JEI/EMI 拖入普通物品与机械动力过滤器到主控台节点及物品选择抽屉。
 *
 * <p>本类只能由 JEI 通过 {@code @JeiPlugin} 注解扫描发现，绝不能被 ClientSetup / 主类主动引用。</p>
 */
@JeiPlugin
public class ModJeiPlugin implements IModPlugin {

    @Override
    public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(CreateElectronicRevolution.MOD_ID, "jei_plugin");
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGhostIngredientHandler(ControlTerminalScreen.class, new IGhostIngredientHandler<>() {
            @Override
            public <I> List<Target<I>> getTargetsTyped(ControlTerminalScreen gui, ITypedIngredient<I> ingredient, boolean doStart) {
                ItemStack stack = ingredient.getIngredient(VanillaTypes.ITEM_STACK).orElse(ItemStack.EMPTY);
                if (stack.isEmpty()) {
                    return Collections.emptyList();
                }
                List<ControlTerminalScreen.ItemDropTarget> rawTargets = gui.collectItemDropTargets();
                if (rawTargets.isEmpty()) {
                    return Collections.emptyList();
                }
                List<Target<I>> targets = new ArrayList<>(rawTargets.size());
                for (ControlTerminalScreen.ItemDropTarget dt : rawTargets) {
                    targets.add(new Target<>() {
                        @Override
                        public Rect2i getArea() {
                            return dt.area();
                        }

                        @Override
                        public void accept(I ignored) {
                            dt.onDrop().accept(stack.copy());
                        }
                    });
                }
                return targets;
            }

            @Override
            public void onComplete() {
            }
        });
    }
}
