package com.minecart.create_electronic_revolution.init.blockentity.frontend;

import com.minecart.create_electronic_revolution.client.audio.CustomAudioManager;
import com.minecart.create_electronic_revolution.computer.graph.SimpleChannelBus;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.minecart.create_electronic_revolution.init.sound.AudioPresetConstants;
import com.minecart.create_electronic_revolution.init.block.custom.frontend.WarningBeaconBlock;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 旋转警报灯方块实体（预制设施警报）：
 * 内置 4 套工业设施警报预设（紧急火警 / 机械过载 / 辐射警戒 / 系统巡检），
 * 支持计算机频道、红石信号或常开测试触发，激活时旋转扫描光束并播放设施警报声（受全局音符盒音量控制）。
 */
public class WarningBeaconBlockEntity extends BlockEntity implements IHaveGoggleInformation {

    public static final String[] PRESET_NAMES = {
            "紧急火警 (NFPA T3)",
            "机械过载 (工业双频)",
            "潜艇/舰船总动员",
            "危化/毒气泄漏",
            "高压电弧/电力故障",
            "收容失效 / 设施封锁",
            "反应堆核心熔毁",
            "舰桥红色警戒",
            "安保入侵 / 雷达锁定",
            "系统巡检 / 安全待机"
    };

    public static final int[] COLOR_PALETTE = {
            0xFFFF2B2B, // 红
            0xFFFFC125, // 琥珀黄
            0xFFFF6A1A, // 橙红
            0xFF33C3FF, // 冰蓝
            0xFF33EE77, // 安全绿
            0xFFB85CFF  // 紫
    };

    public static final String[] COLOR_NAMES = {"红", "琥珀黄", "橙红", "冰蓝", "安全绿", "紫"};

    private String channel = "alarm";
    private double threshold = 0.5;
    private int presetIndex = 0;
    private int colorIndex = 0;
    private float spinSpeed = 16.0F;
    private boolean strobe = true;
    private boolean forceOn = false;
    private int soundMode = 1; // 0=静音, 1=设施脉冲警报, 2=设施双频警报
    private float soundVolume = 0.85F;
    private boolean active = false;
    private int tickCounter = 0;

    // 客户端旋转角度
    private float spinAngle = 0.0F;
    private float prevSpinAngle = 0.0F;

    public WarningBeaconBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.WARNING_BEACON.get(), pos, state);
    }

    public String getChannel() {
        return channel;
    }

    public double getThreshold() {
        return threshold;
    }

    public int getPresetIndex() {
        return presetIndex;
    }

    public int getColorIndex() {
        return colorIndex;
    }

    public int getColorRgb() {
        return COLOR_PALETTE[Math.floorMod(colorIndex, COLOR_PALETTE.length)];
    }

    public float getSpinSpeed() {
        return spinSpeed;
    }

    public boolean isStrobe() {
        return strobe;
    }

    public boolean isForceOn() {
        return forceOn;
    }

    public int getSoundMode() {
        return soundMode;
    }

    public float getSoundVolume() {
        return soundVolume;
    }

    public boolean isActive() {
        return active;
    }

    public float getSpinAngle(float partialTick) {
        return prevSpinAngle + (spinAngle - prevSpinAngle) * partialTick;
    }

    public void applyConfig(String channel, double threshold, int presetIndex, int colorIndex,
                            float spinSpeed, boolean strobe, boolean forceOn, int soundMode, float soundVolume) {
        this.channel = channel == null ? "" : channel.trim();
        this.threshold = Double.isFinite(threshold) ? threshold : 0.5;
        this.presetIndex = Math.max(0, Math.min(PRESET_NAMES.length - 1, presetIndex));
        this.colorIndex = Math.floorMod(colorIndex, COLOR_PALETTE.length);
        float safeSpin = Float.isFinite(spinSpeed) ? spinSpeed : 16.0F;
        this.spinSpeed = Math.max(4.0F, Math.min(32.0F, safeSpin));
        this.strobe = strobe;
        this.forceOn = forceOn;
        this.soundMode = Math.max(0, Math.min(AudioPresetConstants.BEACON_SOUND_NAMES.length - 1, soundMode));
        float safeVol = Float.isFinite(soundVolume) ? soundVolume : 0.85F;
        this.soundVolume = Math.max(0.05F, Math.min(1.5F, safeVol));
        setChanged();
        syncToClient();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, WarningBeaconBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        be.tickCounter++;
        if (be.tickCounter % 4 != 0) return;

        double val = be.channel.isEmpty() ? 0.0 : SimpleChannelBus.read(serverLevel, be.channel);
        boolean redstone = level.hasNeighborSignal(pos);
        boolean shouldActive = be.forceOn || redstone || (val >= be.threshold);

        if (shouldActive != be.active) {
            be.active = shouldActive;
            if (state.hasProperty(WarningBeaconBlock.ACTIVE)
                    && state.getValue(WarningBeaconBlock.ACTIVE) != shouldActive) {
                level.setBlock(pos, state.setValue(WarningBeaconBlock.ACTIVE, shouldActive), 3);
            }
            be.setChanged();
            be.syncToClient();
        }
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, WarningBeaconBlockEntity be) {
        be.prevSpinAngle = be.spinAngle;
        if (be.active) {
            be.spinAngle = (be.spinAngle + be.spinSpeed) % 360.0F;
            if (Math.abs(be.spinAngle - be.prevSpinAngle) > 180.0F) {
                be.prevSpinAngle = be.spinAngle - be.spinSpeed;
            }
        }
        BlockPos p = pos.immutable();
        boolean playing = be.active && be.soundMode > 0;
        int sm = be.soundMode;
        float vol = be.soundVolume;
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                CustomAudioManager.updateBeacon(p, playing, sm, vol));
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && level.isClientSide) {
            BlockPos p = worldPosition.immutable();
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> CustomAudioManager.stopAt(p));
        }
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    旋转警报灯（预制设施警报）").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.literal("    预制模式: " + PRESET_NAMES[Math.floorMod(presetIndex, PRESET_NAMES.length)])
                .withStyle(ChatFormatting.YELLOW));
        int smIdx = Math.max(0, Math.min(AudioPresetConstants.BEACON_SOUND_NAMES.length - 1, soundMode));
        tooltip.add(Component.literal("    触发频道: " + (channel.isEmpty() ? "仅红石触发" : channel)
                        + " | 颜色: " + COLOR_NAMES[Math.floorMod(colorIndex, COLOR_NAMES.length)])
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.literal("    伴随警报声: " + AudioPresetConstants.BEACON_SOUND_NAMES[smIdx])
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("    状态: " + (active ? "警报闪烁旋转中" : "待机"))
                .withStyle(active ? ChatFormatting.RED : ChatFormatting.GRAY));
        return true;
    }

    public void syncToClient() {
        if (level instanceof ServerLevel serverLevel) {
            ClientboundBlockEntityDataPacket pkt = ClientboundBlockEntityDataPacket.create(this);
            serverLevel.getChunkSource().chunkMap.getPlayers(new ChunkPos(worldPosition), false)
                    .forEach(player -> player.connection.send(pkt));
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putString("Channel", channel);
        tag.putDouble("Threshold", threshold);
        tag.putInt("Preset", presetIndex);
        tag.putInt("Color", colorIndex);
        tag.putFloat("SpinSpeed", spinSpeed);
        tag.putBoolean("Strobe", strobe);
        tag.putBoolean("ForceOn", forceOn);
        tag.putInt("SoundMode", soundMode);
        tag.putFloat("SoundVolume", soundVolume);
        tag.putBoolean("Active", active);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("Channel")) channel = tag.getString("Channel");
        if (tag.contains("Threshold")) threshold = tag.getDouble("Threshold");
        if (tag.contains("Preset")) presetIndex = Math.max(0, Math.min(PRESET_NAMES.length - 1, tag.getInt("Preset")));
        if (tag.contains("Color")) colorIndex = Math.floorMod(tag.getInt("Color"), COLOR_PALETTE.length);
        if (tag.contains("SpinSpeed")) spinSpeed = Math.max(4.0F, Math.min(32.0F, tag.getFloat("SpinSpeed")));
        strobe = tag.contains("Strobe") ? tag.getBoolean("Strobe") : true;
        forceOn = tag.getBoolean("ForceOn");
        if (tag.contains("SoundMode")) {
            soundMode = Math.max(0, Math.min(AudioPresetConstants.BEACON_SOUND_NAMES.length - 1, tag.getInt("SoundMode")));
        }
        if (tag.contains("SoundVolume")) {
            soundVolume = Math.max(0.05F, Math.min(1.5F, tag.getFloat("SoundVolume")));
        }
        active = tag.getBoolean("Active");
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = super.getUpdateTag();
        saveAdditional(tag);
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
