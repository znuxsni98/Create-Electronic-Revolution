package com.minecart.create_electronic_revolution.init.sound;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 音效注册中心。
 *
 * <p>注册完 SoundEvent 之后，还需要在 {@code assets/create_electronic_revolution/sounds.json}
 * 里把事件名映射到实际音频文件，否则播放时只会得到「找不到音效」的警告。</p>
 */
public class ModSounds {

    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, CreateElectronicRevolution.MOD_ID);

    public static void register(IEventBus eventBus) {
        SOUNDS.register(eventBus);
    }
}
