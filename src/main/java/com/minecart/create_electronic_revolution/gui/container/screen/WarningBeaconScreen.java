package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.gui.widget.CreateLogisticsGuiHelper;
import com.minecart.create_electronic_revolution.init.block.ModBlocks;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.WarningBeaconBlockEntity;
import net.minecraft.world.item.ItemStack;
import com.minecart.create_electronic_revolution.network.ModMessages;
import com.minecart.create_electronic_revolution.network.packet.UpdateWarningBeaconPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 旋转警报灯配置界面：一键套用 4 种预制设施警报，也支持自定义频道、颜色、转速、频闪与测试常亮。
 */
public class WarningBeaconScreen extends Screen {

    private static final int PANEL_W = 316;
    private static final int PANEL_H = 236;

    private final BlockPos pos;
    private String channel = "alarm";
    private double threshold = 0.5;
    private int presetIndex = 0;
    private int colorIndex = 0;
    private float spinSpeed = 16.0F;
    private boolean strobe = true;
    private boolean forceOn = false;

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
            }
        }
    }

    public static void open(BlockPos pos) {
        Minecraft.getInstance().setScreen(new WarningBeaconScreen(pos));
    }

    private void applyPreset(int idx) {
        this.presetIndex = idx;
        switch (idx) {
            case 0 -> { colorIndex = 0; spinSpeed = 18.0F; strobe = true; }   // 紧急火警
            case 1 -> { colorIndex = 1; spinSpeed = 11.0F; strobe = false; }  // 机械过载
            case 2 -> { colorIndex = 2; spinSpeed = 24.0F; strobe = true; }   // 反应堆辐射
            default -> { colorIndex = 3; spinSpeed = 6.0F; strobe = false; }  // 系统巡检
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

        // 4 个预制设施警报一键按钮（2×2 排列）
        int halfW = (w - 6) / 2;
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
        channelBox = new EditBox(this.font, x + 76, top + 90, w - 76, 16, Component.literal("频道"));
        channelBox.setMaxLength(48);
        channelBox.setValue(channel);
        this.addRenderableWidget(channelBox);

        // 颜色与频闪切换
        this.addRenderableWidget(Button.builder(
                Component.literal("灯光颜色: " + WarningBeaconBlockEntity.COLOR_NAMES[colorIndex]),
                btn -> {
                    colorIndex = (colorIndex + 1) % WarningBeaconBlockEntity.COLOR_PALETTE.length;
                    refreshPanelWidgets();
                }).bounds(x, top + 116, halfW, 18).build());

        this.addRenderableWidget(Button.builder(
                Component.literal(strobe ? "频闪效果: 开启" : "频闪效果: 常亮"),
                btn -> {
                    strobe = !strobe;
                    refreshPanelWidgets();
                }).bounds(x + halfW + 6, top + 116, halfW, 18).build());

        // 旋转速度
        this.addRenderableWidget(Button.builder(Component.literal("-"), btn -> {
            spinSpeed = Math.max(4.0F, spinSpeed - 2.0F);
            refreshPanelWidgets();
        }).bounds(x + 76, top + 142, 24, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("+"), btn -> {
            spinSpeed = Math.min(32.0F, spinSpeed + 2.0F);
            refreshPanelWidgets();
        }).bounds(x + w - 24, top + 142, 24, 18).build());

        // 测试常亮
        this.addRenderableWidget(Button.builder(
                Component.literal(forceOn ? "强制常亮测试: 开" : "强制常亮测试: 关（按频道/红石）"),
                btn -> {
                    forceOn = !forceOn;
                    refreshPanelWidgets();
                }).bounds(x, top + 170, w, 18).build());

        // 保存 / 取消
        this.addRenderableWidget(Button.builder(Component.literal("取消"), btn -> this.onClose())
                .bounds(x, top + PANEL_H - 28, halfW, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("保存设置"), btn -> {
            if (channelBox != null) channel = channelBox.getValue();
            ModMessages.sendToServer(new UpdateWarningBeaconPacket(
                    pos, channel, threshold, presetIndex, colorIndex, spinSpeed, strobe, forceOn));
            this.onClose();
        }).bounds(x + halfW + 6, top + PANEL_H - 28, halfW, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g);
        int accent = WarningBeaconBlockEntity.COLOR_PALETTE[colorIndex];
        CreateLogisticsGuiHelper.drawLogisticsWindow(g, this.font, left, top, PANEL_W, PANEL_H,
                "旋转警报灯 · 预制设施警报配置", new ItemStack(ModBlocks.WARNING_BEACON.get()), false);
        CreateLogisticsGuiHelper.drawRecessedTray(g, left + 10, top + 24, PANEL_W - 20, 178);

        g.drawString(this.font, "预制设施警报模式:", left + 14, top + 25, 0xFFB0BCC8, false);
        g.drawString(this.font, "触发频道:", left + 14, top + 94, 0xFFB0BCC8, false);
        g.drawString(this.font, "扫描转速:", left + 14, top + 147, 0xFFB0BCC8, false);

        int barX = left + 118;
        int barW = PANEL_W - 160;
        g.fill(barX, top + 144, barX + barW, top + 158, 0xFF0E1014);
        int fillW = (int) (barW * ((spinSpeed - 4.0F) / 28.0F));
        g.fill(barX, top + 144, barX + Math.max(4, fillW), top + 158, accent);
        g.drawCenteredString(this.font, Math.round(spinSpeed) + "°/t", barX + barW / 2, top + 147, 0xFFFFFFFF);

        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
