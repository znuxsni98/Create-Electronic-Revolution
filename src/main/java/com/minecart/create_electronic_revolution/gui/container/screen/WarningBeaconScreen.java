package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.client.audio.CustomAudioManager;
import com.minecart.create_electronic_revolution.gui.widget.CreateLogisticsGuiHelper;
import com.minecart.create_electronic_revolution.init.block.ModBlocks;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.WarningBeaconBlockEntity;
import com.minecart.create_electronic_revolution.network.ModMessages;
import com.minecart.create_electronic_revolution.network.packet.UpdateWarningBeaconPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 旋转警报灯配置界面：
 * 分类提供 10 套现实工业与经典游戏设施警报预设（现实工业 5 套 + 科幻/游戏设施 5 套），
 * 支持 11 种警报声自由搭配与试听、频道、颜色、转速、频闪与常亮测试。
 */
public class WarningBeaconScreen extends Screen {

    private static final int PANEL_W = 336;
    private static final int PANEL_H = 294;

    private final BlockPos pos;
    private String channel = "alarm";
    private double threshold = 0.5;
    private int presetIndex = 0;
    private int presetTab = 0; // 0 = 现实工业警报 (0..4), 1 = 科幻/游戏设施 (5..9)
    private int colorIndex = 0;
    private float spinSpeed = 16.0F;
    private boolean strobe = true;
    private boolean forceOn = false;
    private int soundMode = 1;
    private float soundVolume = 0.85F;

    private EditBox channelBox;
    private int left;
    private int top;

    public WarningBeaconScreen(BlockPos pos) {
        super(Component.literal("旋转警报灯 · 设施警报配置"));
        this.pos = pos;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            BlockEntity be = mc.level.getBlockEntity(pos);
            if (be instanceof WarningBeaconBlockEntity beacon) {
                this.channel = beacon.getChannel();
                this.threshold = beacon.getThreshold();
                this.presetIndex = beacon.getPresetIndex();
                this.presetTab = (this.presetIndex >= 5) ? 1 : 0;
                this.colorIndex = beacon.getColorIndex();
                this.spinSpeed = beacon.getSpinSpeed();
                this.strobe = beacon.isStrobe();
                this.forceOn = beacon.isForceOn();
                this.soundMode = beacon.getSoundMode();
                this.soundVolume = beacon.getSoundVolume();
            }
        }
    }

    public static void open(BlockPos pos) {
        Minecraft.getInstance().setScreen(new WarningBeaconScreen(pos));
    }

    private void applyPreset(int idx) {
        this.presetIndex = idx;
        switch (idx) {
            // 现实工业警报
            case 0 -> { colorIndex = 0; spinSpeed = 18.0F; strobe = true; soundMode = 3; }   // 紧急火警 (NFPA T3) -> 红 / NFPA T3
            case 1 -> { colorIndex = 1; spinSpeed = 12.0F; strobe = false; soundMode = 2; }  // 机械过载 -> 琥珀黄 / 设施双频
            case 2 -> { colorIndex = 2; spinSpeed = 16.0F; strobe = true; soundMode = 4; }   // 潜艇/舰船 -> 橙红 / Klaxon 号角
            case 3 -> { colorIndex = 4; spinSpeed = 20.0F; strobe = true; soundMode = 5; }   // 危化/毒气 -> 绿 / 危化颤音
            case 4 -> { colorIndex = 3; spinSpeed = 24.0F; strobe = true; soundMode = 6; }   // 高压电弧 -> 冰蓝 / 电弧蜂鸣
            // 科幻/游戏设施警报
            case 5 -> { colorIndex = 0; spinSpeed = 22.0F; strobe = true; soundMode = 7; }   // 收容失效 (SCP/黑山) -> 红 / 重型号角
            case 6 -> { colorIndex = 2; spinSpeed = 28.0F; strobe = true; soundMode = 8; }   // 反应堆核心熔毁 -> 橙红 / 急促扫频
            case 7 -> { colorIndex = 0; spinSpeed = 20.0F; strobe = true; soundMode = 9; }   // 舰桥红色警戒 -> 红 / 红色警戒扫频
            case 8 -> { colorIndex = 5; spinSpeed = 24.0F; strobe = true; soundMode = 10; }  // 安保入侵 -> 紫 / 安保双连雷达
            default -> { colorIndex = 3; spinSpeed = 6.0F; strobe = false; soundMode = 0; }  // 系统巡检 -> 冰蓝 / 静音
        }
    }

    @Override
    protected void init() {
        super.init();
        this.left = (this.width - PANEL_W) / 2;
        this.top = (this.height - PANEL_H) / 2;
        refreshPanelWidgets();
    }

    private void refreshPanelWidgets() {
        if (channelBox != null) channel = channelBox.getValue();
        this.clearWidgets();

        int x = left + 14;
        int w = PANEL_W - 28;
        int halfW = (w - 6) / 2;

        // 顶部预设分类标签（现实工业 / 科幻游戏）
        this.addRenderableWidget(Button.builder(
                Component.literal((presetTab == 0 ? "▶ " : "") + "现实工业警报 (5)"),
                btn -> {
                    presetTab = 0;
                    refreshPanelWidgets();
                }).bounds(x, top + 28, halfW, 16).build());
        this.addRenderableWidget(Button.builder(
                Component.literal((presetTab == 1 ? "▶ " : "") + "游戏设施警报 (5)"),
                btn -> {
                    presetTab = 1;
                    refreshPanelWidgets();
                }).bounds(x + halfW + 6, top + 28, halfW, 16).build());

        // 当前分类下 5 套预制警报（2 列 × 3 行）
        int startIdx = presetTab * 5;
        int endIdx = Math.min(WarningBeaconBlockEntity.PRESET_NAMES.length, startIdx + 5);
        for (int i = startIdx; i < endIdx; i++) {
            final int idx = i;
            int rel = i - startIdx;
            int col = rel % 2;
            int row = rel / 2;
            int bw = (rel == 4) ? w : halfW;
            int bx = (rel == 4) ? x : (x + col * (halfW + 6));
            String pfx = (presetIndex == i) ? "▶ " : "";
            this.addRenderableWidget(Button.builder(
                    Component.literal(pfx + WarningBeaconBlockEntity.PRESET_NAMES[i]),
                    btn -> {
                        applyPreset(idx);
                        refreshPanelWidgets();
                    }).bounds(bx, top + 48 + row * 19, bw, 17).build());
        }

        // 触发频道
        channelBox = new EditBox(this.font, x + 76, top + 112, w - 76, 16, Component.literal("频道"));
        channelBox.setMaxLength(48);
        channelBox.setValue(channel);
        this.addRenderableWidget(channelBox);

        // 颜色与频闪切换
        this.addRenderableWidget(Button.builder(
                Component.literal("灯光颜色: " + WarningBeaconBlockEntity.COLOR_NAMES[colorIndex]),
                btn -> {
                    colorIndex = (colorIndex + 1) % WarningBeaconBlockEntity.COLOR_PALETTE.length;
                    refreshPanelWidgets();
                }).bounds(x, top + 135, halfW, 18).build());

        this.addRenderableWidget(Button.builder(
                Component.literal(strobe ? "频闪效果: 开启" : "频闪效果: 常亮"),
                btn -> {
                    strobe = !strobe;
                    refreshPanelWidgets();
                }).bounds(x + halfW + 6, top + 135, halfW, 18).build());

        // 旋转速度
        this.addRenderableWidget(Button.builder(Component.literal("-"), btn -> {
            spinSpeed = Math.max(4.0F, spinSpeed - 2.0F);
            refreshPanelWidgets();
        }).bounds(x + 76, top + 159, 24, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("+"), btn -> {
            spinSpeed = Math.min(32.0F, spinSpeed + 2.0F);
            refreshPanelWidgets();
        }).bounds(x + w - 24, top + 159, 24, 18).build());

        // 伴随设施警报声选择 + 试听 / 停止
        int smIdx = Math.max(0, Math.min(CustomAudioManager.BEACON_SOUND_NAMES.length - 1, soundMode));
        this.addRenderableWidget(Button.builder(
                Component.literal("警报声: " + CustomAudioManager.BEACON_SOUND_NAMES[smIdx]),
                btn -> {
                    soundMode = (soundMode + 1) % CustomAudioManager.BEACON_SOUND_NAMES.length;
                    refreshPanelWidgets();
                }).bounds(x, top + 184, w - 98, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("试听"),
                btn -> CustomAudioManager.previewBeacon(soundMode, soundVolume))
                .bounds(x + w - 94, top + 184, 44, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("停止"),
                btn -> CustomAudioManager.stopPreview())
                .bounds(x + w - 46, top + 184, 46, 18).build());

        // 测试常亮
        this.addRenderableWidget(Button.builder(
                Component.literal(forceOn ? "强制常亮测试: 开" : "强制常亮测试: 关（按频道/红石）"),
                btn -> {
                    forceOn = !forceOn;
                    refreshPanelWidgets();
                }).bounds(x, top + 209, w, 18).build());

        // 保存 / 取消
        this.addRenderableWidget(Button.builder(Component.literal("取消"), btn -> {
            CustomAudioManager.stopPreview();
            this.onClose();
        }).bounds(x, top + PANEL_H - 28, halfW, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("保存设置"), btn -> {
            CustomAudioManager.stopPreview();
            if (channelBox != null) channel = channelBox.getValue();
            ModMessages.sendToServer(new UpdateWarningBeaconPacket(
                    pos, channel, threshold, presetIndex, colorIndex, spinSpeed, strobe, forceOn, soundMode, soundVolume));
            this.onClose();
        }).bounds(x + halfW + 6, top + PANEL_H - 28, halfW, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g);
        int accent = WarningBeaconBlockEntity.COLOR_PALETTE[colorIndex];
        CreateLogisticsGuiHelper.drawLogisticsWindow(g, this.font, left, top, PANEL_W, PANEL_H,
                "旋转警报灯 · 设施警报配置", new ItemStack(ModBlocks.WARNING_BEACON.get()), false);
        CreateLogisticsGuiHelper.drawRecessedTray(g, left + 10, top + 23, PANEL_W - 20, 232);

        g.drawString(this.font, "触发频道:", left + 14, top + 116, 0xFFB0BCC8, false);
        g.drawString(this.font, "扫描转速:", left + 14, top + 164, 0xFFB0BCC8, false);

        int barX = left + 118;
        int barW = PANEL_W - 160;
        g.fill(barX, top + 161, barX + barW, top + 175, 0xFF0E1014);
        int fillW = (int) (barW * ((spinSpeed - 4.0F) / 28.0F));
        g.fill(barX, top + 161, barX + Math.max(4, fillW), top + 175, accent);
        g.drawCenteredString(this.font, Math.round(spinSpeed) + "°/t", barX + barW / 2, top + 164, 0xFFFFFFFF);

        int jukeboxPct = Math.round(CustomAudioManager.getGlobalJukeboxVolume() * 100);
        g.drawString(this.font, "全局音符盒音量: " + jukeboxPct + "%", left + 14, top + 234, 0xFF8D99AE, false);

        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        CustomAudioManager.stopPreview();
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
