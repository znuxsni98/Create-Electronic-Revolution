package com.minecart.create_electronic_revolution.init.blockentity.wireless;

import com.minecart.create_electronic_revolution.init.block.custom.wireless.NetworkConnectorBlock;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.ControlConsoleBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.DirectionalStressometerBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.DisplayMonitorBlockEntity;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.SpeakerBlockEntity;
import com.minecart.create_electronic_revolution.init.item.custom.NetworkConnectorItem;
import com.minecart.create_electronic_revolution.wireless.WirelessNetworkManager;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.compat.CreateConnectedCompat;
import com.minecart.create_electronic_revolution.compat.FibTurretCompat;
import com.minecart.create_electronic_revolution.compat.NetMusicCompat;
import com.minecart.create_electronic_revolution.compat.RefinedStorageCompat;
import com.minecart.create_electronic_revolution.computer.graph.SimpleChannelBus;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.kinetics.KineticNetwork;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.gauge.SpeedGaugeBlockEntity;
import com.simibubi.create.content.kinetics.gauge.StressGaugeBlockEntity;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.kinetics.speedController.SpeedControllerBlockEntity;
import com.simibubi.create.content.redstone.nixieTube.NixieTubeBlockEntity;
import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.simibubi.create.content.logistics.packagerLink.PackagerLinkBlockEntity;
import com.simibubi.create.content.logistics.redstoneRequester.RedstoneRequesterBlockEntity;
import com.simibubi.create.content.logistics.stockTicker.StockCheckingBlockEntity;
import com.simibubi.create.content.trains.display.FlapDisplayBlockEntity;
import com.simibubi.create.content.trains.observer.TrackObserverBlockEntity;
import com.simibubi.create.content.trains.station.GlobalStation;
import com.simibubi.create.content.trains.station.StationBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * 网络连接器方块实体（类似机械动力的显示连接器）：
 * <ul>
 *   <li><b>获取信息模式</b>：自动/按类型读取附着设备的物品占比、物品总数、流体占比、FE 电量占比、红石/比较器强度或前方敌对生物数量，上传至指定频段；</li>
 *   <li><b>操作设备模式</b>：订阅指定频段信号，向附着设备输出红石驱动，或直接开关门/活板门/栅栏门/拉杆/触发音符盒。</li>
 * </ul>
 */
public class NetworkConnectorBlockEntity extends BlockEntity
        implements NetworkConnectorItem.IWirelessBindable, IHaveGoggleInformation {

    public static final int MODE_AUTO_READ = 0;
    public static final int MODE_READ_ITEMS_PCT = 1;
    public static final int MODE_READ_ITEMS_COUNT = 2;
    public static final int MODE_READ_FLUID_PCT = 3;
    public static final int MODE_READ_ENERGY_PCT = 4;
    public static final int MODE_READ_REDSTONE = 5;
    public static final int MODE_READ_HOSTILES = 6;
    public static final int MODE_ACTUATE_REDSTONE = 7;
    public static final int MODE_ACTUATE_TOGGLE = 8;
    public static final int MODE_READ_STRESS_PCT = 9;
    public static final int MODE_READ_OVERSTRESSED = 10;
    public static final int MODE_READ_SPEED_RPM = 11;
    public static final int MODE_ACTUATE_SPEED_RPM = 12;
    public static final int MODE_READ_FLUID_AMOUNT = 13;
    public static final int MODE_READ_BOILER_LEVEL = 14;
    public static final int MODE_ACTUATE_DISPLAY = 15;
    public static final int MODE_READ_STOCK_TOTAL = 16;
    public static final int MODE_READ_STOCK_TYPES = 17;
    public static final int MODE_ACTUATE_LOGISTICS_REQ = 18;
    public static final int MODE_READ_TRAIN_STATE = 19;
    public static final int MODE_READ_STRESS_CAPACITY = 20;
    public static final int MODE_READ_STRESS_REMAINING = 21;
    public static final int MODE_READ_CLUTCH_TRIPPED = 22;
    public static final int MODE_ACTUATE_CLUTCH_RESET = 23;
    public static final int MODE_READ_BATTERY_PCT = 24;
    public static final int MODE_ACTUATE_BATTERY_DISCHARGE = 25;
    public static final int MODE_READ_STRESS_USED = 26;
    public static final int MODE_ACTUATE_SPEAKER = 27;
    public static final int MODE_READ_DIR_CAP_PCT = 28;
    public static final int MODE_READ_DIR_TOTAL_STRESS = 29;
    // FIB 炮塔防御联动
    public static final int MODE_READ_FIB_TURRET_COUNT = 30;
    public static final int MODE_READ_FIB_TURRET_ENGAGING = 31;
    public static final int MODE_READ_FIB_TURRET_AMMO = 32;
    public static final int MODE_READ_FIB_TURRET_HEAT = 33;
    public static final int MODE_READ_FIB_TURRET_ENERGY = 34;
    public static final int MODE_ACTUATE_FIB_TURRET_FIRE = 35;
    public static final int MODE_ACTUATE_FIB_TURRET_ROCKET = 36;
    // 精致存储 (Refined Storage) 联动
    public static final int MODE_READ_RS_ITEMS_TOTAL = 37;
    public static final int MODE_READ_RS_ITEMS_TYPES = 38;
    public static final int MODE_READ_RS_FLUID_TOTAL = 39;
    public static final int MODE_READ_RS_ENERGY_PCT = 40;
    public static final int MODE_READ_RS_ENERGY_USAGE = 41;
    public static final int MODE_READ_RS_CRAFTING_TASKS = 42;
    public static final int MODE_ACTUATE_RS_CANCEL_CRAFTING = 43;
    // 网络音乐机 (Net Music) 联动
    public static final int MODE_READ_NETMUSIC_PLAYING = 44;
    public static final int MODE_READ_NETMUSIC_REMAINING = 45;
    public static final int MODE_READ_NETMUSIC_HAS_CD = 46;
    public static final int MODE_ACTUATE_NETMUSIC_PLAY = 47;
    public static final int MODE_ACTUATE_NETMUSIC_LOOP = 48;
    private static final int MODE_COUNT = 49;

    private static final String[] PRESET_FREQS = {
            "link_1", "link_2", "link_3", "link_4",
            "link_5", "link_6", "link_7", "link_8",
            "alpha", "beta", "gamma", "alarm"
    };

    private @Nullable BlockPos boundTerminal = null;
    private String frequency = "link_1";
    private String customLabel = "";
    private int mode = MODE_AUTO_READ;
    private int targetLine = 0;
    private int refreshInterval = 5;
    private String lastDisplayedText = "";

    private boolean signalOnline = false;
    private int lastHops = -1;
    private double liveValue = 0.0;
    private int redstoneOutput = 0;
    private boolean lastActuateBool = false;
    private int tickCounter = 0;
    private int blinkTicks = 0;
    private boolean pendingClutchResetPulse = false;
    private long lastClutchResetTick = -1000L;
    private long lastSpeedApplyTick = -1000L;
    private static volatile java.lang.reflect.Field KINETIC_FLICKER_TALLY_FIELD;
    private static volatile boolean KINETIC_FLICKER_LOOKUP_DONE = false;
    private int pulseCooldown = 0;
    private boolean lastReqTrigger = false;

    public NetworkConnectorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.NETWORK_CONNECTOR.get(), pos, state);
    }

    protected NetworkConnectorBlockEntity(net.minecraft.world.level.block.entity.BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void bindToTerminal(BlockPos terminalPos) {
        if (level != null && !level.isClientSide && this.boundTerminal != null) {
            WirelessNetworkManager.unregisterDevice(level, this.boundTerminal, worldPosition);
        }
        this.boundTerminal = terminalPos.immutable();
        setChanged();
        syncToClient();
    }

    @Override
    public void setRemoved() {
        if (level != null && !level.isClientSide && boundTerminal != null) {
            WirelessNetworkManager.unregisterDevice(level, boundTerminal, worldPosition);
        }
        if (level != null && !level.isClientSide) {
            WirelessNetworkManager.unregisterLoadedDevice(level, worldPosition);
        }
        super.setRemoved();
    }

    public int getRedstoneOutput() {
        return redstoneOutput;
    }

    public int getMode() {
        return mode;
    }

    public @Nullable BlockPos getBoundTerminal() {
        return boundTerminal;
    }

    /** 生成并保证全局唯一的隐藏内部 ID（按方块坐标自动生成，玩家不可见、不可手动修改，彻底杜绝同名串号）。 */
    public String ensureInternalId() {
        if (this.frequency == null || this.frequency.isBlank() || "link_1".equals(this.frequency)) {
            this.frequency = "conn:" + worldPosition.getX() + "," + worldPosition.getY() + "," + worldPosition.getZ();
        }
        return this.frequency;
    }

    public String getFrequency() {
        return ensureInternalId();
    }

    public String getCustomLabel() {
        return customLabel == null ? "" : customLabel;
    }

    public boolean isSignalOnline() {
        return signalOnline;
    }

    public int getLastHops() {
        return lastHops;
    }

    public double getLiveValue() {
        return liveValue;
    }

    public int getTargetLine() {
        return targetLine;
    }

    public int getRefreshInterval() {
        return refreshInterval;
    }

    public boolean isPausedByRedstone() {
        return level != null && level.hasNeighborSignal(worldPosition);
    }

    /**
     * 参考机械动力 Display Link：贴附放置时根据目标方块类型自动选择最合适的默认模式。
     */
    public void autoSelectDefaultMode() {
        if (level == null) return;
        Direction facing = getBlockState().getValue(NetworkConnectorBlock.FACING);
        BlockPos targetPos = worldPosition.relative(facing.getOpposite());
        BlockEntity targetBe = level.getBlockEntity(targetPos);
        if (targetBe instanceof RedstoneRequesterBlockEntity) {
            this.mode = MODE_ACTUATE_LOGISTICS_REQ;
        } else if (targetBe instanceof StockCheckingBlockEntity || targetBe instanceof PackagerLinkBlockEntity) {
            this.mode = MODE_READ_STOCK_TOTAL;
        } else if (targetBe instanceof StationBlockEntity || targetBe instanceof TrackObserverBlockEntity) {
            this.mode = MODE_READ_TRAIN_STATE;
        } else if (targetBe instanceof SpeakerBlockEntity) {
            this.mode = MODE_ACTUATE_SPEAKER;
        } else if (CreateConnectedCompat.isOverstressClutch(targetBe)) {
            this.mode = MODE_READ_CLUTCH_TRIPPED;
        } else if (CreateConnectedCompat.isKineticBattery(targetBe)) {
            this.mode = MODE_READ_BATTERY_PCT;
        } else if (FibTurretCompat.isFibTurretTarget(level, targetPos, targetBe)) {
            this.mode = MODE_READ_FIB_TURRET_ENGAGING;
        } else if (RefinedStorageCompat.isRefinedStorageBlockEntity(targetBe)) {
            this.mode = MODE_READ_RS_ITEMS_TOTAL;
        } else if (NetMusicCompat.isMusicPlayer(targetBe)) {
            this.mode = MODE_ACTUATE_NETMUSIC_PLAY;
        } else if (targetBe instanceof DisplayMonitorBlockEntity || targetBe instanceof FlapDisplayBlockEntity || targetBe instanceof NixieTubeBlockEntity || targetBe instanceof SignBlockEntity) {
            this.mode = MODE_ACTUATE_DISPLAY;
        } else if (targetBe instanceof SpeedControllerBlockEntity) {
            this.mode = MODE_ACTUATE_SPEED_RPM;
        } else if (targetBe instanceof SpeedGaugeBlockEntity) {
            this.mode = MODE_READ_SPEED_RPM;
        } else if (targetBe instanceof DirectionalStressometerBlockEntity) {
            this.mode = MODE_READ_STRESS_USED;
        } else if (targetBe instanceof StressGaugeBlockEntity) {
            this.mode = MODE_READ_STRESS_PCT;
        } else if (targetBe instanceof FluidTankBlockEntity tank) {
            FluidTankBlockEntity ctrl = tank.getControllerBE();
            this.mode = (ctrl != null && ctrl.boiler != null && ctrl.boiler.isActive())
                    ? MODE_READ_BOILER_LEVEL : MODE_READ_FLUID_PCT;
        } else {
            this.mode = MODE_AUTO_READ;
        }
        ensureInternalId();
        setChanged();
        syncToClient();
    }

    /**
     * 判断指定模式是否与当前附着目标方块原生匹配（用于 GUI 上下文高亮推荐）。
     */
    public boolean isModeRecommendedForAttached(int candidateMode) {
        if (level == null) return true;
        Direction facing = getBlockState().getValue(NetworkConnectorBlock.FACING);
        BlockPos targetPos = worldPosition.relative(facing.getOpposite());
        BlockEntity targetBe = level.getBlockEntity(targetPos);
        BlockState targetState = level.getBlockState(targetPos);
        Direction querySide = facing;
        return switch (candidateMode) {
            case MODE_AUTO_READ, MODE_READ_REDSTONE, MODE_READ_HOSTILES, MODE_ACTUATE_REDSTONE -> true;
            case MODE_READ_ITEMS_PCT, MODE_READ_ITEMS_COUNT -> readItemsCount(targetBe, querySide).isPresent();
            case MODE_READ_FLUID_PCT, MODE_READ_FLUID_AMOUNT -> readFluidAmount(targetBe, querySide).isPresent();
            case MODE_READ_BOILER_LEVEL -> readBoilerLevel(targetBe).isPresent();
            case MODE_READ_ENERGY_PCT -> readEnergyFillPercent(targetBe, querySide).isPresent();
            case MODE_READ_DIR_CAP_PCT, MODE_READ_DIR_TOTAL_STRESS -> targetBe instanceof DirectionalStressometerBlockEntity;
            case MODE_READ_STRESS_PCT, MODE_READ_OVERSTRESSED, MODE_READ_STRESS_CAPACITY, MODE_READ_STRESS_REMAINING, MODE_READ_STRESS_USED -> targetBe instanceof StressGaugeBlockEntity || targetBe instanceof DirectionalStressometerBlockEntity
                    || (!(targetBe instanceof SpeedGaugeBlockEntity) && targetBe instanceof KineticBlockEntity);
            case MODE_READ_SPEED_RPM -> targetBe instanceof SpeedGaugeBlockEntity
                    || targetBe instanceof SpeedControllerBlockEntity
                    || (!(targetBe instanceof StressGaugeBlockEntity) && !(targetBe instanceof DirectionalStressometerBlockEntity) && targetBe instanceof KineticBlockEntity);
            case MODE_ACTUATE_SPEED_RPM -> targetBe instanceof SpeedControllerBlockEntity;
            case MODE_ACTUATE_DISPLAY -> targetBe instanceof DisplayMonitorBlockEntity
                    || targetBe instanceof FlapDisplayBlockEntity
                    || targetBe instanceof NixieTubeBlockEntity
                    || targetBe instanceof SignBlockEntity;
            case MODE_ACTUATE_SPEAKER -> targetBe instanceof SpeakerBlockEntity;
            case MODE_READ_CLUTCH_TRIPPED, MODE_ACTUATE_CLUTCH_RESET -> CreateConnectedCompat.isOverstressClutch(targetBe);
            case MODE_READ_BATTERY_PCT, MODE_ACTUATE_BATTERY_DISCHARGE -> CreateConnectedCompat.isKineticBattery(targetBe);
            case MODE_READ_FIB_TURRET_COUNT, MODE_READ_FIB_TURRET_ENGAGING, MODE_READ_FIB_TURRET_AMMO,
                    MODE_READ_FIB_TURRET_HEAT, MODE_READ_FIB_TURRET_ENERGY,
                    MODE_ACTUATE_FIB_TURRET_FIRE, MODE_ACTUATE_FIB_TURRET_ROCKET ->
                    FibTurretCompat.isFibTurretTarget(level, targetPos, targetBe);
            case MODE_READ_RS_ITEMS_TOTAL, MODE_READ_RS_ITEMS_TYPES, MODE_READ_RS_FLUID_TOTAL,
                    MODE_READ_RS_ENERGY_PCT, MODE_READ_RS_ENERGY_USAGE, MODE_READ_RS_CRAFTING_TASKS,
                    MODE_ACTUATE_RS_CANCEL_CRAFTING ->
                    RefinedStorageCompat.isRefinedStorageBlockEntity(targetBe);
            case MODE_READ_NETMUSIC_PLAYING, MODE_READ_NETMUSIC_REMAINING, MODE_READ_NETMUSIC_HAS_CD,
                    MODE_ACTUATE_NETMUSIC_PLAY, MODE_ACTUATE_NETMUSIC_LOOP ->
                    NetMusicCompat.isMusicPlayer(targetBe);
            case MODE_READ_STOCK_TOTAL, MODE_READ_STOCK_TYPES -> targetBe instanceof StockCheckingBlockEntity
                    || targetBe instanceof PackagerLinkBlockEntity;
            case MODE_ACTUATE_LOGISTICS_REQ -> targetBe instanceof RedstoneRequesterBlockEntity;
            case MODE_READ_TRAIN_STATE -> targetBe instanceof StationBlockEntity
                    || targetBe instanceof TrackObserverBlockEntity;
            case MODE_ACTUATE_TOGGLE -> targetState.getBlock() instanceof DoorBlock
                    || targetState.getBlock() instanceof TrapDoorBlock
                    || targetState.getBlock() instanceof FenceGateBlock
                    || targetState.getBlock() instanceof LeverBlock
                    || targetState.getBlock() instanceof NoteBlock;
            default -> false;
        };
    }

    public ItemStack getAttachedBlockStack() {
        if (level == null) return ItemStack.EMPTY;
        Direction facing = getBlockState().getValue(NetworkConnectorBlock.FACING);
        BlockPos targetPos = worldPosition.relative(facing.getOpposite());
        Block targetBlock = level.getBlockState(targetPos).getBlock();
        return new ItemStack(targetBlock);
    }

    public String getAttachedBlockName() {
        if (level == null) return "未知设备";
        Direction facing = getBlockState().getValue(NetworkConnectorBlock.FACING);
        BlockPos targetPos = worldPosition.relative(facing.getOpposite());
        return level.getBlockState(targetPos).getBlock().getName().getString();
    }

    public boolean isAttachedDirectionalStressometer() {
        if (level == null) return false;
        Direction facing = getBlockState().getValue(NetworkConnectorBlock.FACING);
        BlockPos targetPos = worldPosition.relative(facing.getOpposite());
        return level.getBlockEntity(targetPos) instanceof DirectionalStressometerBlockEntity;
    }

    public void applyGuiConfig(int nextMode, String nextFreq, String nextLabel, int nextLine, int nextRefresh) {
        applyGuiConfig(nextMode, nextFreq, nextLabel, nextLine, nextRefresh, null);
    }

    public void applyGuiConfig(int nextMode, String nextFreq, String nextLabel, int nextLine, int nextRefresh,
                               @Nullable Player player) {
        String stableId = ensureInternalId();
        this.mode = Math.max(0, Math.min(MODE_COUNT - 1, nextMode));
        this.customLabel = nextLabel == null ? "" : nextLabel.trim();
        this.targetLine = Math.max(0, Math.min(15, nextLine));
        this.refreshInterval = Math.max(5, Math.min(80, nextRefresh));
        this.lastDisplayedText = "";
        if (!isActuatorMode() && this.redstoneOutput != 0) {
            this.redstoneOutput = 0;
            if (level != null) {
                notifyTargetRedstone(level, worldPosition, getBlockState());
            }
        }
        if (level != null && !level.isClientSide) {
            String effectiveLabel = (this.customLabel != null && !this.customLabel.isBlank())
                    ? this.customLabel : getAttachedBlockName();
            WirelessNetworkManager.NetworkDeviceInfo updatedInfo = new WirelessNetworkManager.NetworkDeviceInfo(
                    worldPosition, "connector", effectiveLabel, stableId,
                    isActuatorMode(), signalOnline, lastHops, liveValue, boundTerminal != null);
            WirelessNetworkManager.registerLoadedDevice(level, updatedInfo);
            if (boundTerminal != null) {
                WirelessNetworkManager.registerDevice(level, boundTerminal, updatedInfo);
            }
            WirelessNetworkManager.notifyDeviceRenamed(level, boundTerminal, stableId, stableId, effectiveLabel);
        }
        setChanged();
        syncToClient();
    }

    public boolean isActuatorMode() {
        return mode == MODE_ACTUATE_REDSTONE || mode == MODE_ACTUATE_TOGGLE
                || mode == MODE_ACTUATE_SPEED_RPM || mode == MODE_ACTUATE_DISPLAY || mode == MODE_ACTUATE_LOGISTICS_REQ
                || mode == MODE_ACTUATE_SPEAKER || mode == MODE_ACTUATE_CLUTCH_RESET || mode == MODE_ACTUATE_BATTERY_DISCHARGE
                || mode == MODE_ACTUATE_FIB_TURRET_FIRE || mode == MODE_ACTUATE_FIB_TURRET_ROCKET
                || mode == MODE_ACTUATE_RS_CANCEL_CRAFTING
                || mode == MODE_ACTUATE_NETMUSIC_PLAY || mode == MODE_ACTUATE_NETMUSIC_LOOP;
    }

    public void setFrequency(String freq, @Nullable Player player) {
        if (freq == null || freq.isBlank()) {
            return;
        }
        String oldFreq = this.frequency;
        this.frequency = freq.trim();
        if (level != null && !level.isClientSide) {
            WirelessNetworkManager.NetworkDeviceInfo conflict =
                    WirelessNetworkManager.findConflictingDevice(level, worldPosition, this.frequency);
            if (conflict != null && (!isActuatorMode() || !conflict.actuator()) && player != null) {
                player.displayClientMessage(Component.literal(String.format(
                        "[警告] 设备 ID [%s] 已被 (%d, %d, %d) 处的「%s」占用，传感器同名会导致数据互相覆盖！",
                        this.frequency, conflict.pos().getX(), conflict.pos().getY(), conflict.pos().getZ(),
                        conflict.displayName()
                )).withStyle(ChatFormatting.YELLOW), false);
            }
            String effectiveLabel = (this.customLabel != null && !this.customLabel.isBlank())
                    ? this.customLabel : getAttachedBlockName();
            WirelessNetworkManager.NetworkDeviceInfo updatedInfo = new WirelessNetworkManager.NetworkDeviceInfo(
                    worldPosition, "connector", effectiveLabel, this.frequency,
                    isActuatorMode(), signalOnline, lastHops, liveValue, boundTerminal != null);
            WirelessNetworkManager.registerLoadedDevice(level, updatedInfo);
            if (boundTerminal != null) {
                WirelessNetworkManager.registerDevice(level, boundTerminal, updatedInfo);
            }
            WirelessNetworkManager.notifyDeviceRenamed(level, boundTerminal, oldFreq, this.frequency, effectiveLabel);
        }
        setChanged();
        syncToClient();
        if (player != null) {
            player.displayClientMessage(Component.translatable(
                    "gui.create_electronic_revolution.wireless.freq_set", this.frequency)
                    .withStyle(ChatFormatting.GOLD), true);
        }
    }

    public void cyclePresetFrequency(@Nullable Player player) {
        int idx = 0;
        for (int i = 0; i < PRESET_FREQS.length; i++) {
            if (PRESET_FREQS[i].equals(this.frequency)) {
                idx = (i + 1) % PRESET_FREQS.length;
                break;
            }
        }
        setFrequency(PRESET_FREQS[idx], player);
    }

    public void cycleMode(@Nullable Player player) {
        this.mode = (this.mode + 1) % MODE_COUNT;
        if (!isActuatorMode() && this.redstoneOutput != 0) {
            this.redstoneOutput = 0;
            if (level != null) {
                notifyTargetRedstone(level, worldPosition, getBlockState());
            }
        }
        setChanged();
        syncToClient();
        if (player != null) {
            player.displayClientMessage(Component.translatable(modeTranslationKey(this.mode))
                    .withStyle(isActuatorMode() ? ChatFormatting.GOLD : ChatFormatting.AQUA), true);
        }
    }

    public void serverTick(Level level, BlockPos pos, BlockState state) {
        if (isRemoved() || level == null || level.isClientSide) {
            return;
        }
        if (pulseCooldown > 0) {
            pulseCooldown--;
        }
        if (blinkTicks > 0) {
            blinkTicks--;
            if (blinkTicks == 0) {
                BlockState curSt = level.getBlockState(pos);
                if (curSt.is(state.getBlock()) && curSt.hasProperty(NetworkConnectorBlock.ACTIVE)
                        && curSt.getValue(NetworkConnectorBlock.ACTIVE)) {
                    level.setBlock(pos, curSt.setValue(NetworkConnectorBlock.ACTIVE, false), Block.UPDATE_CLIENTS);
                }
            }
        }
        // 锁存单 tick 上升沿脉冲（如过载恢复模块的 1-tick 离合复位脉冲），避免被刷新间隔漏检
        if (signalOnline && mode == MODE_ACTUATE_CLUTCH_RESET && Math.abs(SimpleChannelBus.read(level, frequency)) > 1e-4) {
            pendingClutchResetPulse = true;
        }
        tickCounter++;
        int interval = Math.max(5, refreshInterval);
        if (tickCounter % interval != 0) {
            return;
        }
        // 参考机械动力 Display Link：直接收到外部红石充能时暂停采集/刷新
        if (level.hasNeighborSignal(pos)) {
            return;
        }
        int range = Config.SPEC.isLoaded() ? Config.WIRELESS_TERMINAL_RANGE.get() : 64;
        WirelessNetworkManager.LinkStatus status = boundTerminal != null
                ? WirelessNetworkManager.checkLink(level, boundTerminal, pos, range)
                : WirelessNetworkManager.LinkStatus.UNBOUND;

        ensureInternalId();
        boolean online = status.terminalOnline() && status.inRange();
        Direction facing = state.getValue(NetworkConnectorBlock.FACING);
        BlockPos targetPos = pos.relative(facing.getOpposite());

        int nextRedstone = 0;
        double nextVal = 0.0;

        if (online) {
            if (level.getBlockEntity(targetPos) instanceof ControlConsoleBlockEntity attachedConsole) {
                attachedConsole.refreshExternalNetworkLink(boundTerminal, this instanceof ConnectionPanelBlockEntity);
            }
            if (isActuatorMode()) {
                nextVal = SimpleChannelBus.read(level, frequency);
                boolean active = Math.abs(nextVal) > 1e-4;
                if (mode == MODE_ACTUATE_REDSTONE) {
                    nextRedstone = active ? (nextVal < 1.0 && nextVal > 0.0 ? 1 : Math.max(1, Math.min(15, (int) Math.round(nextVal)))) : 0;
                } else if (mode == MODE_ACTUATE_TOGGLE) {
                    nextRedstone = active ? 15 : 0;
                    if (active != lastActuateBool) {
                        applyDeviceActuation(level, targetPos, active);
                        lastActuateBool = active;
                    }
                } else if (mode == MODE_ACTUATE_SPEED_RPM) {
                    if (SimpleChannelBus.hasValue(level, frequency)) {
                        int targetRpm = Math.max(-256, Math.min(256, (int) Math.round(nextVal)));
                        applySpeedControllerRpm(level, targetPos, targetRpm);
                    }
                } else if (mode == MODE_ACTUATE_LOGISTICS_REQ) {
                boolean reqActive = Math.abs(nextVal) > 1e-4;
                if (reqActive && !lastReqTrigger && level.getBlockEntity(targetPos) instanceof RedstoneRequesterBlockEntity req) {
                    req.triggerRequest();
                }
                lastReqTrigger = reqActive;
            } else if (mode == MODE_ACTUATE_DISPLAY) {
                    if (level.getBlockEntity(targetPos) instanceof com.minecart.create_electronic_revolution.init.blockentity.frontend.DisplayMonitorBlockEntity mon) {
                        mon.markConnectorLinked(level.getGameTime(), this.frequency);
                    }
                    if (SimpleChannelBus.hasValue(level, frequency)) {
                        if (level.getBlockEntity(targetPos) instanceof ControlConsoleBlockEntity attachedConsole) {
                            attachedConsole.writeWidgetChannel(frequency, nextVal);
                        } else {
                            applyDisplayTargetText(level, targetPos, nextVal);
                        }
                    }
                } else if (mode == MODE_ACTUATE_SPEAKER) {
                    if (level.getBlockEntity(targetPos) instanceof SpeakerBlockEntity spk) {
                        spk.setChannelFromConnector(frequency);
                    }
                } else if (mode == MODE_ACTUATE_CLUTCH_RESET) {
                    long nowTick = level.getGameTime();
                    BlockEntity clutchBe = level.getBlockEntity(targetPos);
                    boolean triggerPulse = pendingClutchResetPulse || (active && !lastActuateBool);
                    boolean retryWhileTripped = active
                            && (nowTick - lastClutchResetTick >= 20L || nowTick < lastClutchResetTick)
                            && CreateConnectedCompat.readClutchTripped(level, targetPos, clutchBe) > 0.5;
                    if (triggerPulse || retryWhileTripped) {
                        if (CreateConnectedCompat.resetOverstressClutch(level, targetPos, clutchBe)) {
                            lastClutchResetTick = nowTick;
                        }
                    }
                    pendingClutchResetPulse = false;
                    lastActuateBool = active;
                } else if (mode == MODE_ACTUATE_BATTERY_DISCHARGE) {
                    if (active != lastActuateBool) {
                        CreateConnectedCompat.setBatteryDischargeMode(level, targetPos, level.getBlockEntity(targetPos), active);
                        lastActuateBool = active;
                    }
                } else if (mode == MODE_ACTUATE_FIB_TURRET_FIRE) {
                    if (SimpleChannelBus.hasValue(level, frequency)) {
                        FibTurretCompat.setAutoFireEnabled(level, targetPos, level.getBlockEntity(targetPos), active);
                        lastActuateBool = active;
                    }
                } else if (mode == MODE_ACTUATE_FIB_TURRET_ROCKET) {
                    if (SimpleChannelBus.hasValue(level, frequency)) {
                        FibTurretCompat.setAllowRocketEnabled(level, targetPos, level.getBlockEntity(targetPos), active);
                        lastActuateBool = active;
                    }
                } else if (mode == MODE_ACTUATE_RS_CANCEL_CRAFTING) {
                    if (active && !lastActuateBool) {
                        RefinedStorageCompat.cancelAllCraftingTasks(level.getBlockEntity(targetPos));
                    }
                    lastActuateBool = active;
                } else if (mode == MODE_ACTUATE_NETMUSIC_PLAY) {
                    if (SimpleChannelBus.hasValue(level, frequency) && active != lastActuateBool) {
                        NetMusicCompat.setPlaying(level, level.getBlockEntity(targetPos), active);
                        lastActuateBool = active;
                    }
                } else if (mode == MODE_ACTUATE_NETMUSIC_LOOP) {
                    if (SimpleChannelBus.hasValue(level, frequency) && active != lastActuateBool) {
                        NetMusicCompat.setLoopEnabled(level, targetPos, level.getBlockEntity(targetPos), active);
                        lastActuateBool = active;
                    }
                }
            } else {
                nextVal = readAttachedDeviceInfo(level, pos, targetPos, facing);
                SimpleChannelBus.write(level, frequency, nextVal);
                publishStockSnapshotIfPresent(level, targetPos, frequency);
            }
        } else {
            lastActuateBool = false;
        }

        boolean changed = (online != signalOnline)
                || (status.hops() != lastHops)
                || (Math.abs(nextVal - liveValue) > 1e-3)
                || (nextRedstone != redstoneOutput);

        this.signalOnline = online;
        this.lastHops = status.hops();
        this.liveValue = nextVal;

        if (nextRedstone != this.redstoneOutput) {
            this.redstoneOutput = nextRedstone;
            notifyTargetRedstone(level, pos, state);
        }

        // 仿机械动力原版：仅在数值实际变化时闪一下（至少间隔 40 刻），避免频繁刷新方块状态
        if (online && changed && pulseCooldown == 0) {
            blinkTicks = 5;
            pulseCooldown = 40;
        }
        BlockState liveState = level.getBlockState(pos);
        boolean visualActive = blinkTicks > 0;
        if (liveState.is(state.getBlock()) && liveState.hasProperty(NetworkConnectorBlock.ACTIVE)
                && liveState.getValue(NetworkConnectorBlock.ACTIVE) != visualActive) {
            level.setBlock(pos, liveState.setValue(NetworkConnectorBlock.ACTIVE, visualActive), Block.UPDATE_CLIENTS);
        }

        String targetName = (customLabel != null && !customLabel.isBlank())
                ? customLabel
                : level.getBlockState(targetPos).getBlock().getName().getString();
        String devType = (mode == MODE_ACTUATE_SPEAKER || level.getBlockEntity(targetPos) instanceof SpeakerBlockEntity)
                ? "speaker" : "connector";
        WirelessNetworkManager.NetworkDeviceInfo devInfo = new WirelessNetworkManager.NetworkDeviceInfo(
                pos, devType, targetName, frequency, isActuatorMode(), online, status.hops(), nextVal, boundTerminal != null);
        WirelessNetworkManager.registerLoadedDevice(level, devInfo);
        if (boundTerminal != null) {
            WirelessNetworkManager.registerDevice(level, boundTerminal, devInfo);
        }

        if (changed) {
            setChanged();
            syncToClient();
        }
    }

    private double readAttachedDeviceInfo(Level level, BlockPos selfPos, BlockPos targetPos, Direction facing) {
        BlockEntity targetBe = level.getBlockEntity(targetPos);
        BlockState targetState = level.getBlockState(targetPos);
        Direction querySide = facing; // 指向连接器自身的面

        return switch (mode) {
            case MODE_READ_ITEMS_PCT -> readItemsFillPercent(targetBe, querySide).orElse(0.0);
            case MODE_READ_ITEMS_COUNT -> readItemsCount(targetBe, querySide).orElse(0.0);
            case MODE_READ_FLUID_PCT -> readFluidFillPercent(targetBe, querySide).orElse(0.0);
            case MODE_READ_ENERGY_PCT -> readEnergyFillPercent(targetBe, querySide).orElse(0.0);
            case MODE_READ_REDSTONE -> readRedstoneOrComparator(level, targetPos, targetState, querySide);
            case MODE_READ_HOSTILES -> countNearbyHostiles(level, selfPos, facing);
            case MODE_READ_FLUID_AMOUNT -> readFluidAmount(targetBe, querySide).orElse(0.0);
            case MODE_READ_BOILER_LEVEL -> readBoilerLevel(targetBe).orElse(0.0);
            case MODE_READ_STRESS_PCT -> readKineticStressPercent(targetBe).orElse(0.0);
            case MODE_READ_STRESS_CAPACITY -> readKineticStressCapacity(targetBe).orElse(0.0);
            case MODE_READ_STRESS_REMAINING -> readKineticStressRemaining(targetBe).orElse(0.0);
            case MODE_READ_STRESS_USED -> readKineticStressUsed(targetBe).orElse(0.0);
            case MODE_READ_DIR_CAP_PCT -> readDirectionalCapacityPercent(targetBe).orElse(0.0);
            case MODE_READ_DIR_TOTAL_STRESS -> readDirectionalTotalStress(targetBe).orElse(0.0);
            case MODE_ACTUATE_DISPLAY -> {
                if (targetBe instanceof DisplayMonitorBlockEntity mon && level != null) {
                    mon.markConnectorLinked(level.getGameTime(), this.frequency);
                    yield 1.0;
                }
                yield 0.0;
            }
            case MODE_READ_CLUTCH_TRIPPED -> CreateConnectedCompat.readClutchTripped(level, targetPos, targetBe);
            case MODE_READ_BATTERY_PCT -> CreateConnectedCompat.readBatteryChargePct(targetBe);
            case MODE_READ_FIB_TURRET_COUNT -> FibTurretCompat.readTurretCount(level, targetPos, targetBe);
            case MODE_READ_FIB_TURRET_ENGAGING -> FibTurretCompat.readEngagingTurretCount(level, targetPos, targetBe);
            case MODE_READ_FIB_TURRET_AMMO -> FibTurretCompat.readTotalAmmo(level, targetPos, targetBe);
            case MODE_READ_FIB_TURRET_HEAT -> FibTurretCompat.readMaxHeatPercent(level, targetPos, targetBe);
            case MODE_READ_FIB_TURRET_ENERGY -> FibTurretCompat.readPowerPercent(level, targetPos, targetBe);
            case MODE_READ_RS_ITEMS_TOTAL -> RefinedStorageCompat.readTotalItemCount(targetBe);
            case MODE_READ_RS_ITEMS_TYPES -> RefinedStorageCompat.readItemTypeCount(targetBe);
            case MODE_READ_RS_FLUID_TOTAL -> RefinedStorageCompat.readTotalFluidAmount(targetBe);
            case MODE_READ_RS_ENERGY_PCT -> RefinedStorageCompat.readNetworkEnergyPercent(targetBe);
            case MODE_READ_RS_ENERGY_USAGE -> RefinedStorageCompat.readNetworkEnergyUsage(targetBe);
            case MODE_READ_RS_CRAFTING_TASKS -> RefinedStorageCompat.readCraftingTaskCount(targetBe);
            case MODE_READ_NETMUSIC_PLAYING -> NetMusicCompat.readIsPlaying(targetBe);
            case MODE_READ_NETMUSIC_REMAINING -> NetMusicCompat.readRemainingSeconds(targetBe);
            case MODE_READ_NETMUSIC_HAS_CD -> NetMusicCompat.readHasCd(targetBe);
            case MODE_READ_OVERSTRESSED -> readKineticOverStressed(targetBe).orElse(0.0);
            case MODE_READ_SPEED_RPM -> readKineticSpeedRpm(targetBe).orElse(0.0);
            case MODE_READ_STOCK_TOTAL -> readCreateStockTotal(targetBe);
            case MODE_READ_STOCK_TYPES -> readCreateStockTypes(targetBe);
            case MODE_READ_TRAIN_STATE -> readCreateTrainState(targetBe);
            default -> {
                if (targetBe instanceof ControlConsoleBlockEntity attachedConsole) {
                    yield attachedConsole.readWidgetChannel(frequency);
                }
                // MODE_AUTO_READ：按 物品 -> 流体 -> 能量 -> 转速表RPM -> 机械动力应力占比 -> 其他动力RPM -> 比较器/红石 顺序自动识别
                Optional<Double> items = readItemsFillPercent(targetBe, querySide);
                if (items.isPresent()) yield items.get();
                Optional<Double> fluid = readFluidFillPercent(targetBe, querySide);
                if (fluid.isPresent()) yield fluid.get();
                Optional<Double> energy = readEnergyFillPercent(targetBe, querySide);
                if (energy.isPresent()) yield energy.get();
                if (targetBe instanceof SpeedGaugeBlockEntity) {
                    Optional<Double> spd = readKineticSpeedRpm(targetBe);
                    if (spd.isPresent()) yield spd.get();
                }
                Optional<Double> stress = readKineticStressPercent(targetBe);
                if (stress.isPresent()) yield stress.get();
                Optional<Double> speed = readKineticSpeedRpm(targetBe);
                if (speed.isPresent()) yield speed.get();
                yield readRedstoneOrComparator(level, targetPos, targetState, querySide);
            }
        };
    }



    private void publishStockSnapshotIfPresent(Level level, BlockPos targetPos, String channelName) {
        if (level == null || targetPos == null || channelName == null || channelName.isBlank()) {
            return;
        }
        try {
            BlockEntity be = level.getBlockEntity(targetPos);
            if (RefinedStorageCompat.isRefinedStorageBlockEntity(be)) {
                java.util.Map<String, Double> rsCounts = RefinedStorageCompat.collectStockSnapshot(be);
                if (rsCounts != null) {
                    SimpleChannelBus.writeStockSnapshot(level, channelName, rsCounts);
                }
                return;
            }
            InventorySummary sum = null;
            if (be instanceof StockCheckingBlockEntity sc) {
                sum = sc.getRecentSummary();
            } else if (be instanceof PackagerLinkBlockEntity pl && pl.behaviour != null) {
                sum = pl.behaviour.getSummary(null);
            }
            if (sum == null) {
                return;
            }
            java.util.Map<String, Double> counts = new java.util.HashMap<>();
            var stacks = sum.getStacks();
            if (stacks != null) {
                for (com.simibubi.create.content.logistics.BigItemStack bis : stacks) {
                    if (bis == null || bis.stack == null || bis.stack.isEmpty() || bis.count <= 0) continue;
                    net.minecraft.resources.ResourceLocation key =
                            net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(bis.stack.getItem());
                    if (key != null) {
                        counts.merge(key.toString(), (double) bis.count, Double::sum);
                    }
                }
            }
            SimpleChannelBus.writeStockSnapshot(level, channelName, counts);
        } catch (Throwable ignored) {
        }
    }

    private double readCreateStockTotal(@Nullable BlockEntity be) {
        try {
            InventorySummary sum = null;
            if (be instanceof StockCheckingBlockEntity sc) {
                sum = sc.getRecentSummary();
            } else if (be instanceof PackagerLinkBlockEntity pl && pl.behaviour != null) {
                sum = pl.behaviour.getSummary(null);
            }
            return sum == null ? 0.0 : sum.getTotalCount();
        } catch (Throwable ignored) {
            return 0.0;
        }
    }

    private double readCreateStockTypes(@Nullable BlockEntity be) {
        try {
            InventorySummary sum = null;
            if (be instanceof StockCheckingBlockEntity sc) {
                sum = sc.getRecentSummary();
            } else if (be instanceof PackagerLinkBlockEntity pl && pl.behaviour != null) {
                sum = pl.behaviour.getSummary(null);
            }
            return (sum == null || sum.getItemMap() == null) ? 0.0 : sum.getItemMap().size();
        } catch (Throwable ignored) {
            return 0.0;
        }
    }

    private double readCreateTrainState(@Nullable BlockEntity be) {
        try {
            if (be instanceof StationBlockEntity st) {
                GlobalStation gs = st.getStation();
                return (gs != null && gs.getPresentTrain() != null) ? 1.0 : 0.0;
            }
            if (be instanceof TrackObserverBlockEntity obs) {
                return obs.passingTrainUUID != null ? 1.0 : 0.0;
            }
        } catch (Throwable ignored) {
        }
        return 0.0;
    }

    private Optional<Double> readItemsFillPercent(@Nullable BlockEntity be, Direction side) {
        if (be == null) return Optional.empty();
        IItemHandler handler = be.getCapability(ForgeCapabilities.ITEM_HANDLER, side)
                .orElse(be.getCapability(ForgeCapabilities.ITEM_HANDLER, null).orElse(null));
        if (handler == null || handler.getSlots() <= 0) return Optional.empty();
        long total = 0;
        long cap = 0;
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack st = handler.getStackInSlot(i);
            int slotCap = Math.max(1, handler.getSlotLimit(i));
            if (!st.isEmpty()) {
                slotCap = Math.min(slotCap, st.getMaxStackSize());
                total += st.getCount();
            }
            cap += slotCap;
        }
        return Optional.of(cap > 0 ? Math.round((total * 1000.0) / cap) / 10.0 : 0.0);
    }

    private Optional<Double> readItemsCount(@Nullable BlockEntity be, Direction side) {
        if (be == null) return Optional.empty();
        IItemHandler handler = be.getCapability(ForgeCapabilities.ITEM_HANDLER, side)
                .orElse(be.getCapability(ForgeCapabilities.ITEM_HANDLER, null).orElse(null));
        if (handler == null) return Optional.empty();
        long total = 0;
        for (int i = 0; i < handler.getSlots(); i++) {
            total += handler.getStackInSlot(i).getCount();
        }
        return Optional.of((double) total);
    }

    private Optional<Double> readFluidFillPercent(@Nullable BlockEntity be, Direction side) {
        if (be == null) return Optional.empty();
        IFluidHandler handler = be.getCapability(ForgeCapabilities.FLUID_HANDLER, side)
                .orElse(be.getCapability(ForgeCapabilities.FLUID_HANDLER, null).orElse(null));
        if (handler == null || handler.getTanks() <= 0) return Optional.empty();
        long amount = 0;
        long cap = 0;
        for (int i = 0; i < handler.getTanks(); i++) {
            amount += handler.getFluidInTank(i).getAmount();
            cap += handler.getTankCapacity(i);
        }
        return Optional.of(cap > 0 ? Math.round((amount * 1000.0) / cap) / 10.0 : 0.0);
    }

    private Optional<Double> readEnergyFillPercent(@Nullable BlockEntity be, Direction side) {
        if (be == null) return Optional.empty();
        IEnergyStorage storage = be.getCapability(ForgeCapabilities.ENERGY, side)
                .orElse(be.getCapability(ForgeCapabilities.ENERGY, null).orElse(null));
        if (storage == null || storage.getMaxEnergyStored() <= 0) return Optional.empty();
        double pct = (storage.getEnergyStored() * 100.0) / storage.getMaxEnergyStored();
        return Optional.of(Math.round(pct * 10.0) / 10.0);
    }

    private Optional<Double> readFluidAmount(@Nullable BlockEntity be, Direction side) {
        if (be == null) return Optional.empty();
        IFluidHandler handler = be.getCapability(ForgeCapabilities.FLUID_HANDLER, side)
                .orElse(be.getCapability(ForgeCapabilities.FLUID_HANDLER, null).orElse(null));
        if (handler == null || handler.getTanks() <= 0) return Optional.empty();
        long amount = 0;
        for (int i = 0; i < handler.getTanks(); i++) {
            amount += handler.getFluidInTank(i).getAmount();
        }
        return Optional.of((double) amount);
    }

    private Optional<Double> readBoilerLevel(@Nullable BlockEntity be) {
        if (be instanceof FluidTankBlockEntity tank) {
            FluidTankBlockEntity ctrl = tank.getControllerBE();
            if (ctrl != null && ctrl.boiler != null && ctrl.boiler.isActive()) {
                return Optional.of((double) ctrl.boiler.activeHeat);
            }
        }
        return Optional.empty();
    }

    private void applyDisplayTargetText(Level level, BlockPos targetPos, double value) {
        String numStr = Math.abs(value - Math.rint(value)) < 1e-3
                ? Long.toString(Math.round(value))
                : String.format("%.1f", value);
        String text = (customLabel != null && !customLabel.isBlank())
                ? (customLabel + " " + numStr)
                : numStr;
        if (text.equals(lastDisplayedText)) {
            return;
        }
        BlockEntity targetBe = level.getBlockEntity(targetPos);
        if (targetBe instanceof FlapDisplayBlockEntity flap) {
            FlapDisplayBlockEntity ctrl = flap.getController();
            if (ctrl != null) {
                int line = Math.max(0, Math.min(Math.max(0, ctrl.getLines().size() - 1), targetLine));
                ctrl.applyTextManually(line, text);
                lastDisplayedText = text;
            }
            return;
        }
        if (targetBe instanceof NixieTubeBlockEntity nixie) {
            String json = Component.Serializer.toJson(Component.literal(text));
            nixie.displayCustomText(json, 0);
            nixie.updateDisplayedStrings();
            lastDisplayedText = text;
            return;
        }
        if (targetBe instanceof SignBlockEntity sign) {
            int line = Math.max(0, Math.min(3, targetLine));
            sign.updateText(existing -> existing.setMessage(line, Component.literal(text)), true);
            lastDisplayedText = text;
        }
    }

    private Optional<Double> readKineticStressPercent(@Nullable BlockEntity be) {
        if (be instanceof DirectionalStressometerBlockEntity dirGauge) {
            return Optional.of(Math.round(dirGauge.getDirectionalSharePercent() * 10.0) / 10.0);
        }
        if (be instanceof StressGaugeBlockEntity gauge) {
            float cap = gauge.getNetworkCapacity();
            float stress = gauge.getNetworkStress();
            if (cap <= 1e-4F) {
                return Optional.of(stress > 1e-4F || gauge.isOverStressed() ? 100.0 : 0.0);
            }
            return Optional.of(Math.round((stress * 1000.0) / cap) / 10.0);
        }
        if (be instanceof KineticBlockEntity kbe) {
            if (kbe.hasNetwork()) {
                KineticNetwork net = kbe.getOrCreateNetwork();
                if (net != null) {
                    float cap = net.calculateCapacity();
                    float stress = net.calculateStress();
                    if (cap <= 1e-4F) {
                        return Optional.of(stress > 1e-4F || kbe.isOverStressed() ? 100.0 : 0.0);
                    }
                    return Optional.of(Math.round((stress * 1000.0) / cap) / 10.0);
                }
            }
            return Optional.of(kbe.isOverStressed() ? 100.0 : 0.0);
        }
        return Optional.empty();
    }

    private Optional<Double> readDirectionalCapacityPercent(@Nullable BlockEntity be) {
        if (be instanceof DirectionalStressometerBlockEntity dirGauge) {
            float cap = dirGauge.getNetworkCapacity();
            float dir = dirGauge.getDirectionalStress();
            if (cap <= 1e-4F) {
                return Optional.of(dir > 1e-4F ? 100.0 : 0.0);
            }
            return Optional.of(Math.round((dir * 1000.0) / cap) / 10.0);
        }
        return Optional.empty();
    }

    private Optional<Double> readDirectionalTotalStress(@Nullable BlockEntity be) {
        if (be instanceof DirectionalStressometerBlockEntity dirGauge) {
            return Optional.of(Math.round(dirGauge.getTotalStress() * 10.0) / 10.0);
        }
        return Optional.empty();
    }

    private Optional<Double> readKineticStressUsed(@Nullable BlockEntity be) {
        if (be instanceof DirectionalStressometerBlockEntity dirGauge) {
            return Optional.of(Math.round(dirGauge.getDirectionalStress() * 10.0) / 10.0);
        }
        if (be instanceof StressGaugeBlockEntity gauge) {
            return Optional.of(Math.round(gauge.getNetworkStress() * 10.0) / 10.0);
        }
        if (be instanceof KineticBlockEntity kbe && kbe.hasNetwork()) {
            KineticNetwork net = kbe.getOrCreateNetwork();
            if (net != null) {
                return Optional.of(Math.round(net.calculateStress() * 10.0) / 10.0);
            }
        }
        return Optional.empty();
    }

    private Optional<Double> readKineticStressCapacity(@Nullable BlockEntity be) {
        if (be instanceof DirectionalStressometerBlockEntity dirGauge) {
            return Optional.of(Math.round(dirGauge.getNetworkCapacity() * 10.0) / 10.0);
        }
        if (be instanceof StressGaugeBlockEntity gauge) {
            return Optional.of(Math.round(gauge.getNetworkCapacity() * 10.0) / 10.0);
        }
        if (be instanceof KineticBlockEntity kbe && kbe.hasNetwork()) {
            KineticNetwork net = kbe.getOrCreateNetwork();
            if (net != null) {
                return Optional.of(Math.round(net.calculateCapacity() * 10.0) / 10.0);
            }
        }
        return Optional.empty();
    }

    private Optional<Double> readKineticStressRemaining(@Nullable BlockEntity be) {
        if (be instanceof DirectionalStressometerBlockEntity dirGauge) {
            double rem = dirGauge.getNetworkCapacity() - dirGauge.getTotalStress();
            return Optional.of(Math.round(rem * 10.0) / 10.0);
        }
        if (be instanceof StressGaugeBlockEntity gauge) {
            double rem = gauge.getNetworkCapacity() - gauge.getNetworkStress();
            return Optional.of(Math.round(rem * 10.0) / 10.0);
        }
        if (be instanceof KineticBlockEntity kbe && kbe.hasNetwork()) {
            KineticNetwork net = kbe.getOrCreateNetwork();
            if (net != null) {
                double rem = net.calculateCapacity() - net.calculateStress();
                return Optional.of(Math.round(rem * 10.0) / 10.0);
            }
        }
        return Optional.empty();
    }

    private Optional<Double> readKineticOverStressed(@Nullable BlockEntity be) {
        if (be instanceof KineticBlockEntity kbe) {
            return Optional.of(kbe.isOverStressed() ? 1.0 : 0.0);
        }
        return Optional.empty();
    }

    private Optional<Double> readKineticSpeedRpm(@Nullable BlockEntity be) {
        if (be instanceof KineticBlockEntity kbe) {
            return Optional.of(Math.round(Math.abs(kbe.getSpeed()) * 10.0) / 10.0);
        }
        return Optional.empty();
    }

    private void applySpeedControllerRpm(Level level, BlockPos targetPos, int targetRpm) {
        BlockEntity targetBe = level.getBlockEntity(targetPos);
        if (targetBe instanceof SpeedControllerBlockEntity controller && controller.targetSpeed != null) {
            int currentRpm = controller.targetSpeed.getValue();
            if (currentRpm == targetRpm) {
                return;
            }
            long nowTick = level.getGameTime();
            long elapsed = nowTick - lastSpeedApplyTick;
            boolean isStopOrStart = (targetRpm == 0 || currentRpm == 0);
            // 1. 限频保护：普通调速至少间隔 14 tick（0.7s），启停切换至少间隔 6 tick，
            //    确保下游整个动力学网络的 flickerTally（每次 +5、每 tick -1）净增量为负，绝不触发自毁
            long minInterval = isStopOrStart ? 6L : 14L;
            if (elapsed >= 0L && elapsed < minInterval) {
                return;
            }
            // 2. 防微抖死区：运行中 ±1 RPM 波动等待 40 tick 稳定后再微调
            if (!isStopOrStart && Math.abs(targetRpm - currentRpm) <= 1 && elapsed >= 0L && elapsed < 40L) {
                return;
            }
            // 3. 机械动力防闪烁计数护栏：若控制器或上方大齿轮 flickerScore 偏高则暂缓修改
            BlockEntity aboveBe = level.getBlockEntity(targetPos.above());
            if (controller.getFlickerScore() >= 50
                    || (aboveBe instanceof KineticBlockEntity topKbe && topKbe.getFlickerScore() >= 50)) {
                return;
            }
            controller.targetSpeed.setValue(targetRpm);
            controller.setChanged();
            lastSpeedApplyTick = nowTick;
            // 4. 清零本次网络调速引起的控制器与上方齿轮 flickerTally，防止机械动力误判为红石高频闪烁自毁
            clearKineticFlickerTally(controller);
            if (aboveBe instanceof KineticBlockEntity topKbe) {
                clearKineticFlickerTally(topKbe);
            }
        }
    }

    private static void clearKineticFlickerTally(KineticBlockEntity kbe) {
        try {
            if (!KINETIC_FLICKER_LOOKUP_DONE) {
                KINETIC_FLICKER_LOOKUP_DONE = true;
                java.lang.reflect.Field f = KineticBlockEntity.class.getDeclaredField("flickerTally");
                f.setAccessible(true);
                KINETIC_FLICKER_TALLY_FIELD = f;
            }
            java.lang.reflect.Field f = KINETIC_FLICKER_TALLY_FIELD;
            if (f != null) {
                f.setInt(kbe, 0);
            }
        } catch (Exception ignored) {}
    }

    private double readRedstoneOrComparator(Level level, BlockPos targetPos, BlockState targetState, Direction side) {
        if (targetState.hasAnalogOutputSignal()) {
            return targetState.getAnalogOutputSignal(level, targetPos);
        }
        return Math.max(targetState.getSignal(level, targetPos, side), level.getBestNeighborSignal(targetPos));
    }

    private double countNearbyHostiles(Level level, BlockPos selfPos, Direction facing) {
        BlockPos center = selfPos.relative(facing, 6);
        AABB box = new AABB(center).inflate(10.0, 5.0, 10.0);
        List<LivingEntity> hostiles = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e.isAlive() && e instanceof Enemy);
        return hostiles.size();
    }

    private void applyDeviceActuation(Level level, BlockPos targetPos, boolean openOrOn) {
        BlockState state = level.getBlockState(targetPos);
        if (state.getBlock() instanceof DoorBlock door) {
            if (door.isOpen(state) != openOrOn) {
                door.setOpen(null, level, state, targetPos, openOrOn);
            }
            return;
        }
        if (state.getBlock() instanceof TrapDoorBlock && state.hasProperty(TrapDoorBlock.OPEN)) {
            if (state.getValue(TrapDoorBlock.OPEN) != openOrOn) {
                level.setBlock(targetPos, state.setValue(TrapDoorBlock.OPEN, openOrOn), Block.UPDATE_ALL);
                level.playSound(null, targetPos, openOrOn ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE,
                        SoundSource.BLOCKS, 0.7F, 1.0F);
            }
            return;
        }
        if (state.getBlock() instanceof FenceGateBlock && state.hasProperty(FenceGateBlock.OPEN)) {
            if (state.getValue(FenceGateBlock.OPEN) != openOrOn) {
                level.setBlock(targetPos, state.setValue(FenceGateBlock.OPEN, openOrOn), Block.UPDATE_ALL);
                level.playSound(null, targetPos, openOrOn ? SoundEvents.FENCE_GATE_OPEN : SoundEvents.FENCE_GATE_CLOSE,
                        SoundSource.BLOCKS, 0.7F, 1.0F);
            }
            return;
        }
        if (state.getBlock() instanceof LeverBlock && state.hasProperty(LeverBlock.POWERED)) {
            if (state.getValue(LeverBlock.POWERED) != openOrOn) {
                level.setBlock(targetPos, state.setValue(LeverBlock.POWERED, openOrOn), Block.UPDATE_ALL);
                level.updateNeighborsAt(targetPos, state.getBlock());
                level.playSound(null, targetPos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.5F, openOrOn ? 0.6F : 0.5F);
            }
            return;
        }
        if (state.getBlock() instanceof NoteBlock && openOrOn) {
            level.blockEvent(targetPos, state.getBlock(), 0, 0);
        }
    }

    private void notifyTargetRedstone(Level level, BlockPos pos, BlockState state) {
        level.updateNeighborsAt(pos, state.getBlock());
        Direction facing = state.getValue(NetworkConnectorBlock.FACING);
        BlockPos targetPos = pos.relative(facing.getOpposite());
        level.updateNeighborsAt(targetPos, level.getBlockState(targetPos).getBlock());
    }

    public static String modeTranslationKey(int m) {
        return switch (m) {
            case MODE_READ_ITEMS_PCT -> "gui.create_electronic_revolution.connector.mode_items_pct";
            case MODE_READ_ITEMS_COUNT -> "gui.create_electronic_revolution.connector.mode_items_count";
            case MODE_READ_FLUID_PCT -> "gui.create_electronic_revolution.connector.mode_fluid_pct";
            case MODE_READ_ENERGY_PCT -> "gui.create_electronic_revolution.connector.mode_energy_pct";
            case MODE_READ_REDSTONE -> "gui.create_electronic_revolution.connector.mode_redstone_read";
            case MODE_READ_HOSTILES -> "gui.create_electronic_revolution.connector.mode_hostiles";
            case MODE_ACTUATE_REDSTONE -> "gui.create_electronic_revolution.connector.mode_actuate_redstone";
            case MODE_ACTUATE_TOGGLE -> "gui.create_electronic_revolution.connector.mode_actuate_toggle";
            case MODE_READ_STRESS_PCT -> "gui.create_electronic_revolution.connector.mode_stress_pct";
            case MODE_READ_STRESS_CAPACITY -> "gui.create_electronic_revolution.connector.mode_stress_capacity";
            case MODE_READ_STRESS_REMAINING -> "gui.create_electronic_revolution.connector.mode_stress_remaining";
            case MODE_READ_STRESS_USED -> "gui.create_electronic_revolution.connector.mode_stress_used";
            case MODE_READ_CLUTCH_TRIPPED -> "gui.create_electronic_revolution.connector.mode_clutch_tripped";
            case MODE_ACTUATE_CLUTCH_RESET -> "gui.create_electronic_revolution.connector.mode_clutch_reset";
            case MODE_READ_BATTERY_PCT -> "gui.create_electronic_revolution.connector.mode_battery_pct";
            case MODE_ACTUATE_BATTERY_DISCHARGE -> "gui.create_electronic_revolution.connector.mode_battery_discharge";
            case MODE_READ_OVERSTRESSED -> "gui.create_electronic_revolution.connector.mode_overstressed";
            case MODE_READ_SPEED_RPM -> "gui.create_electronic_revolution.connector.mode_speed_rpm";
            case MODE_ACTUATE_SPEED_RPM -> "gui.create_electronic_revolution.connector.mode_actuate_speed_rpm";
            case MODE_READ_FLUID_AMOUNT -> "gui.create_electronic_revolution.connector.mode_fluid_amount";
            case MODE_READ_BOILER_LEVEL -> "gui.create_electronic_revolution.connector.mode_boiler_level";
            case MODE_ACTUATE_DISPLAY -> "gui.create_electronic_revolution.connector.mode_actuate_display";
            case MODE_ACTUATE_SPEAKER -> "gui.create_electronic_revolution.connector.mode_actuate_speaker";
            case MODE_READ_DIR_CAP_PCT -> "gui.create_electronic_revolution.connector.mode_dir_cap_pct";
            case MODE_READ_DIR_TOTAL_STRESS -> "gui.create_electronic_revolution.connector.mode_dir_total_stress";
            case MODE_READ_FIB_TURRET_COUNT -> "gui.create_electronic_revolution.connector.mode_fib_turret_count";
            case MODE_READ_FIB_TURRET_ENGAGING -> "gui.create_electronic_revolution.connector.mode_fib_turret_engaging";
            case MODE_READ_FIB_TURRET_AMMO -> "gui.create_electronic_revolution.connector.mode_fib_turret_ammo";
            case MODE_READ_FIB_TURRET_HEAT -> "gui.create_electronic_revolution.connector.mode_fib_turret_heat";
            case MODE_READ_FIB_TURRET_ENERGY -> "gui.create_electronic_revolution.connector.mode_fib_turret_energy";
            case MODE_ACTUATE_FIB_TURRET_FIRE -> "gui.create_electronic_revolution.connector.mode_fib_turret_fire";
            case MODE_ACTUATE_FIB_TURRET_ROCKET -> "gui.create_electronic_revolution.connector.mode_fib_turret_rocket";
            case MODE_READ_RS_ITEMS_TOTAL -> "gui.create_electronic_revolution.connector.mode_rs_items_total";
            case MODE_READ_RS_ITEMS_TYPES -> "gui.create_electronic_revolution.connector.mode_rs_items_types";
            case MODE_READ_RS_FLUID_TOTAL -> "gui.create_electronic_revolution.connector.mode_rs_fluid_total";
            case MODE_READ_RS_ENERGY_PCT -> "gui.create_electronic_revolution.connector.mode_rs_energy_pct";
            case MODE_READ_RS_ENERGY_USAGE -> "gui.create_electronic_revolution.connector.mode_rs_energy_usage";
            case MODE_READ_RS_CRAFTING_TASKS -> "gui.create_electronic_revolution.connector.mode_rs_crafting_tasks";
            case MODE_ACTUATE_RS_CANCEL_CRAFTING -> "gui.create_electronic_revolution.connector.mode_rs_cancel_crafting";
            case MODE_READ_NETMUSIC_PLAYING -> "gui.create_electronic_revolution.connector.mode_netmusic_playing";
            case MODE_READ_NETMUSIC_REMAINING -> "gui.create_electronic_revolution.connector.mode_netmusic_remaining";
            case MODE_READ_NETMUSIC_HAS_CD -> "gui.create_electronic_revolution.connector.mode_netmusic_has_cd";
            case MODE_ACTUATE_NETMUSIC_PLAY -> "gui.create_electronic_revolution.connector.mode_netmusic_play";
            case MODE_ACTUATE_NETMUSIC_LOOP -> "gui.create_electronic_revolution.connector.mode_netmusic_loop";
            default -> "gui.create_electronic_revolution.connector.mode_auto_read";
        };
    }

    public static String modeTranslationKey(int m, boolean isDirectionalStressometer) {
        if (isDirectionalStressometer) {
            if (m == MODE_READ_STRESS_USED) return "gui.create_electronic_revolution.connector.mode_dir_stress_used";
            if (m == MODE_READ_STRESS_PCT) return "gui.create_electronic_revolution.connector.mode_dir_stress_pct";
        }
        return modeTranslationKey(m);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(
                Component.translatable("block.create_electronic_revolution.network_connector")
                        .withStyle(ChatFormatting.GOLD)));
        if (level != null) {
            Direction facing = getBlockState().getValue(NetworkConnectorBlock.FACING);
            BlockPos targetPos = worldPosition.relative(facing.getOpposite());
            Component targetName = level.getBlockState(targetPos).getBlock().getName();
            tooltip.add(Component.literal("    ").append(
                    Component.translatable("gui.create_electronic_revolution.connector.attached", targetName)
                            .withStyle(ChatFormatting.GRAY)));
        }
        tooltip.add(Component.literal("    ").append(
                Component.translatable(modeTranslationKey(mode, isAttachedDirectionalStressometer()))
                        .withStyle(isActuatorMode() ? ChatFormatting.YELLOW : ChatFormatting.AQUA)));
        tooltip.add(Component.literal("    ").append(
                Component.translatable("gui.create_electronic_revolution.wireless.freq_label", frequency)
                        .withStyle(ChatFormatting.WHITE)));
        if (boundTerminal == null) {
            tooltip.add(Component.literal("    ").append(
                    Component.translatable("gui.create_electronic_revolution.wireless.unbound")
                            .withStyle(ChatFormatting.RED)));
        } else {
            tooltip.add(Component.literal("    ").append(
                    Component.translatable(signalOnline
                                    ? "gui.create_electronic_revolution.wireless.status_online"
                                    : "gui.create_electronic_revolution.wireless.status_out_of_range",
                            Math.max(0, lastHops))
                            .withStyle(signalOnline ? ChatFormatting.GREEN : ChatFormatting.RED)));
        }
        int range = Config.SPEC.isLoaded() ? Config.WIRELESS_TERMINAL_RANGE.get() : 64;
        tooltip.add(Component.literal("    ").append(
                Component.translatable("gui.create_electronic_revolution.wireless.live_val",
                        String.format("%.1f", liveValue), range)
                        .withStyle(ChatFormatting.GRAY)));
        return true;
    }

    private void syncToClient() {
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (boundTerminal != null) {
            tag.putLong("BoundTerminal", boundTerminal.asLong());
        }
        tag.putString("Frequency", frequency);
        tag.putString("CustomLabel", customLabel == null ? "" : customLabel);
        tag.putInt("Mode", mode);
        tag.putInt("TargetLine", targetLine);
        tag.putInt("RefreshInterval", refreshInterval);
        tag.putBoolean("SignalOnline", signalOnline);
        tag.putInt("LastHops", lastHops);
        tag.putDouble("LiveValue", liveValue);
        tag.putInt("RedstoneOut", redstoneOutput);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        boundTerminal = tag.contains("BoundTerminal") ? BlockPos.of(tag.getLong("BoundTerminal")) : null;
        if (tag.contains("Frequency")) {
            frequency = tag.getString("Frequency");
        }
        customLabel = tag.getString("CustomLabel");
        if ((customLabel == null || customLabel.isBlank())
                && frequency != null && !frequency.isBlank()
                && !"link_1".equals(frequency) && !frequency.startsWith("conn:")) {
            customLabel = frequency;
        }
        ensureInternalId();
        mode = Math.max(0, Math.min(MODE_COUNT - 1, tag.getInt("Mode")));
        targetLine = Math.max(0, Math.min(15, tag.getInt("TargetLine")));
        int ri = tag.getInt("RefreshInterval");
        refreshInterval = (ri == 20 || ri == 40) ? ri : 5;
        signalOnline = tag.getBoolean("SignalOnline");
        lastHops = tag.getInt("LastHops");
        liveValue = tag.getDouble("LiveValue");
        redstoneOutput = tag.getInt("RedstoneOut");
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
