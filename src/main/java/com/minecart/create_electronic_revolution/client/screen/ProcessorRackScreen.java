package com.minecart.create_electronic_revolution.client.screen;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.content.rack.ProcessorRackBlockEntity;
import com.minecart.create_electronic_revolution.content.rack.menu.ProcessorRackMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * 处理器架界面：展示 6 个电子管/紫水晶晶体管插槽及本架提供的算力与能耗。
 */
public class ProcessorRackScreen extends AbstractContainerScreen<ProcessorRackMenu> {

    public ProcessorRackScreen(ProcessorRackMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 176;
        this.imageHeight = 166;
        this.inventoryLabelY = 72;
    }

    @Override
    protected void renderBg(GuiGraphics gui, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;

        gui.fill(x - 2, y - 2, x + imageWidth + 2, y + imageHeight + 2, 0xFF8C6B32);
        gui.fill(x, y, x + imageWidth, y + imageHeight, 0xFF1F2329);

        // 6 个电子管槽位底框
        for (int i = 0; i < ProcessorRackBlockEntity.SLOT_COUNT; i++) {
            drawSlot(gui, x + 34 + i * 18, y + 33);
        }

        // 玩家背包与快捷栏槽位底框
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                drawSlot(gui, x + 7 + col * 18, y + 83 + row * 18);
            }
        }
        for (int col = 0; col < 9; col++) {
            drawSlot(gui, x + 7 + col * 18, y + 141);
        }
    }

    private void drawSlot(GuiGraphics gui, int x, int y) {
        gui.fill(x, y, x + 18, y + 18, 0xFF0E1013);
        gui.fill(x + 1, y + 1, x + 17, y + 17, 0xFF343A42);
    }

    @Override
    protected void renderLabels(GuiGraphics gui, int mouseX, int mouseY) {
        gui.drawString(this.font, this.title, 8, 8, 0xFFE6C27A, false);
        gui.drawString(this.font, this.playerInventoryTitle, 8, this.inventoryLabelY, 0xFFB0B8C0, false);

        ProcessorRackBlockEntity be = menu.getBlockEntity();
        int tubes = be.countElectronTubes();
        int transistors = be.countAmethystTransistors();
        int nodes = tubes * Config.NODES_PER_ELECTRON_TUBE.get()
                + transistors * Config.NODES_PER_AMETHYST_TRANSISTOR.get();
        int fe = tubes * Config.ENERGY_PER_ELECTRON_TUBE.get()
                + transistors * Config.ENERGY_PER_AMETHYST_TRANSISTOR.get();

        gui.drawString(this.font, Component.translatable("gui.create_electronic_revolution.processor_rack.stats",
                nodes, fe), 8, 56, 0xFF9BE5A8, false);
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(gui);
        super.render(gui, mouseX, mouseY, partialTick);
        this.renderTooltip(gui, mouseX, mouseY);
    }
}
