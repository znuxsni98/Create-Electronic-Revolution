package com.minecart.create_electronic_revolution.client.audio;

import net.minecraftforge.fml.loading.FMLPaths;

import java.io.ByteArrayInputStream;
import javax.sound.sampled.AudioFileFormat;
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
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

/**
 * C.A.S.S.I.E. 完整版设施语音合成引擎（参考 SCP:SL C.A.S.S.I.E. 架构）：
 * <ul>
 *   <li>优先加载 {@code config/create_electronic_revolution/voice_packs/<包名>/<词>.wav}；</li>
 *   <li>无外部语音包时，内置 Klatt 风格多共振峰（F1/F2/F3）+ 辅音擦音/爆破音素拼接合成器，支持英文与高频中文设施词实时语音合成；</li>
 *   <li>完整 C.A.S.S.I.E. 语法标签：{@code pitch_<f>}、{@code speed_<f>}、{@code gap_<秒>}、{@code overlap_<秒>}、
 *       {@code yield_<秒>}、{@code jam_<强度>[_<重复>]}、{@code stutter_<次数>}、{@code reverb_<0~0.9>}、
 *       {@code echo_<0~1>}、{@code distort_<0~1>}、{@code radio_<0|1>}、{@code vol_<f>}、{@code digits_<0|1>}、
 *       {@code sub_<0|1>}、{@code pack_<包名>}、{@code nato_<词>}，以及停顿符 {@code .} / {@code ..} / {@code ...}；</li>
 *   <li>内置完整广播音效库：{@code bell_start}/{@code bell}、{@code bell_end}、{@code bell_warn}/{@code chime}、
 *       {@code beep}/{@code beep_high}/{@code beep_low}、{@code alarm}/{@code siren}/{@code klaxon}、
 *       {@code static}/{@code glitch}/{@code crackle}、{@code power_down}/{@code power_up}；</li>
 *   <li>完整设施 DSP 链：二阶 IIR 无线电带通滤波（300–3400Hz）+ 过载失真 + 走廊回声 + Schroeder 多梳状/全通大厅混响 + 软限幅。</li>
 * </ul>
 */
public final class CassieVoiceEngine {

    public static final float SAMPLE_RATE = 22050.0F;
    private static final int MAX_OUTPUT_SAMPLES = (int) (SAMPLE_RATE * 35.0F);
    private static <V> Map<String, V> createBoundedCache(int maxEntries) {
        return java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<String, V>(32, 0.75F, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, V> eldest) {
                return size() > maxEntries;
            }
        });
    }

    private static final Map<String, float[]> WORD_CACHE = createBoundedCache(256);

    private static final String[] ONES = {
            "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine",
            "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen"
    };
    private static final String[] TENS = {
            "", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety"
    };
    private static final String[] NATO = {
            "alpha", "bravo", "charlie", "delta", "echo", "foxtrot", "golf", "hotel", "india", "juliet",
            "kilo", "lima", "mike", "november", "oscar", "papa", "quebec", "romeo", "sierra", "tango",
            "uniform", "victor", "whiskey", "xray", "yankee", "zulu"
    };

    /** 高频中文设施播报词 -> 英文音素词映射（若语音包有对应中文 .wav 会优先播放中文 .wav） */
    private static final Map<String, String> CN_FACILITY_MAP = new HashMap<>();
    /** 内置英文词 -> 音素序列映射（覆盖高频设施词汇与数字） */
    private static final Map<String, String[]> LEXICON = new HashMap<>();

    static {
        CN_FACILITY_MAP.put("警告", "warning");
        CN_FACILITY_MAP.put("注意", "attention");
        CN_FACILITY_MAP.put("警报", "alert");
        CN_FACILITY_MAP.put("紧急", "emergency");
        CN_FACILITY_MAP.put("过载", "overload");
        CN_FACILITY_MAP.put("应力", "stress");
        CN_FACILITY_MAP.put("系统", "system");
        CN_FACILITY_MAP.put("正常", "nominal");
        CN_FACILITY_MAP.put("故障", "malfunction");
        CN_FACILITY_MAP.put("启动", "activated");
        CN_FACILITY_MAP.put("开启", "online");
        CN_FACILITY_MAP.put("关闭", "offline");
        CN_FACILITY_MAP.put("停止", "deactivated");
        CN_FACILITY_MAP.put("恢复", "restored");
        CN_FACILITY_MAP.put("完成", "complete");
        CN_FACILITY_MAP.put("反应堆", "reactor");
        CN_FACILITY_MAP.put("能量", "power");
        CN_FACILITY_MAP.put("电力", "power");
        CN_FACILITY_MAP.put("百分比", "percent");
        CN_FACILITY_MAP.put("转速", "speed");
        CN_FACILITY_MAP.put("区域", "sector");
        CN_FACILITY_MAP.put("设施", "facility");
        CN_FACILITY_MAP.put("危险", "critical");
        CN_FACILITY_MAP.put("严重", "critical");
        CN_FACILITY_MAP.put("收容", "containment");
        CN_FACILITY_MAP.put("失效", "breach");
        CN_FACILITY_MAP.put("突破", "breach");
        CN_FACILITY_MAP.put("点", "point");
        CN_FACILITY_MAP.put("负", "minus");
        CN_FACILITY_MAP.put("零", "zero");
        CN_FACILITY_MAP.put("一", "one");
        CN_FACILITY_MAP.put("二", "two");
        CN_FACILITY_MAP.put("三", "three");
        CN_FACILITY_MAP.put("四", "four");
        CN_FACILITY_MAP.put("五", "five");
        CN_FACILITY_MAP.put("六", "six");
        CN_FACILITY_MAP.put("七", "seven");
        CN_FACILITY_MAP.put("八", "eight");
        CN_FACILITY_MAP.put("九", "nine");
        CN_FACILITY_MAP.put("十", "ten");
        CN_FACILITY_MAP.put("百", "hundred");
        CN_FACILITY_MAP.put("千", "thousand");

        // 数字与常用设施播报词精准音素表
        LEXICON.put("zero", new String[]{"Z", "IY", "R", "OW"});
        LEXICON.put("one", new String[]{"W", "AH", "N"});
        LEXICON.put("two", new String[]{"T", "UW"});
        LEXICON.put("three", new String[]{"TH", "R", "IY"});
        LEXICON.put("four", new String[]{"F", "AO", "R"});
        LEXICON.put("five", new String[]{"F", "AY", "V"});
        LEXICON.put("six", new String[]{"S", "IH", "K", "S"});
        LEXICON.put("seven", new String[]{"S", "EH", "V", "AH", "N"});
        LEXICON.put("eight", new String[]{"EY", "T"});
        LEXICON.put("nine", new String[]{"N", "AY", "N"});
        LEXICON.put("ten", new String[]{"T", "EH", "N"});
        LEXICON.put("eleven", new String[]{"IH", "L", "EH", "V", "AH", "N"});
        LEXICON.put("twelve", new String[]{"T", "W", "EH", "L", "V"});
        LEXICON.put("twenty", new String[]{"T", "W", "EH", "N", "T", "IY"});
        LEXICON.put("thirty", new String[]{"TH", "ER", "T", "IY"});
        LEXICON.put("forty", new String[]{"F", "AO", "R", "T", "IY"});
        LEXICON.put("fifty", new String[]{"F", "IH", "F", "T", "IY"});
        LEXICON.put("sixty", new String[]{"S", "IH", "K", "S", "T", "IY"});
        LEXICON.put("seventy", new String[]{"S", "EH", "V", "AH", "N", "T", "IY"});
        LEXICON.put("eighty", new String[]{"EY", "T", "IY"});
        LEXICON.put("ninety", new String[]{"N", "AY", "N", "T", "IY"});
        LEXICON.put("hundred", new String[]{"H", "AH", "N", "D", "R", "AH", "D"});
        LEXICON.put("thousand", new String[]{"TH", "AW", "Z", "AH", "N", "D"});
        LEXICON.put("point", new String[]{"P", "OY", "N", "T"});
        LEXICON.put("minus", new String[]{"M", "AY", "N", "AH", "S"});
        LEXICON.put("percent", new String[]{"P", "ER", "S", "EH", "N", "T"});
        LEXICON.put("warning", new String[]{"W", "AO", "R", "N", "IH", "NG"});
        LEXICON.put("attention", new String[]{"AH", "T", "EH", "N", "SH", "AH", "N"});
        LEXICON.put("alert", new String[]{"AH", "L", "ER", "T"});
        LEXICON.put("emergency", new String[]{"IH", "M", "ER", "JH", "AH", "N", "S", "IY"});
        LEXICON.put("stress", new String[]{"S", "T", "R", "EH", "S"});
        LEXICON.put("overload", new String[]{"OW", "V", "ER", "L", "OW", "D"});
        LEXICON.put("reactor", new String[]{"R", "IY", "AE", "K", "T", "ER"});
        LEXICON.put("system", new String[]{"S", "IH", "S", "T", "AH", "M"});
        LEXICON.put("online", new String[]{"AO", "N", "L", "AY", "N"});
        LEXICON.put("offline", new String[]{"AO", "F", "L", "AY", "N"});
        LEXICON.put("nominal", new String[]{"N", "AA", "M", "IH", "N", "AH", "L"});
        LEXICON.put("critical", new String[]{"K", "R", "IH", "T", "IH", "K", "AH", "L"});
        LEXICON.put("power", new String[]{"P", "AW", "ER"});
        LEXICON.put("facility", new String[]{"F", "AH", "S", "IH", "L", "IH", "T", "IY"});
        LEXICON.put("sector", new String[]{"S", "EH", "K", "T", "ER"});
        LEXICON.put("containment", new String[]{"K", "AH", "N", "T", "EY", "N", "M", "AH", "N", "T"});
        LEXICON.put("breach", new String[]{"B", "R", "IY", "CH"});
        LEXICON.put("activated", new String[]{"AE", "K", "T", "IH", "V", "EY", "T", "IH", "D"});
        LEXICON.put("deactivated", new String[]{"D", "IY", "AE", "K", "T", "IH", "V", "EY", "T", "IH", "D"});
        LEXICON.put("restored", new String[]{"R", "IH", "S", "T", "AO", "R", "D"});
        LEXICON.put("complete", new String[]{"K", "AH", "M", "P", "L", "IY", "T"});
        LEXICON.put("malfunction", new String[]{"M", "AE", "L", "F", "AH", "NG", "K", "SH", "AH", "N"});
        LEXICON.put("detected", new String[]{"D", "IH", "T", "EH", "K", "T", "IH", "D"});
        LEXICON.put("alpha", new String[]{"AE", "L", "F", "AH"});
        LEXICON.put("bravo", new String[]{"B", "R", "AA", "V", "OW"});
        LEXICON.put("charlie", new String[]{"CH", "AA", "R", "L", "IY"});
        LEXICON.put("delta", new String[]{"D", "EH", "L", "T", "AH"});
        LEXICON.put("echo", new String[]{"EH", "K", "OW"});
        LEXICON.put("omega", new String[]{"OW", "M", "EY", "G", "AH"});
        LEXICON.put("speed", new String[]{"S", "P", "IY", "D"});
        LEXICON.put("units", new String[]{"Y", "UW", "N", "IH", "T", "S"});
        LEXICON.put("first", new String[]{"F", "ER", "S", "T"});
        LEXICON.put("second", new String[]{"S", "EH", "K", "AH", "N", "D"});
        LEXICON.put("third", new String[]{"TH", "ER", "D"});
    }

    private CassieVoiceEngine() {}

    private static final Map<String, byte[]> RENDERED_CACHE = createBoundedCache(64);
    private static final java.util.concurrent.ExecutorService CASSIE_POOL =
            java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "CER-CASSIE-TTS");
                t.setDaemon(true);
                return t;
            });

    public static Path getVoicePacksRoot() {
        return FMLPaths.CONFIGDIR.get().resolve("create_electronic_revolution").resolve("voice_packs");
    }

    public static Path getAudioCacheRoot() {
        return FMLPaths.CONFIGDIR.get().resolve("create_electronic_revolution").resolve("cassie_cache");
    }

    private static String cacheHash(String script) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(("v2_pa|" + (script == null ? "" : script.trim())).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(16);
            for (int i = 0; i < 8; i++) sb.append(String.format("%02x", d[i] & 0xFF));
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString((script == null ? "" : script.trim()).hashCode());
        }
    }

    public static boolean isCached(String rawScript) {
        if (rawScript == null || rawScript.isBlank()) return true;
        String key = cacheHash(rawScript);
        if (RENDERED_CACHE.containsKey(key)) return true;
        Path disk = getAudioCacheRoot().resolve(key + ".wav");
        return Files.exists(disk);
    }

    public static double getCachedDurationSeconds(String rawScript) {
        if (rawScript == null || rawScript.isBlank()) return 0.0;
        String key = cacheHash(rawScript);
        byte[] pcm = RENDERED_CACHE.get(key);
        if (pcm == null) {
            Path disk = getAudioCacheRoot().resolve(key + ".wav");
            if (Files.exists(disk)) {
                try {
                    long sz = Files.size(disk);
                    return Math.max(0.0, (sz - 44.0) / (SAMPLE_RATE * 2.0));
                } catch (IOException ignored) {}
            }
            return 0.0;
        }
        return pcm.length / (SAMPLE_RATE * 2.0);
    }

    public static void pregenerateAsync(String rawScript, java.util.function.Consumer<byte[]> onReady, Runnable onError) {
        CASSIE_POOL.submit(() -> {
            try {
                byte[] pcm = synthesizeSentence(rawScript);
                if (onReady != null) onReady.accept(pcm);
            } catch (Exception e) {
                if (onError != null) onError.run();
            }
        });
    }

    public static void ensureDirectories() {
        try {
            Path defaultPack = getVoicePacksRoot().resolve("default");
            if (!Files.exists(defaultPack)) {
                Files.createDirectories(defaultPack);
            }
            Path cacheDir = getAudioCacheRoot();
            if (!Files.exists(cacheDir)) {
                Files.createDirectories(cacheDir);
            }
            Path readme = getVoicePacksRoot().resolve("README.txt");
            String text = """
                    === C.A.S.S.I.E. 完整版设施语音合成器语音包目录 ===
                    1. 优先匹配 voice_packs/<包名>/<词>.wav；未找到 .wav 时自动使用内置多共振峰音素引擎实时合成！
                    2. 示例脚本：
                       bell_start attention . stress overload at {val} percent . pitch_0.85 jam_35 critical power_down bell_end
                       bell_start 警告 应力 过载 {val} 百分比 bell_end
                    3. 完整控制标签列表：
                       - 音效：bell_start / bell / bell_end / bell_warn / chime / beep / beep_high / beep_low /
                               alarm / siren / klaxon / static / glitch / crackle / power_down / power_up
                       - 语音参数：pitch_<0.4~2.0> / speed_<0.5~2.0> / vol_<0.1~2.0>
                       - 节奏衔接：gap_<秒> / overlap_<秒> / yield_<秒> / . / .. / ...
                       - 故障特效：jam_<0~100> 或 jam_<0~100>_<强度> / stutter_<1~5> / distort_<0~1>
                       - 空间声学：reverb_<0~0.9> / echo_<0~1> / radio_<0|1>
                       - 词法扩展：digits_<0|1> (自然读数/逐位拆读) / nato_<词> (军事字母拼读) / sub_<0|1> (顶部广播字幕) / pack_<包名>
                       - 实时数据：{val} 自动替换为节点「数值」引脚值
                    """;
            if (!Files.exists(readme)) {
                Files.writeString(readme, text, StandardCharsets.UTF_8);
            }
        } catch (IOException ignored) {
        }
    }

    public static void clearCache() {
        WORD_CACHE.clear();
        OS_TTS_CACHE.clear();
        RENDERED_CACHE.clear();
        try {
            Path dir = getAudioCacheRoot();
            if (Files.exists(dir)) {
                try (var stream = Files.list(dir)) {
                    stream.filter(p -> p.getFileName().toString().endsWith(".wav")).forEach(p -> {
                        try { Files.deleteIfExists(p); } catch (IOException ignored) {}
                    });
                }
            }
        } catch (IOException ignored) {}
    }

    /**
     * 提取干净的广播字幕（剥离所有 C.A.S.S.I.E. 控制标签与音效名；若含 {@code sub_0} 则返回空串禁用字幕）。
     */
    public static String extractSubtitle(String rawScript) {
        if (rawScript == null || rawScript.isBlank()) return "";
        String[] parts = rawScript.trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            String low = p.toLowerCase(Locale.ROOT);
            if ("sub_0".equals(low)) return "";
            if (isControlOrSfxToken(low)) continue;
            if (low.startsWith("nato_")) {
                String body = p.substring(5);
                if (!body.isEmpty()) {
                    if (sb.length() > 0) sb.append(' ');
                    sb.append(body.toUpperCase(Locale.ROOT));
                }
                continue;
            }
            if (sb.length() > 0) sb.append(' ');
            sb.append(p);
        }
        String res = sb.toString().trim();
        return res.length() > 110 ? res.substring(0, 107) + "..." : res;
    }

    private static boolean isControlOrSfxToken(String low) {
        return low.startsWith("pack_") || low.startsWith("pitch_") || low.startsWith("speed_")
                || low.startsWith("gap_") || low.startsWith("overlap_") || low.startsWith("yield_")
                || low.startsWith("jam_") || low.startsWith("stutter_") || low.startsWith("reverb_")
                || low.startsWith("echo_") || low.startsWith("distort_") || low.startsWith("radio_")
                || low.startsWith("vol_") || low.startsWith("digits_") || low.startsWith("sub_")
                || ".".equals(low) || "..".equals(low) || "...".equals(low) || ",".equals(low)
                || "bell_start".equals(low) || "bell".equals(low) || "bell_end".equals(low)
                || "bell_warn".equals(low) || "chime".equals(low)
                || "beep".equals(low) || "beep_high".equals(low) || "beep_low".equals(low)
                || "alarm".equals(low) || "siren".equals(low) || "klaxon".equals(low)
                || "static".equals(low) || "glitch".equals(low) || "crackle".equals(low)
                || "power_down".equals(low) || "power_up".equals(low);
    }

    /**
     * 将输入词句合成单段 22050Hz 16-bit Signed Mono PCM 字节数组。
     */
    public static byte[] synthesizeSentence(String rawScript) {
        if (rawScript == null || rawScript.isBlank()) {
            return encodePcm(genBell(true));
        }
        ensureDirectories();

        String cacheKey = cacheHash(rawScript);
        byte[] memHit = RENDERED_CACHE.get(cacheKey);
        if (memHit != null && memHit.length > 0) {
            return memHit;
        }
        Path diskWav = getAudioCacheRoot().resolve(cacheKey + ".wav");
        if (Files.exists(diskWav)) {
            float[] diskSamples = readWavToFloat(diskWav);
            if (diskSamples != null && diskSamples.length > 32) {
                byte[] pcm = encodePcm(diskSamples);
                RENDERED_CACHE.put(cacheKey, pcm);
                return pcm;
            }
        }

        String packName = "default";
        float pitch = 0.86F;
        float speed = 0.96F;
        float gapSec = 0.085F;
        float overlapSec = 0.015F;
        float wordGain = 1.0F;
        int jamLevel = 0;
        int jamRepeat = 1;
        int nextStutter = 0;
        float reverbMix = 0.42F;
        float echoMix = 0.24F;
        float distortAmt = 0.08F;
        boolean radioFilter = true;
        boolean digitByDigit = false;

        List<String> rawTokens = splitInitialTokens(rawScript);
        List<float[]> segments = new ArrayList<>();
        List<Float> segmentGaps = new ArrayList<>();
        Random rng = new Random(rawScript.hashCode() * 31L + 17L);

        for (String rawTok : rawTokens) {
            if (rawTok.isEmpty()) continue;
            String lower = rawTok.toLowerCase(Locale.ROOT);

            if (lower.startsWith("pack_")) {
                String p = rawTok.substring(5).trim();
                if (!p.isEmpty() && !p.contains("..") && !p.contains("/") && !p.contains("\\")) packName = p;
                continue;
            }
            if (lower.startsWith("pitch_")) {
                pitch = clamp(parseFloat(lower.substring(6), pitch), 0.4F, 2.0F);
                continue;
            }
            if (lower.startsWith("speed_")) {
                speed = clamp(parseFloat(lower.substring(6), speed), 0.5F, 2.0F);
                continue;
            }
            if (lower.startsWith("vol_")) {
                wordGain = clamp(parseFloat(lower.substring(4), wordGain), 0.1F, 2.0F);
                continue;
            }
            if (lower.startsWith("gap_")) {
                gapSec = clamp(parseFloat(lower.substring(4), gapSec), 0.0F, 2.0F);
                continue;
            }
            if (lower.startsWith("overlap_")) {
                overlapSec = clamp(parseFloat(lower.substring(8), overlapSec), 0.0F, 0.25F);
                continue;
            }
            if (lower.startsWith("yield_")) {
                float ySec = clamp(parseFloat(lower.substring(6), 0.25F), 0.02F, 3.0F);
                segments.add(new float[(int) (SAMPLE_RATE * ySec)]);
                segmentGaps.add(0.0F);
                continue;
            }
            if (lower.startsWith("jam_")) {
                String[] jp = lower.substring(4).split("_");
                jamLevel = (int) clamp(parseFloat(jp[0], jamLevel), 0.0F, 100.0F);
                jamRepeat = jp.length > 1 ? (int) clamp(parseFloat(jp[1], 1.0F), 1.0F, 5.0F) : 1;
                continue;
            }
            if (lower.startsWith("stutter_")) {
                nextStutter = (int) clamp(parseFloat(lower.substring(8), 2.0F), 1.0F, 5.0F);
                continue;
            }
            if (lower.startsWith("reverb_")) {
                reverbMix = clamp(parseFloat(lower.substring(7), reverbMix), 0.0F, 0.9F);
                continue;
            }
            if (lower.startsWith("echo_")) {
                echoMix = clamp(parseFloat(lower.substring(5), echoMix), 0.0F, 0.85F);
                continue;
            }
            if (lower.startsWith("distort_")) {
                distortAmt = clamp(parseFloat(lower.substring(8), distortAmt), 0.0F, 1.0F);
                continue;
            }
            if (lower.startsWith("radio_")) {
                radioFilter = parseFloat(lower.substring(6), 1.0F) >= 0.5F;
                continue;
            }
            if (lower.startsWith("digits_")) {
                digitByDigit = parseFloat(lower.substring(7), 0.0F) >= 0.5F;
                continue;
            }
            if (lower.startsWith("sub_")) {
                continue;
            }
            if (".".equals(rawTok) || ",".equals(rawTok)) {
                segments.add(new float[(int) (SAMPLE_RATE * 0.18F)]);
                segmentGaps.add(0.0F);
                continue;
            }
            if ("..".equals(rawTok)) {
                segments.add(new float[(int) (SAMPLE_RATE * 0.42F)]);
                segmentGaps.add(0.0F);
                continue;
            }
            if ("...".equals(rawTok)) {
                segments.add(new float[(int) (SAMPLE_RATE * 0.72F)]);
                segmentGaps.add(0.0F);
                continue;
            }

            List<String> expanded = expandToken(rawTok, digitByDigit);
            for (String subTok : expanded) {
                String subLow = subTok.toLowerCase(Locale.ROOT);
                float[] clip = resolveTokenAudio(packName, subTok, subLow, pitch, speed, jamLevel, jamRepeat, rng);
                if (clip != null && clip.length > 0) {
                    if (Math.abs(wordGain - 1.0F) > 0.01F) {
                        for (int k = 0; k < clip.length; k++) clip[k] *= wordGain;
                    }
                    if (nextStutter > 0) {
                        clip = applyStutter(clip, nextStutter, rng);
                        nextStutter = 0;
                    }
                    segments.add(clip);
                    segmentGaps.add(gapSec - overlapSec);
                }
            }
        }

        if (segments.isEmpty()) {
            return encodePcm(genBell(true));
        }

        // 计算拼接总长度（含大型地下设施混凝土大厅混响尾音余量）
        float tailSec = (reverbMix > 0.01F || echoMix > 0.01F) ? 1.85F : 0.08F;
        int tailSamples = (int) (SAMPLE_RATE * tailSec);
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

        // 完整设施广播 DSP 链
        if (radioFilter) {
            applyButterworthRadioBandpass(mix, rng);
        }
        if (distortAmt > 0.01F) {
            applyDistortion(mix, distortAmt);
        }
        if (echoMix > 0.01F) {
            applyCorridorEcho(mix, echoMix);
        }
        if (reverbMix > 0.01F) {
            applySchroederFacilityReverb(mix, reverbMix);
        }
        normalizeSoft(mix);
        byte[] finalPcm = encodePcm(mix);
        RENDERED_CACHE.put(cacheKey, finalPcm);
        writePcmToWav(diskWav, finalPcm);
        return finalPcm;
    }

    private static void writePcmToWav(Path target, byte[] pcm) {
        if (target == null || pcm == null || pcm.length == 0) return;
        try {
            AudioFormat fmt = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, SAMPLE_RATE, 16, 1, 2, SAMPLE_RATE, false);
            try (AudioInputStream ais = new AudioInputStream(new ByteArrayInputStream(pcm), fmt, pcm.length / 2)) {
                AudioSystem.write(ais, AudioFileFormat.Type.WAVE, target.toFile());
            }
        } catch (Exception ignored) {}
    }

    private static List<String> splitInitialTokens(String raw) {
        List<String> out = new ArrayList<>();
        for (String p : raw.trim().split("\\s+")) {
            if (!p.isEmpty()) out.add(p);
        }
        return out;
    }

    private static List<String> expandToken(String rawTok, boolean digitByDigit) {
        List<String> out = new ArrayList<>();
        String low = rawTok.toLowerCase(Locale.ROOT);

        // NATO 拼读标签: nato_A3 -> alpha three
        if (low.startsWith("nato_") && low.length() > 5) {
            String body = low.substring(5);
            for (int i = 0; i < body.length(); i++) {
                char c = body.charAt(i);
                if (c >= 'a' && c <= 'z') out.add(NATO[c - 'a']);
                else if (c >= '0' && c <= '9') out.add(ONES[c - '0']);
            }
            return out;
        }

        // 单位后缀（如 92.5% -> 92.5 + percent, 128RPM -> 128 + r p m, 256SU -> 256 + stress units）
        if (low.endsWith("%") && low.length() > 1) {
            out.addAll(expandToken(rawTok.substring(0, rawTok.length() - 1), digitByDigit));
            out.add("percent");
            return out;
        }
        if (low.matches("-?\\d+(\\.\\d+)?su")) {
            out.addAll(expandToken(rawTok.substring(0, rawTok.length() - 2), digitByDigit));
            out.add("stress");
            out.add("units");
            return out;
        }
        if (low.matches("-?\\d+(\\.\\d+)?rpm")) {
            out.addAll(expandToken(rawTok.substring(0, rawTok.length() - 3), digitByDigit));
            out.add("r");
            out.add("p");
            out.add("m");
            return out;
        }
        if ("1st".equals(low)) { out.add("first"); return out; }
        if ("2nd".equals(low)) { out.add("second"); return out; }
        if ("3rd".equals(low)) { out.add("third"); return out; }

        // 编号格式（如 SCP-173 / MTF-9）
        if (low.matches("[a-z]{2,4}-\\d+")) {
            int dash = low.indexOf('-');
            String prefix = low.substring(0, dash);
            for (int i = 0; i < prefix.length(); i++) out.add(String.valueOf(prefix.charAt(i)));
            String num = low.substring(dash + 1);
            for (int i = 0; i < num.length(); i++) out.add(ONES[num.charAt(i) - '0']);
            return out;
        }

        // 纯数值展开
        if (rawTok.matches("-?\\d+(\\.\\d+)?")) {
            if (digitByDigit) {
                for (int i = 0; i < rawTok.length(); i++) {
                    char c = rawTok.charAt(i);
                    if (c == '-') out.add("minus");
                    else if (c == '.') out.add("point");
                    else out.add(ONES[c - '0']);
                }
                return out;
            }
            expandNaturalNumber(rawTok, out);
            return out;
        }

        out.add(rawTok);
        return out;
    }

    private static void expandNaturalNumber(String numStr, List<String> out) {
        String s = numStr;
        if (s.startsWith("-")) {
            out.add("minus");
            s = s.substring(1);
        }
        int dot = s.indexOf('.');
        String intPart = dot >= 0 ? s.substring(0, dot) : s;
        String fracPart = dot >= 0 ? s.substring(dot + 1) : "";
        try {
            long val = Long.parseLong(intPart);
            if (val == 0) {
                out.add("zero");
            } else if (val <= 999999) {
                appendIntUnderMillion((int) val, out);
            } else {
                for (int i = 0; i < intPart.length(); i++) out.add(ONES[intPart.charAt(i) - '0']);
            }
        } catch (NumberFormatException e) {
            for (int i = 0; i < intPart.length(); i++) out.add(ONES[intPart.charAt(i) - '0']);
        }
        if (!fracPart.isEmpty()) {
            out.add("point");
            for (int i = 0; i < fracPart.length(); i++) {
                out.add(ONES[fracPart.charAt(i) - '0']);
            }
        }
    }

    private static void appendIntUnderMillion(int n, List<String> out) {
        if (n >= 1000) {
            appendIntUnderThousand(n / 1000, out);
            out.add("thousand");
            n %= 1000;
        }
        if (n > 0) {
            appendIntUnderThousand(n, out);
        }
    }

    private static void appendIntUnderThousand(int n, List<String> out) {
        if (n >= 100) {
            out.add(ONES[n / 100]);
            out.add("hundred");
            n %= 100;
        }
        if (n >= 20) {
            out.add(TENS[n / 10]);
            if (n % 10 > 0) out.add(ONES[n % 10]);
        } else if (n > 0) {
            out.add(ONES[n]);
        }
    }

    private static float[] resolveTokenAudio(String packName, String rawTok, String lower,
                                             float pitch, float speed, int jamLevel, int jamRepeat, Random rng) {
        // 1. 完整内置广播音效库
        switch (lower) {
            case "bell_start", "bell" -> { return genBell(true); }
            case "bell_end" -> { return genBell(false); }
            case "bell_warn", "chime" -> { return genWarnChime(); }
            case "beep" -> { return genShortBeep(980.0F, 0.14F); }
            case "beep_high" -> { return genShortBeep(1480.0F, 0.12F); }
            case "beep_low" -> { return genShortBeep(520.0F, 0.16F); }
            case "alarm" -> { return genShortAlarm(); }
            case "siren" -> { return genSirenSweep(); }
            case "klaxon" -> { return genKlaxon(); }
            case "static" -> { return genStaticBurst(0.22F, rng); }
            case "glitch" -> { return genGlitchPulse(rng); }
            case "crackle" -> { return genCrackle(0.28F, rng); }
            case "power_down" -> { return genPowerSweep(false); }
            case "power_up" -> { return genPowerSweep(true); }
            default -> {}
        }

        // 2. 优先加载外部语音包 .wav（支持原始大小写、小写、去标点、以及中文词原名）
        String cleanWord = lower.replaceAll("[^a-z0-9_\\u4e00-\\u9fa5]", "");
        float[] loaded = loadWordFromPack(packName, rawTok);
        if (loaded == null && !rawTok.equals(lower)) loaded = loadWordFromPack(packName, lower);
        if (loaded == null && !cleanWord.isEmpty() && !cleanWord.equals(lower)) loaded = loadWordFromPack(packName, cleanWord);
        if (loaded == null && !"default".equals(packName)) {
            loaded = loadWordFromPack("default", lower);
            if (loaded == null && !cleanWord.isEmpty()) loaded = loadWordFromPack("default", cleanWord);
        }

        float[] base;
        if (loaded != null) {
            float rateScale = clamp(pitch * speed, 0.45F, 2.4F);
            base = (Math.abs(rateScale - 1.0F) < 0.015F) ? loaded.clone() : resample(loaded, rateScale);
        } else {
            // 2.5 优先调用系统原生 TTS（Windows SAPI5 / macOS say / Linux espeak-ng），支持清晰中英文发音并自动缓存
            float[] nativeTts = synthesizeViaOsTts(rawTok);
            if (nativeTts != null && nativeTts.length > 32) {
                float rateScale = clamp(pitch * speed, 0.45F, 2.4F);
                base = (Math.abs(rateScale - 1.0F) < 0.015F) ? nativeTts.clone() : resample(nativeTts, rateScale);
            } else {
                // 3. 无系统 TTS 环境时回退到内置 Klatt 多共振峰音素引擎
                String mapped = CN_FACILITY_MAP.getOrDefault(rawTok, CN_FACILITY_MAP.getOrDefault(cleanWord, cleanWord));
                if (mapped.isEmpty()) mapped = lower;
                base = synthesizeFormantWord(mapped, pitch, speed, rng);
            }
        }

        if (jamLevel > 0 && base.length > 64) {
            applyJamEffect(base, jamLevel, jamRepeat, rng);
        }
        applyEdgeFade(base, 120);
        return base;
    }

    private static float[] loadWordFromPack(String packName, String word) {
        if (word == null || word.isEmpty() || word.contains("..") || word.contains("/") || word.contains("\\")) {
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


    private static final Map<String, float[]> OS_TTS_CACHE = createBoundedCache(64);

    /** 清理运行期内存语音缓存（不删除磁盘持久缓存）。 */
    public static void clearRuntimeCaches() {
        WORD_CACHE.clear();
        RENDERED_CACHE.clear();
        OS_TTS_CACHE.clear();
    }
    private static volatile boolean osTtsAvailable = true;

    /**
     * 调用系统原生语音合成器将单词/短语渲染为 22050Hz 单声道浮点 PCM 并缓存：
     * Windows 使用内置 System.Speech (SAPI5，无需安装第三方软件，原生支持中/英文)；
     * macOS 使用 say + afconvert；Linux 使用 espeak-ng / espeak。
     */
    private static float[] synthesizeViaOsTts(String text) {
        if (!osTtsAvailable || text == null || text.isBlank()) return null;
        String key = text.trim();
        if (OS_TTS_CACHE.containsKey(key)) {
            return OS_TTS_CACHE.get(key);
        }
        Path tmpWav = null;
        try {
            tmpWav = Files.createTempFile("cer_cassie_", ".wav");
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            ProcessBuilder pb;
            if (os.contains("win")) {
                String ps = "Add-Type -AssemblyName System.Speech; "
                        + "$s = New-Object System.Speech.Synthesis.SpeechSynthesizer; "
                        + "try { $s.SelectVoiceByHints([System.Speech.Synthesis.VoiceGender]::Male) } catch {} "
                        + "$s.Rate = -2; "
                        + "$fmt = New-Object System.Speech.AudioFormat.SpeechAudioFormatInfo(22050, [System.Speech.AudioFormat.AudioBitsPerSample]::Sixteen, [System.Speech.AudioFormat.AudioChannel]::Mono); "
                        + "$s.SetOutputToWaveFile($env:CER_TTS_OUT, $fmt); "
                        + "$s.Speak($env:CER_TTS_TEXT); "
                        + "$s.Dispose();";
                pb = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden", "-Command", ps);
                pb.environment().put("CER_TTS_TEXT", key);
                pb.environment().put("CER_TTS_OUT", tmpWav.toAbsolutePath().toString());
            } else if (os.contains("mac")) {
                pb = new ProcessBuilder("say", "-r", "145", "-o", tmpWav.toAbsolutePath().toString(), "--data-format=LEI16@22050", "--", key);
            } else {
                pb = new ProcessBuilder("espeak-ng", "-v", "en+m3", "-p", "36", "-s", "135", "-w", tmpWav.toAbsolutePath().toString(), "--", key);
            }
            pb.redirectErrorStream(true);
            pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
            Process proc = pb.start();
            boolean finished = proc.waitFor(4500L, java.util.concurrent.TimeUnit.MILLISECONDS);
            if (!finished) {
                proc.destroyForcibly();
                return null;
            }
            if (proc.exitValue() != 0 || !Files.exists(tmpWav) || Files.size(tmpWav) < 64) {
                return null;
            }
            float[] decoded = readWavToFloat(tmpWav);
            if (decoded != null && decoded.length > 32) {
                float[] trimmed = trimSilence(decoded, 0.012F);
                OS_TTS_CACHE.put(key, trimmed);
                return trimmed;
            }
        } catch (IOException e) {
            // 系统无对应 TTS 命令时关闭探测，避免每次都阻塞
            osTtsAvailable = false;
        } catch (Exception ignored) {
        } finally {
            if (tmpWav != null) {
                try { Files.deleteIfExists(tmpWav); } catch (IOException ignored) {}
            }
        }
        return null;
    }

    private static float[] readWavToFloat(Path wavPath) {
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
                return samples;
            }
        } catch (Exception ignored) {
            return null;
        }
    }

    private static float[] trimSilence(float[] samples, float threshold) {
        int start = 0;
        while (start < samples.length && Math.abs(samples[start]) < threshold) start++;
        int end = samples.length - 1;
        while (end > start && Math.abs(samples[end]) < threshold) end--;
        int pad = (int) (SAMPLE_RATE * 0.015F);
        start = Math.max(0, start - pad);
        end = Math.min(samples.length - 1, end + pad);
        int len = Math.max(1, end - start + 1);
        float[] out = new float[len];
        System.arraycopy(samples, start, out, 0, len);
        return out;
    }

    // =========================================================================
    // 完整版 Klatt 风格多共振峰 + 辅音音素合成器
    // =========================================================================

    private record PhonemeSpec(float f1, float f2, float f3, float durSec, boolean voiced, float noiseMix, boolean plosive) {}

    private static PhonemeSpec specOf(String ph) {
        return switch (ph) {
            // 元音（F1, F2, F3 单位 Hz）
            case "IY" -> new PhonemeSpec(280, 2250, 2900, 0.088F, true, 0.0F, false);
            case "IH" -> new PhonemeSpec(400, 1950, 2550, 0.072F, true, 0.0F, false);
            case "EY" -> new PhonemeSpec(480, 2080, 2650, 0.095F, true, 0.0F, false);
            case "EH" -> new PhonemeSpec(560, 1800, 2500, 0.078F, true, 0.0F, false);
            case "AE" -> new PhonemeSpec(700, 1700, 2450, 0.092F, true, 0.0F, false);
            case "AA" -> new PhonemeSpec(740, 1150, 2450, 0.095F, true, 0.0F, false);
            case "AO" -> new PhonemeSpec(570, 880, 2400, 0.092F, true, 0.0F, false);
            case "OW" -> new PhonemeSpec(460, 920, 2380, 0.098F, true, 0.0F, false);
            case "UW" -> new PhonemeSpec(320, 880, 2250, 0.092F, true, 0.0F, false);
            case "AH" -> new PhonemeSpec(600, 1220, 2420, 0.072F, true, 0.0F, false);
            case "ER" -> new PhonemeSpec(480, 1340, 1700, 0.088F, true, 0.0F, false);
            case "AY" -> new PhonemeSpec(720, 1300, 2450, 0.105F, true, 0.0F, false);
            case "AW" -> new PhonemeSpec(700, 1180, 2400, 0.105F, true, 0.0F, false);
            case "OY" -> new PhonemeSpec(520, 960, 2400, 0.105F, true, 0.0F, false);
            // 流音/半元音/鼻音
            case "W"  -> new PhonemeSpec(310, 720, 2200, 0.055F, true, 0.02F, false);
            case "Y"  -> new PhonemeSpec(290, 2180, 2800, 0.055F, true, 0.02F, false);
            case "R"  -> new PhonemeSpec(430, 1300, 1650, 0.058F, true, 0.04F, false);
            case "L"  -> new PhonemeSpec(360, 1050, 2550, 0.060F, true, 0.02F, false);
            case "M"  -> new PhonemeSpec(280, 950, 2200, 0.062F, true, 0.03F, false);
            case "N"  -> new PhonemeSpec(290, 1500, 2450, 0.060F, true, 0.03F, false);
            case "NG" -> new PhonemeSpec(280, 1200, 2350, 0.065F, true, 0.03F, false);
            // 浊擦音
            case "V"  -> new PhonemeSpec(340, 1300, 2400, 0.055F, true, 0.35F, false);
            case "Z"  -> new PhonemeSpec(320, 1650, 2600, 0.062F, true, 0.55F, false);
            case "JH" -> new PhonemeSpec(350, 1800, 2600, 0.060F, true, 0.50F, true);
            // 清擦音
            case "S"  -> new PhonemeSpec(350, 2600, 4800, 0.072F, false, 1.0F, false);
            case "SH" -> new PhonemeSpec(350, 2100, 3200, 0.075F, false, 1.0F, false);
            case "F"  -> new PhonemeSpec(350, 1700, 3600, 0.065F, false, 0.85F, false);
            case "TH" -> new PhonemeSpec(350, 1900, 3900, 0.062F, false, 0.78F, false);
            case "H"  -> new PhonemeSpec(550, 1500, 2500, 0.052F, false, 0.65F, false);
            // 爆破音
            case "P"  -> new PhonemeSpec(350, 1100, 2300, 0.048F, false, 0.75F, true);
            case "T"  -> new PhonemeSpec(350, 2100, 3500, 0.048F, false, 0.85F, true);
            case "K"  -> new PhonemeSpec(350, 1650, 2800, 0.052F, false, 0.80F, true);
            case "CH" -> new PhonemeSpec(350, 2200, 3300, 0.062F, false, 0.90F, true);
            case "B"  -> new PhonemeSpec(260, 1000, 2200, 0.046F, true, 0.25F, true);
            case "D"  -> new PhonemeSpec(280, 1700, 2600, 0.046F, true, 0.28F, true);
            case "G"  -> new PhonemeSpec(280, 1500, 2400, 0.050F, true, 0.25F, true);
            default   -> new PhonemeSpec(520, 1450, 2450, 0.068F, true, 0.05F, false);
        };
    }

    private static String[] wordToPhonemes(String word) {
        if (LEXICON.containsKey(word)) {
            return LEXICON.get(word);
        }
        // 单字母拼读
        if (word.length() == 1 && word.charAt(0) >= 'a' && word.charAt(0) <= 'z') {
            return switch (word.charAt(0)) {
                case 'a' -> new String[]{"EY"};
                case 'b' -> new String[]{"B", "IY"};
                case 'c' -> new String[]{"S", "IY"};
                case 'd' -> new String[]{"D", "IY"};
                case 'e' -> new String[]{"IY"};
                case 'f' -> new String[]{"EH", "F"};
                case 'g' -> new String[]{"JH", "IY"};
                case 'h' -> new String[]{"EY", "CH"};
                case 'i' -> new String[]{"AY"};
                case 'j' -> new String[]{"JH", "EY"};
                case 'k' -> new String[]{"K", "EY"};
                case 'l' -> new String[]{"EH", "L"};
                case 'm' -> new String[]{"EH", "M"};
                case 'n' -> new String[]{"EH", "N"};
                case 'o' -> new String[]{"OW"};
                case 'p' -> new String[]{"P", "IY"};
                case 'q' -> new String[]{"K", "Y", "UW"};
                case 'r' -> new String[]{"AA", "R"};
                case 's' -> new String[]{"EH", "S"};
                case 't' -> new String[]{"T", "IY"};
                case 'u' -> new String[]{"Y", "UW"};
                case 'v' -> new String[]{"V", "IY"};
                case 'w' -> new String[]{"D", "AH", "B", "L", "Y", "UW"};
                case 'x' -> new String[]{"EH", "K", "S"};
                case 'y' -> new String[]{"W", "AY"};
                default  -> new String[]{"Z", "IY"};
            };
        }
        // 规则式英语字素 -> 音素转换（覆盖任意未收录英文词）
        List<String> phs = new ArrayList<>();
        int i = 0;
        int len = word.length();
        while (i < len) {
            if (i + 1 < len) {
                String pair = word.substring(i, i + 2);
                switch (pair) {
                    case "sh" -> { phs.add("SH"); i += 2; continue; }
                    case "ch" -> { phs.add("CH"); i += 2; continue; }
                    case "th" -> { phs.add("TH"); i += 2; continue; }
                    case "ng" -> { phs.add("NG"); i += 2; continue; }
                    case "ph" -> { phs.add("F"); i += 2; continue; }
                    case "ee", "ea" -> { phs.add("IY"); i += 2; continue; }
                    case "oo" -> { phs.add("UW"); i += 2; continue; }
                    case "ou", "ow" -> { phs.add("AW"); i += 2; continue; }
                    case "ai", "ay" -> { phs.add("EY"); i += 2; continue; }
                    case "oi", "oy" -> { phs.add("OY"); i += 2; continue; }
                    case "er", "ir", "ur" -> { phs.add("ER"); i += 2; continue; }
                    case "ar" -> { phs.add("AA"); phs.add("R"); i += 2; continue; }
                    case "or" -> { phs.add("AO"); phs.add("R"); i += 2; continue; }
                    default -> {}
                }
            }
            char c = word.charAt(i++);
            switch (c) {
                case 'a' -> phs.add("AE");
                case 'e' -> phs.add(i == len && len > 2 ? "" : "EH");
                case 'i' -> phs.add("IH");
                case 'o' -> phs.add("AO");
                case 'u' -> phs.add("AH");
                case 'y' -> phs.add(i == len ? "IY" : "Y");
                case 'b' -> phs.add("B");
                case 'c' -> phs.add("K");
                case 'd' -> phs.add("D");
                case 'f' -> phs.add("F");
                case 'g' -> phs.add("G");
                case 'h' -> phs.add("H");
                case 'j' -> phs.add("JH");
                case 'k' -> phs.add("K");
                case 'l' -> phs.add("L");
                case 'm' -> phs.add("M");
                case 'n' -> phs.add("N");
                case 'p' -> phs.add("P");
                case 'q' -> { phs.add("K"); phs.add("W"); }
                case 'r' -> phs.add("R");
                case 's' -> phs.add("S");
                case 't' -> phs.add("T");
                case 'v' -> phs.add("V");
                case 'w' -> phs.add("W");
                case 'x' -> { phs.add("K"); phs.add("S"); }
                case 'z' -> phs.add("Z");
                default -> {
                    // 非 ASCII 字符（如未映射中文）：按字符码生成清晰双音节机械共振峰
                    if (c > 127) {
                        String[] pool = {"AA", "IY", "OW", "EH", "UW", "AO"};
                        phs.add(pool[c % pool.length]);
                        phs.add("N");
                    }
                }
            }
        }
        phs.removeIf(String::isEmpty);
        if (phs.isEmpty()) phs.add("AH");
        return phs.toArray(new String[0]);
    }

    /**
     * Klatt 风格三共振峰（F1/F2/F3）串联/并联音素合成器（带协同发音平滑过渡与设施机械声码器质感）。
     */
    private static float[] synthesizeFormantWord(String word, float pitch, float speed, Random rng) {
        String[] phs = wordToPhonemes(word);
        PhonemeSpec[] specs = new PhonemeSpec[phs.length];
        int totalSamples = 0;
        int[] lengths = new int[phs.length];
        for (int i = 0; i < phs.length; i++) {
            specs[i] = specOf(phs[i]);
            lengths[i] = Math.max(220, Math.round(specs[i].durSec * SAMPLE_RATE / speed));
            totalSamples += lengths[i];
        }

        float[] out = new float[totalSamples];
        float baseF0 = 118.0F * pitch; // C.A.S.S.I.E. 偏低沉设施男声基频
        double glottalPhase = 0.0;

        // 3 个共振峰二阶谐振器状态
        float y1_1 = 0, y1_2 = 0;
        float y2_1 = 0, y2_2 = 0;
        float y3_1 = 0, y3_2 = 0;
        // 擦音高通状态
        float nPrev = 0, nHp = 0;

        int cursor = 0;
        for (int p = 0; p < specs.length; p++) {
            PhonemeSpec cur = specs[p];
            PhonemeSpec next = (p + 1 < specs.length) ? specs[p + 1] : cur;
            int len = lengths[p];

            for (int i = 0; i < len; i++) {
                float u = i / (float) len;
                // 末尾 28% 向下一个音素协同发音插值
                float coart = (u > 0.72F) ? (u - 0.72F) / 0.28F : 0.0F;
                float f1 = (cur.f1 + (next.f1 - cur.f1) * coart) * (0.95F + 0.08F * pitch);
                float f2 = (cur.f2 + (next.f2 - cur.f2) * coart) * (0.96F + 0.06F * pitch);
                float f3 = (cur.f3 + (next.f3 - cur.f3) * coart);

                // 词尾微降语调（设施广播平直机械韵律）
                float globalPos = (cursor + i) / (float) Math.max(1, totalSamples);
                float f0 = baseF0 * (1.03F - 0.11F * globalPos);

                // 声门激励脉冲（类似 Rosenberg 脉冲的富谐波锯齿波）
                glottalPhase += f0 / SAMPLE_RATE;
                if (glottalPhase >= 1.0) glottalPhase -= 1.0;
                float glottal = cur.voiced
                        ? (float) ((2.0 * glottalPhase - 1.0) * 0.65 + Math.sin(2.0 * Math.PI * glottalPhase) * 0.35)
                        : 0.0F;

                // 辅音擦音/爆破噪声激励
                float white = rng.nextFloat() * 2.0F - 1.0F;
                nHp = 0.85F * (nHp + white - nPrev);
                nPrev = white;

                float env = 1.0F;
                if (cur.plosive) {
                    // 爆破音：前 35% 闭塞静音，后 65% 短促爆破脉冲
                    if (u < 0.35F) {
                        env = 0.04F;
                    } else {
                        float bu = (u - 0.35F) / 0.65F;
                        env = (float) Math.exp(-bu * 4.5);
                    }
                } else {
                    float att = Math.min(1.0F, i / (SAMPLE_RATE * 0.008F));
                    float rel = Math.min(1.0F, (len - i) / (SAMPLE_RATE * 0.010F));
                    env = att * rel;
                }

                float excit = (glottal * (1.0F - cur.noiseMix * 0.7F) + nHp * cur.noiseMix * 0.85F) * env;

                // 3 个并联二阶共振峰滤波器（BW1=70Hz, BW2=110Hz, BW3=170Hz）
                float r1 = (float) Math.exp(-Math.PI * 75.0 / SAMPLE_RATE);
                float a1 = -2.0F * r1 * (float) Math.cos(2.0 * Math.PI * f1 / SAMPLE_RATE);
                float b1 = r1 * r1;
                float out1 = (1.0F - r1) * excit - a1 * y1_1 - b1 * y1_2;
                y1_2 = y1_1; y1_1 = out1;

                float r2 = (float) Math.exp(-Math.PI * 115.0 / SAMPLE_RATE);
                float a2 = -2.0F * r2 * (float) Math.cos(2.0 * Math.PI * f2 / SAMPLE_RATE);
                float b2 = r2 * r2;
                float out2 = (1.0F - r2) * excit - a2 * y2_1 - b2 * y2_2;
                y2_2 = y2_1; y2_1 = out2;

                float r3 = (float) Math.exp(-Math.PI * 180.0 / SAMPLE_RATE);
                float a3 = -2.0F * r3 * (float) Math.cos(2.0 * Math.PI * f3 / SAMPLE_RATE);
                float b3 = r3 * r3;
                float out3 = (1.0F - r3) * excit - a3 * y3_1 - b3 * y3_2;
                y3_2 = y3_1; y3_1 = out3;

                float sample = out1 * 0.56F + out2 * 0.34F + out3 * 0.16F;
                if (!cur.voiced && cur.noiseMix > 0.5F) {
                    sample += nHp * env * 0.24F;
                }
                out[cursor + i] = (float) Math.tanh(sample * 2.1F) * 0.62F;
            }
            cursor += len;
        }
        return out;
    }

    // =========================================================================
    // 内置完整设施广播音效库
    // =========================================================================

    /** SCP:SL 概念设施广播风格的沉重金属双音钟声（带 FM 泛音与低频广播底噪起音） */
    private static float[] genBell(boolean start) {
        float dur = start ? 1.15F : 0.95F;
        int n = (int) (SAMPLE_RATE * dur);
        float[] buf = new float[n];
        double f1 = start ? 659.25 : 493.88;
        double f2 = start ? 493.88 : 392.00;
        for (int i = 0; i < n; i++) {
            double t = i / SAMPLE_RATE;
            double s = 0.0;
            double e1 = Math.min(1.0, t / 0.006) * Math.exp(-t * 3.6);
            double mod1 = 0.35 * Math.sin(2 * Math.PI * f1 * 2.76 * t) * Math.exp(-t * 8.0);
            s += (Math.sin(2 * Math.PI * f1 * t + mod1)
                    + 0.32 * Math.sin(2 * Math.PI * f1 * 2.0 * t) * Math.exp(-t * 5.0)
                    + 0.18 * Math.sin(2 * Math.PI * f1 * 0.5 * t)) * e1;

            double t2 = t - 0.32;
            if (t2 > 0) {
                double e2 = Math.min(1.0, t2 / 0.008) * Math.exp(-t2 * 2.8);
                double mod2 = 0.30 * Math.sin(2 * Math.PI * f2 * 2.76 * t2) * Math.exp(-t2 * 7.0);
                s += (Math.sin(2 * Math.PI * f2 * t2 + mod2)
                        + 0.28 * Math.sin(2 * Math.PI * f2 * 2.0 * t2) * Math.exp(-t2 * 4.5)
                        + 0.22 * Math.sin(2 * Math.PI * f2 * 0.5 * t2)) * e2;
            }
            double humEnv = Math.min(1.0, t / 0.04) * Math.min(1.0, (dur - t) / 0.15);
            s += (0.045 * Math.sin(2 * Math.PI * 60.0 * t) + 0.025 * Math.sin(2 * Math.PI * 120.0 * t)) * humEnv;
            buf[i] = (float) (s * 0.48);
        }
        return buf;
    }

    private static float[] genWarnChime() {
        float dur = 0.68F;
        int n = (int) (SAMPLE_RATE * dur);
        float[] buf = new float[n];
        double[] freqs = {587.33, 783.99, 1046.50};
        for (int i = 0; i < n; i++) {
            double t = i / SAMPLE_RATE;
            double s = 0.0;
            for (int k = 0; k < 3; k++) {
                double tk = t - k * 0.14;
                if (tk > 0 && tk < 0.32) {
                    double e = Math.min(1.0, tk / 0.006) * Math.exp(-tk * 8.0);
                    s += (Math.sin(2 * Math.PI * freqs[k] * tk) + 0.22 * Math.sin(4 * Math.PI * freqs[k] * tk)) * e;
                }
            }
            buf[i] = (float) (s * 0.48);
        }
        return buf;
    }

    private static float[] genShortBeep(float freq, float dur) {
        int n = (int) (SAMPLE_RATE * dur);
        float[] buf = new float[n];
        for (int i = 0; i < n; i++) {
            float t = i / SAMPLE_RATE;
            float env = Math.min(1.0F, t / 0.006F) * Math.min(1.0F, (dur - t) / 0.014F);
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

    private static float[] genSirenSweep() {
        int n = (int) (SAMPLE_RATE * 0.85F);
        float[] buf = new float[n];
        double phase = 0.0;
        for (int i = 0; i < n; i++) {
            float t = i / SAMPLE_RATE;
            float freq = 480.0F + 420.0F * (float) (0.5 - 0.5 * Math.cos(2.0 * Math.PI * t / 0.85));
            phase += 2.0 * Math.PI * freq / SAMPLE_RATE;
            float env = Math.min(1.0F, t / 0.02F) * Math.min(1.0F, (0.85F - t) / 0.05F);
            buf[i] = (float) Math.tanh((Math.sin(phase) + 0.3 * Math.sin(2 * phase)) * 1.3) * 0.48F * env;
        }
        return buf;
    }

    private static float[] genKlaxon() {
        int n = (int) (SAMPLE_RATE * 0.62F);
        float[] buf = new float[n];
        for (int i = 0; i < n; i++) {
            float t = i / SAMPLE_RATE;
            float gate = ((t % 0.30F) < 0.22F) ? 1.0F : 0.05F;
            float s = (float) (Math.sin(2 * Math.PI * 392.0 * t)
                    + 0.6 * Math.sin(2 * Math.PI * 523.25 * t)
                    + 0.4 * Math.sin(2 * Math.PI * 784.0 * t));
            buf[i] = (float) Math.tanh(s * 1.5) * 0.50F * gate;
        }
        return buf;
    }

    private static float[] genStaticBurst(float dur, Random rng) {
        int n = (int) (SAMPLE_RATE * dur);
        float[] buf = new float[n];
        for (int i = 0; i < n; i++) {
            float t = i / SAMPLE_RATE;
            float env = Math.min(1.0F, t / 0.01F) * Math.min(1.0F, (dur - t) / 0.025F);
            buf[i] = (rng.nextFloat() * 2.0F - 1.0F) * 0.30F * env;
        }
        return buf;
    }

    private static float[] genGlitchPulse(Random rng) {
        int n = (int) (SAMPLE_RATE * 0.26F);
        float[] buf = new float[n];
        float freq = 180.0F;
        for (int i = 0; i < n; i++) {
            if (i % 700 == 0) freq = 140.0F + rng.nextFloat() * 980.0F;
            float t = i / SAMPLE_RATE;
            float sq = Math.sin(2 * Math.PI * freq * t) >= 0 ? 1.0F : -1.0F;
            buf[i] = (sq * 0.24F + (rng.nextFloat() * 2.0F - 1.0F) * 0.22F);
        }
        return buf;
    }

    private static float[] genCrackle(float dur, Random rng) {
        int n = (int) (SAMPLE_RATE * dur);
        float[] buf = new float[n];
        for (int i = 0; i < n; i++) {
            buf[i] = rng.nextFloat() < 0.04F ? (rng.nextFloat() * 2.0F - 1.0F) * 0.65F : (rng.nextFloat() * 2.0F - 1.0F) * 0.05F;
        }
        return buf;
    }

    private static float[] genPowerSweep(boolean up) {
        float dur = 0.72F;
        int n = (int) (SAMPLE_RATE * dur);
        float[] buf = new float[n];
        double phase = 0.0;
        for (int i = 0; i < n; i++) {
            float u = i / (float) n;
            float freq = up ? (90.0F + 420.0F * u * u) : (510.0F * (1.0F - 0.84F * u));
            phase += 2.0 * Math.PI * freq / SAMPLE_RATE;
            float env = Math.min(1.0F, u / 0.06F) * Math.min(1.0F, (1.0F - u) / 0.12F);
            buf[i] = (float) Math.tanh((Math.sin(phase) + 0.45 * Math.sin(2 * phase)) * 1.25) * 0.48F * env;
        }
        return buf;
    }

    // =========================================================================
    // 故障与完整设施声学 DSP 链
    // =========================================================================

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

    private static float[] applyStutter(float[] seg, int count, Random rng) {
        int slice = Math.min(seg.length, Math.max(240, (int) (SAMPLE_RATE * 0.085F)));
        int gap = (int) (SAMPLE_RATE * 0.032F);
        int prefixLen = count * (slice + gap);
        float[] out = new float[prefixLen + seg.length];
        for (int c = 0; c < count; c++) {
            int off = c * (slice + gap);
            for (int i = 0; i < slice; i++) {
                float hiss = (rng.nextFloat() * 2.0F - 1.0F) * 0.05F;
                out[off + i] = seg[i] * 0.92F + hiss;
            }
        }
        System.arraycopy(seg, 0, out, prefixLen, seg.length);
        return out;
    }

    private static void applyJamEffect(float[] seg, int jamLevel, int repeatCount, Random rng) {
        float prob = jamLevel / 100.0F;
        int grain = Math.max(120, (int) (SAMPLE_RATE * 0.032F));
        for (int pos = 0; pos + grain * (repeatCount + 1) < seg.length; pos += grain) {
            if (rng.nextFloat() < prob * 0.42F) {
                for (int r = 1; r <= repeatCount; r++) {
                    for (int k = 0; k < grain; k++) {
                        float noise = (rng.nextFloat() * 2.0F - 1.0F) * 0.16F * prob;
                        seg[pos + grain * r + k] = seg[pos + k] * 0.85F + noise;
                    }
                }
                pos += grain * repeatCount;
            }
        }
    }

    /** 地下大型设施 PA 广播音色链：保留厚重低频胸腔共振 + PA 号角中频临场感 + 轻微 AI 金属合成叠层 */
    private static void applyButterworthRadioBandpass(float[] buf, Random rng) {
        float hpA = 0.973F;
        float lpA = 0.72F;
        double w0 = 2.0 * Math.PI * 1750.0 / SAMPLE_RATE;
        double cosW = Math.cos(w0);
        double sinW = Math.sin(w0);
        double A = Math.pow(10.0, 4.2 / 40.0);
        double alpha = sinW / (2.0 * 1.15);
        double b0 = 1.0 + alpha * A, b1 = -2.0 * cosW, b2 = 1.0 - alpha * A;
        double a0 = 1.0 + alpha / A, a1 = -2.0 * cosW, a2 = 1.0 - alpha / A;
        b0 /= a0; b1 /= a0; b2 /= a0; a1 /= a0; a2 /= a0;

        float prevHp = 0, hp = 0, lp = 0;
        double x1 = 0, x2 = 0, y1 = 0, y2 = 0;
        int dblDelay = (int) (SAMPLE_RATE * 0.011F);
        float[] copy = buf.clone();

        for (int i = 0; i < buf.length; i++) {
            float x = copy[i];
            if (i >= dblDelay) {
                float mod = 0.85F + 0.15F * (float) Math.sin(2.0 * Math.PI * 56.0 * i / SAMPLE_RATE);
                x = x * 0.90F + copy[i - dblDelay] * 0.14F * mod;
            }
            hp = hpA * (hp + x - prevHp); prevHp = x;
            double eq = b0 * hp + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2;
            x2 = x1; x1 = hp; y2 = y1; y1 = eq;
            lp = lp + lpA * ((float) eq - lp);
            float hiss = (rng.nextFloat() * 2.0F - 1.0F) * 0.0018F;
            buf[i] = (float) Math.tanh((lp + hiss) * 1.32F);
        }
    }

    private static void applyDistortion(float[] buf, float amount) {
        float drive = 1.0F + amount * 6.0F;
        for (int i = 0; i < buf.length; i++) {
            buf[i] = (float) Math.tanh(buf[i] * drive) * (0.96F - 0.12F * amount);
        }
    }

    /** 地下混凝土走廊双拍回声（Slapback Echo） */
    private static void applyCorridorEcho(float[] buf, float mix) {
        int d1 = (int) (SAMPLE_RATE * 0.285F);
        int d2 = (int) (SAMPLE_RATE * 0.560F);
        float[] src = buf.clone();
        float g1 = 0.30F * mix;
        float g2 = 0.13F * mix;
        for (int i = 0; i < buf.length; i++) {
            float add = 0.0F;
            if (i >= d1) add += src[i - d1] * g1;
            if (i >= d2) add += src[i - d2] * g2;
            buf[i] += add;
        }
    }

    /** 大型地下混凝土设施大厅混响（早期反射 + 6 阻尼梳状滤波器 + 2 全通扩散器，长衰减尾音） */
    private static void applySchroederFacilityReverb(float[] buf, float mix) {
        int[] combDelays = {
                (int) (SAMPLE_RATE * 0.0373F),
                (int) (SAMPLE_RATE * 0.0487F),
                (int) (SAMPLE_RATE * 0.0613F),
                (int) (SAMPLE_RATE * 0.0739F),
                (int) (SAMPLE_RATE * 0.0887F),
                (int) (SAMPLE_RATE * 0.1069F)
        };
        float[] combGains = {0.74F, 0.72F, 0.70F, 0.68F, 0.66F, 0.64F};
        float[] wet = new float[buf.length];

        int[] erDelays = {
                (int) (SAMPLE_RATE * 0.038F),
                (int) (SAMPLE_RATE * 0.067F),
                (int) (SAMPLE_RATE * 0.103F),
                (int) (SAMPLE_RATE * 0.148F)
        };
        float[] erGains = {0.28F, 0.22F, 0.16F, 0.12F};
        for (int i = 0; i < buf.length; i++) {
            float er = 0.0F;
            for (int k = 0; k < erDelays.length; k++) {
                if (i >= erDelays[k]) er += buf[i - erDelays[k]] * erGains[k];
            }
            wet[i] = er * 0.45F;
        }

        for (int c = 0; c < combDelays.length; c++) {
            int d = combDelays[c];
            float g = combGains[c];
            float[] tmp = new float[buf.length];
            float damp = 0.0F;
            for (int i = 0; i < buf.length; i++) {
                float delayed = (i >= d) ? tmp[i - d] : 0.0F;
                damp = damp * 0.42F + delayed * 0.58F;
                tmp[i] = buf[i] + damp * g;
                wet[i] += tmp[i] * (1.0F / combDelays.length);
            }
        }

        int[] apDelays = {(int) (SAMPLE_RATE * 0.0053F), (int) (SAMPLE_RATE * 0.0117F)};
        for (int d : apDelays) {
            float g = 0.52F;
            float[] ap = new float[wet.length];
            for (int i = 0; i < wet.length; i++) {
                float x = wet[i];
                float yd = (i >= d) ? ap[i - d] : 0.0F;
                float xd = (i >= d) ? wet[i - d] : 0.0F;
                ap[i] = -g * x + xd + g * yd;
            }
            wet = ap;
        }

        float dry = 1.0F - mix * 0.25F;
        for (int i = 0; i < buf.length; i++) {
            buf[i] = buf[i] * dry + wet[i] * mix * 0.55F;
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
