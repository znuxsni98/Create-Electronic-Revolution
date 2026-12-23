package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.gui.container.menu.CodeLibraryTableMenu;
import com.minecart.create_electronic_revolution.gui.widget.CreateLogisticsGuiHelper;
import com.minecart.create_electronic_revolution.gui.widget.CreateStyleButton;
import com.minecart.create_electronic_revolution.init.block.ModBlocks;
import com.minecart.create_electronic_revolution.init.blockentity.rack.CodeLibraryTableBlockEntity;
import com.minecart.create_electronic_revolution.network.ModMessages;
import com.minecart.create_electronic_revolution.network.packet.CodeLibraryActionPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * 代码库工作台界面（机械动力物流贴图风格）：带真实上传/下载进度条与 .json 文件列表选择。
 */
public class CodeLibraryTableScreen extends AbstractContainerScreen<CodeLibraryTableMenu> {

    private EditBox nameBox;
    private List<String> files = List.of();
    private int selectedIndex = 0;

    public CodeLibraryTableScreen(CodeLibraryTableMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = 190;
        this.imageHeight = 192;
    }

    @Override
    protected void init() {
        super.init();
        files = CodeLibraryTableBlockEntity.listLibraryFiles();
        this.nameBox = new EditBox(this.font, leftPos + 54, topPos + 34, 122, 16, Component.literal("文件名"));
        this.nameBox.setMaxLength(48);
        this.nameBox.setValue(files.isEmpty() ? "my_program.json" : files.get(Math.min(selectedIndex, files.size() - 1)));
        this.addRenderableWidget(this.nameBox);

        this.addRenderableWidget(new CreateStyleButton(leftPos + 54, topPos + 54, 58, 16,
                Component.literal("上传JSON"), b -> {
            ModMessages.sendToServer(new CodeLibraryActionPacket(
                    menu.blockEntity.getBlockPos(), CodeLibraryActionPacket.ACTION_UPLOAD, nameBox.getValue()));
        }, CreateStyleButton.Style.BRASS));

        this.addRenderableWidget(new CreateStyleButton(leftPos + 116, topPos + 54, 60, 16,
                Component.literal("下载到盘"), b -> {
            ModMessages.sendToServer(new CodeLibraryActionPacket(
                    menu.blockEntity.getBlockPos(), CodeLibraryActionPacket.ACTION_DOWNLOAD, nameBox.getValue()));
        }, CreateStyleButton.Style.WOOD));

        this.addRenderableWidget(new CreateStyleButton(leftPos + 14, topPos + 58, 36, 14,
                Component.literal("切文件"), b -> {
            files = CodeLibraryTableBlockEntity.listLibraryFiles();
            if (!files.isEmpty()) {
                selectedIndex = (selectedIndex + 1) % files.size();
                nameBox.setValue(files.get(selectedIndex));
            }
        }, CreateStyleButton.Style.WOOD));
    }

    @Override
    protected void renderBg(GuiGraphics gui, float partialTick, int mouseX, int mouseY) {
        CreateLogisticsGuiHelper.drawLogisticsWindow(gui, this.font, leftPos, topPos, imageWidth, imageHeight,
                "代码库工作台", new ItemStack(ModBlocks.CODE_LIBRARY_TABLE.get()), false);
        // 磁盘槽背景
        gui.fill(leftPos + 25, topPos + 35, leftPos + 43, topPos + 53, 0xFF2B221B);
        // 真实进度条
        int barX = leftPos + 14;
        int barY = topPos + 76;
        int barW = imageWidth - 28;
        gui.fill(barX, barY, barX + barW, barY + 10, 0xFF1E1915);
        int task = menu.getActiveTask();
        if (task != CodeLibraryTableBlockEntity.TASK_NONE) {
            float ratio = Math.min(1.0F, (float) menu.getProgress() / menu.getMaxProgress());
            int fillW = (int) (barW * ratio);
            int col = (task == CodeLibraryTableBlockEntity.TASK_UPLOAD) ? 0xFF56B86C : 0xFF4EA8DE;
            gui.fill(barX + 1, barY + 1, barX + 1 + Math.max(0, fillW - 2), barY + 9, col);
        }
        String status = menu.blockEntity != null ? menu.blockEntity.getStatusMessage() : "";
        gui.drawString(this.font, status, leftPos + 14, topPos + 90, 0xFFF2E6C8, false);
    }

    @Override
    protected void renderLabels(GuiGraphics gui, int mouseX, int mouseY) {
        // 标题已在物流顶栏绘制
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        renderBackground(gui);
        super.render(gui, mouseX, mouseY, partialTick);
        renderTooltip(gui, mouseX, mouseY);
    }
}
