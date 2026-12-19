package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.gui.widget.CreateDisplayLinkGuiHelper;
import com.minecart.create_electronic_revolution.init.block.ModBlocks;
import com.minecart.create_electronic_revolution.init.blockentity.wireless.AdvancedWirelessTerminalBlockEntity;
import com.minecart.create_electronic_revolution.network.ModMessages;
import com.minecart.create_electronic_revolution.network.packet.UpdateWirelessTerminalPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

/**
 * 高级网络无线终端配置界面（1:1 直接使用机械动力原生 {@code display_link.png} 贴图，227×162）：
 * 支持频段设置、3 种工作模式滚轮切换（接收红石 / 发射红石 / 机械动力无线红石桥接）
 * 以及桥接模式下的双物品频率 ID 配置与实时图标预览。
 */
public class AdvancedWirelessTerminalScreen extends Screen {

    private static final int PANEL_W = CreateDisplayLinkGuiHelper.NATIVE_W;
    private static final int PANEL_H = CreateDisplayLinkGuiHelper.NATIVE_H;

    private static final String[] MODE_LABELS = {
            "接收名称 -> 输出红石",
            "采集红石 -> 发射名称",
            "机械动力无线红石桥接"
    };

    private final AdvancedWirelessTerminalBlockEntity terminal;
    private int selectedMode;
    private int leftPos;
    private int topPos;

    private EditBox freqBox;
    private EditBox itemABox;
    private EditBox itemBBox;

    private int barX, barW, barH;
    private int modeBarY, freqBarY, row3BarY, botBarY;
    private int topIconX, topIconY;
    private int botIconX, botIconY;

    public AdvancedWirelessTerminalScreen(AdvancedWirelessTerminalBlockEntity terminal) {
        super(Component.translatable("block.create_electronic_revolution.advanced_wireless_terminal"));
        this.terminal = terminal;
        this.selectedMode = Math.max(0, Math.min(2, terminal.getMode()));
    }

    public static void open(AdvancedWirelessTerminalBlockEntity terminal) {
        Minecraft.getInstance().setScreen(new AdvancedWirelessTerminalScreen(terminal));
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
        this.modeBarY = topPos + CreateDisplayLinkGuiHelper.SLOT_ROW1_Y;
        this.freqBarY = topPos + CreateDisplayLinkGuiHelper.SLOT_ROW2_Y;
        this.row3BarY = topPos + CreateDisplayLinkGuiHelper.SLOT_ROW3_Y;
        this.botBarY = topPos + CreateDisplayLinkGuiHelper.SLOT_BOT_Y;

        this.freqBox = makeBorderlessBox(barX + 5, freqBarY + 5, barW - 10, 32, "绑定名称", terminal.getFrequency());
        this.addRenderableWidget(this.freqBox);

        this.itemABox = makeBorderlessBox(barX + 5, row3BarY + 5, barW - 10, 64, "桥接物品1", terminal.getCreateItemA());
        this.addRenderableWidget(this.itemABox);

        this.itemBBox = makeBorderlessBox(barX + 5, botBarY + 5, barW - 10, 64, "桥接物品2", terminal.getCreateItemB());
        this.addRenderableWidget(this.itemBBox);

        updateBridgeVisibility();
    }

    private EditBox makeBorderlessBox(int x, int y, int w, int maxLen, String label, String value) {
        EditBox box = new EditBox(this.font, x, y, w, 10, Component.literal(label));
        box.setBordered(false);
        box.setTextColor(0xFFF2F2F2);
        box.setTextColorUneditable(0xFFC2C2C2);
        box.setMaxLength(maxLen);
        box.setValue(value);
        return box;
    }

    private void updateBridgeVisibility() {
        boolean bridge = selectedMode == AdvancedWirelessTerminalBlockEntity.MODE_CREATE_BRIDGE;
        if (itemABox != null) itemABox.setVisible(bridge);
        if (itemBBox != null) itemBBox.setVisible(bridge);
    }

    private void saveAndClose() {
        String freq = freqBox.getValue().trim();
        if (freq.isEmpty()) {
            freq = "基地.警报";
        }
        String a = itemABox.getValue().trim();
        String b = itemBBox.getValue().trim();
        ModMessages.sendToServer(new UpdateWirelessTerminalPacket(terminal.getBlockPos(), freq, selectedMode, a, b));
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
        if (itemABox != null) itemABox.tick();
        if (itemBBox != null) itemBBox.tick();
    }

    private boolean isIn(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (isIn(mouseX, mouseY, barX, modeBarY, barW, barH)) {
            selectedMode = Math.floorMod(selectedMode + (delta > 0 ? -1 : 1), MODE_LABELS.length);
            updateBridgeVisibility();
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
            if (isIn(mouseX, mouseY, barX, modeBarY, barW, barH)) {
                selectedMode = (selectedMode + 1) % MODE_LABELS.length;
                updateBridgeVisibility();
                return true;
            }
        } else if (button == 1) {
            if (isIn(mouseX, mouseY, barX, modeBarY, barW, barH)) {
                selectedMode = Math.floorMod(selectedMode - 1, MODE_LABELS.length);
                updateBridgeVisibility();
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

    private static ItemStack resolvePreviewStack(String id) {
        if (id == null || id.isBlank()) return ItemStack.EMPTY;
        ResourceLocation rl = ResourceLocation.tryParse(id.trim());
        if (rl == null) return ItemStack.EMPTY;
        Item item = ForgeRegistries.ITEMS.getValue(rl);
        return (item == null || item == Items.AIR) ? ItemStack.EMPTY : new ItemStack(item);
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(gui);

        ItemStack preview = new ItemStack(ModBlocks.ADVANCED_WIRELESS_TERMINAL.get());
        CreateDisplayLinkGuiHelper.drawNativeDisplayLink(
                gui, this.font, leftPos, topPos,
                "高级网络无线终端", mouseX, mouseY, preview);

        BlockPos bound = terminal.getBoundTerminal();
        CreateDisplayLinkGuiHelper.drawNativeSlotItem(gui, topIconX, topIconY,
                bound != null ? new ItemStack(ModBlocks.CONTROL_TERMINAL.get()) : ItemStack.EMPTY);

        boolean bridge = selectedMode == AdvancedWirelessTerminalBlockEntity.MODE_CREATE_BRIDGE;
        ItemStack botIcon = bridge
                ? resolvePreviewStack(itemABox.getValue())
                : new ItemStack(selectedMode == AdvancedWirelessTerminalBlockEntity.MODE_TRANSMIT_REDSTONE
                ? Items.REDSTONE_TORCH : Items.REDSTONE);
        if (botIcon.isEmpty()) botIcon = new ItemStack(Items.REDSTONE);
        CreateDisplayLinkGuiHelper.drawNativeSlotItem(gui, botIconX, botIconY, botIcon);

        boolean hovMode = isIn(mouseX, mouseY, barX, modeBarY, barW, barH);
        CreateDisplayLinkGuiHelper.drawNativeSlotText(gui, this.font, barX, modeBarY, barW, barH,
                MODE_LABELS[selectedMode], hovMode, true);

        if (freqBox != null && freqBox.getValue().isEmpty() && !freqBox.isFocused()) {
            gui.drawString(this.font, "无线设备名称", barX + 5, freqBarY + 5, 0xFFC2C2C2, false);
        }

        if (bridge) {
            if (itemABox != null && itemABox.getValue().isEmpty() && !itemABox.isFocused()) {
                gui.drawString(this.font, "频率槽1 (物品ID)", barX + 5, row3BarY + 5, 0xFFC2C2C2, false);
            }
            if (itemBBox != null && itemBBox.getValue().isEmpty() && !itemBBox.isFocused()) {
                gui.drawString(this.font, "频率槽2 (留空为无)", barX + 5, botBarY + 5, 0xFFC2C2C2, false);
            }
        } else {
            int range = Config.SPEC.isLoaded() ? Config.WIRELESS_ADVANCED_RANGE.get() : 128;
            CreateDisplayLinkGuiHelper.drawNativeSlotText(gui, this.font, barX, row3BarY, barW, barH,
                    "通信半径: " + range + " 格 (支持中继)", false, false);
            String info = selectedMode == AdvancedWirelessTerminalBlockEntity.MODE_RECEIVE_REDSTONE
                    ? "输出红石强度: " + terminal.getRedstoneOutput() + " / 15"
                    : "采集发射数值: " + ControlTerminalScreen.formatValue(terminal.getLiveSignalValue());
            CreateDisplayLinkGuiHelper.drawNativeSlotText(gui, this.font, barX, botBarY, barW, barH,
                    info, false, false);
        }

        String footerStatus;
        int footerCol;
        if (bound == null) {
            footerStatus = "未绑定控制终端";
            footerCol = 0xFF9E2B25;
        } else if (terminal.isSignalOnline()) {
            footerStatus = String.format("● 在线(%d跳) 值:%s",
                    Math.max(0, terminal.getLinkHops()),
                    ControlTerminalScreen.formatValue(terminal.getLiveSignalValue()));
            footerCol = 0xFF206B38;
        } else {
            footerStatus = "○ 离线 / 超出信号覆盖范围";
            footerCol = 0xFF9E4B1A;
        }
        gui.drawString(this.font, footerStatus, leftPos + 8, topPos + 143, footerCol, false);

        super.render(gui, mouseX, mouseY, partialTick);

        if (hovMode) {
            gui.renderComponentTooltip(this.font,
                    CreateDisplayLinkGuiHelper.buildScrollTooltip("高级终端工作模式", MODE_LABELS, selectedMode),
                    mouseX, mouseY);
        } else if (CreateDisplayLinkGuiHelper.isMouseOverNativeConfirm(leftPos, topPos, mouseX, mouseY)) {
            gui.renderComponentTooltip(this.font, List.of(Component.literal("§a确认并保存配置")), mouseX, mouseY);
        }
    }
}
