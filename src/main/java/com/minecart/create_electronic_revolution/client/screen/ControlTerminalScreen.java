package com.minecart.create_electronic_revolution.client.screen;

import com.minecart.create_electronic_revolution.content.rack.ComputerState;
import com.minecart.create_electronic_revolution.content.rack.ControlTerminalBlockEntity;
import com.minecart.create_electronic_revolution.content.rack.RackClusterSnapshot;
import com.minecart.create_electronic_revolution.content.rack.menu.ControlTerminalMenu;
import com.minecart.create_electronic_revolution.network.ModMessages;
import com.minecart.create_electronic_revolution.network.packet.TerminalActionPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * 控制终端主界面：显示机柜模式、运行状态、开机自检进度、硬件规模、算力与电力消耗，并提供开机/停机/断电自启/重扫控制。
 */
public class ControlTerminalScreen extends AbstractContainerScreen<ControlTerminalMenu> {

    private Button powerButton;
    private Button autoBootButton;
    private Button rescanButton;

    public ControlTerminalScreen(ControlTerminalMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 248;
        this.imageHeight = 196;
    }

    @Override
    protected void init() {
        super.init();
        int x = this.leftPos;
        int y = this.topPos;

        this.powerButton = this.addRenderableWidget(Button.builder(
                        Component.translatable("gui.create_electronic_revolution.button.boot"),
                        btn -> {
                            ControlTerminalBlockEntity be = menu.getBlockEntity();
                            boolean active = be != null && be.getComputerState().isActive();
                            ModMessages.sendToServer(new TerminalActionPacket(
                                    menu.getBlockPos(),
                                    active ? TerminalActionPacket.Action.SHUTDOWN : TerminalActionPacket.Action.BOOT
                            ));
                        })
                .bounds(x + 12, y + 166, 72, 20)
                .build());

        this.autoBootButton = this.addRenderableWidget(Button.builder(
                        Component.translatable("gui.create_electronic_revolution.button.auto_boot_off"),
                        btn -> ModMessages.sendToServer(new TerminalActionPacket(
                                menu.getBlockPos(),
                                TerminalActionPacket.Action.TOGGLE_AUTO_BOOT
                        )))
                .bounds(x + 90, y + 166, 86, 20)
                .build());

        this.rescanButton = this.addRenderableWidget(Button.builder(
                        Component.translatable("gui.create_electronic_revolution.button.rescan"),
                        btn -> ModMessages.sendToServer(new TerminalActionPacket(
                                menu.getBlockPos(),
                                TerminalActionPacket.Action.RESCAN
                        )))
                .bounds(x + 182, y + 166, 54, 20)
                .build());
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        ControlTerminalBlockEntity be = menu.getBlockEntity();
        if (be == null) {
            return;
        }
        boolean active = be.getComputerState().isActive();
        powerButton.setMessage(Component.translatable(active
                ? "gui.create_electronic_revolution.button.shutdown"
                : "gui.create_electronic_revolution.button.boot"));
        autoBootButton.setMessage(Component.translatable(be.isAutoBoot()
                ? "gui.create_electronic_revolution.button.auto_boot_on"
                : "gui.create_electronic_revolution.button.auto_boot_off"));
    }

    @Override
    protected void renderBg(GuiGraphics gui, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;

        // 外框（工业深铁底 + 黄铜边）
        gui.fill(x - 2, y - 2, x + imageWidth + 2, y + imageHeight + 2, 0xFF8C6B32);
        gui.fill(x, y, x + imageWidth, y + imageHeight, 0xFF1A1D21);
        gui.fill(x + 6, y + 22, x + imageWidth - 6, y + 160, 0xFF101317);

        ControlTerminalBlockEntity be = menu.getBlockEntity();
        if (be == null) {
            return;
        }
        RackClusterSnapshot snap = be.getSnapshot();

        // 电力进度条
        int barX = x + 12;
        int barY = y + 144;
        int barW = imageWidth - 24;
        int barH = 10;
        gui.fill(barX, barY, barX + barW, barY + barH, 0xFF2B2F36);
        if (snap.totalEnergyCapacity > 0) {
            float ratio = Math.min(1.0f, Math.max(0.0f, (float) snap.totalEnergyStored / snap.totalEnergyCapacity));
            int filled = Math.round(barW * ratio);
            int barColor = ratio > 0.25f ? 0xFF38B6FF : 0xFFFF5555;
            gui.fill(barX, barY, barX + filled, barY + barH, barColor);
        }

        // 启动进度条（仅 BOOTING 状态）
        if (be.getComputerState() == ComputerState.BOOTING) {
            int total = be.getBootDurationTicks();
            int done = Math.max(0, total - be.getBootTicksRemaining());
            float progress = Math.min(1.0f, (float) done / total);
            int pX = x + 12;
            int pY = y + 48;
            int pW = imageWidth - 24;
            gui.fill(pX, pY, pX + pW, pY + 5, 0xFF2B2F36);
            gui.fill(pX, pY, pX + Math.round(pW * progress), pY + 5, 0xFFFFCC44);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics gui, int mouseX, int mouseY) {
        gui.drawString(this.font, this.title, 10, 8, 0xFFE6C27A, false);

        ControlTerminalBlockEntity be = menu.getBlockEntity();
        if (be == null) {
            return;
        }
        RackClusterSnapshot snap = be.getSnapshot();
        ComputerState state = be.getComputerState();

        // 模式与状态
        Component modeText = Component.translatable(snap.mainframeMode
                ? "gui.create_electronic_revolution.mode.mainframe"
                : "gui.create_electronic_revolution.mode.mini");
        gui.drawString(this.font, modeText, 12, 27, 0xFF7FD1FF, false);

        Component stateLabel = Component.translatable("gui.create_electronic_revolution.label.state")
                .append(": ")
                .append(Component.translatable(state.getTranslationKey()));
        gui.drawString(this.font, stateLabel, 12, 38, state.getColor(), false);

        // 硬件汇总
        int y = 58;
        gui.drawString(this.font, Component.translatable("gui.create_electronic_revolution.label.hardware",
                snap.processorRackCount, snap.storageRackCount, snap.powerSupplyCount, snap.diskWriterCount),
                12, y, 0xFFD0D6DC, false);

        y += 12;
        gui.drawString(this.font, Component.translatable("gui.create_electronic_revolution.label.tubes",
                snap.electronTubeCount, snap.amethystTransistorCount),
                12, y, 0xFFD0D6DC, false);

        // 算力与能力
        y += 15;
        gui.drawString(this.font, Component.translatable("gui.create_electronic_revolution.label.capacity",
                snap.maxNodes, snap.maxChannels, snap.maxPrograms),
                12, y, 0xFF9BE5A8, false);

        y += 12;
        String hzText = String.format("%.1f Hz (%d tick)", snap.getClockHz(), snap.tickInterval);
        Component timingStatus = Component.translatable(snap.timingUnlocked
                ? "gui.create_electronic_revolution.yes"
                : "gui.create_electronic_revolution.no");
        gui.drawString(this.font, Component.translatable("gui.create_electronic_revolution.label.clock",
                hzText, timingStatus),
                12, y, 0xFFD9A7FF, false);

        // 引导盘状态
        y += 12;
        Component bootDiskText = snap.hasBootDisk
                ? Component.translatable("gui.create_electronic_revolution.label.boot_disk_ready", snap.bootDiskName)
                : Component.translatable("gui.create_electronic_revolution.label.boot_disk_none");
        gui.drawString(this.font, bootDiskText, 12, y, snap.hasBootDisk ? 0xFF77EE99 : 0xFF888F99, false);

        // 电力文本
        gui.drawString(this.font, Component.translatable("gui.create_electronic_revolution.label.energy",
                snap.totalEnergyStored, snap.totalEnergyCapacity, snap.energyPerTick),
                12, 132, 0xFF9AD8FF, false);
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(gui);
        super.render(gui, mouseX, mouseY, partialTick);
        this.renderTooltip(gui, mouseX, mouseY);
    }
}
