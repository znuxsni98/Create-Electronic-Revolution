package com.minecart.create_electronic_revolution.client.media;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.loading.FMLPaths;
import org.jetbrains.annotations.Nullable;

import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineEvent;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 本地自定义图片与音频导入管理器：
 * <ul>
 *   <li>图片目录：{@code config/create_electronic_revolution/images/}（支持 .png，后台线程解码并在主线程注册为 DynamicTexture 供显示屏 GFX_IMAGE 节点绘制）</li>
 *   <li>音频目录：{@code config/create_electronic_revolution/audio/}（支持 .wav，供 AUDIO_PLAY_IMPORT 节点播放，游戏暂停自动静音，播完自动释放句柄）</li>
 * </ul>
 */
public final class MediaAssetManager {

    private static final Map<String, ResourceLocation> LOADED_IMAGES = new ConcurrentHashMap<>();
    private static final Set<ResourceLocation> DYNAMIC_IMAGE_LOCATIONS = ConcurrentHashMap.newKeySet();
    private static final Set<String> LOADING_IMAGES = ConcurrentHashMap.newKeySet();
    private static final Map<String, Long> IMAGE_RETRY_MS = new ConcurrentHashMap<>();
    private static final Map<String, Clip> ACTIVE_CLIPS = new ConcurrentHashMap<>();

    private static final ExecutorService IO_POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "CER-Media-IO");
        t.setDaemon(true);
        return t;
    });

    private static volatile Path cachedImagesDir;
    private static volatile Path cachedAudioDir;

    private MediaAssetManager() {}

    public static Path getImagesDir() {
        Path dir = cachedImagesDir;
        if (dir == null) {
            dir = FMLPaths.CONFIGDIR.get().resolve(CreateElectronicRevolution.MOD_ID).resolve("images");
            try {
                Files.createDirectories(dir);
            } catch (Exception ignored) {}
            cachedImagesDir = dir;
        }
        return dir;
    }

    public static Path getAudioDir() {
        Path dir = cachedAudioDir;
        if (dir == null) {
            dir = FMLPaths.CONFIGDIR.get().resolve(CreateElectronicRevolution.MOD_ID).resolve("audio");
            try {
                Files.createDirectories(dir);
            } catch (Exception ignored) {}
            cachedAudioDir = dir;
        }
        return dir;
    }

    public static void ensureDirectories() {
        getImagesDir();
        getAudioDir();
    }

    /**
     * 解析并按需异步加载用户导入的图片为 Minecraft 纹理（优先查找 config/.../images/，也可写命名空间资源路径）。
     * 避免在渲染线程执行同步磁盘 I/O 与 PNG 解码导致掉帧。
     */
    @Nullable
    public static ResourceLocation getOrLoadImage(String rawName) {
        if (rawName == null || rawName.isBlank()) return null;
        String clean = rawName.trim();
        if (clean.contains(":")) {
            return ResourceLocation.tryParse(clean);
        }
        String safe = clean.replace("\\", "/");
        if (safe.contains("..")) return null;
        if (!safe.toLowerCase(Locale.ROOT).endsWith(".png")) {
            safe = safe + ".png";
        }
        ResourceLocation cached = LOADED_IMAGES.get(safe);
        if (cached != null) return cached;

        if (!LOADING_IMAGES.add(safe)) {
            return null;
        }
        long now = System.currentTimeMillis();
        Long lastTry = IMAGE_RETRY_MS.get(safe);
        if (lastTry != null && now - lastTry < 3000L) {
            LOADING_IMAGES.remove(safe);
            return null;
        }
        IMAGE_RETRY_MS.put(safe, now);

        final String safeKey = safe;
        final Path file = getImagesDir().resolve(safeKey);
        IO_POOL.submit(() -> {
            try {
                if (!Files.isRegularFile(file)) {
                    // 回退检查模组内置预设图片 textures/preset/<safe>
                    ResourceLocation builtin = ResourceLocation.tryBuild(
                            CreateElectronicRevolution.MOD_ID,
                            "textures/preset/" + safeKey.toLowerCase(Locale.ROOT));
                    if (builtin != null) {
                        Minecraft mc = Minecraft.getInstance();
                        mc.execute(() -> {
                            try {
                                if (mc.getResourceManager().getResource(builtin).isPresent()) {
                                    LOADED_IMAGES.put(safeKey, builtin);
                                }
                            } finally {
                                LOADING_IMAGES.remove(safeKey);
                            }
                        });
                        return;
                    }
                    LOADING_IMAGES.remove(safeKey);
                    return;
                }
                NativeImage decoded;
                try (InputStream in = new FileInputStream(file.toFile())) {
                    decoded = NativeImage.read(in);
                }
                final NativeImage img = decoded;
                final String texKey = "imported_img_" + Integer.toUnsignedString(safeKey.hashCode()) + "_" + safeKey.length();
                Minecraft mc = Minecraft.getInstance();
                mc.execute(() -> {
                    try {
                        DynamicTexture tex = new DynamicTexture(img);
                        ResourceLocation rl = mc.getTextureManager().register(texKey, tex);
                        DYNAMIC_IMAGE_LOCATIONS.add(rl);
                        LOADED_IMAGES.put(safeKey, rl);
                    } catch (Exception e) {
                        img.close();
                        CreateElectronicRevolution.LOGGER.warn("[CER-Media] Failed to register imported image {}: {}", safeKey, e.getMessage());
                    } finally {
                        LOADING_IMAGES.remove(safeKey);
                    }
                });
            } catch (Exception e) {
                LOADING_IMAGES.remove(safeKey);
                CreateElectronicRevolution.LOGGER.warn("[CER-Media] Failed to load imported image {}: {}", safeKey, e.getMessage());
            }
        });
        return null;
    }

    /**
     * 播放 config/create_electronic_revolution/audio/ 中用户导入的 .wav 音频文件。
     */
    public static void playImportedAudio(String rawName, float volume) {
        if (rawName == null || rawName.isBlank()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused() || mc.level == null) return;
        String safe = rawName.trim().replace("\\", "/");
        if (safe.contains("..")) return;
        if (!safe.toLowerCase(Locale.ROOT).endsWith(".wav")) {
            safe = safe + ".wav";
        }
        final String safeKey = safe;
        final float safeVol = Float.isFinite(volume) ? volume : 0.8F;
        final Path file = getAudioDir().resolve(safeKey);
        Clip prev = ACTIVE_CLIPS.get(safeKey);
        if (prev != null && prev.isRunning()) {
            return; // 防连发重叠
        }
        IO_POOL.submit(() -> {
            if (!Files.isRegularFile(file)) return;
            Clip clip = null;
            try (AudioInputStream ais = AudioSystem.getAudioInputStream(file.toFile())) {
                Clip old = ACTIVE_CLIPS.remove(safeKey);
                if (old != null) {
                    try {
                        old.stop();
                        old.close();
                    } catch (Exception ignored) {}
                }
                clip = AudioSystem.getClip();
                clip.open(ais);
                if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                    FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
                    float clamped = Math.max(0.01F, Math.min(1.0F, safeVol));
                    float dB = (float) (20.0 * Math.log10(clamped));
                    gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), dB)));
                }
                final Clip opened = clip;
                opened.addLineListener(event -> {
                    if (event.getType() == LineEvent.Type.STOP) {
                        ACTIVE_CLIPS.remove(safeKey, opened);
                        try {
                            opened.close();
                        } catch (Exception ignored) {}
                    }
                });
                ACTIVE_CLIPS.put(safeKey, opened);
                opened.start();
            } catch (Exception e) {
                if (clip != null) {
                    try {
                        clip.close();
                    } catch (Exception ignored) {}
                }
                CreateElectronicRevolution.LOGGER.warn("[CER-Media] Failed to play imported audio {}: {}", safeKey, e.getMessage());
            }
        });
    }

    public static void stopAllAudio() {
        for (Clip c : ACTIVE_CLIPS.values()) {
            try {
                if (c != null) {
                    c.stop();
                    c.close();
                }
            } catch (Exception ignored) {}
        }
        ACTIVE_CLIPS.clear();
    }

    /**
     * 退服/切档时释放全部动态纹理显存与活跃音频句柄。
     */
    public static void clearAll() {
        stopAllAudio();
        Minecraft mc = Minecraft.getInstance();
        for (ResourceLocation rl : DYNAMIC_IMAGE_LOCATIONS) {
            try {
                mc.getTextureManager().release(rl);
            } catch (Exception ignored) {}
        }
        DYNAMIC_IMAGE_LOCATIONS.clear();
        LOADED_IMAGES.clear();
        LOADING_IMAGES.clear();
        IMAGE_RETRY_MS.clear();
    }
}
