package com.minecart.create_electronic_revolution.client.screen;

import com.minecart.create_electronic_revolution.content.item.ProgramDiskItem;
import com.minecart.create_electronic_revolution.content.rack.DiskWriterBlockEntity;
import com.minecart.create_electronic_revolution.content.rack.menu.DiskWriterMenu;
import com.minecart.create_electronic_revolution.network.ModMessages;
import com.minecart.create_electronic_revolution.network.packet.DiskWriterActionPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * 磁盘写入器界面：插入程序磁盘后可重命名程序并切换大型机引导盘标记。
 */
public class DiskWriterScreen extends AbstractContainerScreen<DiskWriterMenu> {

    private EditBox nameBox;
    private Button bootableButton;
    private Button saveButton;
    private boolean bootableState = false;
    private boolean syncedFromDisk = false;

    public DiskWriterScreen(DiskWriterMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 176;
        this.imageHeight = 166;
        this.inventoryLabelY = 72;
    }

    @Override
    protected void init() {
        super.init();
        int x = this.leftPos;
        int y = this.topPos;

        this.nameBox = new EditBox(this.font, x + 44, y + 26, 120, 16,
                Component.translatable("gui.create_electronic_revolution.disk_writer.name_hint"));
        this.nameBox.setMaxLength(32);
        this.addRenderableWidget(this.nameBox);

        this.bootableButton = this.addRenderableWidget(Button.builder(
                        Component.translatable("gui.create_electronic_revolution.disk_writer.bootable_off"),
                        btn -> {
                            bootableState = !bootableState;
                            updateBootableButtonText();
                        })
                .bounds(x + 44, y + 48, 74, 18)
                .build());

        this.saveButton = this.addRenderableWidget(Button.builder(
                        Component.translatable("gui.create_electronic_revolution.disk_writer.write"),
                        btn -> ModMessages.sendToServer(new DiskWriterActionPacket(
                                menu.getBlockEntity().getBlockPos(),
                                nameBox.getValue(),
                                bootableState
                        )))
                .bounds(x + 122, y + 48, 42, 18)
                .build());

        syncFromCurrentDisk();
    }

    private void syncFromCurrentDisk() {
        DiskWriterBlockEntity be = menu.getBlockEntity();
        ItemStack disk = be.getDisk();
        boolean hasDisk = !disk.isEmpty();
        if (hasDisk && !syncedFromDisk) {
            nameBox.setValue(ProgramDiskItem.getProgramName(disk));
            bootableState = ProgramDiskItem.isBootable(disk);
            updateBootableButtonText();
            syncedFromDisk = true;
        } else if (!hasDisk && syncedFromDisk) {
            nameBox.setValue("");
            bootableState = false;
            updateBootableButtonText();
            syncedFromDisk = false;
        }
        nameBox.setEditable(hasDisk);
        bootableButton.active = hasDisk;
        saveButton.active = hasDisk;
    }

    private void updateBootableButtonText() {
        bootableButton.setMessage(Component.translatable(bootableState
                ? "gui.create_electronic_revolution.disk_writer.bootable_on"
                : "gui.create_electronic_revolution.disk_writer.bootable_off"));
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        nameBox.tick();
        syncFromCurrentDisk();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (nameBox.isFocused()) {
            if (keyCode == 256) { // ESC
                this.onClose();
                return true;
            }
            if (nameBox.keyPressed(keyCode, scanCode, modifiers)) {
                return true;
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    protected void renderBg(GuiGraphics gui, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;

        gui.fill(x - 2, y - 2, x + imageWidth + 2, y + imageHeight + 2, 0xFF8C6B32);
        gui.fill(x, y, x + imageWidth, y + imageHeight, 0xFF1F2329);

        // 磁盘槽位
        drawSlot(gui, x + 17, y + 27);

        // 玩家背包与快捷栏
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
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(gui);
        super.render(gui, mouseX, mouseY, partialTick);
        this.renderTooltip(gui, mouseX, mouseY);
    }
}
