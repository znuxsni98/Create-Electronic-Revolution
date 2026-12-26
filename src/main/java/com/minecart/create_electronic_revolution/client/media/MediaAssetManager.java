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
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 本地自定义图片与音频导入管理器：
 * <ul>
 *   <li>图片目录：{@code config/create_electronic_revolution/images/}（支持 .png，自动加载为 DynamicTexture 供显示屏 GFX_IMAGE 节点绘制）</li>
 *   <li>音频目录：{@code config/create_electronic_revolution/audio/}（支持 .wav，供 AUDIO_PLAY_IMPORT 节点播放，游戏暂停自动静音）</li>
 * </ul>
 */
public final class MediaAssetManager {

    private static final Map<String, ResourceLocation> LOADED_IMAGES = new ConcurrentHashMap<>();
    private static final Map<String, Long> IMAGE_RETRY_MS = new ConcurrentHashMap<>();
    private static final Map<String, Clip> ACTIVE_CLIPS = new ConcurrentHashMap<>();

    private MediaAssetManager() {}

    public static Path getImagesDir() {
        Path dir = FMLPaths.CONFIGDIR.get().resolve(CreateElectronicRevolution.MOD_ID).resolve("images");
        try {
            Files.createDirectories(dir);
        } catch (Exception ignored) {}
        return dir;
    }

    public static Path getAudioDir() {
        Path dir = FMLPaths.CONFIGDIR.get().resolve(CreateElectronicRevolution.MOD_ID).resolve("audio");
        try {
            Files.createDirectories(dir);
        } catch (Exception ignored) {}
        return dir;
    }

    public static void ensureDirectories() {
        getImagesDir();
        getAudioDir();
    }

    /**
     * 解析并按需加载用户导入的图片为 Minecraft 纹理（优先查找 config/.../images/，也可写命名空间资源路径）。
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
        if (!safe.toLowerCase(java.util.Locale.ROOT).endsWith(".png")) {
            safe = safe + ".png";
        }
        ResourceLocation cached = LOADED_IMAGES.get(safe);
        if (cached != null) return cached;

        long now = System.currentTimeMillis();
        Long lastTry = IMAGE_RETRY_MS.get(safe);
        if (lastTry != null && now - lastTry < 3000L) {
            return null;
        }
        IMAGE_RETRY_MS.put(safe, now);

        Path file = getImagesDir().resolve(safe);
        if (!Files.isRegularFile(file)) {
            // 若玩家未在 config 目录放同名文件，则回退检查模组内置预设图片 textures/preset/<safe>
            ResourceLocation builtin = ResourceLocation.tryBuild(CreateElectronicRevolution.MOD_ID, "textures/preset/" + safe.toLowerCase(java.util.Locale.ROOT));
            if (builtin != null && Minecraft.getInstance().getResourceManager().getResource(builtin).isPresent()) {
                LOADED_IMAGES.put(safe, builtin);
                return builtin;
            }
            return null;
        }
        try (InputStream in = new FileInputStream(file.toFile())) {
            NativeImage img = NativeImage.read(in);
            DynamicTexture tex = new DynamicTexture(img);
            String key = "imported_img_" + Math.abs(safe.hashCode());
            ResourceLocation rl = Minecraft.getInstance().getTextureManager().register(key, tex);
            LOADED_IMAGES.put(safe, rl);
            return rl;
        } catch (Exception e) {
            CreateElectronicRevolution.LOGGER.warn("[CER-Media] Failed to load imported image {}: {}", safe, e.getMessage());
            return null;
        }
    }

    /**
     * 播放 config/create_electronic_revolution/audio/ 中用户导入的 .wav 音频文件。
     */
    public static void playImportedAudio(String rawName, float volume) {
        if (rawName == null || rawName.isBlank()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) return;
        String safe = rawName.trim().replace("\\", "/");
        if (safe.contains("..")) return;
        if (!safe.toLowerCase(java.util.Locale.ROOT).endsWith(".wav")) {
            safe = safe + ".wav";
        }
        Path file = getAudioDir().resolve(safe);
        if (!Files.isRegularFile(file)) return;

        try {
            Clip prev = ACTIVE_CLIPS.get(safe);
            if (prev != null && prev.isRunning()) {
                return; // 防连发重叠
            }
            if (prev != null) {
                prev.close();
            }
            AudioInputStream ais = AudioSystem.getAudioInputStream(file.toFile());
            Clip clip = AudioSystem.getClip();
            clip.open(ais);
            if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
                float clamped = Math.max(0.01F, Math.min(1.0F, volume));
                float dB = (float) (20.0 * Math.log10(clamped));
                gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), dB)));
            }
            ACTIVE_CLIPS.put(safe, clip);
            clip.start();
        } catch (Exception e) {
            CreateElectronicRevolution.LOGGER.warn("[CER-Media] Failed to play imported audio {}: {}", safe, e.getMessage());
        }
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
}
