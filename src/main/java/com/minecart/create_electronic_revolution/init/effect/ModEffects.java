package com.minecart.create_electronic_revolution.init.effect;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import net.minecraft.world.effect.MobEffect;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 状态效果（药水效果）注册中心。
 *
 * <p>新增效果后记得补两个资源：
 * {@code assets/<modid>/textures/mob_effect/<效果名>.png}（图标）与
 * {@code assets/<modid>/lang} 里的 {@code effect.<modid>.<效果名>} 翻译键。</p>
 */
public class ModEffects {

    public static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, CreateElectronicRevolution.MOD_ID);

    public static void register(IEventBus eventBus) {
        EFFECTS.register(eventBus);
    }
}
