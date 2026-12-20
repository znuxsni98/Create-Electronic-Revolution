package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.computer.graph.GraphNode;
import com.minecart.create_electronic_revolution.gui.widget.CreateLogisticsGuiHelper;
import com.minecart.create_electronic_revolution.computer.graph.SimpleChannelBus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 计算机【音响广播】节点配置弹窗：
 * 可设置目标音响频道，以及是否分别在 聊天框 / 主标题 / 副标题 / 顶部横幅 显示与具体内容（支持 {val} 数值占位符）。
 */
public class SpeakerNodeConfigScreen extends Screen {

    private static final int PANEL_W = 344;
    private static final int PANEL_H = 238;

    private final Screen parent;
    private final GraphNode node;
    private final Runnable onSave;

    private String channel;
    private int flags;
    private String chatText;
    private String titleText;
    private String subtitleText;
    private String topBarText;

    private EditBox channelBox;
    private EditBox chatBox;
    private EditBox titleBox;
    private EditBox subtitleBox;
    private EditBox topBarBox;

    private int left;
    private int top;

    public SpeakerNodeConfigScreen(Screen parent, GraphNode node, Runnable onSave) {
        super(Component.literal("音响广播节点设置"));
        this.parent = parent;
        this.node = node;
        this.onSave = onSave;
        this.channel = node.textParam == null ? "alarm" : node.textParam;
        this.flags = node.speakerFlags;
        this.chatText = node.speakerChat == null ? "" : node.speakerChat;
        this.titleText = node.speakerTitle == null ? "" : node.speakerTitle;
        this.subtitleText = node.speakerSubtitle == null ? "" : node.speakerSubtitle;
        this.topBarText = node.speakerTopBar == null ? "" : node.speakerTopBar;
    }

    @Override
    protected void init() {
        super.init();
        this.left = (this.width - PANEL_W) / 2;
        this.top = (this.height - PANEL_H) / 2;
        refreshPanelWidgets();
    }

    private void syncFromBoxes() {
        if (channelBox != null) channel = channelBox.getValue();
        if (chatBox != null) chatText = chatBox.getValue();
        if (titleBox != null) titleText = titleBox.getValue();
        if (subtitleBox != null) subtitleText = subtitleBox.getValue();
        if (topBarBox != null) topBarText = topBarBox.getValue();
    }

    private void refreshPanelWidgets() {
        syncFromBoxes();
        this.clearWidgets();

        int x = left + 14;
        int y = top + 30;
        int boxX = left + 106;
        int boxW = PANEL_W - 120;

        channelBox = new EditBox(this.font, boxX, y, boxW, 18, Component.literal("频道"));
        channelBox.setMaxLength(48);
        channelBox.setValue(channel);
        this.addRenderableWidget(channelBox);

        // 4 个显示通道开关 + 对应内容输入框
        y += 28;
        addToggleRow(x, boxX, y, boxW, SimpleChannelBus.FLAG_CHAT, "聊天框", chatText, b -> chatBox = b);
        y += 30;
        addToggleRow(x, boxX, y, boxW, SimpleChannelBus.FLAG_TITLE, "主标题", titleText, b -> titleBox = b);
        y += 30;
        addToggleRow(x, boxX, y, boxW, SimpleChannelBus.FLAG_SUBTITLE, "副标题", subtitleText, b -> subtitleBox = b);
        y += 30;
        addToggleRow(x, boxX, y, boxW, SimpleChannelBus.FLAG_TOP_BAR, "顶部栏", topBarText, b -> topBarBox = b);

        // 底部保存 / 取消
        int botY = top + PANEL_H - 30;
        this.addRenderableWidget(Button.builder(Component.literal("取消"), btn -> Minecraft.getInstance().setScreen(parent))
                .bounds(left + PANEL_W - 154, botY, 66, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("保存节点"), btn -> {
            syncFromBoxes();
            node.textParam = channel == null ? "" : channel.trim();
            node.speakerFlags = flags;
            node.speakerChat = chatText == null ? "" : chatText;
            node.speakerTitle = titleText == null ? "" : titleText;
            node.speakerSubtitle = subtitleText == null ? "" : subtitleText;
            node.speakerTopBar = topBarText == null ? "" : topBarText;
            if (onSave != null) {
                onSave.run();
            }
            Minecraft.getInstance().setScreen(parent);
        }).bounds(left + PANEL_W - 82, botY, 68, 20).build());
    }

    private void addToggleRow(int x, int boxX, int y, int boxW, int bit, String label,
                              String val, java.util.function.Consumer<EditBox> setter) {
        boolean on = (flags & bit) != 0;
        this.addRenderableWidget(Button.builder(
                Component.literal((on ? "[✓] " : "[ ] ") + label),
                btn -> {
                    flags ^= bit;
                    refreshPanelWidgets();
                }).bounds(x, y, 86, 18).build());

        EditBox box = new EditBox(this.font, boxX, y, boxW, 18, Component.literal(label));
        box.setMaxLength(120);
        box.setValue(val);
        box.setEditable(on);
        this.addRenderableWidget(box);
        setter.accept(box);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g);
        CreateLogisticsGuiHelper.drawLogisticsWindow(g, this.font, left, top, PANEL_W, PANEL_H,
                "音响广播节点 · 显示位置与播报内容", null, true);
        CreateLogisticsGuiHelper.drawRecessedTray(g, left + 10, top + 26, PANEL_W - 20, PANEL_H - 60);

        g.drawString(this.font, "目标音响频道:", left + 14, top + 35, 0xFFC5D0DC, false);
        g.drawString(this.font, "提示: 勾选位置后填写播报文本，可用 {val} 插入当前输入值", left + 14, top + PANEL_H - 48, 0xFF8C9AA8, false);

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
