package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.gui.widget.CreateDisplayLinkGuiHelper;
import com.minecart.create_electronic_revolution.gui.widget.CreateStyleEditBox;
import com.minecart.create_electronic_revolution.init.block.ModBlocks;
import com.minecart.create_electronic_revolution.init.blockentity.wireless.AdvancedWirelessTerminalBlockEntity;
import com.minecart.create_electronic_revolution.network.ModMessages;
import com.minecart.create_electronic_revolution.network.packet.UpdateWirelessTerminalPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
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
 * 高级网络无线终端配置界面（机械动力显示链接器风格）：
 * 支持频段设置、3 种工作模式滚轮切换（接收红石 / 发射红石 / 机械动力无线红石桥接）
 * 以及桥接模式下的双物品频率 ID 配置与实时图标预览。
 */
public class AdvancedWirelessTerminalScreen extends Screen {

    private static final int PANEL_W = CreateDisplayLinkGuiHelper.NATIVE_W;
    private static final int PANEL_H = 194;
    private static final int DIVIDER_Y = 98;

    private static final String[] MODE_LABELS = {
            "模式: 接收频段 -> 输出红石",
            "模式: 采集红石 -> 发射频段",
            "模式: 机械动力无线红石桥接"
    };

    private final AdvancedWirelessTerminalBlockEntity terminal;
    private int selectedMode;
    private int leftPos;
    private int topPos;

    private CreateStyleEditBox freqBox;
    private CreateStyleEditBox itemABox;
    private CreateStyleEditBox itemBBox;

    private int modeBarX, modeBarY, modeBarW, modeBarH;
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

        int innerL = leftPos + CreateDisplayLinkGuiHelper.TRIM_W + 8;
        int innerR = leftPos + PANEL_W - CreateDisplayLinkGuiHelper.TRIM_W - 8;
        int barL = innerL + 29;
        int barW = innerR - barL;

        this.topIconX = innerL;
        this.topIconY = topPos + 31;

        this.modeBarX = barL;
        this.modeBarY = topPos + 31;
        this.modeBarW = barW;
        this.modeBarH = 20;

        this.freqBox = new CreateStyleEditBox(this.font, barL, topPos + 57, barW, 18, Component.literal("绑定频段"))
                .withPlaceholder("无线频段名称 (如 基地.警报)");
        this.freqBox.setMaxLength(32);
        this.freqBox.setValue(terminal.getFrequency());
        this.addRenderableWidget(this.freqBox);

        this.botIconX = innerL;
        this.botIconY = topPos + DIVIDER_Y + 14;

        this.itemABox = new CreateStyleEditBox(this.font, barL, topPos + DIVIDER_Y + 12, barW, 18, Component.literal("桥接物品1"))
                .withPlaceholder("机械动力频率槽1 (如 minecraft:redstone)");
        this.itemABox.setMaxLength(64);
        this.itemABox.setValue(terminal.getCreateItemA());
        this.addRenderableWidget(this.itemABox);

        this.itemBBox = new CreateStyleEditBox(this.font, barL, topPos + DIVIDER_Y + 35, barW, 18, Component.literal("桥接物品2"))
                .withPlaceholder("机械动力频率槽2 (留空表示无)");
        this.itemBBox.setMaxLength(64);
        this.itemBBox.setValue(terminal.getCreateItemB());
        this.addRenderableWidget(this.itemBBox);

        updateBridgeVisibility();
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
        if (isIn(mouseX, mouseY, modeBarX, modeBarY, modeBarW, modeBarH)) {
            selectedMode = Math.floorMod(selectedMode + (delta > 0 ? -1 : 1), MODE_LABELS.length);
            updateBridgeVisibility();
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
            if (isIn(mouseX, mouseY, modeBarX, modeBarY, modeBarW, modeBarH)) {
                selectedMode = (selectedMode + 1) % MODE_LABELS.length;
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
        CreateDisplayLinkGuiHelper.drawDisplayLinkFrame(
                gui, this.font, leftPos, topPos, PANEL_W, PANEL_H,
                "高级网络无线终端", DIVIDER_Y, 38, DIVIDER_Y + 21,
                mouseX, mouseY, preview);

        BlockPos bound = terminal.getBoundTerminal();
        CreateDisplayLinkGuiHelper.drawIconSlot(gui, topIconX, topIconY,
                bound != null ? new ItemStack(ModBlocks.CONTROL_TERMINAL.get()) : ItemStack.EMPTY);

        boolean bridge = selectedMode == AdvancedWirelessTerminalBlockEntity.MODE_CREATE_BRIDGE;
        ItemStack botIcon = bridge
                ? resolvePreviewStack(itemABox.getValue())
                : new ItemStack(selectedMode == AdvancedWirelessTerminalBlockEntity.MODE_TRANSMIT_REDSTONE
                ? Items.REDSTONE_TORCH : Items.REDSTONE);
        if (botIcon.isEmpty()) botIcon = new ItemStack(Items.REDSTONE);
        CreateDisplayLinkGuiHelper.drawIconSlot(gui, botIconX, botIconY, botIcon);

        boolean hovMode = isIn(mouseX, mouseY, modeBarX, modeBarY, modeBarW, modeBarH);
        CreateDisplayLinkGuiHelper.drawScrollBar(gui, this.font, modeBarX, modeBarY, modeBarW, modeBarH,
                MODE_LABELS[selectedMode], hovMode, true);

        if (!bridge) {
            int range = Config.SPEC.isLoaded() ? Config.WIRELESS_ADVANCED_RANGE.get() : 128;
            String info1 = selectedMode == AdvancedWirelessTerminalBlockEntity.MODE_RECEIVE_REDSTONE
                    ? "当前输出红石强度: " + terminal.getRedstoneOutput() + " / 15"
                    : "当前采集发射数值: " + ControlTerminalScreen.formatValue(terminal.getLiveSignalValue());
            CreateDisplayLinkGuiHelper.drawScrollBar(gui, this.font, modeBarX, topPos + DIVIDER_Y + 12, modeBarW, 18,
                    info1, false, false);
            CreateDisplayLinkGuiHelper.drawScrollBar(gui, this.font, modeBarX, topPos + DIVIDER_Y + 35, modeBarW, 18,
                    "单跳有效通信半径: " + range + " 格 (支持中继)", false, false);
        }

        String footerStatus;
        int footerCol;
        if (bound == null) {
            footerStatus = "未绑定控制终端 (用网络连接器右键绑定)";
            footerCol = 0xFF9E2B25;
        } else if (terminal.isSignalOnline()) {
            footerStatus = String.format("● 在线 (%d跳) | 实时值: %s",
                    Math.max(0, terminal.getLinkHops()),
                    ControlTerminalScreen.formatValue(terminal.getLiveSignalValue()));
            footerCol = 0xFF206B38;
        } else {
            footerStatus = "○ 离线 / 超出信号覆盖范围";
            footerCol = 0xFF9E4B1A;
        }
        gui.drawString(this.font, footerStatus, leftPos + 8, topPos + PANEL_H - 16, footerCol, false);

        super.render(gui, mouseX, mouseY, partialTick);

        if (hovMode) {
            gui.renderComponentTooltip(this.font,
                    CreateDisplayLinkGuiHelper.buildScrollTooltip("高级终端工作模式", MODE_LABELS, selectedMode),
                    mouseX, mouseY);
        } else if (CreateDisplayLinkGuiHelper.isMouseOverConfirm(leftPos, topPos, PANEL_W, PANEL_H, mouseX, mouseY)) {
            gui.renderComponentTooltip(this.font, List.of(Component.literal("§a确认并保存配置")), mouseX, mouseY);
        }
    }
}
