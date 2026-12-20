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
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 工业显示器方块实体：最多配置 6 行监控条目，支持数值、进度条、状态灯和静态文本四种显示模式，
 * 自动从 SimpleChannelBus 拉取实时数值并通过定向数据包同步至客户端 3D 渲染。
 */
public class DisplayMonitorBlockEntity extends BlockEntity implements IHaveGoggleInformation {

    public static final int MAX_ROWS = 6;
    public static final int MODE_VALUE = 0;
    public static final int MODE_BAR = 1;
    public static final int MODE_STATUS = 2;
    public static final int MODE_TEXT = 3;

    public static final int[] THEME_COLORS = {
            0xFF55FF99, // 磷光绿
            0xFFFFC857, // 琥珀黄
            0xFF66D9FF, // 冰蓝
            0xFFFF6B6B  // 警报红
    };

    public static final String[] THEME_NAMES = {"磷光绿", "琥珀黄", "冰蓝", "警报红"};
    public static final String[] MODE_NAMES = {"数值", "进度条", "状态灯", "文本"};

    public static class MonitorRow {
        public String label;
        public String channel;
        public int mode;
        public String unit;
        public double maxValue;
        public double liveValue;

        public MonitorRow(String label, String channel, int mode, String unit, double maxValue) {
            this.label = label == null ? "" : label;
            this.channel = channel == null ? "" : channel;
            this.mode = Math.max(0, Math.min(3, mode));
            this.unit = unit == null ? "" : unit;
            this.maxValue = maxValue <= 0.0 ? 100.0 : maxValue;
            this.liveValue = 0.0;
        }

        public MonitorRow copy() {
            MonitorRow r = new MonitorRow(label, channel, mode, unit, maxValue);
            r.liveValue = this.liveValue;
            return r;
        }

        public CompoundTag toNbt() {
            CompoundTag t = new CompoundTag();
            t.putString("Label", label);
            t.putString("Channel", channel);
            t.putInt("Mode", mode);
            t.putString("Unit", unit);
            t.putDouble("MaxValue", maxValue);
            t.putDouble("LiveValue", liveValue);
            return t;
        }

        public static MonitorRow fromNbt(CompoundTag t) {
            MonitorRow r = new MonitorRow(
                    t.getString("Label"),
                    t.getString("Channel"),
                    t.getInt("Mode"),
                    t.getString("Unit"),
                    t.contains("MaxValue") ? t.getDouble("MaxValue") : 100.0
            );
            r.liveValue = t.getDouble("LiveValue");
            return r;
        }
    }

    private String title = "系统监控";
    private int themeIndex = 0;
    private final List<MonitorRow> rows = new ArrayList<>();
    private int tickCounter = 0;

    public DisplayMonitorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.DISPLAY_MONITOR.get(), pos, state);
        rows.add(new MonitorRow("转速", "rpm", MODE_VALUE, "RPM", 256.0));
        rows.add(new MonitorRow("应力", "link_1", MODE_BAR, "%", 100.0));
        rows.add(new MonitorRow("状态", "running", MODE_STATUS, "", 1.0));
    }

    public String getTitle() {
        return title;
    }

    public int getThemeIndex() {
        return themeIndex;
    }

    public int getThemeColor() {
        return THEME_COLORS[Math.floorMod(themeIndex, THEME_COLORS.length)];
    }

    public List<MonitorRow> getRows() {
        return rows;
    }

    public void applyConfig(String newTitle, int newTheme, List<MonitorRow> newRows) {
        this.title = (newTitle == null || newTitle.isBlank()) ? "系统监控" : newTitle.trim();
        this.themeIndex = Math.floorMod(newTheme, THEME_COLORS.length);
        this.rows.clear();
        if (newRows != null) {
            int limit = Math.min(MAX_ROWS, newRows.size());
            for (int i = 0; i < limit; i++) {
                this.rows.add(newRows.get(i).copy());
            }
        }
        if (level != null && !level.isClientSide) {
            refreshLiveValues(level);
        }
        setChanged();
        syncToTrackingClients();
    }

    public void serverTick(Level level, BlockPos pos, BlockState state) {
        if (level.isClientSide) {
            return;
        }
        tickCounter++;
        if (tickCounter % 5 != 0) {
            return;
        }
        if (refreshLiveValues(level)) {
            syncToTrackingClients();
        }
    }

    private boolean refreshLiveValues(Level level) {
        boolean changed = false;
        for (MonitorRow row : rows) {
            if (row.mode == MODE_TEXT || row.channel == null || row.channel.isBlank()) {
                continue;
            }
            double next = SimpleChannelBus.read(level, row.channel);
            if (Math.abs(next - row.liveValue) > 1e-4) {
                row.liveValue = next;
                changed = true;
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

    public static String formatNum(double v) {
        if (!Double.isFinite(v)) return "0";
        if (Math.abs(v - Math.rint(v)) < 1e-3) {
            return Long.toString(Math.round(v));
        }
        return String.format(Locale.ROOT, "%.1f", v);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(
                Component.literal(title).withStyle(ChatFormatting.GOLD)));
        for (MonitorRow row : rows) {
            if (row.mode == MODE_TEXT) {
                tooltip.add(Component.literal("    " + row.label).withStyle(ChatFormatting.GRAY));
            } else if (row.mode == MODE_STATUS) {
                boolean on = row.liveValue > 0.5;
                tooltip.add(Component.literal("    " + row.label + ": ")
                        .withStyle(ChatFormatting.GRAY)
                        .append(Component.literal(on ? "ON" : "OFF")
                                .withStyle(on ? ChatFormatting.GREEN : ChatFormatting.RED)));
            } else {
                tooltip.add(Component.literal("    " + row.label + ": ")
                        .withStyle(ChatFormatting.GRAY)
                        .append(Component.literal(formatNum(row.liveValue) + (row.unit.isEmpty() ? "" : " " + row.unit))
                                .withStyle(ChatFormatting.AQUA)));
            }
        }
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putString("Title", title);
        tag.putInt("Theme", themeIndex);
        ListTag list = new ListTag();
        for (MonitorRow row : rows) {
            list.add(row.toNbt());
        }
        tag.put("Rows", list);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("Title")) {
            this.title = tag.getString("Title");
        }
        this.themeIndex = Math.floorMod(tag.getInt("Theme"), THEME_COLORS.length);
        if (tag.contains("Rows", Tag.TAG_LIST)) {
            this.rows.clear();
            ListTag list = tag.getList("Rows", Tag.TAG_COMPOUND);
            int limit = Math.min(MAX_ROWS, list.size());
            for (int i = 0; i < limit; i++) {
                this.rows.add(MonitorRow.fromNbt(list.getCompound(i)));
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
