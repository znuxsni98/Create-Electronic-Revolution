package com.minecart.create_electronic_revolution.init;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import net.minecraft.core.particles.ParticleType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 粒子类型注册中心。
 *
 * <p>客户端还需要两样东西才能看见自定义粒子：
 * 一个是 {@code assets/<modid>/particles/<粒子名>.json} 粒子定义，
 * 另一个是在 {@code client/ClientSetup} 里用 {@code RegisterParticleProvidersEvent} 绑定工厂。</p>
 */
public class ModParticles {

    public static final DeferredRegister<ParticleType<?>> PARTICLE_TYPES =
            DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, CreateElectronicRevolution.MOD_ID);

    public static void register(IEventBus eventBus) {
        PARTICLE_TYPES.register(eventBus);
    }
}
