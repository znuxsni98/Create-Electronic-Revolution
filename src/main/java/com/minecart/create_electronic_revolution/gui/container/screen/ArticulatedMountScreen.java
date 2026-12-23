package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.init.blockentity.frontend.ArticulatedMountBlockEntity;
import com.minecart.create_electronic_revolution.network.ModMessages;
import com.minecart.create_electronic_revolution.network.packet.UpdateArticulatedMountPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 万向控制台 / 万向屏幕配置界面：
 * - 修改旋转杆长度、新增/删除连杆（1~4节）、调整每节偏航/俯仰与末端云台角度
 * - 调整末端面板长宽（0.5~2.5格）与画面拆分输出（列×行 + 切片序号）
 * - 保存/应用/删除预制动作（供计算机 MOUNT_POSE 节点按序号平滑调用）
 */
public class ArticulatedMountScreen extends Screen {

    private final ArticulatedMountBlockEntity be;
    private final List<ArticulatedMountBlockEntity.ArmSegment> editSegs = new ArrayList<>();
    private final List<ArticulatedMountBlockEntity.PresetPose> editPresets = new ArrayList<>();
    private int selectedSeg = 0;
    private int selectedPreset = 0;

    private float panelW;
    private float panelH;
    private int splitCols;
    private int splitRows;
    private int splitIdx;
    private float headYaw;
    private float headPitch;

    private EditBox mountChBox;
    private EditBox contentChBox;
    private EditBox presetNameBox;

    private int left;
    private int top;
    private final int guiW = 310;
    private final int guiH = 224;

    public ArticulatedMountScreen(ArticulatedMountBlockEntity be) {
        super(Component.literal(be.isDisplayMode() ? "万向屏幕支架配置" : "万向控制台支架配置"));
        this.be = be;
        for (ArticulatedMountBlockEntity.ArmSegment s : be.getSegments()) {
            editSegs.add(new ArticulatedMountBlockEntity.ArmSegment(s.length, s.targetYaw, s.targetPitch));
        }
        if (editSegs.isEmpty()) editSegs.add(new ArticulatedMountBlockEntity.ArmSegment(1.0F, 0F, 20F));
        for (ArticulatedMountBlockEntity.PresetPose p : be.getPresets()) {
            editPresets.add(ArticulatedMountBlockEntity.PresetPose.fromNbt(p.toNbt()));
        }
        this.panelW = be.getPanelWidth();
        this.panelH = be.getPanelHeight();
        this.splitCols = be.getSplitCols();
        this.splitRows = be.getSplitRows();
        this.splitIdx = be.getSplitIndex();
        this.headYaw = be.getHeadTargetYaw();
        this.headPitch = be.getHeadTargetPitch();
    }

    public static void open(ArticulatedMountBlockEntity be) {
        Minecraft.getInstance().setScreen(new ArticulatedMountScreen(be));
    }

    @Override
    protected void init() {
        super.init();
        left = (this.width - guiW) / 2;
        top = (this.height - guiH) / 2;
        clearWidgets();

        mountChBox = new EditBox(font, left + 68, top + 24, 78, 16, Component.literal("动作频道"));
        mountChBox.setMaxLength(32);
        mountChBox.setValue(be.getMountChannel());
        addRenderableWidget(mountChBox);

        contentChBox = new EditBox(font, left + 216, top + 24, 82, 16, Component.literal("内容频道"));
        contentChBox.setMaxLength(32);
        contentChBox.setValue(be.getContentChannel());
        addRenderableWidget(contentChBox);

        // 连杆选择与增删
        addRenderableWidget(Button.builder(Component.literal("<"), b -> {
            selectedSeg = Math.max(0, selectedSeg - 1);
        }).bounds(left + 12, top + 56, 18, 16).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> {
            selectedSeg = Math.min(editSegs.size() - 1, selectedSeg + 1);
        }).bounds(left + 96, top + 56, 18, 16).build());
        addRenderableWidget(Button.builder(Component.literal("+杆"), b -> {
            if (editSegs.size() < ArticulatedMountBlockEntity.MAX_SEGMENTS) {
                editSegs.add(new ArticulatedMountBlockEntity.ArmSegment(0.8F, 0F, 15F));
                selectedSeg = editSegs.size() - 1;
            }
        }).bounds(left + 120, top + 56, 30, 16).build());
        addRenderableWidget(Button.builder(Component.literal("-杆"), b -> {
            if (editSegs.size() > 1) {
                editSegs.remove(selectedSeg);
                selectedSeg = Math.min(selectedSeg, editSegs.size() - 1);
            }
        }).bounds(left + 154, top + 56, 30, 16).build());

        // 杆长、Yaw、Pitch 调节
        addRenderableWidget(Button.builder(Component.literal("长-"), b -> adjustSeg(s -> s.length = Mth.clamp(s.length - 0.1F, 0.3F, 3.0F)))
                .bounds(left + 12, top + 78, 34, 16).build());
        addRenderableWidget(Button.builder(Component.literal("长+"), b -> adjustSeg(s -> s.length = Mth.clamp(s.length + 0.1F, 0.3F, 3.0F)))
                .bounds(left + 50, top + 78, 34, 16).build());

        addRenderableWidget(Button.builder(Component.literal("偏航-"), b -> adjustSeg(s -> s.targetYaw = Mth.wrapDegrees(s.targetYaw - 15F)))
                .bounds(left + 94, top + 78, 42, 16).build());
        addRenderableWidget(Button.builder(Component.literal("偏航+"), b -> adjustSeg(s -> s.targetYaw = Mth.wrapDegrees(s.targetYaw + 15F)))
                .bounds(left + 140, top + 78, 42, 16).build());

        addRenderableWidget(Button.builder(Component.literal("俯仰-"), b -> adjustSeg(s -> s.targetPitch = Mth.clamp(s.targetPitch - 10F, -85F, 85F)))
                .bounds(left + 190, top + 78, 42, 16).build());
        addRenderableWidget(Button.builder(Component.literal("俯仰+"), b -> adjustSeg(s -> s.targetPitch = Mth.clamp(s.targetPitch + 10F, -85F, 85F)))
                .bounds(left + 236, top + 78, 42, 16).build());

        // 末端尺寸 & 画面拆分
        addRenderableWidget(Button.builder(Component.literal("宽-"), b -> panelW = Mth.clamp(panelW - 0.15F, 0.5F, 2.5F))
                .bounds(left + 12, top + 114, 30, 16).build());
        addRenderableWidget(Button.builder(Component.literal("宽+"), b -> panelW = Mth.clamp(panelW + 0.15F, 0.5F, 2.5F))
                .bounds(left + 44, top + 114, 30, 16).build());
        addRenderableWidget(Button.builder(Component.literal("高-"), b -> panelH = Mth.clamp(panelH - 0.15F, 0.5F, 2.5F))
                .bounds(left + 80, top + 114, 30, 16).build());
        addRenderableWidget(Button.builder(Component.literal("高+"), b -> panelH = Mth.clamp(panelH + 0.15F, 0.5F, 2.5F))
                .bounds(left + 112, top + 114, 30, 16).build());

        addRenderableWidget(Button.builder(Component.literal("列+"), b -> {
            splitCols = (splitCols % 4) + 1;
            splitIdx = Math.min(splitIdx, splitCols * splitRows - 1);
        }).bounds(left + 154, top + 114, 34, 16).build());
        addRenderableWidget(Button.builder(Component.literal("行+"), b -> {
            splitRows = (splitRows % 4) + 1;
            splitIdx = Math.min(splitIdx, splitCols * splitRows - 1);
        }).bounds(left + 192, top + 114, 34, 16).build());
        addRenderableWidget(Button.builder(Component.literal("切片+"), b -> {
            splitIdx = (splitIdx + 1) % Math.max(1, splitCols * splitRows);
        }).bounds(left + 230, top + 114, 46, 16).build());

        // 预制动作管理
        presetNameBox = new EditBox(font, left + 12, top + 156, 98, 16, Component.literal("预制名称"));
        presetNameBox.setMaxLength(20);
        presetNameBox.setValue("动作" + (editPresets.size() + 1));
        addRenderableWidget(presetNameBox);

        addRenderableWidget(Button.builder(Component.literal("存为预制"), b -> saveCurrentAsPreset())
                .bounds(left + 116, top + 156, 56, 16).build());
        addRenderableWidget(Button.builder(Component.literal("切换"), b -> {
            if (!editPresets.isEmpty()) selectedPreset = (selectedPreset + 1) % editPresets.size();
        }).bounds(left + 176, top + 156, 36, 16).build());
        addRenderableWidget(Button.builder(Component.literal("执行"), b -> {
            if (selectedPreset >= 0 && selectedPreset < editPresets.size()) {
                sendSync(selectedPreset);
            }
        }).bounds(left + 216, top + 156, 36, 16).build());
        addRenderableWidget(Button.builder(Component.literal("删"), b -> {
            if (selectedPreset >= 0 && selectedPreset < editPresets.size()) {
                editPresets.remove(selectedPreset);
                selectedPreset = Math.max(0, Math.min(selectedPreset, editPresets.size() - 1));
            }
        }).bounds(left + 256, top + 156, 24, 16).build());

        // 底部保存关闭
        addRenderableWidget(Button.builder(Component.literal("保存并应用"), b -> {
            sendSync(-1);
            onClose();
        }).bounds(left + 96, top + 194, 118, 20).build());
    }

    private void adjustSeg(java.util.function.Consumer<ArticulatedMountBlockEntity.ArmSegment> fn) {
        if (selectedSeg >= 0 && selectedSeg < editSegs.size()) {
            fn.accept(editSegs.get(selectedSeg));
        }
    }

    private void saveCurrentAsPreset() {
        if (editPresets.size() >= ArticulatedMountBlockEntity.MAX_PRESETS) return;
        ArticulatedMountBlockEntity.PresetPose p = new ArticulatedMountBlockEntity.PresetPose();
        String nm = presetNameBox.getValue().trim();
        p.name = nm.isEmpty() ? ("动作" + (editPresets.size() + 1)) : nm;
        p.segYaws = new float[editSegs.size()];
        p.segPitches = new float[editSegs.size()];
        for (int i = 0; i < editSegs.size(); i++) {
            p.segYaws[i] = editSegs.get(i).targetYaw;
            p.segPitches[i] = editSegs.get(i).targetPitch;
        }
        p.headYaw = headYaw;
        p.headPitch = headPitch;
        editPresets.add(p);
        selectedPreset = editPresets.size() - 1;
    }

    private void sendSync(int applyPresetIdx) {
        CompoundTag tag = new CompoundTag();
        tag.putString("MountChannel", mountChBox.getValue().trim());
        tag.putString("ContentChannel", contentChBox.getValue().trim());
        tag.putFloat("PanelW", panelW);
        tag.putFloat("PanelH", panelH);
        tag.putInt("SplitCols", splitCols);
        tag.putInt("SplitRows", splitRows);
        tag.putInt("SplitIdx", splitIdx);
        tag.putFloat("HeadTYaw", headYaw);
        tag.putFloat("HeadTPitch", headPitch);

        ListTag sl = new ListTag();
        for (ArticulatedMountBlockEntity.ArmSegment s : editSegs) sl.add(s.toNbt());
        tag.put("Segments", sl);

        ListTag pl = new ListTag();
        for (ArticulatedMountBlockEntity.PresetPose p : editPresets) pl.add(p.toNbt());
        tag.put("Presets", pl);

        ModMessages.sendToServer(new UpdateArticulatedMountPacket(be.getBlockPos(), tag, applyPresetIdx));
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        renderBackground(gg);
        gg.fill(left, top, left + guiW, top + guiH, 0xF0181D24);
        gg.renderOutline(left, top, guiW, guiH, 0xFF7B6542);

        gg.drawString(font, title, left + 12, top + 8, 0xFFF2D28B, false);
        gg.drawString(font, "动作频道:", left + 12, top + 28, 0xFFB8C4CE, false);
        gg.drawString(font, "内容频道:", left + 160, top + 28, 0xFFB8C4CE, false);

        ArticulatedMountBlockEntity.ArmSegment cur = editSegs.get(Math.min(selectedSeg, editSegs.size() - 1));
        gg.drawString(font, "连杆 " + (selectedSeg + 1) + "/" + editSegs.size(), left + 36, top + 60, 0xFFE6EEF4, false);
        gg.drawString(font, String.format(Locale.ROOT, "长:%.1f 偏航:%.0f° 俯仰:%.0f°",
                cur.length, cur.targetYaw, cur.targetPitch), left + 190, top + 60, 0xFF7BE8B4, false);

        gg.drawString(font, String.format(Locale.ROOT, "面板: %.2f×%.2f 格 | 拆分: %d×%d (#%d)",
                panelW, panelH, splitCols, splitRows, splitIdx + 1), left + 12, top + 100, 0xFF9CD4FF, false);

        String presetText = editPresets.isEmpty()
                ? "预制动作: (无)"
                : ("预制 #" + selectedPreset + ": " + editPresets.get(Math.min(selectedPreset, editPresets.size() - 1)).name
                + " (共" + editPresets.size() + "个，MOUNT_POSE 按序号调用)");
        gg.drawString(font, presetText, left + 12, top + 142, 0xFFF2D28B, false);

        super.render(gg, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
