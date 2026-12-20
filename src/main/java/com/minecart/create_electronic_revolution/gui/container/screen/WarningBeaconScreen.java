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
 * 旋转警报灯配置界面：一键套用 4 种预制设施警报，支持设施警报声选择与试听、频道、颜色、转速、频闪与测试常亮。
 */
public class WarningBeaconScreen extends Screen {

    private static final int PANEL_W = 324;
    private static final int PANEL_H = 264;

    private final BlockPos pos;
    private String channel = "alarm";
    private double threshold = 0.5;
    private int presetIndex = 0;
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
        super(Component.literal("旋转警报灯 · 预制设施警报"));
        this.pos = pos;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            BlockEntity be = mc.level.getBlockEntity(pos);
            if (be instanceof WarningBeaconBlockEntity beacon) {
                this.channel = beacon.getChannel();
                this.threshold = beacon.getThreshold();
                this.presetIndex = beacon.getPresetIndex();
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
            case 0 -> { colorIndex = 0; spinSpeed = 18.0F; strobe = true; soundMode = 1; }   // 紧急火警 -> 设施脉冲
            case 1 -> { colorIndex = 1; spinSpeed = 11.0F; strobe = false; soundMode = 2; }  // 机械过载 -> 设施双频
            case 2 -> { colorIndex = 2; spinSpeed = 24.0F; strobe = true; soundMode = 2; }   // 反应堆辐射 -> 设施双频
            default -> { colorIndex = 3; spinSpeed = 6.0F; strobe = false; soundMode = 0; }  // 系统巡检 -> 静音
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

        // 4 个预制设施警报一键按钮（2×2 排列）
        for (int i = 0; i < WarningBeaconBlockEntity.PRESET_NAMES.length; i++) {
            final int idx = i;
            int col = i % 2;
            int row = i / 2;
            String pfx = (presetIndex == i) ? "▶ " : "";
            this.addRenderableWidget(Button.builder(
                    Component.literal(pfx + WarningBeaconBlockEntity.PRESET_NAMES[i]),
                    btn -> {
                        applyPreset(idx);
                        refreshPanelWidgets();
                    }).bounds(x + col * (halfW + 6), top + 36 + row * 22, halfW, 18).build());
        }

        // 触发频道
        channelBox = new EditBox(this.font, x + 76, top + 88, w - 76, 16, Component.literal("频道"));
        channelBox.setMaxLength(48);
        channelBox.setValue(channel);
        this.addRenderableWidget(channelBox);

        // 颜色与频闪切换
        this.addRenderableWidget(Button.builder(
                Component.literal("灯光颜色: " + WarningBeaconBlockEntity.COLOR_NAMES[colorIndex]),
                btn -> {
                    colorIndex = (colorIndex + 1) % WarningBeaconBlockEntity.COLOR_PALETTE.length;
                    refreshPanelWidgets();
                }).bounds(x, top + 112, halfW, 18).build());

        this.addRenderableWidget(Button.builder(
                Component.literal(strobe ? "频闪效果: 开启" : "频闪效果: 常亮"),
                btn -> {
                    strobe = !strobe;
                    refreshPanelWidgets();
                }).bounds(x + halfW + 6, top + 112, halfW, 18).build());

        // 旋转速度
        this.addRenderableWidget(Button.builder(Component.literal("-"), btn -> {
            spinSpeed = Math.max(4.0F, spinSpeed - 2.0F);
            refreshPanelWidgets();
        }).bounds(x + 76, top + 136, 24, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("+"), btn -> {
            spinSpeed = Math.min(32.0F, spinSpeed + 2.0F);
            refreshPanelWidgets();
        }).bounds(x + w - 24, top + 136, 24, 18).build());

        // 伴随设施警报声选择 + 试听
        int smIdx = Math.max(0, Math.min(CustomAudioManager.BEACON_SOUND_NAMES.length - 1, soundMode));
        this.addRenderableWidget(Button.builder(
                Component.literal("警报声: " + CustomAudioManager.BEACON_SOUND_NAMES[smIdx]),
                btn -> {
                    soundMode = (soundMode + 1) % CustomAudioManager.BEACON_SOUND_NAMES.length;
                    refreshPanelWidgets();
                }).bounds(x, top + 162, w - 98, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("试听"),
                btn -> CustomAudioManager.previewBeacon(soundMode, soundVolume))
                .bounds(x + w - 94, top + 162, 44, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("停止"),
                btn -> CustomAudioManager.stopPreview())
                .bounds(x + w - 46, top + 162, 46, 18).build());

        // 测试常亮
        this.addRenderableWidget(Button.builder(
                Component.literal(forceOn ? "强制常亮测试: 开" : "强制常亮测试: 关（按频道/红石）"),
                btn -> {
                    forceOn = !forceOn;
                    refreshPanelWidgets();
                }).bounds(x, top + 188, w, 18).build());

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
                "旋转警报灯 · 预制设施警报配置", new ItemStack(ModBlocks.WARNING_BEACON.get()), false);
        CreateLogisticsGuiHelper.drawRecessedTray(g, left + 10, top + 24, PANEL_W - 20, 202);

        g.drawString(this.font, "预制设施警报模式:", left + 14, top + 25, 0xFFB0BCC8, false);
        g.drawString(this.font, "触发频道:", left + 14, top + 92, 0xFFB0BCC8, false);
        g.drawString(this.font, "扫描转速:", left + 14, top + 141, 0xFFB0BCC8, false);

        int barX = left + 118;
        int barW = PANEL_W - 160;
        g.fill(barX, top + 138, barX + barW, top + 152, 0xFF0E1014);
        int fillW = (int) (barW * ((spinSpeed - 4.0F) / 28.0F));
        g.fill(barX, top + 138, barX + Math.max(4, fillW), top + 152, accent);
        g.drawCenteredString(this.font, Math.round(spinSpeed) + "°/t", barX + barW / 2, top + 141, 0xFFFFFFFF);

        int jukeboxPct = Math.round(CustomAudioManager.getGlobalJukeboxVolume() * 100);
        g.drawString(this.font, "全局音符盒音量: " + jukeboxPct + "%", left + 14, top + 211, 0xFF8D99AE, false);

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
