package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.client.audio.CustomAudioManager;
import com.minecart.create_electronic_revolution.gui.widget.CreateLogisticsGuiHelper;
import com.minecart.create_electronic_revolution.init.block.ModBlocks;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.AirRaidSirenBlockEntity;
import com.minecart.create_electronic_revolution.network.ModMessages;
import com.minecart.create_electronic_revolution.network.packet.UpdateAirRaidSirenPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 旋转防空警报器配置界面：
 * 显示后方传动轴通入的机械转速（需 >= 128 RPM），可选择 3 种防空警报声、调节音量、静音及本地试听。
 */
public class AirRaidSirenScreen extends Screen {

    private static final int PANEL_W = 326;
    private static final int PANEL_H = 186;

    private final BlockPos pos;
    private int sirenMode = 0;
    private float volume = 0.90F;
    private boolean muted = false;

    private int left;
    private int top;

    public AirRaidSirenScreen(BlockPos pos) {
        super(Component.literal("旋转防空警报器"));
        this.pos = pos;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            BlockEntity be = mc.level.getBlockEntity(pos);
            if (be instanceof AirRaidSirenBlockEntity siren) {
                this.sirenMode = Math.max(0, Math.min(CustomAudioManager.SIREN_MODE_NAMES.length - 1, siren.getSirenMode()));
                this.volume = siren.getVolume();
                this.muted = siren.isMuted();
            }
        }
    }

    public static void open(BlockPos pos) {
        Minecraft.getInstance().setScreen(new AirRaidSirenScreen(pos));
    }

    @Override
    protected void init() {
        super.init();
        this.left = (this.width - PANEL_W) / 2;
        this.top = (this.height - PANEL_H) / 2;
        refreshPanelWidgets();
    }

    private void refreshPanelWidgets() {
        this.clearWidgets();

        int bx = left + 14;
        int by = top + 50;
        for (int i = 0; i < CustomAudioManager.SIREN_MODE_NAMES.length; i++) {
            final int modeIdx = i;
            String prefix = (sirenMode == i) ? "▶ " : "  ";
            this.addRenderableWidget(Button.builder(
                    Component.literal(prefix + CustomAudioManager.SIREN_MODE_NAMES[i]),
                    btn -> {
                        sirenMode = modeIdx;
                        refreshPanelWidgets();
                    }).bounds(bx, by + i * 22, 114, 19).build());
        }

        // 音量调节
        int vy = top + 122;
        this.addRenderableWidget(Button.builder(Component.literal("-"), btn -> {
            volume = Math.max(0.1F, Math.round((volume - 0.1F) * 10F) / 10F);
            refreshPanelWidgets();
        }).bounds(bx + 44, vy, 22, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("+"), btn -> {
            volume = Math.min(1.5F, Math.round((volume + 0.1F) * 10F) / 10F);
            refreshPanelWidgets();
        }).bounds(bx + 156, vy, 22, 18).build());

        // 静音切换
        this.addRenderableWidget(Button.builder(
                Component.literal(muted ? "状态: 已静音" : "状态: 允许鸣响"),
                btn -> {
                    muted = !muted;
                    refreshPanelWidgets();
                }).bounds(bx + 186, vy, 112, 18).build());

        // 底部按钮行
        int botY = top + PANEL_H - 28;
        this.addRenderableWidget(Button.builder(Component.literal("试听当前警报"),
                btn -> CustomAudioManager.previewSiren(sirenMode, volume))
                .bounds(bx, botY, 98, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("停止试听"),
                btn -> CustomAudioManager.stopPreview())
                .bounds(bx + 102, botY, 74, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("保存设置"), btn -> {
            CustomAudioManager.stopPreview();
            ModMessages.sendToServer(new UpdateAirRaidSirenPacket(pos, sirenMode, volume, muted));
            this.onClose();
        }).bounds(bx + 182, botY, 116, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g);

        CreateLogisticsGuiHelper.drawLogisticsWindow(g, this.font, left, top, PANEL_W, PANEL_H,
                "旋转防空警报器 · 警报声控制", new ItemStack(ModBlocks.AIR_RAID_SIREN.get()), false);

        String statusText = "等待后方传动轴通入应力 (>= 128 RPM)";
        int statusColor = 0xFF9EA7B3;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getBlockEntity(pos) instanceof AirRaidSirenBlockEntity siren) {
            float rpm = Math.abs(siren.getSpeed());
            if (siren.isOverStressed()) {
                statusText = "当前状态: 应力过载（无法旋转）";
                statusColor = 0xFFFF5555;
            } else if (rpm >= AirRaidSirenBlockEntity.MIN_ACTIVE_RPM) {
                statusText = String.format("当前转速: %.0f RPM · %s", rpm, muted ? "已静音" : "警报鸣响中！");
                statusColor = muted ? 0xFFFFD166 : 0xFF55FF88;
            } else {
                statusText = String.format("当前转速: %.0f RPM（需后方通入 >= 128 RPM）", rpm);
            }
        }
        CreateLogisticsGuiHelper.drawShippingTag(g, left + 10, top + 25, PANEL_W - 20);
        int tagTextCol = statusColor == 0xFFFF5555 ? 0xFFB02222 : (statusColor == 0xFF55FF88 ? 0xFF1D6E36 : 0xFF4A3728);
        g.drawString(this.font, statusText, left + 36, top + 32, tagTextCol, false);

        int dx = left + 132;
        int dy = top + 50;
        for (int i = 0; i < CustomAudioManager.SIREN_MODE_DESCS.length; i++) {
            int y = dy + i * 22;
            boolean sel = (sirenMode == i);
            g.fill(dx, y, left + PANEL_W - 14, y + 19, sel ? 0xFF2D2224 : 0xFF13151A);
            if (sel) {
                g.renderOutline(dx, y, left + PANEL_W - 14 - dx, 19, 0xFFD9534F);
            }
            g.drawString(this.font, CustomAudioManager.SIREN_MODE_DESCS[i], dx + 6, y + 6,
                    sel ? 0xFFFFE5B4 : 0xFF95A0AC, false);
        }

        int vy = top + 122;
        g.drawString(this.font, "音量:", left + 14, vy + 5, 0xFFC5CFD9, false);
        int barX = left + 84;
        int barW = 82;
        g.fill(barX, vy + 2, barX + barW, vy + 16, 0xFF0E1014);
        int fillW = (int) (barW * Math.min(1.0F, volume / 1.5F));
        g.fill(barX, vy + 2, barX + fillW, vy + 16, 0xFFE06C75);
        g.drawCenteredString(this.font, Math.round(volume * 100) + "%", barX + barW / 2, vy + 5, 0xFFFFFFFF);

        int jukeboxPct = Math.round(CustomAudioManager.getGlobalJukeboxVolume() * 100);
        g.drawString(this.font, "全局音符盒音量: " + jukeboxPct + "%", left + 14, top + 143, 0xFF8D99AE, false);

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
