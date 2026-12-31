package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.client.audio.CustomAudioManager;
import com.minecart.create_electronic_revolution.gui.widget.CreateLogisticsGuiHelper;
import com.minecart.create_electronic_revolution.init.block.ModBlocks;
import net.minecraft.world.item.ItemStack;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.SpeakerBlockEntity;
import com.minecart.create_electronic_revolution.network.ModMessages;
import com.minecart.create_electronic_revolution.network.packet.UpdateSpeakerPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.List;

/**
 * 工业音响配置界面：
 * 左侧为内置音频与玩家导入的 .wav 列表（支持一键打开音频目录与刷新），
 * 右侧为触发频道、阈值、音量、传播范围（动态显示功耗与储电）、循环模式及试听控制。
 */
public class SpeakerScreen extends Screen {

    private static final int PANEL_W = 376;
    private static final int PANEL_H = 264;
    private static final int VISIBLE_TRACKS = 8;

    private final BlockPos pos;
    private List<String> trackIds = new ArrayList<>();
    private int scrollOffset = 0;

    private String selectedTrack = "builtin:chime";
    private String channel = "alarm";
    private float volume = 0.85F;
    private boolean loop = false;
    private double threshold = 0.5;
    private int range = 32;

    private EditBox channelBox;
    private EditBox thresholdBox;

    private int left;
    private int top;

    public SpeakerScreen(BlockPos pos) {
        super(Component.literal("工业音响配置"));
        this.pos = pos;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            BlockEntity be = mc.level.getBlockEntity(pos);
            if (be instanceof SpeakerBlockEntity speaker) {
                this.channel = speaker.getChannel();
                this.selectedTrack = speaker.getTrackId();
                this.volume = speaker.getVolume();
                this.loop = speaker.isLoop();
                this.threshold = speaker.getThreshold();
                this.range = speaker.getRange();
            }
        }
        reloadTracks();
    }

    public static void open(BlockPos pos) {
        Minecraft.getInstance().setScreen(new SpeakerScreen(pos));
    }

    private void reloadTracks() {
        this.trackIds = CustomAudioManager.listAvailableTrackIds();
        if (scrollOffset > Math.max(0, trackIds.size() - VISIBLE_TRACKS)) {
            scrollOffset = Math.max(0, trackIds.size() - VISIBLE_TRACKS);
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
        this.clearWidgets();

        int listX = left + 12;

        // 音频列表翻页与目录导入按钮
        this.addRenderableWidget(Button.builder(Component.literal("打开音频目录"), btn -> CustomAudioManager.openAudioFolder())
                .bounds(listX, top + PANEL_H - 52, 84, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("刷新导入"), btn -> {
            reloadTracks();
            refreshPanelWidgets();
        }).bounds(listX + 88, top + PANEL_H - 52, 76, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("▲"), btn -> {
            if (scrollOffset > 0) {
                scrollOffset--;
                refreshPanelWidgets();
            }
        }).bounds(listX, top + PANEL_H - 30, 80, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("▼"), btn -> {
            if (scrollOffset < Math.max(0, trackIds.size() - VISIBLE_TRACKS)) {
                scrollOffset++;
                refreshPanelWidgets();
            }
        }).bounds(listX + 84, top + PANEL_H - 30, 80, 18).build());

        // 右侧参数区
        int rx = left + 188;
        int ry = top + 32;
        int rw = 176;

        channelBox = new EditBox(this.font, rx, ry + 11, rw, 16, Component.literal("频道"));
        channelBox.setMaxLength(48);
        channelBox.setValue(channel);
        channelBox.setResponder(s -> channel = s);
        this.addRenderableWidget(channelBox);

        thresholdBox = new EditBox(this.font, rx, ry + 43, 72, 16, Component.literal("阈值"));
        thresholdBox.setMaxLength(12);
        thresholdBox.setValue(String.valueOf(threshold));
        thresholdBox.setResponder(s -> {
            try {
                threshold = Double.parseDouble(s.trim());
            } catch (NumberFormatException ignored) {
            }
        });
        this.addRenderableWidget(thresholdBox);

        // 循环模式切换
        this.addRenderableWidget(Button.builder(
                Component.literal(loop ? "模式: 循环播放" : "模式: 单次触发"),
                btn -> {
                    loop = !loop;
                    refreshPanelWidgets();
                }).bounds(rx + 78, ry + 42, rw - 78, 18).build());

        // 音量调节
        this.addRenderableWidget(Button.builder(Component.literal("-"), btn -> {
            volume = Math.max(0.1F, Math.round((volume - 0.1F) * 10F) / 10F);
            refreshPanelWidgets();
        }).bounds(rx, ry + 75, 24, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("+"), btn -> {
            volume = Math.min(1.5F, Math.round((volume + 0.1F) * 10F) / 10F);
            refreshPanelWidgets();
        }).bounds(rx + rw - 24, ry + 75, 24, 18).build());

        // 传播范围调节（8 ~ 128 格，步长 8）
        this.addRenderableWidget(Button.builder(Component.literal("-"), btn -> {
            range = Math.max(SpeakerBlockEntity.MIN_RANGE, range - 8);
            refreshPanelWidgets();
        }).bounds(rx, ry + 109, 24, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("+"), btn -> {
            range = Math.min(SpeakerBlockEntity.MAX_RANGE, range + 8);
            refreshPanelWidgets();
        }).bounds(rx + rw - 24, ry + 109, 24, 18).build());

        // 试听与停止
        this.addRenderableWidget(Button.builder(Component.literal("本地试听"),
                btn -> CustomAudioManager.previewTrack(selectedTrack, volume))
                .bounds(rx, ry + 146, 85, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("停止试听"),
                btn -> CustomAudioManager.stopPreview())
                .bounds(rx + 91, ry + 146, 85, 18).build());

        // 广播测试与保存
        this.addRenderableWidget(Button.builder(Component.literal("保存并测试广播"), btn -> {
            CustomAudioManager.stopPreview();
            ModMessages.sendToServer(new UpdateSpeakerPacket(pos, channel, selectedTrack, volume, loop, threshold, range, true));
        }).bounds(rx, top + PANEL_H - 52, rw, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("保存并关闭"), btn -> {
            CustomAudioManager.stopPreview();
            ModMessages.sendToServer(new UpdateSpeakerPacket(pos, channel, selectedTrack, volume, loop, threshold, range, false));
            this.onClose();
        }).bounds(rx, top + PANEL_H - 30, rw, 18).build());
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int listX = left + 12;
        int listY = top + 30;
        int listW = 164;
        int rowH = 20;
        if (mouseX >= listX && mouseX <= listX + listW && mouseY >= listY && mouseY < listY + VISIBLE_TRACKS * rowH) {
            int idx = scrollOffset + (int) ((mouseY - listY) / rowH);
            if (idx >= 0 && idx < trackIds.size()) {
                selectedTrack = trackIds.get(idx);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g);

        CreateLogisticsGuiHelper.drawLogisticsWindow(g, this.font, left, top, PANEL_W, PANEL_H,
                "工业音响 · 音频导入与范围广播", new ItemStack(ModBlocks.SPEAKER.get()), false);

        // 左侧音频列表凹陷木槽
        int listX = left + 12;
        int listY = top + 30;
        int listW = 164;
        int rowH = 20;
        CreateLogisticsGuiHelper.drawRecessedTray(g, listX - 2, listY - 2, listW + 4, VISIBLE_TRACKS * rowH + 4);
        CreateLogisticsGuiHelper.drawRecessedTray(g, left + 183, top + 28, 185, 178);
        for (int i = 0; i < VISIBLE_TRACKS; i++) {
            int idx = scrollOffset + i;
            if (idx >= trackIds.size()) break;
            String id = trackIds.get(idx);
            int y = listY + i * rowH;
            boolean sel = id.equals(selectedTrack);
            boolean hov = mouseX >= listX && mouseX <= listX + listW && mouseY >= y && mouseY < y + rowH;
            int bg = sel ? 0xFF2D4C6E : (hov ? 0xFF202833 : 0xFF14181F);
            g.fill(listX, y, listX + listW, y + rowH - 1, bg);
            if (sel) {
                g.fill(listX, y, listX + 3, y + rowH - 1, 0xFFF2C14E);
            }
            String label = CustomAudioManager.getTrackDisplayName(id);
            if (this.font.width(label) > listW - 10) {
                label = this.font.plainSubstrByWidth(label, listW - 16) + "..";
            }
            g.drawString(this.font, label, listX + 6, y + 6, sel ? 0xFFFFFFFF : 0xFFC5D0DC, false);
        }

        // 右侧参数标签
        int rx = left + 188;
        int ry = top + 32;
        int rw = 176;
        g.drawString(this.font, "触发频道 (留空则仅红石触发):", rx, ry, 0xFFAAB8C5, false);
        g.drawString(this.font, "触发阈值 (>=):", rx, ry + 32, 0xFFAAB8C5, false);
        g.drawString(this.font, "输出音量:", rx, ry + 64, 0xFFAAB8C5, false);

        // 音量条
        int barX = rx + 28;
        int barW = rw - 56;
        g.fill(barX, ry + 77, barX + barW, ry + 91, 0xFF0E1217);
        int fillW = (int) (barW * Math.min(1.0F, volume / 1.5F));
        g.fill(barX, ry + 77, barX + fillW, ry + 91, 0xFF47B881);
        g.drawCenteredString(this.font, Math.round(volume * 100) + "%", barX + barW / 2, ry + 80, 0xFFFFFFFF);

        // 传播范围与耗电
        int cost = SpeakerBlockEntity.computePowerCostPerTick(range);
        g.drawString(this.font, "传播范围 (工作功耗 " + cost + " FE/t):", rx, ry + 98, 0xFFFFD166, false);
        g.fill(barX, ry + 111, barX + barW, ry + 125, 0xFF0E1217);
        int rFill = (int) (barW * ((float) (range - SpeakerBlockEntity.MIN_RANGE)
                / (SpeakerBlockEntity.MAX_RANGE - SpeakerBlockEntity.MIN_RANGE)));
        g.fill(barX, ry + 111, barX + Math.max(4, rFill), ry + 125, 0xFFE5A93C);
        g.drawCenteredString(this.font, range + " 格", barX + barW / 2, ry + 114, 0xFFFFFFFF);

        // 实时储电状态
        int stored = 0;
        boolean lowPwr = false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getBlockEntity(pos) instanceof SpeakerBlockEntity speaker) {
            stored = speaker.getEnergyStored();
            lowPwr = speaker.isLowPower();
        }
        String pwrStr = "储电: " + stored + " / " + SpeakerBlockEntity.ENERGY_CAPACITY + " FE"
                + (lowPwr ? " [缺电]" : "");
        g.drawString(this.font, pwrStr, rx, ry + 132, lowPwr ? 0xFFFF6B6B : 0xFF8BE9FD, false);

        g.drawString(this.font, Component.translatable("gui.create_electronic_revolution.speaker.audio_hint"), rx, ry + 169, 0xFF7D8B99, false);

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
