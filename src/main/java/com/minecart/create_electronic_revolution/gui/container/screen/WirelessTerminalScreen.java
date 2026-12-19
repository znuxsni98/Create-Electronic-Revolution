package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.gui.widget.CreateDisplayLinkGuiHelper;
import com.minecart.create_electronic_revolution.gui.widget.CreateStyleEditBox;
import com.minecart.create_electronic_revolution.init.block.ModBlocks;
import com.minecart.create_electronic_revolution.init.blockentity.wireless.WirelessTerminalBlockEntity;
import com.minecart.create_electronic_revolution.network.ModMessages;
import com.minecart.create_electronic_revolution.network.packet.UpdateWirelessTerminalPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/**
 * 无线网络终端配置界面（机械动力显示链接器风格）。
 */
public class WirelessTerminalScreen extends Screen {

    private static final int PANEL_W = 236;
    private static final int PANEL_H = 152;
    private static final int DIVIDER_Y = 78;

    private static final String[] PRESETS = {"基地.警报", "防线.开关", "产线.启停", "电力.调度", "link_1", "alpha"};

    private final WirelessTerminalBlockEntity terminal;
    private int presetIdx = 0;
    private int leftPos;
    private int topPos;

    private CreateStyleEditBox freqBox;
    private int presetBarX, presetBarY, presetBarW, presetBarH;
    private int topIconX, topIconY;
    private int botIconX, botIconY;

    public WirelessTerminalScreen(WirelessTerminalBlockEntity terminal) {
        super(Component.translatable("block.create_electronic_revolution.wireless_terminal"));
        this.terminal = terminal;
        String cur = terminal.getFrequency();
        for (int i = 0; i < PRESETS.length; i++) {
            if (PRESETS[i].equals(cur)) {
                presetIdx = i;
                break;
            }
        }
    }

    public static void open(WirelessTerminalBlockEntity terminal) {
        Minecraft.getInstance().setScreen(new WirelessTerminalScreen(terminal));
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - PANEL_W) / 2;
        this.topPos = (this.height - PANEL_H) / 2;

        int innerL = leftPos + CreateDisplayLinkGuiHelper.TRIM_W + 8;
        int innerR = leftPos + PANEL_W - CreateDisplayLinkGuiHelper.TRIM_W - 8;
        int barL = innerL + 29;
        int barW = innerR - barL;

        this.topIconX = innerL;
        this.topIconY = topPos + 31;

        this.freqBox = new CreateStyleEditBox(this.font, barL, topPos + 31, barW, 18, Component.literal("监听频段"))
                .withPlaceholder("输入监听频段名称");
        this.freqBox.setMaxLength(32);
        this.freqBox.setValue(terminal.getFrequency());
        this.addRenderableWidget(this.freqBox);

        this.presetBarX = barL;
        this.presetBarY = topPos + 53;
        this.presetBarW = barW;
        this.presetBarH = 18;

        this.botIconX = innerL;
        this.botIconY = topPos + DIVIDER_Y + 14;
    }

    private void saveAndClose() {
        String freq = freqBox.getValue().trim();
        if (freq.isEmpty()) {
            freq = PRESETS[0];
        }
        ModMessages.sendToServer(new UpdateWirelessTerminalPacket(terminal.getBlockPos(), freq, 0, "", ""));
        this.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (freqBox != null) freqBox.tick();
    }

    private boolean isIn(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (isIn(mouseX, mouseY, presetBarX, presetBarY, presetBarW, presetBarH)) {
            presetIdx = Math.floorMod(presetIdx + (delta > 0 ? -1 : 1), PRESETS.length);
            freqBox.setValue(PRESETS[presetIdx]);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (CreateDisplayLinkGuiHelper.isMouseOverConfirm(leftPos, topPos, PANEL_W, PANEL_H, mouseX, mouseY)) {
                saveAndClose();
                return true;
            }
            if (isIn(mouseX, mouseY, presetBarX, presetBarY, presetBarW, presetBarH)) {
                presetIdx = (presetIdx + 1) % PRESETS.length;
                freqBox.setValue(PRESETS[presetIdx]);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 257 || keyCode == 335) {
            saveAndClose();
            return true;
        }
        if (keyCode == 256) {
            this.onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(gui);

        ItemStack preview = new ItemStack(ModBlocks.WIRELESS_TERMINAL.get());
        CreateDisplayLinkGuiHelper.drawDisplayLinkFrame(
                gui, this.font, leftPos, topPos, PANEL_W, PANEL_H,
                "无线网络终端", DIVIDER_Y, 38, DIVIDER_Y + 21,
                mouseX, mouseY, preview);

        BlockPos bound = terminal.getBoundTerminal();
        CreateDisplayLinkGuiHelper.drawIconSlot(gui, topIconX, topIconY,
                bound != null ? new ItemStack(ModBlocks.CONTROL_TERMINAL.get()) : ItemStack.EMPTY);
        CreateDisplayLinkGuiHelper.drawIconSlot(gui, botIconX, botIconY, new ItemStack(Items.REDSTONE));

        boolean hovPreset = isIn(mouseX, mouseY, presetBarX, presetBarY, presetBarW, presetBarH);
        CreateDisplayLinkGuiHelper.drawScrollBar(gui, this.font, presetBarX, presetBarY, presetBarW, presetBarH,
                "快捷预设: " + PRESETS[presetIdx], hovPreset, true);

        // 下半区红石输出显示条
        int outX = presetBarX;
        int outY = topPos + DIVIDER_Y + 15;
        int range = Config.SPEC.isLoaded() ? Config.WIRELESS_TERMINAL_RANGE.get() : 64;
        String outText = "红石输出强度: " + terminal.getRedstoneOutput() + " / 15  (半径 " + range + " 格)";
        CreateDisplayLinkGuiHelper.drawScrollBar(gui, this.font, outX, outY, presetBarW, 18,
                outText, false, false);

        String footerStatus;
        int footerCol;
        if (bound == null) {
            footerStatus = "未绑定主机 (用网络连接器右键绑定)";
            footerCol = 0xFF9E2B25;
        } else if (terminal.isSignalOnline()) {
            footerStatus = String.format("● 在线 (%d跳) | 主机(%d,%d,%d)",
                    Math.max(0, terminal.getLinkHops()), bound.getX(), bound.getY(), bound.getZ());
            footerCol = 0xFF206B38;
        } else {
            footerStatus = "○ 离线 / 超出有效信号范围";
            footerCol = 0xFF9E4B1A;
        }
        gui.drawString(this.font, footerStatus, leftPos + 8, topPos + PANEL_H - 16, footerCol, false);

        super.render(gui, mouseX, mouseY, partialTick);

        if (hovPreset) {
            gui.renderComponentTooltip(this.font,
                    CreateDisplayLinkGuiHelper.buildScrollTooltip("快捷频段预设", PRESETS, presetIdx),
                    mouseX, mouseY);
        } else if (CreateDisplayLinkGuiHelper.isMouseOverConfirm(leftPos, topPos, PANEL_W, PANEL_H, mouseX, mouseY)) {
            gui.renderComponentTooltip(this.font, List.of(Component.literal("§a确认并保存频段")), mouseX, mouseY);
        }
    }
}
