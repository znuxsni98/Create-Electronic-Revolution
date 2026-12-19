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
 * JEI（以及通过 EMI 内置 JEI 桥接的 EMI）拖入支持：
 * 可直接将物品或机械动力过滤器拖放到主控台节点、物品选择浮层或空白画布上。
 */
@JeiPlugin
public class CerJeiPlugin implements IModPlugin {

    private static final ResourceLocation UID =
            new ResourceLocation(CreateElectronicRevolution.MOD_ID, "jei_plugin");

    @Override
    public ResourceLocation getPluginUid() {
        return UID;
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
