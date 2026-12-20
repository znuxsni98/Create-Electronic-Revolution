package com.minecart.create_electronic_revolution.init.blockentity.frontend;

import com.minecart.create_electronic_revolution.computer.graph.SimpleChannelBus;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.minecart.create_electronic_revolution.init.block.custom.frontend.DisplayMonitorBlock;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Queue;
import java.util.Set;

/**
 * 工业显示器方块实体：
 * - 支持同朝向相邻显示器无缝连接合并为 W×H 矩形大屏（最大 4×4）。
 * - 最多配置 12 行监控条目，支持数值、进度条、状态灯和静态/动态文本四种显示模式，
 *   并响应 DISPLAY_TEXT（动态文本）与 DISPLAY_THEME（动态主题色）节点控制。
 */
public class DisplayMonitorBlockEntity extends BlockEntity implements IHaveGoggleInformation {

    public static final int MAX_ROWS = 12;
    public static final int MAX_MERGE_SPAN = 4;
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
        public String liveText = "";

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
            r.liveText = this.liveText;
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
            if (liveText != null && !liveText.isEmpty()) {
                t.putString("LiveText", liveText);
            }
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
            r.liveText = t.getString("LiveText");
            return r;
        }
    }

    private String title = "系统监控";
    private int themeIndex = 0;
    private int dynamicThemeOverride = -1;
    private final List<MonitorRow> rows = new ArrayList<>();
    private int tickCounter = 0;

    // 多方块无缝合并字段（控制器为左下角：最小水平 u、最小垂直 y）
    @Nullable
    private BlockPos controllerPos = null;
    private int spanW = 1;
    private int spanH = 1;

    public DisplayMonitorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.DISPLAY_MONITOR.get(), pos, state);
        rows.add(new MonitorRow("转速", "rpm", MODE_VALUE, "RPM", 256.0));
        rows.add(new MonitorRow("应力", "link_1", MODE_BAR, "%", 100.0));
        rows.add(new MonitorRow("状态", "running", MODE_STATUS, "", 1.0));
    }

    public boolean isController() {
        return controllerPos == null || controllerPos.equals(this.worldPosition);
    }

    public int getSpanW() {
        return Math.max(1, Math.min(MAX_MERGE_SPAN, spanW));
    }

    public int getSpanH() {
        return Math.max(1, Math.min(MAX_MERGE_SPAN, spanH));
    }

    public DisplayMonitorBlockEntity resolveController() {
        if (controllerPos != null && !controllerPos.equals(this.worldPosition) && level != null) {
            if (level.getBlockEntity(controllerPos) instanceof DisplayMonitorBlockEntity ctrl && ctrl.isController()) {
                return ctrl;
            }
        }
        return this;
    }

    public String getTitle() {
        return resolveController().title;
    }

    public int getThemeIndex() {
        return resolveController().themeIndex;
    }

    public int getEffectiveThemeIndex() {
        DisplayMonitorBlockEntity ctrl = resolveController();
        if (ctrl.dynamicThemeOverride >= 0) {
            return Math.floorMod(ctrl.dynamicThemeOverride, THEME_COLORS.length);
        }
        return Math.floorMod(ctrl.themeIndex, THEME_COLORS.length);
    }

    public int getThemeColor() {
        return THEME_COLORS[getEffectiveThemeIndex()];
    }

    public List<MonitorRow> getRows() {
        return resolveController().rows;
    }

    public void applyConfig(String newTitle, int newTheme, List<MonitorRow> newRows) {
        DisplayMonitorBlockEntity ctrl = resolveController();
        ctrl.title = (newTitle == null || newTitle.isBlank()) ? "系统监控" : newTitle.trim();
        ctrl.themeIndex = Math.floorMod(newTheme, THEME_COLORS.length);
        ctrl.rows.clear();
        if (newRows != null) {
            int limit = Math.min(MAX_ROWS, newRows.size());
            for (int i = 0; i < limit; i++) {
                ctrl.rows.add(newRows.get(i).copy());
            }
        }
        if (ctrl.level != null && !ctrl.level.isClientSide) {
            ctrl.refreshLiveValues(ctrl.level);
        }
        ctrl.setChanged();
        ctrl.syncToTrackingClients();
    }

    /**
     * 当显示器被放置或拆除时，重新扫描同朝向连通平面区域并按最大矩形规则（≤ 4×4）自动合并。
     */
    public static void rebuildMultiblockAround(Level level, BlockPos origin, Direction facing) {
        if (level.isClientSide) return;
        Direction rightDir = facing.getCounterClockWise();
        Direction leftDir = rightDir.getOpposite();

        Set<BlockPos> cluster = new HashSet<>();
        Queue<BlockPos> queue = new ArrayDeque<>();
        for (BlockPos seed : List.of(origin, origin.relative(leftDir), origin.relative(rightDir), origin.above(), origin.below())) {
            if (isSameFacingMonitor(level, seed, facing) && cluster.add(seed.immutable())) {
                queue.add(seed.immutable());
            }
        }
        while (!queue.isEmpty() && cluster.size() < 64) {
            BlockPos cur = queue.poll();
            for (BlockPos nxt : List.of(cur.relative(leftDir), cur.relative(rightDir), cur.above(), cur.below())) {
                if (isSameFacingMonitor(level, nxt, facing) && cluster.add(nxt.immutable())) {
                    queue.add(nxt.immutable());
                }
            }
        }
        if (cluster.isEmpty()) return;

        // 找到已有最多配置行的原控制器以便迁移配置
        DisplayMonitorBlockEntity donor = null;
        for (BlockPos p : cluster) {
            if (level.getBlockEntity(p) instanceof DisplayMonitorBlockEntity be && be.isController()) {
                if (donor == null || be.rows.size() > donor.rows.size()) {
                    donor = be;
                }
            }
        }
        String savedTitle = donor != null ? donor.title : "系统监控";
        int savedTheme = donor != null ? donor.themeIndex : 0;
        List<MonitorRow> savedRows = new ArrayList<>();
        if (donor != null) {
            for (MonitorRow r : donor.rows) savedRows.add(r.copy());
        }

        // 先全部重置为 1×1
        for (BlockPos p : cluster) {
            if (level.getBlockEntity(p) instanceof DisplayMonitorBlockEntity be) {
                be.controllerPos = null;
                be.spanW = 1;
                be.spanH = 1;
            }
        }

        // 贪心划分矩形（按 y 升序、再按 rightDir 投影升序选左下角起点）
        List<BlockPos> sorted = new ArrayList<>(cluster);
        sorted.sort((a, b) -> {
            int cmpY = Integer.compare(a.getY(), b.getY());
            if (cmpY != 0) return cmpY;
            int projA = a.getX() * rightDir.getStepX() + a.getZ() * rightDir.getStepZ();
            int projB = b.getX() * rightDir.getStepX() + b.getZ() * rightDir.getStepZ();
            return Integer.compare(projA, projB);
        });

        Set<BlockPos> assigned = new HashSet<>();
        boolean donated = false;
        for (BlockPos start : sorted) {
            if (assigned.contains(start)) continue;
            int bestW = 1;
            int bestH = 1;
            int bestArea = 1;
            for (int w = 1; w <= MAX_MERGE_SPAN; w++) {
                for (int h = 1; h <= MAX_MERGE_SPAN; h++) {
                    if (w * h <= bestArea) continue;
                    if (rectAvailable(start, rightDir, w, h, cluster, assigned)) {
                        bestW = w;
                        bestH = h;
                        bestArea = w * h;
                    }
                }
            }
            if (level.getBlockEntity(start) instanceof DisplayMonitorBlockEntity ctrl) {
                ctrl.controllerPos = null;
                ctrl.spanW = bestW;
                ctrl.spanH = bestH;
                if (!donated && !savedRows.isEmpty()) {
                    ctrl.title = savedTitle;
                    ctrl.themeIndex = savedTheme;
                    ctrl.rows.clear();
                    for (MonitorRow r : savedRows) ctrl.rows.add(r.copy());
                    donated = true;
                }
                ctrl.setChanged();
                ctrl.syncToTrackingClients();
            }
            for (int u = 0; u < bestW; u++) {
                for (int v = 0; v < bestH; v++) {
                    BlockPos memberPos = start.relative(rightDir, u).above(v).immutable();
                    assigned.add(memberPos);
                    if (!memberPos.equals(start) && level.getBlockEntity(memberPos) instanceof DisplayMonitorBlockEntity member) {
                        member.controllerPos = start.immutable();
                        member.spanW = 1;
                        member.spanH = 1;
                        member.setChanged();
                        member.syncToTrackingClients();
                    }
                }
            }
        }
    }

    private static boolean rectAvailable(BlockPos start, Direction rightDir, int w, int h,
                                         Set<BlockPos> cluster, Set<BlockPos> assigned) {
        for (int u = 0; u < w; u++) {
            for (int v = 0; v < h; v++) {
                BlockPos p = start.relative(rightDir, u).above(v);
                if (!cluster.contains(p) || assigned.contains(p)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean isSameFacingMonitor(Level level, BlockPos pos, Direction facing) {
        BlockState st = level.getBlockState(pos);
        return st.getBlock() instanceof DisplayMonitorBlock && st.getValue(DisplayMonitorBlock.FACING) == facing;
    }

    public void serverTick(Level level, BlockPos pos, BlockState state) {
        if (level.isClientSide || !isController()) {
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
        // 检查 DISPLAY_THEME 动态主题（优先匹配 "theme" 或标题同名频道）
        Integer dynTheme = SimpleChannelBus.readDisplayTheme(level, "theme");
        if (dynTheme == null && title != null && !title.isBlank()) {
            dynTheme = SimpleChannelBus.readDisplayTheme(level, title);
        }
        int nextDyn = dynTheme == null ? -1 : Math.floorMod(dynTheme, THEME_COLORS.length);
        if (nextDyn != dynamicThemeOverride) {
            dynamicThemeOverride = nextDyn;
            changed = true;
        }

        for (MonitorRow row : rows) {
            if (row.channel == null || row.channel.isBlank()) {
                continue;
            }
            if (row.mode == MODE_TEXT) {
                String txt = SimpleChannelBus.readDisplayText(level, row.channel);
                String nextTxt = txt == null ? "" : txt;
                if (!nextTxt.equals(row.liveText)) {
                    row.liveText = nextTxt;
                    changed = true;
                }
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

    @Override
    public AABB getRenderBoundingBox() {
        if (isController() && (spanW > 1 || spanH > 1)) {
            return new AABB(worldPosition).inflate(MAX_MERGE_SPAN + 1);
        }
        return super.getRenderBoundingBox();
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
        DisplayMonitorBlockEntity ctrl = resolveController();
        String sizeTag = (ctrl.spanW > 1 || ctrl.spanH > 1) ? (" (" + ctrl.spanW + "×" + ctrl.spanH + ")") : "";
        tooltip.add(Component.literal("    ").append(
                Component.literal(ctrl.title + sizeTag).withStyle(ChatFormatting.GOLD)));
        for (MonitorRow row : ctrl.rows) {
            if (row.mode == MODE_TEXT) {
                String shown = (row.liveText != null && !row.liveText.isEmpty()) ? row.liveText : row.label;
                tooltip.add(Component.literal("    " + shown).withStyle(ChatFormatting.GRAY));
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
        tag.putInt("DynTheme", dynamicThemeOverride);
        tag.putInt("SpanW", spanW);
        tag.putInt("SpanH", spanH);
        if (controllerPos != null) {
            tag.putInt("CtrlX", controllerPos.getX());
            tag.putInt("CtrlY", controllerPos.getY());
            tag.putInt("CtrlZ", controllerPos.getZ());
        }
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
        this.dynamicThemeOverride = tag.contains("DynTheme") ? tag.getInt("DynTheme") : -1;
        this.spanW = tag.contains("SpanW") ? Math.max(1, Math.min(MAX_MERGE_SPAN, tag.getInt("SpanW"))) : 1;
        this.spanH = tag.contains("SpanH") ? Math.max(1, Math.min(MAX_MERGE_SPAN, tag.getInt("SpanH"))) : 1;
        if (tag.contains("CtrlX")) {
            this.controllerPos = new BlockPos(tag.getInt("CtrlX"), tag.getInt("CtrlY"), tag.getInt("CtrlZ"));
        } else {
            this.controllerPos = null;
        }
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
