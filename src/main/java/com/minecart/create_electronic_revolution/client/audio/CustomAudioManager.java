package com.minecart.create_electronic_revolution.client.audio;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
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
 * 2. 内置实录单周期无缝循环防空警报（空袭/核打击/生化）与旋转警报灯专属设施警报（脉冲/双频）；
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
            "空袭警报 (实录)",
            "核打击警报 (实录)",
            "生化警报 (实录)",
            "预先警报 (合成)",
            "解除警报 (合成)"
    };

    public static final String[] SIREN_MODE_DESCS = {
            "三段起伏防空警报 · 单周期无缝循环",
            "重型核打击警戒鸣响 · 单周期无缝循环",
            "低沉生化泄漏警报 · 单周期无缝循环",
            "鸣3秒停2秒循环 · 缓慢起落",
            "持续平稳长鸣 · 解除警戒"
    };

    public static final String[] BEACON_SOUND_NAMES = {
            "静音 (仅灯光)",
            "设施脉冲警报",
            "设施双频警报"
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
        Clip clip = openClipForTrack(safeTrack);
        if (clip == null) return;

        float clampedRange = Math.max(8.0F, Math.min(128.0F, maxRange));
        applyDistanceGain(clip, key, clampedVol, clampedRange);
        ActiveSource src = new ActiveSource();
        src.clip = clip;
        src.trackKey = safeTrack;
        src.loop = loop;
        src.baseVolume = clampedVol;
        src.maxRange = clampedRange;
        ACTIVE_SOURCES.put(key, src);

        if (loop) {
            clip.loop(Clip.LOOP_CONTINUOUSLY);
        } else {
            clip.start();
        }
    }

    public static synchronized void updateSiren(BlockPos pos, boolean active, int sirenMode, float volume, float speedRpm) {
        BlockPos key = pos.immutable();
        if (!active) {
            stopAt(key);
            return;
        }
        int mode = Math.max(0, Math.min(SIREN_MODE_NAMES.length - 1, sirenMode));
        String trackKey = "siren:" + mode;
        float speedFactor = Math.max(0.45F, Math.min(1.15F, 0.5F + (Math.abs(speedRpm) / 128.0F) * 0.65F));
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
        clip.loop(Clip.LOOP_CONTINUOUSLY);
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
        clip.loop(Clip.LOOP_CONTINUOUSLY);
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
        if ("siren:3".equals(key)) return genSirenPreWarning();
        if ("siren:4".equals(key)) return genSirenAllClear();
        if ("siren:0".equals(key)) return genSirenAirRaid();
        return genSirenIndustrial();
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

    private static double sirenWave(double phase) {
        return 0.58 * Math.sin(phase)
                + 0.26 * Math.sin(phase * 2.0)
                + 0.12 * Math.sin(phase * 3.0)
                + 0.04 * Math.sin(phase * 5.0);
    }

    private static byte[] genSirenPreWarning() {
        int n = (int) (SAMPLE_RATE * 5.0);
        double[] buf = new double[n];
        double phase = 0.0;
        for (int i = 0; i < n; i++) {
            double t = i / SAMPLE_RATE;
            double freq;
            double amp;
            if (t < 1.5) {
                double p = t / 1.5;
                freq = 220.0 + 440.0 * p;
                amp = 0.35 + 0.55 * p;
            } else if (t < 3.3) {
                freq = 660.0 + 12.0 * Math.sin(2 * Math.PI * 2.0 * t);
                amp = 0.90;
            } else if (t < 4.5) {
                double p = (t - 3.3) / 1.2;
                freq = 660.0 - 440.0 * p;
                amp = 0.90 * (1.0 - p * 0.82);
            } else {
                freq = 220.0;
                amp = 0.14;
            }
            phase += 2 * Math.PI * freq / SAMPLE_RATE;
            buf[i] = sirenWave(phase) * amp;
        }
        return encodePcm(buf);
    }

    private static byte[] genSirenAirRaid() {
        int n = (int) (SAMPLE_RATE * 3.0);
        double[] buf = new double[n];
        double phase = 0.0;
        for (int i = 0; i < n; i++) {
            double t = i / SAMPLE_RATE;
            double mod = 0.5 - 0.5 * Math.cos(2 * Math.PI * t / 3.0);
            double freq = 390.0 + 390.0 * mod;
            double amp = 0.65 + 0.28 * mod;
            phase += 2 * Math.PI * freq / SAMPLE_RATE;
            buf[i] = sirenWave(phase) * amp;
        }
        return encodePcm(buf);
    }

    private static byte[] genSirenAllClear() {
        int n = (int) (SAMPLE_RATE * 2.0);
        double[] buf = new double[n];
        double phase = 0.0;
        for (int i = 0; i < n; i++) {
            double t = i / SAMPLE_RATE;
            double freq = 540.0 + 6.0 * Math.sin(2 * Math.PI * 1.5 * t);
            phase += 2 * Math.PI * freq / SAMPLE_RATE;
            buf[i] = sirenWave(phase) * 0.78;
        }
        return encodePcm(buf);
    }

    private static byte[] genSirenIndustrial() {
        int n = (int) (SAMPLE_RATE * 1.6);
        double[] buf = new double[n];
        for (int i = 0; i < n; i++) {
            double t = i / SAMPLE_RATE;
            boolean on = (t < 0.62) || (t >= 0.80 && t < 1.42);
            if (!on) {
                buf[i] = 0.0;
                continue;
            }
            double s = 0.5 * Math.sin(2 * Math.PI * 440.0 * t)
                    + 0.35 * Math.sin(2 * Math.PI * 554.37 * t)
                    + 0.15 * Math.sin(2 * Math.PI * 880.0 * t);
            buf[i] = s * 0.82;
        }
        return encodePcm(buf);
    }
}
