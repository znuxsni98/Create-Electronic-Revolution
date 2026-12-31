package com.minecart.create_electronic_revolution.init.blockentity.frontend;

import com.minecart.create_electronic_revolution.client.audio.CustomAudioManager;
import com.minecart.create_electronic_revolution.computer.graph.SimpleChannelBus;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.minecart.create_electronic_revolution.network.ModMessages;
import com.minecart.create_electronic_revolution.network.packet.PlaySpeakerAudioPacket;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fml.DistExecutor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 工业音响方块实体：
 * - 支持设置传播范围（8~128 格），范围越大工作时耗电越高；
 * - 接入 Forge Energy 供电（兼容电缆直供与自动吸取相邻供电器电力）；
 * - 触发时向范围内玩家广播音频，并执行计算机【音响广播/音响音量/音响切歌】节点的动态控制。
 */
public class SpeakerBlockEntity extends BlockEntity implements IHaveGoggleInformation {

    public static final int ENERGY_CAPACITY = 20000;
    public static final int MIN_RANGE = 8;
    public static final int MAX_RANGE = 128;

    private static final String[] BUILTIN_TRACKS = {
            "builtin:chime",
            "builtin:beep",
            "builtin:alarm",
            "builtin:siren",
            "builtin:radar"
    };

    private String channel = "alarm";
    private String trackId = "builtin:chime";
    private float volume = 0.85F;
    private boolean loop = false;
    private double threshold = 0.5;
    private int range = 32;

    private boolean activePlaying = false;
    private boolean lowPower = false;
    private boolean lastTriggered = false;
    private long lastAnnouncementTime = -1L;
    private int tickCounter = 0;

    // 客户端 3D 振膜脉冲动画计时
    private int clientPulseTicks = 0;

    private final EnergyStorage energyStorage = new EnergyStorage(ENERGY_CAPACITY, 2000, 0) {
        @Override
        public int receiveEnergy(int maxReceive, boolean simulate) {
            int accepted = super.receiveEnergy(maxReceive, simulate);
            if (accepted > 0 && !simulate) {
                setChanged();
            }
            return accepted;
        }
    };
    private LazyOptional<IEnergyStorage> energyCap = LazyOptional.of(() -> energyStorage);

    public SpeakerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SPEAKER.get(), pos, state);
    }

    public String getChannel() {
        return channel;
    }

    /** 由附着的网络连接器同步频道，使音响直接兼容有线/无线网络 */
    public void setChannelFromConnector(String freq) {
        if (freq == null || freq.isBlank()) return;
        String trimmed = freq.trim();
        if (!trimmed.equals(this.channel)) {
            this.channel = trimmed;
            setChanged();
            syncToClient();
        }
    }

    public String getTrackId() {
        return trackId;
    }

    public float getVolume() {
        return volume;
    }

    public boolean isLoop() {
        return loop;
    }

    public double getThreshold() {
        return threshold;
    }

    public int getRange() {
        return range;
    }

    public int getEnergyStored() {
        return energyStorage.getEnergyStored();
    }

    public int getMaxEnergyStored() {
        return energyStorage.getMaxEnergyStored();
    }

    /** 根据传播范围计算工作功耗 (FE/t)，范围越大功耗按平方增长 */
    public static int computePowerCostPerTick(int rangeBlocks) {
        int r = Math.max(MIN_RANGE, Math.min(MAX_RANGE, rangeBlocks));
        return Math.max(4, (r * r) / 32);
    }

    public int getPowerCostPerTick() {
        return computePowerCostPerTick(range);
    }

    public boolean isActivePlaying() {
        return activePlaying;
    }

    public boolean isLowPower() {
        return lowPower;
    }

    public int getClientPulseTicks() {
        return clientPulseTicks;
    }

    public void triggerClientVisualPulse(boolean playing) {
        this.activePlaying = playing;
        this.clientPulseTicks = playing ? 24 : 0;
    }

    public void applyConfig(String channel, String trackId, float volume, boolean loop, double threshold, int range) {
        this.channel = channel == null ? "" : channel.trim();
        this.trackId = (trackId == null || trackId.trim().isEmpty()) ? "builtin:chime" : trackId.trim();
        float safeVol = Float.isFinite(volume) ? volume : 0.85F;
        this.volume = Math.max(0.05F, Math.min(1.5F, safeVol));
        this.loop = loop;
        this.threshold = Double.isFinite(threshold) ? threshold : 0.5;
        this.range = Math.max(MIN_RANGE, Math.min(MAX_RANGE, range));
        setChanged();
        syncToClient();
    }

    public void broadcastPlayTest() {
        if (level instanceof ServerLevel) {
            int burstCost = getPowerCostPerTick() * 20;
            if (energyStorage.getEnergyStored() < burstCost) {
                lowPower = true;
                syncToClient();
                return;
            }
            consumeEnergyInternal(burstCost);
            lowPower = false;
            ModMessages.sendToAll(new PlaySpeakerAudioPacket(worldPosition, trackId, volume, false, true, range, ""));
            syncToClient();
        }
    }

    private static String resolveEffectiveTrack(String fallbackTrack, @Nullable Integer dynIndex) {
        if (dynIndex == null) {
            return fallbackTrack;
        }
        int idx = Math.floorMod(dynIndex, BUILTIN_TRACKS.length);
        return BUILTIN_TRACKS[idx];
    }

    private void consumeEnergyInternal(int amount) {
        int next = Math.max(0, energyStorage.getEnergyStored() - Math.max(0, amount));
        energyStorage.deserializeNBT(net.minecraft.nbt.IntTag.valueOf(next));
        setChanged();
    }

    private void pullAdjacentEnergy(ServerLevel serverLevel) {
        int space = energyStorage.getMaxEnergyStored() - energyStorage.getEnergyStored();
        if (space <= 0) return;
        for (Direction dir : Direction.values()) {
            if (space <= 0) break;
            BlockEntity neighbor = serverLevel.getBlockEntity(worldPosition.relative(dir));
            if (neighbor == null) continue;
            neighbor.getCapability(ForgeCapabilities.ENERGY, dir.getOpposite()).ifPresent(src -> {
                if (src.canExtract()) {
                    int canTake = Math.min(2000, energyStorage.getMaxEnergyStored() - energyStorage.getEnergyStored());
                    if (canTake > 0) {
                        int extracted = src.extractEnergy(canTake, false);
                        if (extracted > 0) {
                            energyStorage.receiveEnergy(extracted, false);
                        }
                    }
                }
            });
            space = energyStorage.getMaxEnergyStored() - energyStorage.getEnergyStored();
        }
    }

    private String dispatchAnnouncements(ServerLevel serverLevel, SimpleChannelBus.SpeakerAnnouncement ann) {
        if (ann == null || ann.flags == 0) return "";
        double maxDistSq = (double) range * range;
        for (ServerPlayer player : serverLevel.players()) {
            double dSq = player.distanceToSqr(
                    worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5);
            if (dSq > maxDistSq) continue;

            if ((ann.flags & SimpleChannelBus.FLAG_CHAT) != 0 && !ann.chatText.isBlank()) {
                player.sendSystemMessage(Component.literal(ann.chatText));
            }
            boolean hasTitle = (ann.flags & SimpleChannelBus.FLAG_TITLE) != 0 && !ann.titleText.isBlank();
            boolean hasSub = (ann.flags & SimpleChannelBus.FLAG_SUBTITLE) != 0 && !ann.subtitleText.isBlank();
            if (hasTitle || hasSub) {
                player.connection.send(new ClientboundSetTitlesAnimationPacket(5, 50, 10));
                if (hasTitle) {
                    player.connection.send(new ClientboundSetTitleTextPacket(Component.literal(ann.titleText)));
                } else {
                    player.connection.send(new ClientboundSetTitleTextPacket(Component.empty()));
                }
                if (hasSub) {
                    player.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(ann.subtitleText)));
                }
            }
        }
        return ((ann.flags & SimpleChannelBus.FLAG_TOP_BAR) != 0 && !ann.topBarText.isBlank()) ? ann.topBarText : "";
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, SpeakerBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        be.tickCounter++;
        if (be.tickCounter % 4 != 0) return;

        be.pullAdjacentEnergy(serverLevel);

        double val = be.channel.isEmpty() ? 0.0 : SimpleChannelBus.read(serverLevel, be.channel);
        Float dynVol = be.channel.isEmpty() ? null : SimpleChannelBus.readSpeakerVolume(serverLevel, be.channel);
        Integer dynTrack = be.channel.isEmpty() ? null : SimpleChannelBus.readSpeakerTrack(serverLevel, be.channel);
        float effVolume = (dynVol != null) ? Math.max(0.05F, Math.min(2.0F, dynVol)) : be.volume;
        String effTrack = resolveEffectiveTrack(be.trackId, dynTrack);

        boolean redstone = level.hasNeighborSignal(pos);
        boolean triggered = redstone || (val >= be.threshold);
        int tickCost4 = be.getPowerCostPerTick() * 4;

        if (triggered) {
            if (be.loop) {
                if (be.energyStorage.getEnergyStored() >= tickCost4) {
                    be.consumeEnergyInternal(tickCost4);
                    be.lowPower = false;
                    boolean justStarted = !be.activePlaying;
                    if (justStarted || be.tickCounter % 40 == 0) {
                        be.activePlaying = true;
                        String topBanner = "";
                        if (justStarted && !be.channel.isEmpty()) {
                            SimpleChannelBus.SpeakerAnnouncement ann =
                                    SimpleChannelBus.readSpeakerAnnouncement(serverLevel, be.channel);
                            if (ann != null && ann.gameTime != be.lastAnnouncementTime) {
                                be.lastAnnouncementTime = ann.gameTime;
                                topBanner = be.dispatchAnnouncements(serverLevel, ann);
                            }
                        }
                        ModMessages.sendToAll(new PlaySpeakerAudioPacket(
                                pos, effTrack, effVolume, true, true, be.range, topBanner));
                        be.syncToClient();
                    }
                } else {
                    if (be.activePlaying || !be.lowPower) {
                        be.activePlaying = false;
                        be.lowPower = true;
                        ModMessages.sendToAll(new PlaySpeakerAudioPacket(
                                pos, effTrack, effVolume, false, false, be.range, ""));
                        be.syncToClient();
                    }
                }
            } else if (!be.lastTriggered) {
                int burstCost = be.getPowerCostPerTick() * 20;
                if (be.energyStorage.getEnergyStored() >= burstCost) {
                    be.consumeEnergyInternal(burstCost);
                    be.lowPower = false;
                    be.activePlaying = true;
                    String topBanner = "";
                    if (!be.channel.isEmpty()) {
                        SimpleChannelBus.SpeakerAnnouncement ann =
                                SimpleChannelBus.readSpeakerAnnouncement(serverLevel, be.channel);
                        if (ann != null) {
                            be.lastAnnouncementTime = ann.gameTime;
                            topBanner = be.dispatchAnnouncements(serverLevel, ann);
                        }
                    }
                    ModMessages.sendToAll(new PlaySpeakerAudioPacket(
                            pos, effTrack, effVolume, false, true, be.range, topBanner));
                    be.syncToClient();
                } else {
                    be.lowPower = true;
                    be.syncToClient();
                }
            }
        } else {
            boolean dirty = false;
            if (be.activePlaying) {
                be.activePlaying = false;
                dirty = true;
                if (be.loop) {
                    ModMessages.sendToAll(new PlaySpeakerAudioPacket(
                            pos, effTrack, effVolume, false, false, be.range, ""));
                }
            }
            if (be.lowPower && be.energyStorage.getEnergyStored() >= tickCost4) {
                be.lowPower = false;
                dirty = true;
            }
            if (dirty || be.tickCounter % 20 == 0) {
                be.syncToClient();
            }
        }
        be.lastTriggered = triggered;
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, SpeakerBlockEntity be) {
        if (be.clientPulseTicks > 0) {
            be.clientPulseTicks--;
        }
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> CustomAudioManager.tickAttenuation(pos));
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        energyCap.invalidate();
        if (level != null && level.isClientSide) {
            BlockPos pos = worldPosition.immutable();
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> CustomAudioManager.stopAt(pos));
        }
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        energyCap.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        energyCap = LazyOptional.of(() -> energyStorage);
    }

    @NotNull
    @Override
    public <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ENERGY) {
            return energyCap.cast();
        }
        return super.getCapability(cap, side);
    }

    public void notifyBrokenOnServer() {
        if (level instanceof ServerLevel) {
            ModMessages.sendToAll(new PlaySpeakerAudioPacket(worldPosition, trackId, volume, false, false, range, ""));
        }
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    工业音响").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.literal("    触发频道: " + (channel.isEmpty() ? "仅红石触发" : channel))
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.literal("    传播范围: " + range + " 格 | 工作功耗: " + getPowerCostPerTick() + " FE/t")
                .withStyle(ChatFormatting.YELLOW));
        tooltip.add(Component.literal("    当前储电: " + getEnergyStored() + " / " + getMaxEnergyStored() + " FE")
                .withStyle(lowPower ? ChatFormatting.RED : ChatFormatting.GREEN));
        tooltip.add(Component.literal("    状态: " + (lowPower ? "电力不足" : (activePlaying ? "广播中" : "待机")))
                .withStyle(lowPower ? ChatFormatting.RED : (activePlaying ? ChatFormatting.GREEN : ChatFormatting.GRAY)));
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
        tag.putString("TrackId", trackId);
        tag.putFloat("Volume", volume);
        tag.putBoolean("Loop", loop);
        tag.putDouble("Threshold", threshold);
        tag.putInt("Range", range);
        tag.putBoolean("ActivePlaying", activePlaying);
        tag.putBoolean("LowPower", lowPower);
        tag.put("Energy", energyStorage.serializeNBT());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("Channel")) channel = tag.getString("Channel");
        if (tag.contains("TrackId")) trackId = tag.getString("TrackId");
        if (tag.contains("Volume")) volume = tag.getFloat("Volume");
        if (tag.contains("Loop")) loop = tag.getBoolean("Loop");
        if (tag.contains("Threshold")) threshold = tag.getDouble("Threshold");
        if (tag.contains("Range")) range = Math.max(MIN_RANGE, Math.min(MAX_RANGE, tag.getInt("Range")));
        activePlaying = tag.getBoolean("ActivePlaying");
        lowPower = tag.getBoolean("LowPower");
        if (tag.contains("Energy")) {
            energyStorage.deserializeNBT(tag.get("Energy"));
        }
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
