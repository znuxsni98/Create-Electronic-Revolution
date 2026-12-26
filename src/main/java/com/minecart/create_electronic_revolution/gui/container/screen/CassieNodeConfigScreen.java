package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.client.audio.CassieVoiceEngine;
import com.minecart.create_electronic_revolution.client.audio.CustomAudioManager;
import com.minecart.create_electronic_revolution.computer.graph.GraphNode;
import com.minecart.create_electronic_revolution.gui.widget.CreateLogisticsGuiHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * C.A.S.S.I.E. 设施语音合成器节点设置弹窗：
 * 支持编辑长播报台词、查看持久缓存状态、手动预生成音频（之后无需重复生成）以及即时试听广播。
 */
public class CassieNodeConfigScreen extends Screen {

    private static final int PANEL_W = 368;
    private static final int PANEL_H = 216;

    private final Screen parent;
    private final GraphNode node;
    private final Runnable onSave;

    private String scriptText;
    private EditBox scriptBox;
    private Button pregenBtn;
    private Button previewBtn;

    private volatile boolean generating = false;
    private volatile String statusMsg = "";
    private volatile int statusColor = 0xFF9FB0C2;

    private int left;
    private int top;

    public CassieNodeConfigScreen(Screen parent, GraphNode node, Runnable onSave) {
        super(Component.literal("C.A.S.S.I.E. 语音广播设置"));
        this.parent = parent;
        this.node = node;
        this.onSave = onSave;
        this.scriptText = (node.textParam == null || node.textParam.isBlank())
                ? "bell_start warning . stress overload detected bell_end"
                : node.textParam;
    }

    @Override
    protected void init() {
        super.init();
        this.left = (this.width - PANEL_W) / 2;
        this.top = (this.height - PANEL_H) / 2;

        int x = left + 14;
        int w = PANEL_W - 28;

        scriptBox = new EditBox(this.font, x, top + 44, w, 20, Component.literal("播报台词"));
        scriptBox.setMaxLength(512);
        scriptBox.setValue(scriptText);
        scriptBox.setResponder(val -> {
            this.scriptText = val;
            if (!generating) refreshCacheStatus();
        });
        this.addRenderableWidget(scriptBox);

        // 功能按钮行：手动预生成 / 试听广播 / 清空缓存
        int btnY = top + 96;
        pregenBtn = Button.builder(Component.literal("手动预生成"), btn -> startPregenerate(false))
                .bounds(x, btnY, 108, 20).build();
        this.addRenderableWidget(pregenBtn);

        previewBtn = Button.builder(Component.literal("试听广播"), btn -> startPregenerate(true))
                .bounds(x + 116, btnY, 108, 20).build();
        this.addRenderableWidget(previewBtn);

        this.addRenderableWidget(Button.builder(Component.literal("清空缓存"), btn -> {
            CassieVoiceEngine.clearCache();
            statusMsg = "已清空全部语音缓存";
            statusColor = 0xFFE6B566;
        }).bounds(x + 232, btnY, 108, 20).build());

        // 底部保存 / 取消
        int botY = top + PANEL_H - 30;
        this.addRenderableWidget(Button.builder(Component.literal("取消"),
                        btn -> Minecraft.getInstance().setScreen(parent))
                .bounds(left + PANEL_W - 154, botY, 66, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("保存节点"), btn -> {
            if (scriptBox != null) scriptText = scriptBox.getValue();
            node.textParam = scriptText == null ? "" : scriptText.trim();
            if (onSave != null) onSave.run();
            Minecraft.getInstance().setScreen(parent);
        }).bounds(left + PANEL_W - 82, botY, 68, 20).build());

        refreshCacheStatus();
    }

    private void refreshCacheStatus() {
        String s = scriptText == null ? "" : scriptText.trim();
        if (s.isEmpty()) {
            statusMsg = "请输入播报台词（为空时仅播放设施钟声）";
            statusColor = 0xFF9FB0C2;
            return;
        }
        if (CassieVoiceEngine.isCached(s)) {
            double sec = CassieVoiceEngine.getCachedDurationSeconds(s);
            statusMsg = String.format(Locale.ROOT, "● 已预生成持久化缓存 (%.1fs) · 触发即播不卡顿", sec);
            statusColor = 0xFF6EE7B7;
        } else {
            statusMsg = "○ 未预生成 · 可点「手动预生成」，长广播触发前也会自动预生成";
            statusColor = 0xFFF5C97B;
        }
    }

    private void startPregenerate(boolean playAfter) {
        if (generating) return;
        if (scriptBox != null) scriptText = scriptBox.getValue();
        String s = scriptText == null ? "" : scriptText.trim();
        if (s.isEmpty()) return;

        if (playAfter && CassieVoiceEngine.isCached(s)) {
            CustomAudioManager.playCassiePreview(s);
            refreshCacheStatus();
            return;
        }

        generating = true;
        if (pregenBtn != null) pregenBtn.active = false;
        if (previewBtn != null) previewBtn.active = false;
        statusMsg = "◌ 正在后台预生成设施广播音频，请稍候...";
        statusColor = 0xFF7DD3FC;

        CassieVoiceEngine.pregenerateAsync(s, pcm -> {
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                generating = false;
                if (pregenBtn != null) pregenBtn.active = true;
                if (previewBtn != null) previewBtn.active = true;
                refreshCacheStatus();
                if (playAfter && pcm != null && pcm.length > 0) {
                    CustomAudioManager.playCassiePreview(s);
                }
            });
        }, () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                generating = false;
                if (pregenBtn != null) pregenBtn.active = true;
                if (previewBtn != null) previewBtn.active = true;
                statusMsg = "× 预生成失败，请检查脚本内容";
                statusColor = 0xFFF87171;
            });
        });
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g);
        CreateLogisticsGuiHelper.drawLogisticsWindow(g, this.font, left, top, PANEL_W, PANEL_H,
                "C.A.S.S.I.E. 设施语音合成器 · 预生成与试听", null, true);
        CreateLogisticsGuiHelper.drawRecessedTray(g, left + 10, top + 26, PANEL_W - 20, PANEL_H - 60);

        g.drawString(this.font, "播报台词（支持中/英文、{val} 数值占位符与广播标签）:", left + 14, top + 31, 0xFFC5D0DC, false);
        g.drawString(this.font, statusMsg, left + 14, top + 73, statusColor, false);

        g.drawString(this.font, "常用标签: bell_start / bell_end / pitch_0.82 / jam_35 / stutter_2", left + 14, top + 128, 0xFF94A3B8, false);
        g.drawString(this.font, "空间混响: reverb_0.45 / echo_0.25 / . .. ... (停顿) / sub_0 (关字幕)", left + 14, top + 142, 0xFF94A3B8, false);
        g.drawString(this.font, "提示: 预生成后保存在本地 cassie_cache，重启游戏也无需重新生成", left + 14, top + 158, 0xFF7D93A8, false);

        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
