package com.minecart.create_electronic_revolution.init.blockentity.frontend;

import com.minecart.create_electronic_revolution.computer.graph.SimpleChannelBus;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 模块化控制台方块实体：在 4×3 = 12 个自定义面板槽位上管理按钮、拉杆开关、步进旋钮、指示灯和微型显示屏，
 * 双向对接 SimpleChannelBus 频道总线并实时同步 3D 状态至客户端。
 */
public class ControlConsoleBlockEntity extends BlockEntity implements IHaveGoggleInformation {

    public static final int COLS = 4;
    public static final int ROWS = 3;
    public static final int SLOT_COUNT = COLS * ROWS;

    public static final int TYPE_NONE = 0;
    public static final int TYPE_BUTTON = 1;
    public static final int TYPE_LEVER = 2;
    public static final int TYPE_DIAL = 3;
    public static final int TYPE_LAMP = 4;
    public static final int TYPE_MINI_DISPLAY = 5;

    public static final String[] TYPE_NAMES = {"空位", "按钮", "拉杆开关", "旋钮", "指示灯", "微型屏"};

    public static final int[] WIDGET_COLORS = {
            0xFF47C96B, // 绿
            0xFFE05252, // 红
            0xFFF2C94C, // 黄
            0xFF4EA8DE, // 蓝
            0xFFF28C38, // 橙
            0xFFE8E6DF  // 白
    };

    public static final String[] COLOR_NAMES = {"绿", "红", "黄", "蓝", "橙", "白"};

    public static class ConsoleWidget {
        public int type;
        public String label;
        public String channel;
        public int colorIndex;
        public double minValue;
        public double maxValue;
        public double step;
        public double currentValue;
        public int pulseTicks; // 按钮按下倒计时

        public ConsoleWidget() {
            this.type = TYPE_NONE;
            this.label = "";
            this.channel = "";
            this.colorIndex = 0;
            this.minValue = 0.0;
            this.maxValue = 1.0;
            this.step = 1.0;
            this.currentValue = 0.0;
            this.pulseTicks = 0;
        }

        public ConsoleWidget copy() {
            ConsoleWidget w = new ConsoleWidget();
            w.type = this.type;
            w.label = this.label;
            w.channel = this.channel;
            w.colorIndex = this.colorIndex;
            w.minValue = this.minValue;
            w.maxValue = this.maxValue;
            w.step = this.step;
            w.currentValue = this.currentValue;
            w.pulseTicks = this.pulseTicks;
            return w;
        }

        public int getColorRgb() {
            return WIDGET_COLORS[Math.floorMod(colorIndex, WIDGET_COLORS.length)];
        }

        public CompoundTag toNbt() {
            CompoundTag t = new CompoundTag();
            t.putInt("Type", type);
            t.putString("Label", label == null ? "" : label);
            t.putString("Channel", channel == null ? "" : channel);
            t.putInt("Color", colorIndex);
            t.putDouble("MinVal", minValue);
            t.putDouble("MaxVal", maxValue);
            t.putDouble("Step", step);
            t.putDouble("CurVal", currentValue);
            t.putInt("Pulse", pulseTicks);
            return t;
        }

        public static ConsoleWidget fromNbt(CompoundTag t) {
            ConsoleWidget w = new ConsoleWidget();
            w.type = Math.max(0, Math.min(TYPE_MINI_DISPLAY, t.getInt("Type")));
            w.label = t.getString("Label");
            w.channel = t.getString("Channel");
            w.colorIndex = Math.floorMod(t.getInt("Color"), WIDGET_COLORS.length);
            w.minValue = t.getDouble("MinVal");
            w.maxValue = t.contains("MaxVal") ? t.getDouble("MaxVal") : 1.0;
            w.step = t.contains("Step") && t.getDouble("Step") > 0 ? t.getDouble("Step") : 1.0;
            w.currentValue = t.getDouble("CurVal");
            w.pulseTicks = t.getInt("Pulse");
            return w;
        }
    }

    private String consoleTitle = "自定义控制台";
    private final ConsoleWidget[] widgets = new ConsoleWidget[SLOT_COUNT];
    private int tickCounter = 0;

    public ControlConsoleBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CONTROL_CONSOLE.get(), pos, state);
        for (int i = 0; i < SLOT_COUNT; i++) {
            widgets[i] = new ConsoleWidget();
        }
    }

    public String getConsoleTitle() {
        return consoleTitle;
    }

    public ConsoleWidget getWidget(int slot) {
        if (slot < 0 || slot >= SLOT_COUNT) {
            return new ConsoleWidget();
        }
        return widgets[slot];
    }

    public ConsoleWidget[] copyWidgets() {
        ConsoleWidget[] out = new ConsoleWidget[SLOT_COUNT];
        for (int i = 0; i < SLOT_COUNT; i++) {
            out[i] = widgets[i].copy();
        }
        return out;
    }

    public void applyConfig(String title, ConsoleWidget[] updated) {
        this.consoleTitle = (title == null || title.isBlank()) ? "自定义控制台" : title.trim();
        if (updated != null) {
            for (int i = 0; i < Math.min(SLOT_COUNT, updated.length); i++) {
                if (updated[i] != null) {
                    this.widgets[i] = updated[i].copy();
                }
            }
        }
        if (level != null && !level.isClientSide) {
            pushOutputChannels(level);
            pollInputChannels(level);
        }
        setChanged();
        syncToTrackingClients();
    }

    public void interactSlot(int slot, Player player, boolean reverse) {
        if (level == null || level.isClientSide || slot < 0 || slot >= SLOT_COUNT) {
            return;
        }
        ConsoleWidget w = widgets[slot];
        if (w.type == TYPE_BUTTON) {
            w.currentValue = w.maxValue;
            w.pulseTicks = 10;
            if (!w.channel.isBlank()) {
                SimpleChannelBus.write(level, w.channel, w.currentValue);
            }
            level.playSound(null, worldPosition, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.7F, 1.1F);
            setChanged();
            syncToTrackingClients();
        } else if (w.type == TYPE_LEVER) {
            boolean isOn = Math.abs(w.currentValue - w.maxValue) < 1e-4;
            w.currentValue = isOn ? w.minValue : w.maxValue;
            if (!w.channel.isBlank()) {
                SimpleChannelBus.write(level, w.channel, w.currentValue);
            }
            level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.7F, isOn ? 0.75F : 1.15F);
            setChanged();
            syncToTrackingClients();
        } else if (w.type == TYPE_DIAL) {
            double step = Math.max(0.01, w.step);
            double next = w.currentValue + (reverse ? -step : step);
            double lo = Math.min(w.minValue, w.maxValue);
            double hi = Math.max(w.minValue, w.maxValue);
            if (next > hi + 1e-6) next = lo;
            if (next < lo - 1e-6) next = hi;
            w.currentValue = Math.max(lo, Math.min(hi, next));
            if (!w.channel.isBlank()) {
                SimpleChannelBus.write(level, w.channel, w.currentValue);
            }
            level.playSound(null, worldPosition, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.45F, reverse ? 0.9F : 1.25F);
            if (player != null) {
                String name = w.label.isBlank() ? ("旋钮 #" + (slot + 1)) : w.label;
                player.displayClientMessage(Component.literal(name + ": " + DisplayMonitorBlockEntity.formatNum(w.currentValue)), true);
            }
            setChanged();
            syncToTrackingClients();
        }
    }

    public void serverTick(Level level, BlockPos pos, BlockState state) {
        if (level.isClientSide) {
            return;
        }
        tickCounter++;
        boolean dirty = false;

        // 处理按钮脉冲释放
        for (ConsoleWidget w : widgets) {
            if (w.type == TYPE_BUTTON && w.pulseTicks > 0) {
                w.pulseTicks--;
                if (w.pulseTicks == 0) {
                    w.currentValue = w.minValue;
                    if (!w.channel.isBlank()) {
                        SimpleChannelBus.write(level, w.channel, w.currentValue);
                    }
                    level.playSound(null, worldPosition, SoundEvents.STONE_BUTTON_CLICK_OFF, SoundSource.BLOCKS, 0.5F, 0.9F);
                    dirty = true;
                }
            }
        }

        // 每 5 tick 维持输出型控件总线值并拉取输入型控件（指示灯/微型屏）实时值
        if (tickCounter % 5 == 0) {
            pushOutputChannels(level);
            if (pollInputChannels(level)) {
                dirty = true;
            }
        }

        if (dirty) {
            setChanged();
            syncToTrackingClients();
        }
    }

    private void pushOutputChannels(Level level) {
        for (ConsoleWidget w : widgets) {
            if ((w.type == TYPE_LEVER || w.type == TYPE_DIAL || (w.type == TYPE_BUTTON && w.pulseTicks > 0))
                    && w.channel != null && !w.channel.isBlank()) {
                SimpleChannelBus.write(level, w.channel, w.currentValue);
            }
        }
    }

    private boolean pollInputChannels(Level level) {
        boolean changed = false;
        for (ConsoleWidget w : widgets) {
            if ((w.type == TYPE_LAMP || w.type == TYPE_MINI_DISPLAY)
                    && w.channel != null && !w.channel.isBlank()) {
                double next = SimpleChannelBus.read(level, w.channel);
                if (Math.abs(next - w.currentValue) > 1e-4) {
                    w.currentValue = next;
                    changed = true;
                }
            }
        }
        return changed;
    }

    private void syncToTrackingClients() {
        if (level instanceof ServerLevel serverLevel) {
            Packet<ClientGamePacketListener> packet = getUpdatePacket();
            if (packet != null) {
                serverLevel.getChunkSource().chunkMap
                        .getPlayers(new ChunkPos(worldPosition), false)
                        .forEach(player -> player.connection.send(packet));
            }
        }
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(
                Component.literal(consoleTitle).withStyle(ChatFormatting.GOLD)));
        int installed = 0;
        for (ConsoleWidget w : widgets) {
            if (w.type != TYPE_NONE) {
                installed++;
                if (installed <= 5) {
                    String name = w.label.isBlank() ? TYPE_NAMES[w.type] : w.label;
                    tooltip.add(Component.literal("    [" + TYPE_NAMES[w.type] + "] " + name + " = "
                            + DisplayMonitorBlockEntity.formatNum(w.currentValue))
                            .withStyle(ChatFormatting.AQUA));
                }
            }
        }
        if (installed == 0) {
            tooltip.add(Component.literal("    空白面板（右键自定义组件）").withStyle(ChatFormatting.GRAY));
        } else if (installed > 5) {
            tooltip.add(Component.literal("    ... 共 " + installed + " 个面板组件").withStyle(ChatFormatting.GRAY));
        }
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putString("Title", consoleTitle);
        ListTag list = new ListTag();
        for (int i = 0; i < SLOT_COUNT; i++) {
            list.add(widgets[i].toNbt());
        }
        tag.put("Widgets", list);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("Title")) {
            this.consoleTitle = tag.getString("Title");
        }
        if (tag.contains("Widgets", Tag.TAG_LIST)) {
            ListTag list = tag.getList("Widgets", Tag.TAG_COMPOUND);
            for (int i = 0; i < Math.min(SLOT_COUNT, list.size()); i++) {
                widgets[i] = ConsoleWidget.fromNbt(list.getCompound(i));
            }
        }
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
