package com.minecart.create_electronic_revolution.init.blockentity.frontend;

import com.minecart.create_electronic_revolution.client.audio.CustomAudioManager;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import java.util.List;

/**
 * 旋转防空警报器方块实体（机械动力 KineticBlockEntity）：
 * 底部传动轴通入旋转应力驱动正八边形圆柱警报头 360° 旋转并发出防空警报，
 * 可在 GUI 中选择 4 种警报声（预先警报 / 空袭警报 / 解除警报 / 工业警报）、调节音量或静音。
 */
public class AirRaidSirenBlockEntity extends KineticBlockEntity {

    public static final float MIN_ACTIVE_RPM = 8.0F;

    private int sirenMode = 1; // 默认空袭警报
    private float volume = 0.90F;
    private boolean muted = false;

    // 客户端旋转头与底部应力杆角度（度）
    private float rotorAngle = 0.0F;
    private float prevRotorAngle = 0.0F;
    private float shaftAngle = 0.0F;
    private float prevShaftAngle = 0.0F;

    public AirRaidSirenBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.AIR_RAID_SIREN.get(), pos, state);
    }

    public int getSirenMode() {
        return sirenMode;
    }

    public float getVolume() {
        return volume;
    }

    public boolean isMuted() {
        return muted;
    }

    public float getRotorAngle(float partialTick) {
        return prevRotorAngle + (rotorAngle - prevRotorAngle) * partialTick;
    }

    public float getShaftAngle(float partialTick) {
        return prevShaftAngle + (shaftAngle - prevShaftAngle) * partialTick;
    }

    public boolean isSounding() {
        return !muted && !isOverStressed() && Math.abs(getSpeed()) >= MIN_ACTIVE_RPM;
    }

    public void applyConfig(int mode, float volume, boolean muted) {
        this.sirenMode = Math.max(0, Math.min(3, mode));
        this.volume = Math.max(0.05F, Math.min(1.5F, volume));
        this.muted = muted;
        setChanged();
        sendData();
    }

    @Override
    public float calculateStressApplied() {
        return 4.0F;
    }

    @Override
    public void tick() {
        super.tick();
        if (level != null && level.isClientSide) {
            prevRotorAngle = rotorAngle;
            prevShaftAngle = shaftAngle;
            float speed = getSpeed();
            boolean powered = !isOverStressed() && Math.abs(speed) >= MIN_ACTIVE_RPM;
            if (!isOverStressed() && Math.abs(speed) > 0.01F) {
                float shaftStep = speed * 0.3F;
                shaftAngle = (shaftAngle + shaftStep) % 360.0F;
                if (shaftAngle < 0) shaftAngle += 360.0F;
                if (Math.abs(shaftAngle - prevShaftAngle) > 180.0F) {
                    prevShaftAngle = shaftAngle - shaftStep;
                }
            }
            if (powered) {
                float degPerTick = Math.signum(speed) * Math.min(18.0F, 2.5F + Math.abs(speed) * 0.12F);
                rotorAngle = (rotorAngle + degPerTick) % 360.0F;
                if (rotorAngle < 0) rotorAngle += 360.0F;
                if (Math.abs(rotorAngle - prevRotorAngle) > 180.0F) {
                    prevRotorAngle = rotorAngle - degPerTick;
                }
            }
            boolean active = powered && !muted;
            BlockPos pos = worldPosition.immutable();
            int mode = this.sirenMode;
            float vol = this.volume;
            float rpm = Math.abs(speed);
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                    CustomAudioManager.updateSiren(pos, active, mode, vol, rpm));
        }
    }

    @Override
    public void remove() {
        super.remove();
        stopClientSiren();
    }

    @Override
    public void invalidate() {
        super.invalidate();
        stopClientSiren();
    }

    private void stopClientSiren() {
        if (level != null && level.isClientSide) {
            BlockPos pos = worldPosition.immutable();
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> CustomAudioManager.stopAt(pos));
        }
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        super.addToGoggleTooltip(tooltip, isPlayerSneaking);
        tooltip.add(Component.literal("    旋转防空警报器").withStyle(ChatFormatting.GOLD));
        String modeName = switch (sirenMode) {
            case 0 -> "预先警报";
            case 1 -> "空袭警报";
            case 2 -> "解除警报";
            default -> "工业警报";
        };
        tooltip.add(Component.literal("    警报声: " + modeName + " | 音量 " + Math.round(volume * 100) + "%")
                .withStyle(ChatFormatting.AQUA));
        String status;
        ChatFormatting color;
        if (isOverStressed()) {
            status = "应力过载";
            color = ChatFormatting.RED;
        } else if (Math.abs(getSpeed()) < MIN_ACTIVE_RPM) {
            status = "待机（需底部通入 >= 8 RPM 应力）";
            color = ChatFormatting.GRAY;
        } else if (muted) {
            status = "旋转中（已静音）";
            color = ChatFormatting.YELLOW;
        } else {
            status = "警报鸣响中！";
            color = ChatFormatting.RED;
        }
        tooltip.add(Component.literal("    状态: " + status).withStyle(color));
        return true;
    }

    @Override
    protected void write(CompoundTag compound, boolean clientPacket) {
        super.write(compound, clientPacket);
        compound.putInt("SirenMode", sirenMode);
        compound.putFloat("Volume", volume);
        compound.putBoolean("Muted", muted);
    }

    @Override
    protected void read(CompoundTag compound, boolean clientPacket) {
        super.read(compound, clientPacket);
        if (compound.contains("SirenMode")) sirenMode = compound.getInt("SirenMode");
        if (compound.contains("Volume")) volume = compound.getFloat("Volume");
        muted = compound.getBoolean("Muted");
    }
}
