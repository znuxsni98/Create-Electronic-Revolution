package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.computer.graph.CreateFilterHelper;
import com.minecart.create_electronic_revolution.computer.graph.GraphNode;
import com.minecart.create_electronic_revolution.computer.graph.NodeType;
import com.minecart.create_electronic_revolution.gui.widget.CreateStyleButton;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * 机械动力风格物品/过滤器多选抽屉：
 * - 锚定在左侧/中左区域，不遮挡、不压暗右侧 JEI/EMI 列表与原生搜索栏
 * - 上方为 2×4 已选物品槽（支持滚动查看更多），点击槽位可移除
 * - 支持直接从背包点击或从 JEI/EMI 拖入普通物品及机械动力过滤器
 */
final class TerminalItemPickerOverlay {

    private static final int PANEL_W = 224;
    private static final int PANEL_H = 212;
    private static final int SEL_COLS = 4;
    private static final int SEL_ROWS = 2;
    private static final int SEL_PAGE_SLOTS = SEL_COLS * SEL_ROWS; // 8

    private GraphNode pickingNode = null;
    private boolean slotB = false;
    private int scrollRow = 0;

    private int leftPos;
    private int topPos;
    private int imageWidth;
    private int imageHeight;
    private Runnable onGraphChanged = () -> {};

    private CreateStyleButton clearBtn;
    private CreateStyleButton manualBtn;
    private CreateStyleButton closeBtn;
    private CreateStyleButton scrollUpBtn;
    private CreateStyleButton scrollDownBtn;

    void init(int leftPos, int topPos, int imageWidth, int imageHeight,
              Runnable onGraphChanged, BiConsumer<GraphNode, Boolean> onManualInput) {
        this.leftPos = leftPos;
        this.topPos = topPos;
        this.imageWidth = imageWidth;
        this.imageHeight = imageHeight;
        this.onGraphChanged = onGraphChanged != null ? onGraphChanged : () -> {};

        int ix = panelX();
        int iy = panelY();

        this.scrollUpBtn = new CreateStyleButton(ix + PANEL_W - 30, iy + 36, 18, 16, Component.literal("▲"), b -> {
            scrollRow = Math.max(0, scrollRow - 1);
        }, CreateStyleButton.Style.WOOD);

        this.scrollDownBtn = new CreateStyleButton(ix + PANEL_W - 30, iy + 58, 18, 16, Component.literal("▼"), b -> {
            int maxRow = Math.max(0, totalSelectedRows() - SEL_ROWS);
            scrollRow = Math.min(maxRow, scrollRow + 1);
        }, CreateStyleButton.Style.WOOD);

        this.clearBtn = new CreateStyleButton(ix + 10, iy + PANEL_H - 26, 56, 18, Component.literal("清空"), b -> {
            if (pickingNode != null) {
                setParamValue("");
                scrollRow = 0;
                this.onGraphChanged.run();
            }
        }, CreateStyleButton.Style.WOOD);

        this.manualBtn = new CreateStyleButton(ix + 72, iy + PANEL_H - 26, 72, 18, Component.literal("手动输入ID"), b -> {
            GraphNode targetNode = pickingNode;
            boolean targetSlotB = slotB;
            pickingNode = null;
            if (targetNode != null && onManualInput != null) {
                onManualInput.accept(targetNode, targetSlotB);
            }
        }, CreateStyleButton.Style.WOOD);

        this.closeBtn = new CreateStyleButton(ix + 150, iy + PANEL_H - 26, 64, 18, Component.literal("完成"), b -> {
            pickingNode = null;
        }, CreateStyleButton.Style.BRASS);
    }

    private int panelX() {
        // 锚定在偏左位置，把屏幕右侧完整留给 JEI/EMI 列表与搜索框
        return Math.max(8, leftPos + 14);
    }

    private int panelY() {
        return topPos + Math.max(8, (imageHeight - PANEL_H) / 2);
    }

    private boolean isMultiMode() {
        if (pickingNode == null) return false;
        return pickingNode.type != NodeType.CREATE_LINK_IN
                && pickingNode.type != NodeType.CREATE_LINK_OUT;
    }

    private String getParamValue() {
        if (pickingNode == null) return "";
        String v = slotB ? pickingNode.itemParamB : pickingNode.itemParamA;
        return v == null ? "" : v;
    }

    private void setParamValue(String val) {
        if (pickingNode == null) return;
        if (slotB) {
            pickingNode.itemParamB = val;
        } else {
            pickingNode.itemParamA = val;
        }
    }

    private List<String> selectedList() {
        return CreateFilterHelper.splitMulti(getParamValue());
    }

    private int totalSelectedRows() {
        int n = selectedList().size();
        return Math.max(1, (n + SEL_COLS - 1) / SEL_COLS);
    }

    boolean isOpen() {
        return pickingNode != null;
    }

    void open(GraphNode node, boolean slotB) {
        this.pickingNode = node;
        this.slotB = slotB;
        this.scrollRow = 0;
    }

    void close() {
        this.pickingNode = null;
    }

    Rect2i getPanelArea() {
        return new Rect2i(panelX(), panelY(), PANEL_W, PANEL_H);
    }

    void applyDroppedStack(ItemStack stack) {
        if (pickingNode == null || stack == null || stack.isEmpty()) return;
        String encoded = CreateFilterHelper.encodeParam(stack);
        if (!encoded.isEmpty()) {
            if (isMultiMode()) {
                setParamValue(CreateFilterHelper.appendMulti(getParamValue(), encoded));
                int maxRow = Math.max(0, totalSelectedRows() - SEL_ROWS);
                scrollRow = maxRow;
                onGraphChanged.run();
            } else {
                setParamValue(encoded);
                onGraphChanged.run();
                pickingNode = null;
            }
        }
    }

    boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (!isOpen()) return false;
        int ix = panelX();
        int iy = panelY();
        if (mouseX < ix || mouseX > ix + PANEL_W || mouseY < iy || mouseY > iy + PANEL_H) {
            return false; // 放行滚动给右侧 JEI/EMI 翻页！
        }
        int maxRow = Math.max(0, totalSelectedRows() - SEL_ROWS);
        if (delta > 0) {
            scrollRow = Math.max(0, scrollRow - 1);
        } else if (delta < 0) {
            scrollRow = Math.min(maxRow, scrollRow + 1);
        }
        return true;
    }

    boolean mouseClicked(Minecraft mc, double mouseX, double mouseY, int button) {
        if (!isOpen()) return false;
        int ix = panelX();
        int iy = panelY();
        // 点击抽屉右侧外部时放行给 JEI/EMI 列表与原生搜索框！
        if (mouseX < ix || mouseX > ix + PANEL_W || mouseY < iy || mouseY > iy + PANEL_H) {
            return false;
        }
        if (scrollUpBtn.mouseClicked(mouseX, mouseY, button)
                || scrollDownBtn.mouseClicked(mouseX, mouseY, button)
                || clearBtn.mouseClicked(mouseX, mouseY, button)
                || manualBtn.mouseClicked(mouseX, mouseY, button)
                || closeBtn.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button == 0 && handleSelectedSlotClick(mouseX, mouseY)) {
            return true;
        }
        if (button == 0 && handleInventorySlotClick(mc, mouseX, mouseY)) {
            return true;
        }
        return true;
    }

    boolean keyPressed(int keyCode) {
        if (!isOpen()) return false;
        if (keyCode == 256) {
            pickingNode = null;
            return true;
        }
        // 其他按键不吞掉，确保 JEI 原生搜索框能正常打字！
        return false;
    }

    private boolean handleSelectedSlotClick(double mouseX, double mouseY) {
        if (pickingNode == null) return false;
        List<String> list = selectedList();
        int ix = panelX();
        int iy = panelY();
        int gridX = ix + 14;
        int gridY = iy + 36;
        for (int i = 0; i < SEL_PAGE_SLOTS; i++) {
            int dataIdx = scrollRow * SEL_COLS + i;
            if (dataIdx >= list.size()) break;
            int col = i % SEL_COLS;
            int row = i / SEL_COLS;
            int sx = gridX + col * 24;
            int sy = gridY + row * 21;
            if (mouseX >= sx && mouseX <= sx + 19 && mouseY >= sy && mouseY <= sy + 19) {
                list.remove(dataIdx);
                setParamValue(CreateFilterHelper.joinMulti(list));
                int maxRow = Math.max(0, totalSelectedRows() - SEL_ROWS);
                if (scrollRow > maxRow) scrollRow = maxRow;
                onGraphChanged.run();
                return true;
            }
        }
        return false;
    }

    private boolean handleInventorySlotClick(Minecraft mc, double mouseX, double mouseY) {
        if (pickingNode == null || mc == null || mc.player == null) {
            return false;
        }
        int ix = panelX();
        int iy = panelY();
        int gridX = ix + 10;
        int gridY = iy + 96;
        Inventory inv = mc.player.getInventory();
        for (int slot = 0; slot < 36; slot++) {
            int col = slot % 9;
            int row = slot / 9;
            int sx = gridX + col * 22;
            int sy = gridY + row * 20;
            if (mouseX >= sx && mouseX <= sx + 18 && mouseY >= sy && mouseY <= sy + 18) {
                ItemStack stack = inv.getItem(slot);
                if (!stack.isEmpty()) {
                    String encoded = CreateFilterHelper.encodeParam(stack);
                    if (!encoded.isEmpty()) {
                        if (isMultiMode()) {
                            setParamValue(CreateFilterHelper.appendMulti(getParamValue(), encoded));
                            onGraphChanged.run();
                        } else {
                            setParamValue(encoded);
                            onGraphChanged.run();
                            pickingNode = null;
                        }
                        return true;
                    }
                }
            }
        }
        return false;
    }

    void render(GuiGraphics gui, Font font, Minecraft mc, int mouseX, int mouseY, float partialTick) {
        if (!isOpen()) return;
        int ix = panelX();
        int iy = panelY();

        // 仅在抽屉本身周围加轻量阴影，绝不压暗右侧 JEI/EMI 区域
        gui.fill(ix - 3, iy - 3, ix + PANEL_W + 4, iy + PANEL_H + 4, 0x55000000);
        gui.fill(ix - 2, iy - 2, ix + PANEL_W + 2, iy + PANEL_H + 2, ControlTerminalScreen.COL_WOOD_OUTER);
        gui.fill(ix - 1, iy - 1, ix + PANEL_W + 1, iy + PANEL_H + 1, ControlTerminalScreen.COL_WOOD_LIGHT);
        gui.fill(ix, iy, ix + PANEL_W, iy + PANEL_H, ControlTerminalScreen.COL_WOOD_PANEL);

        // 羊皮纸顶栏
        gui.fill(ix, iy, ix + PANEL_W, iy + 21, ControlTerminalScreen.COL_PARCHMENT_MID);
        gui.fill(ix, iy, ix + PANEL_W, iy + 2, 0xFFECE2CC);
        gui.fill(ix, iy + 20, ix + PANEL_W, iy + 21, ControlTerminalScreen.COL_WOOD_OUTER);
        String nameLbl = (pickingNode != null && pickingNode.textParam != null && !pickingNode.textParam.isBlank())
                ? (" · " + pickingNode.textParam) : "";
        String title = isMultiMode()
                ? ("物品/过滤器选择" + nameLbl)
                : (slotB ? "频率物品 #2" : "频率物品 #1");
        gui.drawString(font, font.plainSubstrByWidth(title, PANEL_W - 20), ix + 9, iy + 6, 0xFF3A2618, false);

        // 上方：2×4 已选物品木质槽位区
        List<String> list = selectedList();
        String countHint = "已选 " + list.size() + " 项（点击移除 / 可从右侧 JEI 拖入）";
        gui.drawString(font, font.plainSubstrByWidth(countHint, PANEL_W - 18), ix + 10, iy + 25, 0xFFD9CCB2, false);

        int selX = ix + 14;
        int selY = iy + 36;
        gui.fill(selX - 3, selY - 2, selX + SEL_COLS * 24 + 2, selY + SEL_ROWS * 21 + 2, 0xFF3A271C);
        gui.fill(selX - 2, selY - 1, selX + SEL_COLS * 24 + 1, selY + SEL_ROWS * 21 + 1, 0xFF6B4C35);

        ItemStack hoverStack = ItemStack.EMPTY;
        String hoverRaw = null;
        for (int i = 0; i < SEL_PAGE_SLOTS; i++) {
            int col = i % SEL_COLS;
            int row = i / SEL_COLS;
            int sx = selX + col * 24;
            int sy = selY + row * 21;
            int dataIdx = scrollRow * SEL_COLS + i;
            boolean hov = mouseX >= sx && mouseX <= sx + 19 && mouseY >= sy && mouseY <= sy + 19;
            gui.fill(sx, sy, sx + 19, sy + 19, hov ? 0xFFF2D272 : 0xFF4B3626);
            gui.fill(sx + 1, sy + 1, sx + 18, sy + 18, 0xFF7D5D43);
            if (dataIdx < list.size()) {
                String raw = list.get(dataIdx);
                ItemStack icon = CreateFilterHelper.decodeDisplayStack(raw);
                if (!icon.isEmpty()) {
                    gui.renderItem(icon, sx + 2, sy + 2);
                    if (hov) {
                        hoverStack = icon;
                        hoverRaw = raw;
                    }
                }
            }
        }

        // 右侧滚动条指示
        int totalRows = totalSelectedRows();
        if (totalRows > SEL_ROWS) {
            String pageStr = (scrollRow + 1) + "/" + (totalRows - SEL_ROWS + 1);
            gui.drawString(font, pageStr, ix + PANEL_W - 60, iy + 50, 0xFFF2D272, false);
        } else {
            gui.drawString(font, "支持过滤", ix + PANEL_W - 76, iy + 48, 0xFFAFA89C, false);
            gui.drawString(font, "与多选", ix + PANEL_W - 72, iy + 59, 0xFFAFA89C, false);
        }

        // 分隔线
        gui.fill(ix + 8, iy + 82, ix + PANEL_W - 8, iy + 83, ControlTerminalScreen.COL_WOOD_OUTER);
        gui.drawString(font, "背包物品（点击添加）", ix + 10, iy + 86, 0xFFD9CCB2, false);

        // 下方：9×4 玩家背包槽位
        int invX = ix + 10;
        int invY = iy + 96;
        if (mc != null && mc.player != null) {
            Inventory inv = mc.player.getInventory();
            for (int slot = 0; slot < 36; slot++) {
                int col = slot % 9;
                int row = slot / 9;
                int sx = invX + col * 22;
                int sy = invY + row * 20;
                boolean hov = mouseX >= sx && mouseX <= sx + 18 && mouseY >= sy && mouseY <= sy + 18;
                gui.fill(sx, sy, sx + 18, sy + 18, hov ? 0xFFF2D272 : 0xFF3E2D20);
                gui.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0xFF6B4F3A);
                ItemStack st = inv.getItem(slot);
                if (!st.isEmpty()) {
                    gui.renderItem(st, sx + 1, sy + 1);
                    if (hov) {
                        hoverStack = st;
                        hoverRaw = null;
                    }
                }
            }
        }

        scrollUpBtn.render(gui, mouseX, mouseY, partialTick);
        scrollDownBtn.render(gui, mouseX, mouseY, partialTick);
        clearBtn.render(gui, mouseX, mouseY, partialTick);
        manualBtn.render(gui, mouseX, mouseY, partialTick);
        closeBtn.render(gui, mouseX, mouseY, partialTick);

        if (!hoverStack.isEmpty()) {
            if (hoverRaw != null && CreateFilterHelper.isFilterParam(hoverRaw)) {
                gui.renderComponentTooltip(font, List.of(
                        hoverStack.getHoverName(),
                        Component.literal("§7机械动力过滤器（点击移除）")
                ), mouseX, mouseY);
            } else {
                gui.renderTooltip(font, hoverStack, mouseX, mouseY);
            }
        }
    }
}
