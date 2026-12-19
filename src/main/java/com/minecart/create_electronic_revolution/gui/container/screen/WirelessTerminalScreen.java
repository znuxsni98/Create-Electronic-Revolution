package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.gui.widget.CreateDisplayLinkGuiHelper;
import com.minecart.create_electronic_revolution.init.block.ModBlocks;
import com.minecart.create_electronic_revolution.init.blockentity.wireless.WirelessTerminalBlockEntity;
import com.minecart.create_electronic_revolution.network.ModMessages;
import com.minecart.create_electronic_revolution.network.packet.UpdateWirelessTerminalPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/**
 * 无线网络终端配置界面（1:1 直接使用机械动力原生 {@code display_link.png} 贴图，227×162）。
 */
public class WirelessTerminalScreen extends Screen {

    private static final int PANEL_W = CreateDisplayLinkGuiHelper.NATIVE_W;
    private static final int PANEL_H = CreateDisplayLinkGuiHelper.NATIVE_H;

    private static final String[] PRESETS = {"基地.警报", "防线.开关", "产线.启停", "电力.调度", "link_1", "alpha"};

    private final WirelessTerminalBlockEntity terminal;
    private int presetIdx = 0;
    private int leftPos;
    private int topPos;

    private EditBox freqBox;
    private int barX, barW, barH;
    private int freqBarY, presetBarY, rangeBarY, outBarY;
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

        this.topIconX = leftPos + CreateDisplayLinkGuiHelper.SLOT_ICON_X;
        this.topIconY = topPos + CreateDisplayLinkGuiHelper.SLOT_ROW1_Y;
        this.botIconX = leftPos + CreateDisplayLinkGuiHelper.SLOT_ICON_X;
        this.botIconY = topPos + CreateDisplayLinkGuiHelper.SLOT_BOT_Y;

        this.barX = leftPos + CreateDisplayLinkGuiHelper.SLOT_BAR_X;
        this.barW = CreateDisplayLinkGuiHelper.SLOT_BAR_W;
        this.barH = CreateDisplayLinkGuiHelper.SLOT_BAR_H;
        this.freqBarY = topPos + CreateDisplayLinkGuiHelper.SLOT_ROW1_Y;
        this.presetBarY = topPos + CreateDisplayLinkGuiHelper.SLOT_ROW2_Y;
        this.rangeBarY = topPos + CreateDisplayLinkGuiHelper.SLOT_ROW3_Y;
        this.outBarY = topPos + CreateDisplayLinkGuiHelper.SLOT_BOT_Y;

        this.freqBox = new EditBox(this.font, barX + 5, freqBarY + 5, barW - 10, 10, Component.literal("监听频段"));
        this.freqBox.setBordered(false);
        this.freqBox.setTextColor(0xFFF2F2F2);
        this.freqBox.setTextColorUneditable(0xFFC2C2C2);
        this.freqBox.setMaxLength(32);
        this.freqBox.setValue(terminal.getFrequency());
        this.addRenderableWidget(this.freqBox);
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
        if (isIn(mouseX, mouseY, barX, presetBarY, barW, barH)) {
            presetIdx = Math.floorMod(presetIdx + (delta > 0 ? -1 : 1), PRESETS.length);
            freqBox.setValue(PRESETS[presetIdx]);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (CreateDisplayLinkGuiHelper.isMouseOverNativeConfirm(leftPos, topPos, mouseX, mouseY)) {
                saveAndClose();
                return true;
            }
            if (isIn(mouseX, mouseY, barX, presetBarY, barW, barH)) {
                presetIdx = (presetIdx + 1) % PRESETS.length;
                freqBox.setValue(PRESETS[presetIdx]);
                return true;
            }
        } else if (button == 1) {
            if (isIn(mouseX, mouseY, barX, presetBarY, barW, barH)) {
                presetIdx = Math.floorMod(presetIdx - 1, PRESETS.length);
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
        CreateDisplayLinkGuiHelper.drawNativeDisplayLink(
                gui, this.font, leftPos, topPos,
                "无线网络终端", mouseX, mouseY, preview);

        BlockPos bound = terminal.getBoundTerminal();
        CreateDisplayLinkGuiHelper.drawNativeSlotItem(gui, topIconX, topIconY,
                bound != null ? new ItemStack(ModBlocks.CONTROL_TERMINAL.get()) : ItemStack.EMPTY);
        CreateDisplayLinkGuiHelper.drawNativeSlotItem(gui, botIconX, botIconY, new ItemStack(Items.REDSTONE));

        if (freqBox != null && freqBox.getValue().isEmpty() && !freqBox.isFocused()) {
            gui.drawString(this.font, "输入监听频段名称", barX + 5, freqBarY + 5, 0xFFC2C2C2, false);
        }

        boolean hovPreset = isIn(mouseX, mouseY, barX, presetBarY, barW, barH);
        CreateDisplayLinkGuiHelper.drawNativeSlotText(gui, this.font, barX, presetBarY, barW, barH,
                "快捷预设: " + PRESETS[presetIdx], hovPreset, true);

        int range = Config.SPEC.isLoaded() ? Config.WIRELESS_TERMINAL_RANGE.get() : 64;
        CreateDisplayLinkGuiHelper.drawNativeSlotText(gui, this.font, barX, rangeBarY, barW, barH,
                "通信半径: " + range + " 格", false, false);

        CreateDisplayLinkGuiHelper.drawNativeSlotText(gui, this.font, barX, outBarY, barW, barH,
                "红石输出强度: " + terminal.getRedstoneOutput() + " / 15", false, false);

        String footerStatus;
        int footerCol;
        if (bound == null) {
            footerStatus = "未绑定主机 (用网络连接器右键绑定)";
            footerCol = 0xFF9E2B25;
        } else if (terminal.isSignalOnline()) {
            footerStatus = String.format("● 在线(%d跳) 主机(%d,%d,%d)",
                    Math.max(0, terminal.getLinkHops()), bound.getX(), bound.getY(), bound.getZ());
            footerCol = 0xFF206B38;
        } else {
            footerStatus = "○ 离线 / 超出有效信号范围";
            footerCol = 0xFF9E4B1A;
        }
        gui.drawString(this.font, footerStatus, leftPos + 8, topPos + 143, footerCol, false);

        super.render(gui, mouseX, mouseY, partialTick);

        if (hovPreset) {
            gui.renderComponentTooltip(this.font,
                    CreateDisplayLinkGuiHelper.buildScrollTooltip("快捷频段预设", PRESETS, presetIdx),
                    mouseX, mouseY);
        } else if (CreateDisplayLinkGuiHelper.isMouseOverNativeConfirm(leftPos, topPos, mouseX, mouseY)) {
            gui.renderComponentTooltip(this.font, List.of(Component.literal("§a确认并保存频段")), mouseX, mouseY);
        }
    }
}
