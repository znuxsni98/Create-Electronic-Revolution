package com.minecart.create_electronic_revolution.client.audio;

import net.minecraftforge.fml.loading.FMLPaths;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

/**
 * C.A.S.S.I.E. 风格模块化设施语音拼接合成器（基础引擎）：
 * <ul>
 *   <li>从 {@code config/create_electronic_revolution/voice_packs/<包名>/} 按词名匹配 {@code .wav} 语音片段；</li>
 *   <li>支持 C.A.S.S.I.E. 控制标签：{@code bell_start} / {@code bell_end} / {@code beep} / {@code alarm} / {@code static}、
 *       {@code pitch_<f>}、{@code speed_<f>}、{@code gap_<秒>}、{@code overlap_<秒>}、{@code jam_<0~100>}、
 *       {@code reverb_<0~1>}、{@code radio_<0|1>}、{@code pack_<包名>}，以及停顿符 {@code .} / {@code ..}；</li>
 *   <li>支持数字自动拆词（如 {@code 92.5} -> {@code 9 2 point 5}），未收录词条自动回退为机器人共振峰音节脉冲；</li>
 *   <li>统一经过设施广播 DSP 链（300Hz–3400Hz 无线电带通滤波 + 轻量过载 + 设施走廊多抽头混响尾音），输出 22050Hz 16-bit PCM。</li>
 * </ul>
 */
public final class CassieVoiceEngine {

    public static final float SAMPLE_RATE = 22050.0F;
    private static final int MAX_OUTPUT_SAMPLES = (int) (SAMPLE_RATE * 25.0F);
    private static final Map<String, float[]> WORD_CACHE = new ConcurrentHashMap<>();

    private CassieVoiceEngine() {}

    public static Path getVoicePacksRoot() {
        return FMLPaths.CONFIGDIR.get().resolve("create_electronic_revolution").resolve("voice_packs");
    }

    public static void ensureDirectories() {
        try {
            Path defaultPack = getVoicePacksRoot().resolve("default");
            if (!Files.exists(defaultPack)) {
                Files.createDirectories(defaultPack);
            }
            Path readme = getVoicePacksRoot().resolve("README.txt");
            if (!Files.exists(readme)) {
                String text = """
                        === C.A.S.S.I.E. 设施语音拼接合成器语音包目录 ===
                        1. 将单词或词组的 .wav 音频放入 default/ 文件夹（或新建自定义子文件夹作为独立语音包）。
                           例如：warning.wav、reactor.wav、0.wav ~ 9.wav、point.wav、警告.wav、过载.wav 等。
                        2. 在「设施语音合成 (C.A.S.S.I.E.)」节点参数栏按空格分隔词句，例如：
                           bell_start warning stress overload {val} percent bell_end
                        3. 支持的控制标签：
                           - bell_start / bell_end / beep / alarm / static : 内置广播提示音与电流声
                           - pitch_0.85 : 调整后续音高（0.5 ~ 1.8）
                           - speed_1.1  : 调整后续语速（0.6 ~ 1.8）
                           - gap_0.15   : 设置词间停顿秒数（也可用 . 表示短停，.. 表示长停）
                           - overlap_0.04 : 设置词间提前叠化衔接秒数
                           - jam_25     : 开启故障卡顿/滋啦效果（0 ~ 100）
                           - reverb_0.45 : 设置设施走廊混响尾音强度（0.0 ~ 0.9）
                           - radio_1 / radio_0 : 开关无线电广播带通滤镜
                           - pack_<包名> : 切换子文件夹语音包
                           - {val} : 自动替换为节点「数值」引脚的实时数值并逐位拆读
                        """;
                Files.writeString(readme, text, StandardCharsets.UTF_8);
            }
        } catch (IOException ignored) {
        }
    }

    public static void clearCache() {
        WORD_CACHE.clear();
    }

    /**
     * 将输入词句合成单段 22050Hz 16-bit Signed Mono PCM 字节数组。
     */
    public static byte[] synthesizeSentence(String rawScript) {
        if (rawScript == null || rawScript.isBlank()) {
            return encodePcm(genBell(true));
        }
        ensureDirectories();

        String packName = "default";
        float pitch = 1.0F;
        float speed = 1.0F;
        float gapSec = 0.06F;
        float overlapSec = 0.025F;
        int jamLevel = 0;
        float reverbMix = 0.36F;
        boolean radioFilter = true;

        List<String> tokens = tokenize(rawScript);
        List<float[]> segments = new ArrayList<>();
        List<Float> segmentGaps = new ArrayList<>();
        Random rng = new Random(rawScript.hashCode() * 31L + 17L);

        for (String rawTok : tokens) {
            if (rawTok.isEmpty()) continue;
            String lower = rawTok.toLowerCase(Locale.ROOT);

            if (lower.startsWith("pack_")) {
                String p = rawTok.substring(5).trim();
                if (!p.isEmpty() && !p.contains("..") && !p.contains("/") && !p.contains("\\")) {
                    packName = p;
                }
                continue;
            }
            if (lower.startsWith("pitch_")) {
                pitch = clamp(parseFloat(lower.substring(6), pitch), 0.5F, 1.8F);
                continue;
            }
            if (lower.startsWith("speed_")) {
                speed = clamp(parseFloat(lower.substring(6), speed), 0.6F, 1.8F);
                continue;
            }
            if (lower.startsWith("gap_")) {
                gapSec = clamp(parseFloat(lower.substring(4), gapSec), 0.0F, 1.5F);
                continue;
            }
            if (lower.startsWith("overlap_")) {
                overlapSec = clamp(parseFloat(lower.substring(8), overlapSec), 0.0F, 0.25F);
                continue;
            }
            if (lower.startsWith("jam_")) {
                jamLevel = (int) clamp(parseFloat(lower.substring(4), jamLevel), 0.0F, 100.0F);
                continue;
            }
            if (lower.startsWith("reverb_")) {
                reverbMix = clamp(parseFloat(lower.substring(7), reverbMix), 0.0F, 0.9F);
                continue;
            }
            if (lower.startsWith("radio_")) {
                radioFilter = parseFloat(lower.substring(6), 1.0F) >= 0.5F;
                continue;
            }
            if (".".equals(rawTok) || ",".equals(rawTok)) {
                segments.add(new float[(int) (SAMPLE_RATE * 0.18F)]);
                segmentGaps.add(0.0F);
                continue;
            }
            if ("..".equals(rawTok) || "...".equals(rawTok)) {
                segments.add(new float[(int) (SAMPLE_RATE * 0.42F)]);
                segmentGaps.add(0.0F);
                continue;
            }

            float[] clip = resolveTokenAudio(packName, rawTok, lower, pitch, speed, jamLevel, rng);
            if (clip != null && clip.length > 0) {
                segments.add(clip);
                segmentGaps.add(gapSec - overlapSec);
            }
        }

        if (segments.isEmpty()) {
            return encodePcm(genBell(true));
        }

        // 计算拼接后总长度（包含混响尾音余量）
        int tailSamples = (int) (SAMPLE_RATE * (reverbMix > 0.01F ? 0.65F : 0.05F));
        int cursor = 0;
        int totalLen = 0;
        for (int i = 0; i < segments.size(); i++) {
            float[] seg = segments.get(i);
            totalLen = Math.max(totalLen, cursor + seg.length);
            int step = seg.length + Math.round(segmentGaps.get(i) * SAMPLE_RATE);
            cursor = Math.max(0, cursor + Math.max(seg.length / 3, step));
        }
        totalLen = Math.min(MAX_OUTPUT_SAMPLES, totalLen + tailSamples);

        float[] mix = new float[totalLen];
        cursor = 0;
        for (int i = 0; i < segments.size(); i++) {
            float[] seg = segments.get(i);
            for (int j = 0; j < seg.length; j++) {
                int idx = cursor + j;
                if (idx >= totalLen) break;
                mix[idx] += seg[j];
            }
            int step = seg.length + Math.round(segmentGaps.get(i) * SAMPLE_RATE);
            cursor = Math.max(0, cursor + Math.max(seg.length / 3, step));
            if (cursor >= totalLen) break;
        }

        // 设施广播 DSP 链：无线电带通滤波 + 温和软限幅 + 走廊混响尾音
        if (radioFilter) {
            applyRadioBandpass(mix, rng);
        }
        if (reverbMix > 0.01F) {
            applyFacilityReverb(mix, reverbMix);
        }
        normalizeSoft(mix);
        return encodePcm(mix);
    }

    private static List<String> tokenize(String raw) {
        List<String> out = new ArrayList<>();
        String[] parts = raw.trim().split("\\s+");
        for (String p : parts) {
            if (p.isEmpty()) continue;
            // 自动展开纯数值（如 -92.5 -> minus 9 2 point 5）
            if (p.matches("-?\\d+(\\.\\d+)?")) {
                for (int i = 0; i < p.length(); i++) {
                    char c = p.charAt(i);
                    if (c == '-') out.add("minus");
                    else if (c == '.') out.add("point");
                    else out.add(String.valueOf(c));
                }
            } else {
                out.add(p);
            }
        }
        return out;
    }

    private static float[] resolveTokenAudio(String packName, String rawTok, String lower,
                                             float pitch, float speed, int jamLevel, Random rng) {
        // 1. 内置广播控制音效
        if ("bell_start".equals(lower) || "bell".equals(lower)) return genBell(true);
        if ("bell_end".equals(lower)) return genBell(false);
        if ("beep".equals(lower)) return genShortBeep(960.0F, 0.14F);
        if ("alarm".equals(lower)) return genShortAlarm();
        if ("static".equals(lower)) return genStaticBurst(0.22F, rng);

        // 2. 优先加载语音包中的 .wav 文件
        float[] loaded = loadWordFromPack(packName, rawTok);
        if (loaded == null && !rawTok.equals(lower)) {
            loaded = loadWordFromPack(packName, lower);
        }
        if (loaded == null && !"default".equals(packName)) {
            loaded = loadWordFromPack("default", lower);
        }

        float[] base;
        if (loaded != null) {
            float rateScale = clamp(pitch * speed, 0.45F, 2.4F);
            base = (Math.abs(rateScale - 1.0F) < 0.015F) ? loaded.clone() : resample(loaded, rateScale);
        } else {
            // 3. 基础回退：未收录词条合成机器人共振峰音节脉冲（立即可听可测）
            base = genRoboticWordFallback(lower, pitch, speed);
        }

        if (jamLevel > 0 && base.length > 64) {
            applyJamEffect(base, jamLevel, rng);
        }
        applyEdgeFade(base, 140);
        return base;
    }

    private static float[] loadWordFromPack(String packName, String word) {
        if (word.contains("..") || word.contains("/") || word.contains("\\")) {
            return null;
        }
        String cacheKey = packName + "/" + word;
        if (WORD_CACHE.containsKey(cacheKey)) {
            return WORD_CACHE.get(cacheKey);
        }
        Path wavPath = getVoicePacksRoot().resolve(packName).resolve(word + ".wav");
        if (!Files.exists(wavPath)) {
            return null;
        }
        try (InputStream fis = Files.newInputStream(wavPath);
             AudioInputStream raw = AudioSystem.getAudioInputStream(new BufferedInputStream(fis))) {
            AudioFormat targetFmt = new AudioFormat(
                    AudioFormat.Encoding.PCM_SIGNED,
                    SAMPLE_RATE, 16, 1, 2, SAMPLE_RATE, false);
            try (AudioInputStream decoded = AudioSystem.getAudioInputStream(targetFmt, raw)) {
                byte[] bytes = decoded.readAllBytes();
                int count = bytes.length / 2;
                float[] samples = new float[count];
                for (int i = 0; i < count; i++) {
                    int lo = bytes[i * 2] & 0xFF;
                    int hi = bytes[i * 2 + 1];
                    short s = (short) ((hi << 8) | lo);
                    samples[i] = s / 32768.0F;
                }
                WORD_CACHE.put(cacheKey, samples);
                return samples;
            }
        } catch (Exception ignored) {
            return null;
        }
    }

    /** 线性插值重采样（同时实现 C.A.S.S.I.E. 风格的变调/变速效果） */
    private static float[] resample(float[] in, float rateScale) {
        int outLen = Math.max(16, Math.round(in.length / rateScale));
        float[] out = new float[outLen];
        for (int i = 0; i < outLen; i++) {
            float srcPos = i * rateScale;
            int idx = (int) srcPos;
            float frac = srcPos - idx;
            float s0 = in[Math.min(idx, in.length - 1)];
            float s1 = in[Math.min(idx + 1, in.length - 1)];
            out[i] = s0 + (s1 - s0) * frac;
        }
        return out;
    }

    /** 机器人共振峰音节回退合成（无外部词库时也能发出清晰的设施机器播报节奏） */
    private static float[] genRoboticWordFallback(String token, float pitch, float speed) {
        int syllables = Math.max(1, Math.min(4, (token.length() + 2) / 3));
        float sylDur = clamp(0.115F / speed, 0.065F, 0.18F);
        int sylSamples = (int) (SAMPLE_RATE * sylDur);
        int gapSamples = (int) (SAMPLE_RATE * 0.02F);
        float[] out = new float[syllables * (sylSamples + gapSamples)];

        int hash = token.hashCode();
        float f0 = 132.0F * pitch;
        float[] formantA = {520F, 700F, 430F, 620F, 360F, 820F};
        float[] formantB = {1450F, 1850F, 2150F, 1280F, 1650F, 2350F};

        for (int s = 0; s < syllables; s++) {
            int offset = s * (sylSamples + gapSamples);
            int fi = Math.floorMod(hash + s * 7, formantA.length);
            float f1 = formantA[fi] * (0.92F + 0.16F * pitch);
            float f2 = formantB[fi] * (0.94F + 0.12F * pitch);
            float localF0 = f0 * (1.0F - 0.06F * s);
            for (int i = 0; i < sylSamples; i++) {
                float t = i / SAMPLE_RATE;
                float env = Math.min(1.0F, i / (SAMPLE_RATE * 0.012F))
                        * Math.min(1.0F, (sylSamples - i) / (SAMPLE_RATE * 0.018F));
                // 锯齿基频脉冲驱动双共振峰（经典机械声码器质感）
                float carrier = (float) (Math.sin(2 * Math.PI * localF0 * t) * 0.55
                        + Math.sin(2 * Math.PI * localF0 * 2.0 * t) * 0.30
                        + Math.sin(2 * Math.PI * localF0 * 3.0 * t) * 0.15);
                float mod = (float) (0.55 * Math.sin(2 * Math.PI * f1 * t)
                        + 0.35 * Math.sin(2 * Math.PI * f2 * t));
                out[offset + i] = (float) Math.tanh((carrier * 0.55 + mod * (0.5 + 0.5 * carrier)) * 1.15) * 0.48F * env;
            }
        }
        return out;
    }

    /** 设施广播开播/结束双音提示钟（bell_start / bell_end） */
    private static float[] genBell(boolean start) {
        float dur = start ? 0.52F : 0.44F;
        int n = (int) (SAMPLE_RATE * dur);
        float[] buf = new float[n];
        double f1 = start ? 659.25 : 783.99;
        double f2 = start ? 880.00 : 523.25;
        for (int i = 0; i < n; i++) {
            double t = i / SAMPLE_RATE;
            double s = 0.0;
            if (t < 0.28) {
                double e1 = Math.min(1.0, t / 0.008) * Math.exp(-t * 7.5);
                s += (Math.sin(2 * Math.PI * f1 * t) + 0.28 * Math.sin(2 * Math.PI * f1 * 2 * t)) * e1;
            }
            double t2 = t - 0.16;
            if (t2 > 0) {
                double e2 = Math.min(1.0, t2 / 0.008) * Math.exp(-t2 * 7.0);
                s += (Math.sin(2 * Math.PI * f2 * t2) + 0.25 * Math.sin(2 * Math.PI * f2 * 2 * t2)) * e2;
            }
            buf[i] = (float) (s * 0.52);
        }
        return buf;
    }

    private static float[] genShortBeep(float freq, float dur) {
        int n = (int) (SAMPLE_RATE * dur);
        float[] buf = new float[n];
        for (int i = 0; i < n; i++) {
            float t = i / SAMPLE_RATE;
            float env = Math.min(1.0F, t / 0.008F) * Math.min(1.0F, (dur - t) / 0.015F);
            buf[i] = (float) Math.sin(2 * Math.PI * freq * t) * 0.52F * env;
        }
        return buf;
    }

    private static float[] genShortAlarm() {
        int n = (int) (SAMPLE_RATE * 0.55F);
        float[] buf = new float[n];
        for (int i = 0; i < n; i++) {
            float t = i / SAMPLE_RATE;
            float freq = (t < 0.25F) ? 740.0F : 560.0F;
            float env = Math.min(1.0F, t / 0.01F) * Math.min(1.0F, (0.55F - t) / 0.03F);
            buf[i] = (float) Math.tanh((Math.sin(2 * Math.PI * freq * t)
                    + 0.35 * Math.sin(2 * Math.PI * freq * 2 * t)) * 1.4) * 0.52F * env;
        }
        return buf;
    }

    private static float[] genStaticBurst(float dur, Random rng) {
        int n = (int) (SAMPLE_RATE * dur);
        float[] buf = new float[n];
        for (int i = 0; i < n; i++) {
            float t = i / SAMPLE_RATE;
            float env = Math.min(1.0F, t / 0.01F) * Math.min(1.0F, (dur - t) / 0.025F);
            buf[i] = (rng.nextFloat() * 2.0F - 1.0F) * 0.28F * env;
        }
        return buf;
    }

    /** C.A.S.S.I.E. 故障卡顿效果（jam_1 ~ jam_100） */
    private static void applyJamEffect(float[] seg, int jamLevel, Random rng) {
        float prob = jamLevel / 100.0F;
        int grain = Math.max(120, (int) (SAMPLE_RATE * 0.035F));
        for (int pos = 0; pos + grain * 2 < seg.length; pos += grain) {
            if (rng.nextFloat() < prob * 0.45F) {
                // 局部重复卡顿 + 轻微电流滋啦
                for (int k = 0; k < grain; k++) {
                    float noise = (rng.nextFloat() * 2.0F - 1.0F) * 0.14F * prob;
                    seg[pos + grain + k] = seg[pos + k] * 0.85F + noise;
                }
            }
        }
    }

    /** 300Hz–3400Hz 无线电广播带通滤波 + 轻微电流底噪 */
    private static void applyRadioBandpass(float[] buf, Random rng) {
        float hpAlpha = 0.915F; // ~300Hz 高通
        float lpAlpha = 0.58F;  // ~3400Hz 低通
        float prevIn = 0.0F;
        float hpOut = 0.0F;
        float lpOut = 0.0F;
        for (int i = 0; i < buf.length; i++) {
            float x = buf[i];
            hpOut = hpAlpha * (hpOut + x - prevIn);
            prevIn = x;
            lpOut = lpOut + lpAlpha * (hpOut - lpOut);
            float hiss = (rng.nextFloat() * 2.0F - 1.0F) * 0.006F;
            buf[i] = (float) Math.tanh((lpOut + hiss) * 1.25F);
        }
    }

    /** 多抽头设施大厅混响尾音 */
    private static void applyFacilityReverb(float[] buf, float mix) {
        int[] delays = {
                (int) (SAMPLE_RATE * 0.067F),
                (int) (SAMPLE_RATE * 0.113F),
                (int) (SAMPLE_RATE * 0.179F),
                (int) (SAMPLE_RATE * 0.251F)
        };
        float[] gains = {0.38F * mix, 0.28F * mix, 0.20F * mix, 0.14F * mix};
        for (int t = 0; t < delays.length; t++) {
            int d = delays[t];
            float g = gains[t];
            for (int i = d; i < buf.length; i++) {
                buf[i] += buf[i - d] * g;
            }
        }
    }

    private static void applyEdgeFade(float[] buf, int fadeSamples) {
        int n = Math.min(fadeSamples, buf.length / 4);
        for (int i = 0; i < n; i++) {
            float w = i / (float) Math.max(1, n);
            buf[i] *= w;
            buf[buf.length - 1 - i] *= w;
        }
    }

    private static void normalizeSoft(float[] buf) {
        float peak = 0.001F;
        for (float v : buf) {
            float a = Math.abs(v);
            if (a > peak) peak = a;
        }
        float scale = (peak > 0.88F) ? (0.88F / peak) : 1.0F;
        for (int i = 0; i < buf.length; i++) {
            buf[i] = clamp(buf[i] * scale, -1.0F, 1.0F);
        }
    }

    private static byte[] encodePcm(float[] samples) {
        byte[] out = new byte[samples.length * 2];
        for (int i = 0; i < samples.length; i++) {
            short s = (short) (clamp(samples[i], -1.0F, 1.0F) * 30000.0F);
            out[i * 2] = (byte) (s & 0xFF);
            out[i * 2 + 1] = (byte) ((s >> 8) & 0xFF);
        }
        return out;
    }

    private static float parseFloat(String s, float def) {
        try {
            return Float.parseFloat(s.trim());
        } catch (Exception e) {
            return def;
        }
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
