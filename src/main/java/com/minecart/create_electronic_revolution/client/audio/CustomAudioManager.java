package com.minecart.create_electronic_revolution.client.audio;

import net.minecraft.Util;
import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.fml.loading.FMLPaths;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 客户端自定义音频管理器：
 * 1. 支持从 config/create_electronic_revolution/audio/ 目录导入外部 .wav 音频文件；
 * 2. 内置单周期无缝循环防空警报（空袭/核打击/生化）与旋转警报灯专属设施警报（脉冲/双频）；
 * 3. 全局遵循 Minecraft 「主音量 × 唱片机/音符盒」音量控制，并按玩家与音源距离实时衰减音量。
 */
public final class CustomAudioManager {

    private static final float SAMPLE_RATE = 22050.0F;
    private static final AudioFormat PCM_FORMAT = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);
    private static final String RESOURCE_AUDIO_ROOT = "/assets/create_electronic_revolution/audio/";

    public static final String[] BUILTIN_SPEAKER_IDS = {
            "builtin:chime",
            "builtin:beep",
            "builtin:alarm_pulse",
            "builtin:startup",
            "builtin:shutdown",
            "builtin:click_relay"
    };

    public static final String[] BUILTIN_SPEAKER_LABELS = {
            "[内置] 广播提示音",
            "[内置] 电子滴声",
            "[内置] 故障双音警报",
            "[内置] 主机开机自检音",
            "[内置] 停机泄压音",
            "[内置] 继电器吸合声"
    };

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

    private static final Map<String, String> RESOURCE_WAV_MAP = Map.of(
            "siren:0", "siren_air_raid.wav",
            "siren:1", "siren_nuclear.wav",
            "siren:2", "siren_biohazard.wav",
            "beacon:1", "siren_facility_pulse.wav",
            "beacon:2", "siren_facility_horn.wav"
    );

    private static final Map<String, byte[]> SYNTH_CACHE = new ConcurrentHashMap<>();
    private static final Map<BlockPos, ActiveSource> ACTIVE_SOURCES = new ConcurrentHashMap<>();
    private static Clip previewClip = null;
    private static volatile boolean gamePaused = false;

    private static class ActiveSource {
        Clip clip;
        String trackKey;
        boolean loop;
        float baseVolume;
        float maxRange;
    }

    private CustomAudioManager() {}

    public static Path getAudioDirectory() {
        Path dir = FMLPaths.CONFIGDIR.get().resolve("create_electronic_revolution").resolve("audio");
        try {
            if (!Files.exists(dir)) {
                Files.createDirectories(dir);
                Path readme = dir.resolve("README.txt");
                String text = "将 16-bit PCM 格式的 .wav 音频文件放入此目录，即可在游戏内的【工业音响】界面刷新并导入播放。\n"
                        + "Place 16-bit PCM .wav audio files in this folder, then click Refresh in the Industrial Speaker GUI.\n";
                Files.writeString(readme, text, StandardCharsets.UTF_8);
            }
        } catch (IOException ignored) {
        }
        return dir;
    }

    public static void openAudioFolder() {
        Path dir = getAudioDirectory();
        Util.getPlatform().openUri(dir.toUri());
    }

    public static List<String> listAvailableTrackIds() {
        List<String> list = new ArrayList<>();
        Collections.addAll(list, BUILTIN_SPEAKER_IDS);
        Path dir = getAudioDirectory();
        File[] files = dir.toFile().listFiles();
        if (files != null) {
            List<String> custom = new ArrayList<>();
            for (File f : files) {
                if (f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(".wav")) {
                    custom.add("file:" + f.getName());
                }
            }
            Collections.sort(custom);
            list.addAll(custom);
        }
        return list;
    }

    public static String getTrackDisplayName(String trackId) {
        if (trackId == null || trackId.isEmpty()) return BUILTIN_SPEAKER_LABELS[0];
        for (int i = 0; i < BUILTIN_SPEAKER_IDS.length; i++) {
            if (BUILTIN_SPEAKER_IDS[i].equals(trackId)) {
                return BUILTIN_SPEAKER_LABELS[i];
            }
        }
        if (trackId.startsWith("file:")) {
            return "[导入] " + trackId.substring(5);
        }
        return trackId;
    }

    public static synchronized void playSpeakerTrack(BlockPos pos, String trackId, float volume, boolean loop) {
        playSpeakerTrack(pos, trackId, volume, loop, 48.0F);
    }

    public static synchronized void playSpeakerTrack(BlockPos pos, String trackId, float volume, boolean loop, float maxRange) {
        BlockPos key = pos.immutable();
        String safeTrack = (trackId == null || trackId.isEmpty()) ? BUILTIN_SPEAKER_IDS[0] : trackId;
        float clampedVol = Math.max(0.05F, Math.min(1.5F, volume));

        ActiveSource existing = ACTIVE_SOURCES.get(key);
        if (loop && existing != null && existing.loop && safeTrack.equals(existing.trackKey)
                && existing.clip != null && existing.clip.isRunning()) {
            existing.baseVolume = clampedVol;
            existing.maxRange = Math.max(8.0F, Math.min(128.0F, maxRange));
            applyDistanceGain(existing.clip, key, clampedVol, existing.maxRange);
            return;
        }

        stopAt(key);
        float clampedRange = Math.max(8.0F, Math.min(128.0F, maxRange));

        // C.A.S.S.I.E. 语音广播：未命中磁盘/内存缓存时自动后台预生成并写入持久缓存，生成完毕后再流畅播放，避免长广播卡顿主线程
        if (safeTrack.startsWith("cassie:")) {
            String script = safeTrack.substring(7);
            if (!CassieVoiceEngine.isCached(script)) {
                CassieVoiceEngine.pregenerateAsync(script, pcm -> {
                    if (pcm != null && pcm.length > 0) {
                        Minecraft mc = Minecraft.getInstance();
                        mc.execute(() -> playPcmAt(key, safeTrack, pcm, clampedVol, loop, clampedRange));
                    }
                }, null);
                return;
            }
        }

        Clip clip = openClipForTrack(safeTrack);
        if (clip == null) return;
        startClipAt(key, safeTrack, clip, clampedVol, loop, clampedRange);
    }

    private static synchronized void playPcmAt(BlockPos key, String trackKey, byte[] pcm,
                                               float volume, boolean loop, float maxRange) {
        try {
            stopAt(key);
            try (AudioInputStream ais = new AudioInputStream(
                    new ByteArrayInputStream(pcm), PCM_FORMAT, pcm.length / 2)) {
                Clip clip = AudioSystem.getClip();
                clip.open(ais);
                startClipAt(key, trackKey, clip, volume, loop, maxRange);
            }
        } catch (Exception ignored) {
        }
    }

    private static void startClipAt(BlockPos key, String trackKey, Clip clip,
                                    float volume, boolean loop, float maxRange) {
        applyDistanceGain(clip, key, volume, maxRange);
        ActiveSource src = new ActiveSource();
        src.clip = clip;
        src.trackKey = trackKey;
        src.loop = loop;
        src.baseVolume = volume;
        src.maxRange = maxRange;
        ACTIVE_SOURCES.put(key, src);

        if (!gamePaused) {
            if (loop) {
                clip.loop(Clip.LOOP_CONTINUOUSLY);
            } else {
                clip.start();
            }
        }
    }

    /** 供编辑器内语音播报节点设置窗口「试听播报」使用（当前使用 Minecraft 自带讲述人） */
    public static void playCassiePreview(String script) {
        playCassieBroadcast(null, script, 1.0F, 128.0F);
    }

    public static synchronized void updateSiren(BlockPos pos, boolean active, int sirenMode, float volume, float speedRpm) {
        BlockPos key = pos.immutable();
        if (!active) {
            stopAt(key);
            return;
        }
        int mode = Math.max(0, Math.min(SIREN_MODE_NAMES.length - 1, sirenMode));
        String trackKey = "siren:" + mode;
        float speedFactor = Math.max(0.70F, Math.min(1.15F, 0.70F + (Math.abs(speedRpm) / 256.0F) * 0.45F));
        float effectiveVol = Math.max(0.05F, Math.min(1.5F, volume * speedFactor));

        ActiveSource existing = ACTIVE_SOURCES.get(key);
        if (existing != null && trackKey.equals(existing.trackKey) && existing.clip != null && existing.clip.isOpen()) {
            existing.baseVolume = effectiveVol;
            applyDistanceGain(existing.clip, key, effectiveVol, 96.0F);
            if (!existing.clip.isRunning()) {
                existing.clip.loop(Clip.LOOP_CONTINUOUSLY);
            }
            return;
        }

        stopAt(key);
        Clip clip = openClipForTrack(trackKey);
        if (clip == null) return;

        applyDistanceGain(clip, key, effectiveVol, 96.0F);
        ActiveSource src = new ActiveSource();
        src.clip = clip;
        src.trackKey = trackKey;
        src.loop = true;
        src.baseVolume = effectiveVol;
        src.maxRange = 96.0F;
        ACTIVE_SOURCES.put(key, src);
        if (!gamePaused) {
            clip.loop(Clip.LOOP_CONTINUOUSLY);
        }
    }

    /**
     * 更新旋转警报灯的配套设施警报声（模式 0=静音，1=设施脉冲警报，2=设施双频警报）。
     */
    public static synchronized void updateBeacon(BlockPos pos, boolean active, int soundMode, float volume) {
        BlockPos key = pos.immutable();
        if (!active || soundMode <= 0) {
            stopAt(key);
            return;
        }
        int mode = Math.max(1, Math.min(BEACON_SOUND_NAMES.length - 1, soundMode));
        String trackKey = "beacon:" + mode;
        float clampedVol = Math.max(0.05F, Math.min(1.5F, volume));

        ActiveSource existing = ACTIVE_SOURCES.get(key);
        if (existing != null && trackKey.equals(existing.trackKey) && existing.clip != null && existing.clip.isOpen()) {
            existing.baseVolume = clampedVol;
            applyDistanceGain(existing.clip, key, clampedVol, 48.0F);
            if (!existing.clip.isRunning()) {
                existing.clip.loop(Clip.LOOP_CONTINUOUSLY);
            }
            return;
        }

        stopAt(key);
        Clip clip = openClipForTrack(trackKey);
        if (clip == null) return;

        applyDistanceGain(clip, key, clampedVol, 48.0F);
        ActiveSource src = new ActiveSource();
        src.clip = clip;
        src.trackKey = trackKey;
        src.loop = true;
        src.baseVolume = clampedVol;
        src.maxRange = 48.0F;
        ACTIVE_SOURCES.put(key, src);
        if (!gamePaused) {
            clip.loop(Clip.LOOP_CONTINUOUSLY);
        }
    }

    public static synchronized void tickAttenuation(BlockPos pos) {
        ActiveSource src = ACTIVE_SOURCES.get(pos);
        if (src == null || src.clip == null) return;
        if (!src.loop && !src.clip.isRunning() && src.clip.getFramePosition() >= src.clip.getFrameLength()) {
            stopAt(pos);
            return;
        }
        applyDistanceGain(src.clip, pos, src.baseVolume, src.maxRange);
    }

    public static synchronized void stopAt(BlockPos pos) {
        ActiveSource src = ACTIVE_SOURCES.remove(pos);
        if (src != null && src.clip != null) {
            try {
                src.clip.stop();
                src.clip.close();
            } catch (Exception ignored) {
            }
        }
    }

    private static String lastNarratorText = "";
    private static long lastNarratorTimeMs = 0L;
    private static boolean narratorClearedOnTitle = false;

    public static synchronized void stopNarrator() {
        lastNarratorText = "";
        try {
            com.mojang.text2speech.Narrator narrator = com.mojang.text2speech.Narrator.getNarrator();
            if (narrator != null && narrator.active()) {
                narrator.clear();
            }
        } catch (Throwable ignored) {
        }
    }

    /** 语音合成播报（未完成）：当前暂用 Minecraft 自带讲述人朗读，保留 CassieVoiceEngine 代码供后续完善。 */
    public static synchronized void playCassieBroadcast(BlockPos pos, String script, float volume, float maxRange) {
        if (script == null || script.isBlank()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || mc.player == null || mc.isPaused()) {
            return;
        }
        String clean = CassieVoiceEngine.extractSubtitle(script);
        String toSpeak = (clean == null || clean.isBlank()) ? script.trim() : clean.trim();
        if (toSpeak.isEmpty()) return;
        long nowMs = System.currentTimeMillis();
        if (toSpeak.equals(lastNarratorText) && nowMs - lastNarratorTimeMs < 8000L) {
            return;
        }
        if (nowMs - lastNarratorTimeMs < 2500L) {
            return;
        }
        lastNarratorText = toSpeak;
        lastNarratorTimeMs = nowMs;
        narratorClearedOnTitle = false;
        try {
            com.mojang.text2speech.Narrator narrator = com.mojang.text2speech.Narrator.getNarrator();
            if (narrator != null && narrator.active()) {
                narrator.say(toSpeak, true);
            }
        } catch (Throwable ignored) {
        }
    }

    public static synchronized void previewTrack(String trackId, float volume) {
        stopPreview();
        Clip clip = openClipForTrack(trackId);
        if (clip == null) return;
        setClipGain(clip, Math.max(0.05F, Math.min(1.0F, volume)));
        previewClip = clip;
        clip.start();
    }

    public static synchronized void previewSiren(int sirenMode, float volume) {
        stopPreview();
        int mode = Math.max(0, Math.min(SIREN_MODE_NAMES.length - 1, sirenMode));
        Clip clip = openClipForTrack("siren:" + mode);
        if (clip == null) return;
        setClipGain(clip, Math.max(0.05F, Math.min(1.0F, volume)));
        previewClip = clip;
        clip.start();
    }

    public static synchronized void previewBeacon(int soundMode, float volume) {
        stopPreview();
        if (soundMode <= 0) return;
        int mode = Math.max(1, Math.min(BEACON_SOUND_NAMES.length - 1, soundMode));
        Clip clip = openClipForTrack("beacon:" + mode);
        if (clip == null) return;
        setClipGain(clip, Math.max(0.05F, Math.min(1.0F, volume)));
        previewClip = clip;
        clip.start();
    }

    public static synchronized void stopPreview() {
        if (previewClip != null) {
            try {
                previewClip.stop();
                previewClip.close();
            } catch (Exception ignored) {
            }
            previewClip = null;
        }
    }

    /**
     * 读取 Minecraft 全局「主音量 × 唱片机/音符盒」音量倍率（0.0 ~ 1.0）。
     */
    public static float getGlobalJukeboxVolume() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null) {
            return 1.0F;
        }
        float master = mc.options.getSoundSourceVolume(SoundSource.MASTER);
        float records = mc.options.getSoundSourceVolume(SoundSource.RECORDS);
        return Math.max(0.0F, Math.min(1.0F, master * records));
    }

    private static void applyDistanceGain(Clip clip, BlockPos pos, float baseVolume, float maxRange) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        float gain = baseVolume;
        if (player != null) {
            double dist = Math.sqrt(player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5));
            if (dist >= maxRange) {
                gain = 0.0F;
            } else {
                float ratio = (float) (1.0 - dist / maxRange);
                gain = baseVolume * ratio * ratio;
            }
        }
        setClipGain(clip, gain);
    }

    private static void setClipGain(Clip clip, float linearVolume) {
        try {
            if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                FloatControl ctrl = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
                float globalScale = getGlobalJukeboxVolume();
                float effective = linearVolume * globalScale;
                if (effective <= 0.0005F) {
                    ctrl.setValue(ctrl.getMinimum());
                    return;
                }
                float clamped = Math.max(0.0005F, Math.min(1.5F, effective));
                float db = (float) (20.0 * Math.log10(clamped));
                db = Math.max(ctrl.getMinimum(), Math.min(ctrl.getMaximum(), db));
                ctrl.setValue(db);
            }
        } catch (Exception ignored) {
        }
    }

    private static Clip openClipFromStream(InputStream rawStream) throws Exception {
        try (AudioInputStream raw = AudioSystem.getAudioInputStream(new BufferedInputStream(rawStream))) {
            AudioFormat baseFmt = raw.getFormat();
            AudioFormat decodedFmt = new AudioFormat(
                    AudioFormat.Encoding.PCM_SIGNED,
                    baseFmt.getSampleRate(),
                    16,
                    baseFmt.getChannels(),
                    baseFmt.getChannels() * 2,
                    baseFmt.getSampleRate(),
                    false
            );
            try (AudioInputStream decoded = AudioSystem.getAudioInputStream(decodedFmt, raw)) {
                Clip clip = AudioSystem.getClip();
                clip.open(decoded);
                return clip;
            }
        }
    }

    private static Clip openClipForTrack(String trackKey) {
        try {
            if (trackKey != null && trackKey.startsWith("file:")) {
                String fileName = trackKey.substring(5);
                if (fileName.contains("..") || fileName.contains("/") || fileName.contains("\\")) {
                    return null;
                }
                Path path = getAudioDirectory().resolve(fileName);
                if (!Files.exists(path)) return null;
                try (InputStream fis = Files.newInputStream(path)) {
                    return openClipFromStream(fis);
                }
            }

            if (trackKey != null && RESOURCE_WAV_MAP.containsKey(trackKey)) {
                String resPath = RESOURCE_AUDIO_ROOT + RESOURCE_WAV_MAP.get(trackKey);
                try (InputStream res = CustomAudioManager.class.getResourceAsStream(resPath)) {
                    if (res != null) {
                        return openClipFromStream(res);
                    }
                }
                return null;
            }

            if (trackKey != null && trackKey.startsWith("cassie:")) {
                byte[] pcm = CassieVoiceEngine.synthesizeSentence(trackKey.substring(7));
                if (pcm == null || pcm.length == 0) return null;
                try (AudioInputStream ais = new AudioInputStream(
                        new ByteArrayInputStream(pcm), PCM_FORMAT, pcm.length / 2)) {
                    Clip clip = AudioSystem.getClip();
                    clip.open(ais);
                    return clip;
                }
            }

            byte[] pcm = SYNTH_CACHE.computeIfAbsent(trackKey, CustomAudioManager::synthesizeTrack);
            if (pcm == null || pcm.length == 0) return null;
            try (AudioInputStream ais = new AudioInputStream(
                    new ByteArrayInputStream(pcm), PCM_FORMAT, pcm.length / 2)) {
                Clip clip = AudioSystem.getClip();
                clip.open(ais);
                return clip;
            }
        } catch (Exception ignored) {
            return null;
        }
    }

    private static byte[] synthesizeTrack(String key) {
        if ("builtin:beep".equals(key)) return genBeep();
        if ("builtin:chime".equals(key)) return genChime();
        if ("builtin:alarm_pulse".equals(key)) return genAlarmPulse();
        if ("builtin:startup".equals(key)) return genStartup();
        if ("builtin:shutdown".equals(key)) return genShutdown();
        if ("builtin:click_relay".equals(key)) return genClickRelay();
        if ("beacon:3".equals(key)) return genBeaconNfpaT3();
        if ("beacon:4".equals(key)) return genBeaconSubmarineKlaxon();
        if ("beacon:5".equals(key)) return genBeaconHazmatWarble();
        if ("beacon:6".equals(key)) return genBeaconArcFault();
        if ("beacon:7".equals(key)) return genBeaconContainmentHorn();
        if ("beacon:8".equals(key)) return genBeaconMeltdownSweep();
        if ("beacon:9".equals(key)) return genBeaconRedAlert();
        if ("beacon:10".equals(key)) return genBeaconSecurityBreach();
        return genChime();
    }

    /** 通用工业喇叭大厅混响（赋予警报空间纵深与真实厂房回声） */
    private static void addIndustrialReverb(double[] buf, double mix) {
        int[] taps = {
                (int) (SAMPLE_RATE * 0.058),
                (int) (SAMPLE_RATE * 0.119),
                (int) (SAMPLE_RATE * 0.193),
                (int) (SAMPLE_RATE * 0.287)
        };
        double[] gains = {0.42 * mix, 0.30 * mix, 0.20 * mix, 0.13 * mix};
        for (int k = 0; k < taps.length; k++) {
            int d = taps[k];
            double g = gains[k];
            for (int i = d; i < buf.length; i++) {
                buf[i] = Math.max(-0.98, Math.min(0.98, buf[i] + buf[i - d] * g));
            }
        }
    }

    /** 柔和多谐波铜管/号角锯齿合成（无刺耳混叠，厚重有冲击力） */
    private static double hornWave(double phase, int harmonics) {
        double sum = 0.0;
        for (int h = 1; h <= harmonics; h++) {
            sum += Math.sin(phase * h) / Math.pow(h, 0.85);
        }
        return sum * 0.52;
    }

    /** 现实：国际 ISO 8201 / NFPA Temporal-3 火警（强穿透三连电子号角 + 建筑混响） */
    private static byte[] genBeaconNfpaT3() {
        double dur = 4.0;
        int n = (int) (SAMPLE_RATE * dur);
        double[] buf = new double[n];
        double p1 = 0, p2 = 0;
        for (int i = 0; i < n; i++) {
            double t = i / SAMPLE_RATE;
            double local = -1.0;
            if (t < 0.50) local = t;
            else if (t >= 1.00 && t < 1.50) local = t - 1.00;
            else if (t >= 2.00 && t < 2.50) local = t - 2.00;
            if (local >= 0.0) {
                double env = Math.min(1.0, local / 0.008) * Math.min(1.0, (0.50 - local) / 0.015);
                // 真实火警号角：520Hz 基频 + 失谐双声部 + 2950Hz 压电穿透峰
                p1 += 2 * Math.PI * 520.0 / SAMPLE_RATE;
                p2 += 2 * Math.PI * 523.5 / SAMPLE_RATE;
                double body = hornWave(p1, 6) * 0.55 + hornWave(p2, 5) * 0.45;
                double piezo = Math.sin(2 * Math.PI * 2950.0 * t) * 0.22;
                buf[i] = Math.tanh((body + piezo) * 1.85) * 0.72 * env;
            }
        }
        addIndustrialReverb(buf, 0.42);
        return encodePcm(buf);
    }

    /** 现实：潜艇/舰船经典 Klaxon「阿乌嘎」机械振膜号角（厚重低频起振 + 嘶哑金属共鸣） */
    private static byte[] genBeaconSubmarineKlaxon() {
        double dur = 2.0;
        int n = (int) (SAMPLE_RATE * dur);
        double[] buf = new double[n];
        double p1 = 0, p2 = 0, pSub = 0;
        for (int i = 0; i < n; i++) {
            double t = i / SAMPLE_RATE;
            if (t < 1.32) {
                double freq;
                if (t < 0.24) {
                    double u = t / 0.24;
                    freq = 135.0 + 285.0 * (u * u);
                } else if (t < 0.78) {
                    freq = 420.0 + Math.sin(t * 42.0) * 18.0;
                } else {
                    double u = (t - 0.78) / 0.54;
                    freq = 420.0 - 275.0 * Math.pow(u, 0.85);
                }
                double env = Math.min(1.0, t / 0.022) * Math.min(1.0, (1.32 - t) / 0.09);
                p1 += 2 * Math.PI * freq / SAMPLE_RATE;
                p2 += 2 * Math.PI * (freq * 1.012) / SAMPLE_RATE;
                pSub += 2 * Math.PI * (freq * 0.5) / SAMPLE_RATE;
                // 机械振膜高频鼻音共振（880Hz 调制）
                double rasp = 0.82 + 0.18 * Math.sin(2 * Math.PI * 95.0 * t);
                double raw = (hornWave(p1, 8) + hornWave(p2, 7) * 0.7 + Math.sin(pSub) * 0.45) * rasp;
                buf[i] = Math.tanh(raw * 2.1) * 0.76 * env;
            }
        }
        addIndustrialReverb(buf, 0.50);
        return encodePcm(buf);
    }

    /** 现实：化工厂/毒气泄漏高危双声部颤音警笛（极具紧迫感） */
    private static byte[] genBeaconHazmatWarble() {
        double dur = 1.6;
        int n = (int) (SAMPLE_RATE * dur);
        double[] buf = new double[n];
        double p1 = 0, p2 = 0;
        for (int i = 0; i < n; i++) {
            double t = i / SAMPLE_RATE;
            double mod = Math.sin(2 * Math.PI * 8.5 * t);
            double f1 = 840.0 + 260.0 * mod;
            double f2 = 630.0 + 195.0 * mod;
            p1 += 2 * Math.PI * f1 / SAMPLE_RATE;
            p2 += 2 * Math.PI * f2 / SAMPLE_RATE;
            double gate = (t < 1.38) ? Math.min(1.0, t / 0.015) * Math.min(1.0, (1.38 - t) / 0.06) : 0.0;
            double raw = hornWave(p1, 5) * 0.68 + hornWave(p2, 4) * 0.42;
            buf[i] = Math.tanh(raw * 1.75) * 0.68 * gate;
        }
        addIndustrialReverb(buf, 0.38);
        return encodePcm(buf);
    }

    /** 现实：高压电力室/弧光故障压电三连急促告警 + 60Hz 交流电嗡鸣 */
    private static byte[] genBeaconArcFault() {
        double dur = 1.1;
        int n = (int) (SAMPLE_RATE * dur);
        double[] buf = new double[n];
        for (int i = 0; i < n; i++) {
            double t = i / SAMPLE_RATE;
            double env = 0.0;
            double freq = 2150.0;
            if (t < 0.13) {
                env = Math.min(1.0, t / 0.005) * Math.min(1.0, (0.13 - t) / 0.01);
                freq = 2150.0;
            } else if (t >= 0.18 && t < 0.31) {
                double lt = t - 0.18;
                env = Math.min(1.0, lt / 0.005) * Math.min(1.0, (0.13 - lt) / 0.01);
                freq = 1620.0;
            } else if (t >= 0.36 && t < 0.56) {
                double lt = t - 0.36;
                env = Math.min(1.0, lt / 0.005) * Math.min(1.0, (0.20 - lt) / 0.015);
                freq = 2150.0;
            }
            double hum = (Math.sin(2 * Math.PI * 120.0 * t) * 0.12 + Math.sin(2 * Math.PI * 240.0 * t) * 0.08);
            double beep = env > 0 ? Math.tanh((Math.sin(2 * Math.PI * freq * t) * 0.75
                    + Math.sin(2 * Math.PI * freq * 1.5 * t) * 0.30) * 1.5) * 0.65 * env : 0.0;
            buf[i] = Math.max(-0.95, Math.min(0.95, beep + hum * (env > 0 ? 1.0 : 0.35)));
        }
        addIndustrialReverb(buf, 0.32);
        return encodePcm(buf);
    }

    /** 游戏（参考 SCP / 黑山基地）：收容失效深沉三声部工业雾号 + 长走廊金属混响 */
    private static byte[] genBeaconContainmentHorn() {
        double dur = 3.6;
        int n = (int) (SAMPLE_RATE * dur);
        double[] buf = new double[n];
        double p1 = 0, p2 = 0, p3 = 0, pSub = 0;
        for (int i = 0; i < n; i++) {
            double t = i / SAMPLE_RATE;
            double env = 0.0;
            double bend = 1.0;
            if (t < 1.10) {
                env = Math.min(1.0, t / 0.07) * Math.min(1.0, (1.10 - t) / 0.22);
                bend = 1.0 - 0.035 * (t / 1.10);
            } else if (t >= 1.38 && t < 2.55) {
                double lt = t - 1.38;
                env = Math.min(1.0, lt / 0.07) * Math.min(1.0, (1.17 - lt) / 0.26);
                bend = 1.0 - 0.055 * (lt / 1.17);
            }
            if (env > 0.0) {
                // 不协和低沉压迫感三和弦雾号（110Hz + 155.5Hz 增四度 + 221Hz 失谐）
                p1 += 2 * Math.PI * (110.0 * bend) / SAMPLE_RATE;
                p2 += 2 * Math.PI * (155.56 * bend) / SAMPLE_RATE;
                p3 += 2 * Math.PI * (221.4 * bend) / SAMPLE_RATE;
                pSub += 2 * Math.PI * (55.0 * bend) / SAMPLE_RATE;
                double tremor = 0.90 + 0.10 * Math.sin(2 * Math.PI * 11.0 * t);
                double raw = hornWave(p1, 9) * 0.62 + hornWave(p2, 7) * 0.48
                        + hornWave(p3, 6) * 0.34 + Math.sin(pSub) * 0.48;
                buf[i] = Math.tanh(raw * 1.95) * 0.76 * env * tremor;
            }
        }
        addIndustrialReverb(buf, 0.72);
        return encodePcm(buf);
    }

    /** 游戏（参考科幻反应堆核心熔毁）：重低音心跳脉冲 + 急促尖啸上升扫频 */
    private static byte[] genBeaconMeltdownSweep() {
        double dur = 1.5;
        int n = (int) (SAMPLE_RATE * dur);
        double[] buf = new double[n];
        double p1 = 0, p2 = 0, pSub = 0;
        for (int i = 0; i < n; i++) {
            double t = i / SAMPLE_RATE;
            double cyc = (t % 0.75) / 0.75;
            double freq = 240.0 + 1080.0 * Math.pow(cyc, 1.45);
            p1 += 2 * Math.PI * freq / SAMPLE_RATE;
            p2 += 2 * Math.PI * (freq * 1.018) / SAMPLE_RATE;
            double subFreq = 85.0 * Math.pow(0.45, cyc);
            pSub += 2 * Math.PI * subFreq / SAMPLE_RATE;
            double env = Math.min(1.0, cyc / 0.03) * Math.min(1.0, (1.0 - cyc) / 0.08);
            double subEnv = Math.exp(-cyc * 6.0);
            double raw = (hornWave(p1, 6) * 0.6 + hornWave(p2, 5) * 0.45) * env + Math.sin(pSub) * 0.55 * subEnv;
            buf[i] = Math.tanh(raw * 1.85) * 0.74;
        }
        addIndustrialReverb(buf, 0.48);
        return encodePcm(buf);
    }

    /** 游戏（参考星舰/太空站红色警戒）：经典金属双段上扬 Klaxon 急鸣 */
    private static byte[] genBeaconRedAlert() {
        double dur = 1.8;
        int n = (int) (SAMPLE_RATE * dur);
        double[] buf = new double[n];
        double p1 = 0, p2 = 0;
        for (int i = 0; i < n; i++) {
            double t = i / SAMPLE_RATE;
            double local = -1.0;
            if (t < 0.48) local = t / 0.48;
            else if (t >= 0.60 && t < 1.08) local = (t - 0.60) / 0.48;
            if (local >= 0.0) {
                // 经典星舰 Red Alert：从 410Hz 急速拉升至 1060Hz 后短促收尾
                double freq = 410.0 + 650.0 * Math.pow(Math.sin(local * Math.PI * 0.72), 1.2);
                p1 += 2 * Math.PI * freq / SAMPLE_RATE;
                p2 += 2 * Math.PI * (freq * 1.50) / SAMPLE_RATE;
                double env = Math.min(1.0, local / 0.05) * Math.min(1.0, (1.0 - local) / 0.10);
                double raw = hornWave(p1, 7) * 0.68 + hornWave(p2, 4) * 0.36;
                buf[i] = Math.tanh(raw * 1.90) * 0.72 * env;
            }
        }
        addIndustrialReverb(buf, 0.52);
        return encodePcm(buf);
    }

    /** 游戏（参考潜行/设施安保入侵）：锐利战术雷达双连锁定 + 低频警报底脉冲 */
    private static byte[] genBeaconSecurityBreach() {
        double dur = 1.1;
        int n = (int) (SAMPLE_RATE * dur);
        double[] buf = new double[n];
        double p = 0;
        for (int i = 0; i < n; i++) {
            double t = i / SAMPLE_RATE;
            double env = 0.0;
            double freq = 1150.0;
            if (t < 0.16) {
                env = Math.min(1.0, t / 0.006) * Math.min(1.0, (0.16 - t) / 0.02);
                freq = 1150.0 + (t / 0.16) * 280.0;
            } else if (t >= 0.22 && t < 0.44) {
                double lt = t - 0.22;
                env = Math.min(1.0, lt / 0.006) * Math.min(1.0, (0.22 - lt) / 0.025);
                freq = 1680.0 + (lt / 0.22) * 320.0;
            }
            if (env > 0.0) {
                p += 2 * Math.PI * freq / SAMPLE_RATE;
                double raw = hornWave(p, 5) * 0.72 + Math.sin(2 * Math.PI * 190.0 * t) * 0.28;
                buf[i] = Math.tanh(raw * 1.70) * 0.68 * env;
            }
        }
        addIndustrialReverb(buf, 0.36);
        return encodePcm(buf);
    }

    private static byte[] encodePcm(double[] samples) {
        byte[] out = new byte[samples.length * 2];
        for (int i = 0; i < samples.length; i++) {
            double clamped = Math.max(-1.0, Math.min(1.0, samples[i]));
            short s = (short) (clamped * 30000.0);
            out[i * 2] = (byte) (s & 0xFF);
            out[i * 2 + 1] = (byte) ((s >> 8) & 0xFF);
        }
        return out;
    }

    private static byte[] genBeep() {
        int n = (int) (SAMPLE_RATE * 0.28);
        double[] buf = new double[n];
        for (int i = 0; i < n; i++) {
            double t = i / SAMPLE_RATE;
            double env = Math.min(1.0, t / 0.01) * Math.min(1.0, (0.28 - t) / 0.04);
            buf[i] = Math.sin(2 * Math.PI * 880.0 * t) * 0.65 * env;
        }
        return encodePcm(buf);
    }

    private static byte[] genChime() {
        int n = (int) (SAMPLE_RATE * 1.15);
        double[] buf = new double[n];
        double[] notes = {523.25, 659.25, 783.99};
        for (int i = 0; i < n; i++) {
            double t = i / SAMPLE_RATE;
            double sum = 0.0;
            for (int k = 0; k < notes.length; k++) {
                double dt = t - k * 0.16;
                if (dt > 0) {
                    double env = Math.min(1.0, dt / 0.01) * Math.exp(-dt * 4.0);
                    sum += (Math.sin(2 * Math.PI * notes[k] * dt) + 0.25 * Math.sin(2 * Math.PI * notes[k] * 2 * dt)) * env;
                }
            }
            buf[i] = sum * 0.42;
        }
        return encodePcm(buf);
    }

    private static byte[] genAlarmPulse() {
        int n = (int) (SAMPLE_RATE * 1.0);
        double[] buf = new double[n];
        for (int i = 0; i < n; i++) {
            double t = i / SAMPLE_RATE;
            double freq = ((int) (t * 4.0) % 2 == 0) ? 920.0 : 660.0;
            double s = Math.sin(2 * Math.PI * freq * t) + 0.35 * Math.sin(2 * Math.PI * freq * 2 * t);
            buf[i] = s * 0.55;
        }
        return encodePcm(buf);
    }

    private static byte[] genStartup() {
        int n = (int) (SAMPLE_RATE * 1.2);
        double[] buf = new double[n];
        double[] freqs = {330.0, 440.0, 554.37, 659.25, 880.0};
        for (int i = 0; i < n; i++) {
            double t = i / SAMPLE_RATE;
            int idx = Math.min(freqs.length - 1, (int) (t / 0.2));
            double localT = t - idx * 0.2;
            double env = Math.min(1.0, localT / 0.01) * Math.exp(-localT * 5.0);
            buf[i] = (Math.sin(2 * Math.PI * freqs[idx] * t) + 0.2 * Math.sin(2 * Math.PI * freqs[idx] * 2 * t)) * 0.55 * env;
        }
        return encodePcm(buf);
    }

    private static byte[] genShutdown() {
        int n = (int) (SAMPLE_RATE * 1.0);
        double[] buf = new double[n];
        double phase = 0.0;
        for (int i = 0; i < n; i++) {
            double t = i / SAMPLE_RATE;
            double freq = 620.0 * Math.pow(0.25, t);
            phase += 2 * Math.PI * freq / SAMPLE_RATE;
            double env = Math.max(0.0, 1.0 - t);
            buf[i] = Math.sin(phase) * 0.65 * env;
        }
        return encodePcm(buf);
    }

    private static byte[] genClickRelay() {
        int n = (int) (SAMPLE_RATE * 0.12);
        double[] buf = new double[n];
        for (int i = 0; i < n; i++) {
            double t = i / SAMPLE_RATE;
            double env = Math.exp(-t * 48.0);
            double noise = Math.sin(2 * Math.PI * 1950.0 * t) * 0.5 + Math.sin(2 * Math.PI * 420.0 * t) * 0.5;
            buf[i] = noise * env * 0.8;
        }
        return encodePcm(buf);
    }

    /** 单人暂停界面时立刻静音暂停全部 Java Clip，恢复游戏时无缝续播；退出存档时全部停止。 */
    public static void handleClientTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            if (!ACTIVE_SOURCES.isEmpty() || previewClip != null) {
                for (BlockPos k : new java.util.ArrayList<>(ACTIVE_SOURCES.keySet())) { stopAt(k); }
                if (previewClip != null) { try { previewClip.stop(); previewClip.close(); } catch (Exception ignored) {} previewClip = null; }
            }
            if (!narratorClearedOnTitle) {
                stopNarrator();
                narratorClearedOnTitle = true;
            }
            gamePaused = false;
            return;
        }
        narratorClearedOnTitle = false;
        boolean nowPaused = mc.isPaused();
        if (nowPaused == gamePaused) {
            return;
        }
        gamePaused = nowPaused;
        if (nowPaused) {
            stopNarrator();
            for (ActiveSource src : ACTIVE_SOURCES.values()) {
                if (src != null && src.clip != null && src.clip.isRunning()) {
                    src.clip.stop();
                }
            }
            if (previewClip != null && previewClip.isRunning()) {
                previewClip.stop();
            }
        } else {
            for (ActiveSource src : ACTIVE_SOURCES.values()) {
                if (src != null && src.clip != null && src.clip.isOpen() && !src.clip.isRunning()) {
                    if (src.loop) {
                        src.clip.loop(Clip.LOOP_CONTINUOUSLY);
                    } else if (src.clip.getFramePosition() < src.clip.getFrameLength()) {
                        src.clip.start();
                    }
                }
            }
        }
    }

    @Mod.EventBusSubscriber(modid = CreateElectronicRevolution.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class PauseSyncEvents {
        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase == TickEvent.Phase.END) {
                CustomAudioManager.handleClientTick();
            }
        }
    }
}
