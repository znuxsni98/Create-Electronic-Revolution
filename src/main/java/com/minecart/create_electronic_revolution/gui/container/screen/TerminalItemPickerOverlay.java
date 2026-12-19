package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.gui.widget.CreateStyleButton;

import com.minecart.create_electronic_revolution.computer.graph.GraphNode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.function.BiConsumer;

/**
 * 机械动力无线发射节点（CREATE_LINK_OUT）双物品频段选择浮层。
 */
final class TerminalItemPickerOverlay {

    private static final int PANEL_W = 236;
    private static final int PANEL_H = 146;

    private GraphNode pickingNode = null;
    private boolean slotB = false;

    private int leftPos;
    private int topPos;
    private int imageWidth;
    private int imageHeight;
    private Runnable onGraphChanged = () -> {};

    private CreateStyleButton clearBtn;
    private CreateStyleButton manualBtn;
    private CreateStyleButton closeBtn;

    void init(int leftPos, int topPos, int imageWidth, int imageHeight,
              Runnable onGraphChanged, BiConsumer<GraphNode, Boolean> onManualInput) {
        this.leftPos = leftPos;
        this.topPos = topPos;
        this.imageWidth = imageWidth;
        this.imageHeight = imageHeight;
        this.onGraphChanged = onGraphChanged != null ? onGraphChanged : () -> {};

        int ix = leftPos + (imageWidth - PANEL_W) / 2;
        int iy = topPos + (imageHeight - PANEL_H) / 2;

        this.clearBtn = new CreateStyleButton(ix + 12, iy + 122, 62, 18, Component.literal("清空槽位"), b -> {
            if (pickingNode != null) {
                if (slotB) {
                    pickingNode.itemParamB = "";
                } else {
                    pickingNode.itemParamA = "";
                }
                this.onGraphChanged.run();
            }
            pickingNode = null;
        }, CreateStyleButton.Style.WOOD);

        this.manualBtn = new CreateStyleButton(ix + 82, iy + 122, 74, 18, Component.literal("手动输入ID"), b -> {
            GraphNode targetNode = pickingNode;
            boolean targetSlotB = slotB;
            pickingNode = null;
            if (targetNode != null && onManualInput != null) {
                onManualInput.accept(targetNode, targetSlotB);
            }
        }, CreateStyleButton.Style.WOOD);

        this.closeBtn = new CreateStyleButton(ix + 164, iy + 122, 60, 18, Component.literal("关闭"), b -> {
            pickingNode = null;
        }, CreateStyleButton.Style.BRASS);
    }

    boolean isOpen() {
        return pickingNode != null;
    }

    void open(GraphNode node, boolean slotB) {
        this.pickingNode = node;
        this.slotB = slotB;
    }

    void close() {
        this.pickingNode = null;
    }

    net.minecraft.client.renderer.Rect2i getPanelArea() {
        int ix = leftPos + (imageWidth - PANEL_W) / 2;
        int iy = topPos + (imageHeight - PANEL_H) / 2;
        return new net.minecraft.client.renderer.Rect2i(ix, iy, PANEL_W, PANEL_H);
    }

    void applyDroppedStack(ItemStack stack) {
        if (pickingNode == null || stack == null || stack.isEmpty()) return;
        String encoded = com.minecart.create_electronic_revolution.computer.graph.CreateFilterHelper.encodeParam(stack);
        if (!encoded.isEmpty()) {
            if (slotB) {
                pickingNode.itemParamB = encoded;
            } else {
                pickingNode.itemParamA = encoded;
            }
            onGraphChanged.run();
        }
        pickingNode = null;
    }

    boolean mouseClicked(Minecraft mc, double mouseX, double mouseY, int button) {
        if (!isOpen()) return false;
        if (clearBtn.mouseClicked(mouseX, mouseY, button)
                || manualBtn.mouseClicked(mouseX, mouseY, button)
                || closeBtn.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button == 0 && handleSlotClick(mc, mouseX, mouseY)) {
            return true;
        }
        int ix = leftPos + (imageWidth - PANEL_W) / 2;
        int iy = topPos + (imageHeight - PANEL_H) / 2;
        if (mouseX < ix || mouseX > ix + PANEL_W || mouseY < iy || mouseY > iy + PANEL_H) {
            pickingNode = null;
        }
        return true;
    }

    boolean keyPressed(int keyCode) {
        if (!isOpen()) return false;
        if (keyCode == 256) {
            pickingNode = null;
        }
        return true;
    }

    private boolean handleSlotClick(Minecraft mc, double mouseX, double mouseY) {
        if (pickingNode == null || mc == null || mc.player == null) {
            return false;
        }
        int ix = leftPos + (imageWidth - PANEL_W) / 2;
        int iy = topPos + (imageHeight - PANEL_H) / 2;
        int gridX = ix + 14;
        int gridY = iy + 36;
        Inventory inv = mc.player.getInventory();
        for (int slot = 0; slot < 36; slot++) {
            int col = slot % 9;
            int row = slot / 9;
            int sx = gridX + col * 23;
            int sy = gridY + row * 20;
            if (mouseX >= sx && mouseX <= sx + 18 && mouseY >= sy && mouseY <= sy + 18) {
                ItemStack stack = inv.getItem(slot);
                if (!stack.isEmpty()) {
                    String encoded = com.minecart.create_electronic_revolution.computer.graph.CreateFilterHelper.encodeParam(stack);
                    if (!encoded.isEmpty()) {
                        if (slotB) {
                            pickingNode.itemParamB = encoded;
                        } else {
                            pickingNode.itemParamA = encoded;
                        }
                    }
                    onGraphChanged.run();
                    pickingNode = null;
                    return true;
                }
            }
        }
        return false;
    }

    void render(GuiGraphics gui, Font font, Minecraft mc, int mouseX, int mouseY, float partialTick) {
        if (!isOpen()) return;
        gui.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0x88000000);
        int ix = leftPos + (imageWidth - PANEL_W) / 2;
        int iy = topPos + (imageHeight - PANEL_H) / 2;

        gui.fill(ix - 2, iy - 2, ix + PANEL_W + 2, iy + PANEL_H + 2, ControlTerminalScreen.COL_WOOD_OUTER);
        gui.fill(ix - 1, iy - 1, ix + PANEL_W + 1, iy + PANEL_H + 1, ControlTerminalScreen.COL_WOOD_LIGHT);
        gui.fill(ix, iy, ix + PANEL_W, iy + PANEL_H, ControlTerminalScreen.COL_WOOD_PANEL);
        gui.fill(ix, iy, ix + PANEL_W, iy + 20, ControlTerminalScreen.COL_PARCHMENT_MID);
        gui.fill(ix, iy + 19, ix + PANEL_W, iy + 20, ControlTerminalScreen.COL_WOOD_OUTER);
        String title = (pickingNode != null
                && (pickingNode.type == com.minecart.create_electronic_revolution.computer.graph.NodeType.CREATE_LINK_OUT
                || pickingNode.type == com.minecart.create_electronic_revolution.computer.graph.NodeType.CREATE_LINK_IN))
                ? (slotB ? "选择机械无线频率物品 #2" : "选择机械无线频率物品 #1")
                : "选择物品参数 (背包点击 / 手动输入ID)";
        gui.drawString(font, title, ix + 10, iy + 6, 0xFF3A2618, false);
        gui.drawString(font, "点击背包中的物品设为频率（兼容机械动力无线红石）", ix + 10, iy + 24, 0xFFD9CCB2, false);

        int gridX = ix + 14;
        int gridY = iy + 36;
        if (mc != null && mc.player != null) {
            Inventory inv = mc.player.getInventory();
            for (int slot = 0; slot < 36; slot++) {
                int col = slot % 9;
                int row = slot / 9;
                int sx = gridX + col * 23;
                int sy = gridY + row * 20;
                boolean hov = mouseX >= sx && mouseX <= sx + 18 && mouseY >= sy && mouseY <= sy + 18;
                gui.fill(sx, sy, sx + 18, sy + 18,
                        hov ? ControlTerminalScreen.COL_BRASS_ACCENT : ControlTerminalScreen.COL_WOOD_WELL);
                gui.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0xFF2F241D);
                ItemStack stack = inv.getItem(slot);
                if (!stack.isEmpty()) {
                    gui.renderItem(stack, sx + 1, sy + 1);
                }
            }
        }

        clearBtn.render(gui, mouseX, mouseY, partialTick);
        manualBtn.render(gui, mouseX, mouseY, partialTick);
        closeBtn.render(gui, mouseX, mouseY, partialTick);
    }
}
