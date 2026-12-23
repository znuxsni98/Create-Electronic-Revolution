package com.minecart.create_electronic_revolution.init.blockentity.frontend;

import com.minecart.create_electronic_revolution.computer.graph.SimpleChannelBus;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.minecart.create_electronic_revolution.init.block.custom.frontend.ArticulatedMountBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 万向控制台 / 万向屏幕方块实体：
 * - 结构：底盘 -> 旋转轴 -> 可增删/可调长多节连杆（1..4节）-> 末端单格可调尺寸面板（控制台或显示屏）。
 * - 支持画面拆分输出（splitCols × splitRows，显示第 splitIndex 块切片）。
 * - 支持预制动作库与计算机实时指令（MOUNT_POSE 写 {@code <mountChannel>.pose}，
 *   MOUNT_ANGLE 写 {@code <mountChannel>.yaw} / {@code .pitch}），所有动作均平滑过渡。
 */
public class ArticulatedMountBlockEntity extends BlockEntity {

    public static final int MAX_SEGMENTS = 4;
    public static final int MAX_PRESETS = 12;

    public static class ArmSegment {
        public float length = 1.0F;
        public float targetYaw = 0.0F;
        public float targetPitch = 25.0F;
        public float currentYaw = 0.0F;
        public float currentPitch = 25.0F;
        public float prevYaw = 0.0F;
        public float prevPitch = 25.0F;

        public ArmSegment() {}

        public ArmSegment(float length, float yaw, float pitch) {
            this.length = Mth.clamp(length, 0.3F, 3.0F);
            this.targetYaw = yaw;
            this.targetPitch = Mth.clamp(pitch, -89.0F, 89.0F);
            this.currentYaw = this.targetYaw;
            this.currentPitch = this.targetPitch;
            this.prevYaw = this.targetYaw;
            this.prevPitch = this.targetPitch;
        }

        public CompoundTag toNbt() {
            CompoundTag t = new CompoundTag();
            t.putFloat("Len", length);
            t.putFloat("TYaw", targetYaw);
            t.putFloat("TPitch", targetPitch);
            t.putFloat("CYaw", currentYaw);
            t.putFloat("CPitch", currentPitch);
            return t;
        }

        public static ArmSegment fromNbt(CompoundTag t) {
            ArmSegment s = new ArmSegment(
                    t.contains("Len") ? t.getFloat("Len") : 1.0F,
                    t.getFloat("TYaw"),
                    t.getFloat("TPitch"));
            s.currentYaw = t.contains("CYaw") ? t.getFloat("CYaw") : s.targetYaw;
            s.currentPitch = t.contains("CPitch") ? t.getFloat("CPitch") : s.targetPitch;
            s.prevYaw = s.currentYaw;
            s.prevPitch = s.currentPitch;
            return s;
        }
    }

    public static class PresetPose {
        public String name = "待机";
        public float[] segYaws = new float[0];
        public float[] segPitches = new float[0];
        public float headYaw = 0.0F;
        public float headPitch = 0.0F;

        public CompoundTag toNbt() {
            CompoundTag t = new CompoundTag();
            t.putString("Name", name == null ? "" : name);
            t.putFloat("HYaw", headYaw);
            t.putFloat("HPitch", headPitch);
            ListTag yList = new ListTag();
            ListTag pList = new ListTag();
            for (int i = 0; i < segYaws.length; i++) {
                CompoundTag item = new CompoundTag();
                item.putFloat("V", segYaws[i]);
                yList.add(item);
            }
            for (int i = 0; i < segPitches.length; i++) {
                CompoundTag item = new CompoundTag();
                item.putFloat("V", segPitches[i]);
                pList.add(item);
            }
            t.put("Yaws", yList);
            t.put("Pitches", pList);
            return t;
        }

        public static PresetPose fromNbt(CompoundTag t) {
            PresetPose p = new PresetPose();
            p.name = t.getString("Name");
            p.headYaw = t.getFloat("HYaw");
            p.headPitch = t.getFloat("HPitch");
            ListTag yl = t.getList("Yaws", Tag.TAG_COMPOUND);
            ListTag pl = t.getList("Pitches", Tag.TAG_COMPOUND);
            int n = Math.min(yl.size(), pl.size());
            p.segYaws = new float[n];
            p.segPitches = new float[n];
            for (int i = 0; i < n; i++) {
                p.segYaws[i] = yl.getCompound(i).getFloat("V");
                p.segPitches[i] = pl.getCompound(i).getFloat("V");
            }
            return p;
        }
    }

    private String mountChannel = "arm1";
    private String contentChannel = "main";
    private float panelWidth = 1.0F;
    private float panelHeight = 0.85F;
    private int splitCols = 1;
    private int splitRows = 1;
    private int splitIndex = 0;

    private final List<ArmSegment> segments = new ArrayList<>();
    private final List<PresetPose> presets = new ArrayList<>();
    private float headTargetYaw = 0.0F;
    private float headTargetPitch = -15.0F;
    private float headCurrentYaw = 0.0F;
    private float headCurrentPitch = -15.0F;
    private float headPrevYaw = 0.0F;
    private float headPrevPitch = -15.0F;

    private boolean consoleActive = false;
    private String displayTitle = "万向监控";
    private int displayTheme = 0;
    private final List<String> displayLines = new ArrayList<>();

    private double lastPoseCmd = Double.NaN;
    private double lastYawCmd = Double.NaN;
    private double lastPitchCmd = Double.NaN;
    private int tickCounter = 0;

    public ArticulatedMountBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ARTICULATED_MOUNT.get(), pos, state);
        segments.add(new ArmSegment(1.0F, 0.0F, 22.0F));
        // 默认附带 2 个实用预制动作：展开 / 折叠
        PresetPose open = new PresetPose();
        open.name = "展开工作";
        open.segYaws = new float[]{0.0F};
        open.segPitches = new float[]{22.0F};
        open.headYaw = 0.0F;
        open.headPitch = -15.0F;
        presets.add(open);

        PresetPose fold = new PresetPose();
        fold.name = "收起折叠";
        fold.segYaws = new float[]{0.0F};
        fold.segPitches = new float[]{78.0F};
        fold.headYaw = 0.0F;
        fold.headPitch = -75.0F;
        presets.add(fold);
    }

    public boolean isDisplayMode() {
        return getBlockState().getBlock() instanceof ArticulatedMountBlock b && b.isDisplay();
    }

    public String getMountChannel() { return mountChannel; }
    public String getContentChannel() { return contentChannel; }
    public float getPanelWidth() { return panelWidth; }
    public float getPanelHeight() { return panelHeight; }
    public int getSplitCols() { return splitCols; }
    public int getSplitRows() { return splitRows; }
    public int getSplitIndex() { return splitIndex; }
    public List<ArmSegment> getSegments() { return segments; }
    public List<PresetPose> getPresets() { return presets; }
    public float getHeadTargetYaw() { return headTargetYaw; }
    public float getHeadTargetPitch() { return headTargetPitch; }
    public float getHeadCurrentYaw() { return headCurrentYaw; }
    public float getHeadCurrentPitch() { return headCurrentPitch; }
    public float getHeadPrevYaw() { return headPrevYaw; }
    public float getHeadPrevPitch() { return headPrevPitch; }
    public boolean isConsoleActive() { return consoleActive; }
    public String getDisplayTitle() { return displayTitle; }
    public int getDisplayTheme() { return displayTheme; }
    public List<String> getDisplayLines() { return displayLines; }

    public void setContentChannel(String ch) {
        this.contentChannel = (ch == null || ch.isBlank()) ? "main" : ch.trim();
        setChanged();
        syncToClients();
    }

    public boolean toggleConsoleOutput() {
        this.consoleActive = !this.consoleActive;
        if (level != null && !level.isClientSide && !contentChannel.isBlank()) {
            SimpleChannelBus.write(level, contentChannel, consoleActive ? 1.0 : 0.0);
        }
        setChanged();
        syncToClients();
        return this.consoleActive;
    }

    public void applyPreset(int idx) {
        if (idx < 0 || idx >= presets.size()) return;
        PresetPose p = presets.get(idx);
        for (int i = 0; i < segments.size(); i++) {
            if (i < p.segYaws.length) segments.get(i).targetYaw = p.segYaws[i];
            if (i < p.segPitches.length) segments.get(i).targetPitch = Mth.clamp(p.segPitches[i], -89.0F, 89.0F);
        }
        this.headTargetYaw = p.headYaw;
        this.headTargetPitch = Mth.clamp(p.headPitch, -89.0F, 89.0F);
        setChanged();
        syncToClients();
    }

    /** 供客户端渲染与服务端共同平滑插值。 */
    private boolean stepSmoothMotion() {
        boolean moved = false;
        float alpha = 0.16F;
        for (ArmSegment seg : segments) {
            seg.prevYaw = seg.currentYaw;
            seg.prevPitch = seg.currentPitch;
            float dy = Mth.wrapDegrees(seg.targetYaw - seg.currentYaw);
            float dp = seg.targetPitch - seg.currentPitch;
            if (Math.abs(dy) > 0.05F || Math.abs(dp) > 0.05F) {
                seg.currentYaw += dy * alpha;
                seg.currentPitch += dp * alpha;
                moved = true;
            } else {
                seg.currentYaw = seg.targetYaw;
                seg.currentPitch = seg.targetPitch;
            }
        }
        headPrevYaw = headCurrentYaw;
        headPrevPitch = headCurrentPitch;
        float hdy = Mth.wrapDegrees(headTargetYaw - headCurrentYaw);
        float hdp = headTargetPitch - headCurrentPitch;
        if (Math.abs(hdy) > 0.05F || Math.abs(hdp) > 0.05F) {
            headCurrentYaw += hdy * alpha;
            headCurrentPitch += hdp * alpha;
            moved = true;
        } else {
            headCurrentYaw = headTargetYaw;
            headCurrentPitch = headTargetPitch;
        }
        return moved;
    }

    public void clientTick() {
        stepSmoothMotion();
    }

    public void serverTick(Level level, BlockPos pos, BlockState state) {
        if (level.isClientSide) return;
        tickCounter++;
        boolean dirty = false;

        // 1. 监听计算机 MOUNT_POSE / MOUNT_ANGLE 频道
        if (mountChannel != null && !mountChannel.isBlank()) {
            double poseVal = SimpleChannelBus.read(level, mountChannel + ".pose");
            if (Double.isFinite(poseVal) && poseVal != lastPoseCmd && (tickCounter > 1 || poseVal != 0.0)) {
                lastPoseCmd = poseVal;
                int pIdx = (int) Math.round(poseVal);
                if (pIdx >= 0 && pIdx < presets.size()) {
                    applyPreset(pIdx);
                }
            }
            double yawVal = SimpleChannelBus.read(level, mountChannel + ".yaw");
            if (Double.isFinite(yawVal) && yawVal != lastYawCmd && (tickCounter > 1 || yawVal != 0.0)) {
                lastYawCmd = yawVal;
                if (!segments.isEmpty()) {
                    segments.get(0).targetYaw = (float) yawVal;
                    dirty = true;
                }
            }
            double pitchVal = SimpleChannelBus.read(level, mountChannel + ".pitch");
            if (Double.isFinite(pitchVal) && pitchVal != lastPitchCmd && (tickCounter > 1 || pitchVal != 0.0)) {
                lastPitchCmd = pitchVal;
                if (!segments.isEmpty()) {
                    segments.get(0).targetPitch = Mth.clamp((float) pitchVal, -89.0F, 89.0F);
                    dirty = true;
                }
            }
        }

        // 2. 平滑插值推进
        stepSmoothMotion();

        // 3. 显示屏模式：周期同步频道内容（支持拆分页）
        if (isDisplayMode() && tickCounter % 5 == 0) {
            String titleOverride = SimpleChannelBus.readText(level, "disp:" + contentChannel + ":title");
            String newTitle = (titleOverride != null && !titleOverride.isBlank()) ? titleOverride : ("频道: " + contentChannel);
            if (!newTitle.equals(displayTitle)) {
                displayTitle = newTitle;
                dirty = true;
            }
            int themeVal = (int) Math.round(SimpleChannelBus.read(level, "disp:" + contentChannel + ":theme"));
            int clampedTheme = Math.floorMod(themeVal, DisplayMonitorBlockEntity.THEME_COLORS.length);
            if (clampedTheme != displayTheme) {
                displayTheme = clampedTheme;
                dirty = true;
            }
            List<String> nextLines = new ArrayList<>();
            for (int i = 1; i <= 8; i++) {
                String line = SimpleChannelBus.readText(level, "disp:" + contentChannel + ":line_" + i);
                if (line != null && !line.isBlank()) {
                    nextLines.add(line);
                }
            }
            if (nextLines.isEmpty()) {
                double v = SimpleChannelBus.read(level, contentChannel);
                String t = SimpleChannelBus.readText(level, contentChannel);
                if (t != null && !t.isBlank()) {
                    nextLines.add(t);
                } else {
                    nextLines.add(contentChannel + ": " + DisplayMonitorBlockEntity.formatNum(v));
                }
            }
            if (!nextLines.equals(displayLines)) {
                displayLines.clear();
                displayLines.addAll(nextLines);
                dirty = true;
            }
        }

        if (dirty) {
            setChanged();
            syncToClients();
        }
    }

    public CompoundTag writeConfigTag() {
        CompoundTag tag = new CompoundTag();
        tag.putString("MountChannel", mountChannel);
        tag.putString("ContentChannel", contentChannel);
        tag.putFloat("PanelW", panelWidth);
        tag.putFloat("PanelH", panelHeight);
        tag.putInt("SplitCols", splitCols);
        tag.putInt("SplitRows", splitRows);
        tag.putInt("SplitIdx", splitIndex);
        tag.putFloat("HeadTYaw", headTargetYaw);
        tag.putFloat("HeadTPitch", headTargetPitch);

        ListTag segList = new ListTag();
        for (ArmSegment s : segments) segList.add(s.toNbt());
        tag.put("Segments", segList);

        ListTag pList = new ListTag();
        for (PresetPose p : presets) pList.add(p.toNbt());
        tag.put("Presets", pList);
        return tag;
    }

    public void applyConfigTag(CompoundTag tag) {
        if (tag.contains("MountChannel")) {
            String mc = tag.getString("MountChannel").trim();
            mountChannel = mc.isEmpty() ? "arm1" : mc;
        }
        if (tag.contains("ContentChannel")) {
            String cc = tag.getString("ContentChannel").trim();
            contentChannel = cc.isEmpty() ? "main" : cc;
        }
        if (tag.contains("PanelW")) panelWidth = Mth.clamp(tag.getFloat("PanelW"), 0.5F, 2.5F);
        if (tag.contains("PanelH")) panelHeight = Mth.clamp(tag.getFloat("PanelH"), 0.5F, 2.5F);
        if (tag.contains("SplitCols")) splitCols = Mth.clamp(tag.getInt("SplitCols"), 1, 4);
        if (tag.contains("SplitRows")) splitRows = Mth.clamp(tag.getInt("SplitRows"), 1, 4);
        int maxIdx = Math.max(0, splitCols * splitRows - 1);
        if (tag.contains("SplitIdx")) splitIndex = Mth.clamp(tag.getInt("SplitIdx"), 0, maxIdx);
        else splitIndex = Mth.clamp(splitIndex, 0, maxIdx);

        if (tag.contains("HeadTYaw")) headTargetYaw = tag.getFloat("HeadTYaw");
        if (tag.contains("HeadTPitch")) headTargetPitch = Mth.clamp(tag.getFloat("HeadTPitch"), -89.0F, 89.0F);

        if (tag.contains("Segments", Tag.TAG_LIST)) {
            ListTag segList = tag.getList("Segments", Tag.TAG_COMPOUND);
            List<ArmSegment> nextSegs = new ArrayList<>();
            int lim = Math.min(MAX_SEGMENTS, Math.max(1, segList.size()));
            for (int i = 0; i < lim; i++) {
                ArmSegment parsed = ArmSegment.fromNbt(segList.getCompound(i));
                if (i < segments.size()) {
                    // 保留当前姿态以保证平滑过渡
                    parsed.currentYaw = segments.get(i).currentYaw;
                    parsed.currentPitch = segments.get(i).currentPitch;
                    parsed.prevYaw = segments.get(i).prevYaw;
                    parsed.prevPitch = segments.get(i).prevPitch;
                }
                nextSegs.add(parsed);
            }
            if (!nextSegs.isEmpty()) {
                segments.clear();
                segments.addAll(nextSegs);
            }
        }
        if (tag.contains("Presets", Tag.TAG_LIST)) {
            ListTag pList = tag.getList("Presets", Tag.TAG_COMPOUND);
            presets.clear();
            int lim = Math.min(MAX_PRESETS, pList.size());
            for (int i = 0; i < lim; i++) {
                presets.add(PresetPose.fromNbt(pList.getCompound(i)));
            }
        }
        setChanged();
        syncToClients();
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.merge(writeConfigTag());
        tag.putFloat("HeadCYaw", headCurrentYaw);
        tag.putFloat("HeadCPitch", headCurrentPitch);
        tag.putBoolean("ConsoleActive", consoleActive);
        tag.putString("DispTitle", displayTitle);
        tag.putInt("DispTheme", displayTheme);
        ListTag lines = new ListTag();
        for (String l : displayLines) {
            CompoundTag lt = new CompoundTag();
            lt.putString("L", l);
            lines.add(lt);
        }
        tag.put("DispLines", lines);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        applyConfigTag(tag);
        headCurrentYaw = tag.contains("HeadCYaw") ? tag.getFloat("HeadCYaw") : headTargetYaw;
        headCurrentPitch = tag.contains("HeadCPitch") ? tag.getFloat("HeadCPitch") : headTargetPitch;
        headPrevYaw = headCurrentYaw;
        headPrevPitch = headCurrentPitch;
        consoleActive = tag.getBoolean("ConsoleActive");
        displayTitle = tag.contains("DispTitle") ? tag.getString("DispTitle") : "万向监控";
        displayTheme = tag.getInt("DispTheme");
        displayLines.clear();
        ListTag lines = tag.getList("DispLines", Tag.TAG_COMPOUND);
        for (int i = 0; i < lines.size(); i++) {
            displayLines.add(lines.getCompound(i).getString("L"));
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag);
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    public void syncToClients() {
        if (level instanceof ServerLevel sl) {
            Packet<ClientGamePacketListener> pkt = getUpdatePacket();
            if (pkt != null) {
                sl.getChunkSource().chunkMap.getPlayers(new ChunkPos(worldPosition), false)
                        .forEach(p -> p.connection.send(pkt));
            }
        }
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(6.0);
    }
}
