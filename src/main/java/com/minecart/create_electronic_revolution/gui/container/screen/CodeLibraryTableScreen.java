package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.gui.container.menu.CodeLibraryTableMenu;
import com.minecart.create_electronic_revolution.init.block.ModBlocks;
import com.minecart.create_electronic_revolution.init.blockentity.rack.CodeLibraryTableBlockEntity;
import com.minecart.create_electronic_revolution.network.ModMessages;
import com.minecart.create_electronic_revolution.network.packet.CodeLibraryActionPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.widget.IconButton;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * 代码库工作台界面：1:1 复刻机械动力「蓝图桌」原生界面（schematics.png + player_inventory.png + IconButton + 3D 方块预览），
 * 支持滚轮切换 / 手动输入 .json 文件名、一键打开代码库目录、刷新列表、下载烧录（带真实箭头进度条）与上传导出。
 */
public class CodeLibraryTableScreen extends AbstractContainerScreen<CodeLibraryTableMenu> {

    private static final ResourceLocation SCHEMATICS_TEX =
            ResourceLocation.fromNamespaceAndPath("create", "textures/gui/schematics.png");
    private static final ResourceLocation PLAYER_INV_TEX =
            ResourceLocation.fromNamespaceAndPath("create", "textures/gui/player_inventory.png");

    private static final int TABLE_U = 10;
    private static final int TABLE_V = 139;
    private static final int TABLE_W = 214;
    private static final int TABLE_H = 85;

    private static final int PROG_U = 10;
    private static final int PROG_V = 224;
    private static final int PROG_W = 84;
    private static final int PROG_H = 16;

    private static final int INV_X_OFFSET = 30;
    private static final int INV_Y_OFFSET = 93;
    private static final int INV_W = 176;
    private static final int INV_H = 108;

    private EditBox nameBox;
    private IconButton folderButton;
    private IconButton refreshButton;
    private IconButton confirmButton;
    private IconButton uploadButton;

    private List<String> files = List.of();
    private int selectedIndex = 0;

    public CodeLibraryTableScreen(CodeLibraryTableMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = TABLE_W;
        this.imageHeight = INV_Y_OFFSET + INV_H; // 201
    }

    @Override
    protected void init() {
        super.init();
        refreshFileList(false);

        // 1. 左侧文件夹图标按钮（与机械动力蓝图桌同位置 x+20, y+21）
        this.folderButton = new IconButton(leftPos + 20, topPos + 21, AllIcons.I_OPEN_FOLDER);
        this.folderButton.withCallback(() -> Util.getPlatform().openFile(CodeLibraryTableBlockEntity.getLibraryDir().toFile()));
        this.folderButton.setToolTip(Component.literal("打开代码库文件夹 (cer_code_library)"));
        this.addRenderableWidget(this.folderButton);

        // 2. 中部蓝图凹槽内的无边框文件名输入框（支持键盘输入或滚轮切换已有 .json）
        this.nameBox = new EditBox(this.font, leftPos + 48, topPos + 26, 131, 10, Component.literal("代码文件名"));
        this.nameBox.setBordered(false);
        this.nameBox.setMaxLength(48);
        this.nameBox.setTextColor(0xFFF2F2F2);
        this.nameBox.setTextColorUneditable(0xFFB8B8B8);
        if (!files.isEmpty()) {
            this.nameBox.setValue(files.get(Math.min(selectedIndex, files.size() - 1)));
        }
        this.addRenderableWidget(this.nameBox);

        // 3. 右侧外部刷新按钮（与机械动力蓝图桌同位置 x+218, y+21）
        this.refreshButton = new IconButton(leftPos + 218, topPos + 21, AllIcons.I_REFRESH);
        this.refreshButton.withCallback(() -> refreshFileList(true));
        this.refreshButton.setToolTip(Component.literal("刷新代码文件列表"));
        this.addRenderableWidget(this.refreshButton);

        // 4. 下方确认烧录按钮（✓，与机械动力蓝图桌同位置 x+44, y+56）：下载 JSON 到程序盘
        this.confirmButton = new IconButton(leftPos + 44, topPos + 56, AllIcons.I_CONFIRM);
        this.confirmButton.withCallback(() -> ModMessages.sendToServer(new CodeLibraryActionPacket(
                menu.blockEntity.getBlockPos(), CodeLibraryActionPacket.ACTION_DOWNLOAD, nameBox.getValue())));
        this.confirmButton.setToolTip(Component.literal("确认烧录：将选中 .json 下载到程序盘"));
        this.addRenderableWidget(this.confirmButton);

        // 5. 右侧外部上传导出按钮（+，位于刷新按钮下方 x+218, y+41）：将左侧程序盘上传保存为 .json
        this.uploadButton = new IconButton(leftPos + 218, topPos + 41, AllIcons.I_ADD);
        this.uploadButton.withCallback(() -> ModMessages.sendToServer(new CodeLibraryActionPacket(
                menu.blockEntity.getBlockPos(), CodeLibraryActionPacket.ACTION_UPLOAD, nameBox.getValue())));
        this.uploadButton.setToolTip(Component.literal("上传导出：将左侧程序盘保存为 .json"));
        this.addRenderableWidget(this.uploadButton);
    }

    private void refreshFileList(boolean updateBox) {
        files = CodeLibraryTableBlockEntity.listLibraryFiles();
        if (files.isEmpty()) {
            selectedIndex = 0;
        } else {
            selectedIndex = Math.max(0, Math.min(selectedIndex, files.size() - 1));
            if (updateBox && nameBox != null) {
                nameBox.setValue(files.get(selectedIndex));
            }
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (nameBox != null) {
            nameBox.tick();
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        // 在蓝色文件选择条区域滚轮切换 .json 文件（复刻蓝图桌滚轮选蓝图体验）
        int barX = leftPos + 44;
        int barY = topPos + 21;
        if (mouseX >= barX && mouseX <= barX + 139 && mouseY >= barY && mouseY <= barY + 18) {
            files = CodeLibraryTableBlockEntity.listLibraryFiles();
            if (!files.isEmpty()) {
                int step = delta > 0 ? -1 : 1;
                selectedIndex = (selectedIndex + step + files.size()) % files.size();
                if (nameBox != null) {
                    nameBox.setValue(files.get(selectedIndex));
                }
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (nameBox != null && nameBox.isFocused()) {
            if (keyCode == 256) { // ESC
                nameBox.setFocused(false);
                return true;
            }
            return nameBox.keyPressed(keyCode, scanCode, modifiers) || true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    protected void renderBg(GuiGraphics gui, float partialTick, int mouseX, int mouseY) {
        // 1. 顶部蓝图桌原生面板（schematics.png, 214×85）
        gui.blit(SCHEMATICS_TEX, leftPos, topPos, TABLE_U, TABLE_V, TABLE_W, TABLE_H, 256, 256);

        // 居中标题（与机械动力蓝图桌同色 0xFF592424）
        String header = this.title.getString();
        int hw = this.font.width(header);
        gui.drawString(this.font, header, leftPos + (TABLE_W - hw) / 2, topPos + 4, 0xFF592424, false);

        // 2. 真实箭头进度条（SCHEMATIC_TABLE_PROGRESS: u=10, v=224, 84×16，对齐于 x+70, y+57）
        int task = menu.getActiveTask();
        if (task != CodeLibraryTableBlockEntity.TASK_NONE) {
            float ratio = Math.min(1.0F, Math.max(0.0F, (float) menu.getProgress() / menu.getMaxProgress()));
            int fillW = Math.max(1, (int) (PROG_W * ratio));
            gui.blit(SCHEMATICS_TEX, leftPos + 70, topPos + 57, PROG_U, PROG_V, fillW, PROG_H, 256, 256);
        }

        // 3. 底部玩家物品栏原生面板（player_inventory.png, 176×108）
        gui.blit(PLAYER_INV_TEX, leftPos + INV_X_OFFSET, topPos + INV_Y_OFFSET, 0, 0, INV_W, INV_H, 256, 256);
        gui.drawString(this.font, this.playerInventoryTitle, leftPos + INV_X_OFFSET + 8, topPos + INV_Y_OFFSET + 6, 0xFF592424, false);

        // 4. 空文件选择条提示文字（复刻“没有保存的蓝图”）
        if (nameBox != null && nameBox.getValue().isEmpty() && !nameBox.isFocused()) {
            String hint = files.isEmpty() ? "没有保存的代码 (.json)" : "滚轮切换或输入文件名";
            gui.drawString(this.font, hint, leftPos + 49, topPos + 26, 0xFFB8B8B8, false);
        }

        // 5. 右侧 3D 方块图标预览（复刻蓝图桌右侧悬浮 3D 工作台模型）
        PoseStack pose = gui.pose();
        pose.pushPose();
        pose.translate(leftPos + 216, topPos + 72, 100);
        pose.scale(3.0F, 3.0F, 1.0F);
        gui.renderItem(new ItemStack(ModBlocks.CODE_LIBRARY_TABLE.get()), 0, 0);
        pose.popPose();
    }

    @Override
    protected void renderLabels(GuiGraphics gui, int mouseX, int mouseY) {
        // 标题与物品栏标题已在 renderBg 中按蓝图桌原生坐标绘制
        String status = menu.blockEntity != null ? menu.blockEntity.getStatusMessage() : "";
        if (status != null && !status.isEmpty() && !status.equals("请放入程序盘")) {
            int sw = this.font.width(status);
            int sx = (TABLE_W - sw) / 2;
            gui.drawString(this.font, status, sx, 84, 0xFF3E2614, false);
        }
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        renderBackground(gui);
        super.render(gui, mouseX, mouseY, partialTick);
        renderTooltip(gui, mouseX, mouseY);
    }
}
