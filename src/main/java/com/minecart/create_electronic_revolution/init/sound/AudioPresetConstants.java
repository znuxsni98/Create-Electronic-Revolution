package com.minecart.create_electronic_revolution.init.sound;

/**
 * 双端共享的警报声预设常量表（无任何客户端类依赖，确保专用服务端安全加载）。
 */
public final class AudioPresetConstants {

    public static final String[] SIREN_MODE_NAMES = {
            "空袭警报",
            "核打击警报",
            "生化警报"
    };

    public static final String[] SIREN_MODE_DESCS = {
            "三段起伏防空警报 · 单周期循环",
            "重型核打击警戒鸣响 · 单周期循环",
            "低沉生化泄漏警报 · 单周期循环"
    };

    public static final String[] BEACON_SOUND_NAMES = {
            "静音 (仅灯光)",
            "设施脉冲警报",
            "设施双频警报",
            "[现实] NFPA T3 三连火警",
            "[现实] 潜艇 Klaxon 号角",
            "[现实] 危化高频颤音警报",
            "[现实] 高压电弧急促蜂鸣",
            "[游戏] 收容失效重型号角",
            "[游戏] 核心熔毁急促扫频",
            "[游戏] 星舰红色警戒扫频",
            "[游戏] 安保双连雷达锁定"
    };

    private AudioPresetConstants() {}
}
