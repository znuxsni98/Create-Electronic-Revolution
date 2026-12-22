package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.gui.widget.CreateLogisticsGuiHelper;
import com.minecart.create_electronic_revolution.init.block.ModBlocks;
import net.minecraft.world.item.ItemStack;
import com.minecart.create_electronic_revolution.gui.widget.CreateStyleButton;
import com.minecart.create_electronic_revolution.init.blockentity.frontend.MicrophoneBlockEntity;
import com.minecart.create_electronic_revolution.network.ModMessages;
import com.minecart.create_electronic_revolution.network.packet.UpdateMicrophonePacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 工业麦克风配置界面：设置消息输出频道、发送者频道、拾音范围与是否附带玩家 UUID。
 */
public class MicrophoneScreen extends Screen {

    private static final int PANEL_W = 248;
    private static final int PANEL_H = 178;

    private final MicrophoneBlockEntity mic;
    private int leftPos;
    private int topPos;

    private EditBox channelBox;
    private EditBox senderChannelBox;
    private EditBox rangeBox;
    private boolean includeUuid;

    public MicrophoneScreen(MicrophoneBlockEntity mic) {
        super(Component.translatable("block.create_electronic_revolution.microphone"));
        this.mic = mic;
        this.includeUuid = mic.isIncludeUuid();
    }

    public static void open(MicrophoneBlockEntity mic) {
        Minecraft.getInstance().setScreen(new MicrophoneScreen(mic));
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - PANEL_W) / 2;
        this.topPos = (this.height - PANEL_H) / 2;

        this.channelBox = new EditBox(this.font, leftPos + 82, topPos + 32, 152, 16, Component.literal("消息频道"));
        this.channelBox.setMaxLength(48);
        this.channelBox.setValue(mic.getChannelName());
        this.addRenderableWidget(this.channelBox);

        this.senderChannelBox = new EditBox(this.font, leftPos + 82, topPos + 58, 152, 16, Component.literal("发送者频道"));
        this.senderChannelBox.setMaxLength(48);
        this.senderChannelBox.setValue(mic.getSenderChannel());
        this.addRenderableWidget(this.senderChannelBox);

        this.rangeBox = new EditBox(this.font, leftPos + 82, topPos + 84, 70, 16, Component.literal("拾音范围"));
        this.rangeBox.setMaxLength(4);
        this.rangeBox.setValue(Integer.toString(mic.getRange()));
        this.addRenderableWidget(this.rangeBox);

        this.addRenderableWidget(new CreateStyleButton(leftPos + 14, topPos + 110, PANEL_W - 28, 18,
                Component.literal("附带发送者 UUID: " + (includeUuid ? "开启" : "关闭")), b -> {
            includeUuid = !includeUuid;
            b.setMessage(Component.literal("附带发送者 UUID: " + (includeUuid ? "开启" : "关闭")));
        }, CreateStyleButton.Style.WOOD));

        this.addRenderableWidget(new CreateStyleButton(leftPos + 14, topPos + PANEL_H - 28, 96, 18,
                Component.literal("取消"), b -> this.onClose(), CreateStyleButton.Style.WOOD));
        this.addRenderableWidget(new CreateStyleButton(leftPos + PANEL_W - 110, topPos + PANEL_H - 28, 96, 18,
                Component.literal("保存配置"), b -> {
            int r = mic.getRange();
            try {
                r = Integer.parseInt(rangeBox.getValue().trim());
            } catch (NumberFormatException ignored) {}
            ModMessages.sendToServer(new UpdateMicrophonePacket(
                    mic.getBlockPos(),
                    channelBox.getValue().trim(),
                    senderChannelBox.getValue().trim(),
                    r,
                    includeUuid
            ));
            this.onClose();
        }, CreateStyleButton.Style.BRASS));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(gui);
        CreateLogisticsGuiHelper.drawLogisticsWindow(gui, this.font, leftPos, topPos, PANEL_W, PANEL_H, "麦克风配置", new ItemStack(ModBlocks.MICROPHONE.get()), false);
        gui.drawCenteredString(this.font, "工业麦克风设置", leftPos + PANEL_W / 2, topPos + 10, 0xFFF2D272);
        gui.drawString(this.font, "消息频道:", leftPos + 14, topPos + 36, 0xFFE6DEC8, false);
        gui.drawString(this.font, "发送者频道:", leftPos + 14, topPos + 62, 0xFFE6DEC8, false);
        gui.drawString(this.font, "拾音半径:", leftPos + 14, topPos + 88, 0xFFE6DEC8, false);
        gui.drawString(this.font, "格 (4~128)", leftPos + 158, topPos + 88, 0xFFB0A690, false);
        super.render(gui, mouseX, mouseY, partialTick);
    }
}
