package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.gui.widget.CreateStyleButton;

import com.minecart.create_electronic_revolution.computer.graph.NodeGraph;
import com.minecart.create_electronic_revolution.computer.graph.ProjectFileTree;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import com.minecart.create_electronic_revolution.gui.widget.CreateStyleEditBox;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * 类 IntelliJ IDEA 左侧「项目结构」面板：管理计算机内部文件夹与多电路（.cer）文件树。
 */
final class TerminalProjectTreePanel {

    private static final int ROW_H = 16;

    /** 跨终端共享的项目文件/目录剪贴板（登出世界时由 ControlTerminalScreen.clearClientCaches 清理） */
    private static ProjectFileTree.ClipboardEntry CLIPBOARD = null;

    static void clearClipboard() {
        CLIPBOARD = null;
    }

    private final ControlTerminalScreen host;
    private Font font;
    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private int panelHeight;

    private String selectedEntryId = "file_main";
    private int scroll = 0;
    private boolean focused = false;

    private String renamingEntryId = null;
    private EditBox renameBox;

    private CreateStyleButton addFileBtn;
    private CreateStyleButton addFolderBtn;
    private CreateStyleButton copyBtn;
    private CreateStyleButton pasteBtn;
    private CreateStyleButton cloneBtn;
    private CreateStyleButton renameBtn;
    private CreateStyleButton deleteBtn;

    TerminalProjectTreePanel(ControlTerminalScreen host) {
        this.host = host;
    }

    void init(Font font, int panelLeft, int panelTop, int panelWidth, int panelHeight) {
        this.font = font;
        this.panelLeft = panelLeft;
        this.panelTop = panelTop;
        this.panelWidth = panelWidth;
        this.panelHeight = panelHeight;

        int bw = (panelWidth - 10) / 2;
        int y1 = panelTop + 16;
        int y2 = y1 + 16;
        int y3 = y2 + 16;

        this.addFileBtn = new CreateStyleButton(panelLeft + 4, y1, bw, 14, Component.literal("+ 文件"), b -> {
            focused = true;
            createFileIn(resolveTargetFolderId(host.getLocalGraph().getProjectTree()));
        }, CreateStyleButton.Style.BRASS);

        this.addFolderBtn = new CreateStyleButton(panelLeft + 6 + bw, y1, panelWidth - 10 - bw, 14, Component.literal("+ 目录"), b -> {
            focused = true;
            createFolderIn(resolveTargetFolderId(host.getLocalGraph().getProjectTree()));
        }, CreateStyleButton.Style.WOOD);

        this.copyBtn = new CreateStyleButton(panelLeft + 4, y2, bw, 14, Component.literal("复制"), b -> {
            focused = true;
            copySelected();
        }, CreateStyleButton.Style.WOOD);

        this.pasteBtn = new CreateStyleButton(panelLeft + 6 + bw, y2, panelWidth - 10 - bw, 14, Component.literal("粘贴"), b -> {
            focused = true;
            pasteIntoSelected();
        }, CreateStyleButton.Style.BRASS);

        int bw3 = (panelWidth - 12) / 3;
        this.cloneBtn = new CreateStyleButton(panelLeft + 4, y3, bw3, 14, Component.literal("克隆"), b -> {
            focused = true;
            cloneSelected();
        }, CreateStyleButton.Style.BRASS);

        this.renameBtn = new CreateStyleButton(panelLeft + 6 + bw3, y3, bw3, 14, Component.literal("改名"), b -> {
            focused = true;
            beginRenameSelected();
        }, CreateStyleButton.Style.WOOD);

        this.deleteBtn = new CreateStyleButton(panelLeft + 8 + bw3 * 2, y3, panelWidth - 12 - bw3 * 2, 14, Component.literal("删除"), b -> {
            focused = true;
            deleteSelected();
        }, CreateStyleButton.Style.WOOD);

        this.renameBox = new CreateStyleEditBox(font, panelLeft + 4, panelTop + panelHeight - 20, panelWidth - 8, 16, Component.literal("重命名")).withPlaceholder("输入新名称");
        this.renameBox.setMaxLength(28);
        this.renameBox.setVisible(false);
    }

    void tick() {
        if (renameBox != null && renameBox.isVisible()) {
            renameBox.tick();
        }
    }

    boolean isRenaming() {
        return renamingEntryId != null && renameBox != null && renameBox.isVisible();
    }

    boolean isFocused() {
        return focused;
    }

    void setFocused(boolean focused) {
        this.focused = focused;
    }

    boolean hasClipboard() {
        return CLIPBOARD != null;
    }

    private void createFileIn(String parentId) {
        NodeGraph g = host.getLocalGraph();
        ProjectFileTree tree = g.getProjectTree();
        ProjectFileTree.Entry created = tree.createFile(parentId, "circuit.cer");
        selectedEntryId = created.id;
        if (tree.switchActiveFile(g, created.id)) {
            host.onProjectFileSwitched();
        }
        host.syncGraphToServer();
        host.showToast("已新建电路文件：" + created.name);
    }

    private void createFolderIn(String parentId) {
        NodeGraph g = host.getLocalGraph();
        ProjectFileTree tree = g.getProjectTree();
        ProjectFileTree.Entry created = tree.createFolder(parentId, "module");
        selectedEntryId = created.id;
        host.syncGraphToServer();
        host.showToast("已新建目录：" + created.name);
    }

    private void cloneSelected() {
        NodeGraph g = host.getLocalGraph();
        ProjectFileTree tree = g.getProjectTree();
        String srcId = (selectedEntryId != null && !selectedEntryId.isEmpty()) ? selectedEntryId : tree.getActiveFileId();
        ProjectFileTree.Entry cloned = tree.cloneFileWithSmartPrefix(g, srcId);
        if (cloned != null) {
            selectedEntryId = cloned.id;
            if (tree.switchActiveFile(g, cloned.id)) {
                host.onProjectFileSwitched();
            }
            host.syncGraphToServer();
            host.showToast("已克隆并递增前缀：" + cloned.name);
        } else {
            host.showToast("请先选择一个 .cer 电路文件");
        }
    }

    private void deleteSelected() {
        NodeGraph g = host.getLocalGraph();
        ProjectFileTree tree = g.getProjectTree();
        if (selectedEntryId == null || selectedEntryId.isEmpty()) return;
        ProjectFileTree.Entry target = tree.findById(selectedEntryId);
        if (target == null) return;
        if (tree.deleteEntry(selectedEntryId, g)) {
            selectedEntryId = tree.getActiveFileId();
            host.onProjectFileSwitched();
            host.syncGraphToServer();
            host.showToast("已删除：" + target.name);
        } else {
            host.showToast("至少需保留一个电路文件");
        }
    }

    boolean copySelected() {
        NodeGraph g = host.getLocalGraph();
        ProjectFileTree tree = g.getProjectTree();
        String srcId = (selectedEntryId != null && !selectedEntryId.isEmpty()) ? selectedEntryId : tree.getActiveFileId();
        ProjectFileTree.ClipboardEntry copied = tree.copyEntry(g, srcId);
        if (copied == null) {
            host.showToast("请先选择要复制的文件或目录");
            return false;
        }
        CLIPBOARD = copied;
        host.showToast((copied.folder ? "已复制目录：" : "已复制文件：") + copied.name);
        return true;
    }

    boolean pasteIntoSelected() {
        ProjectFileTree tree = host.getLocalGraph().getProjectTree();
        return pasteIntoFolder(resolveTargetFolderId(tree));
    }

    boolean pasteIntoFolder(String targetParentId) {
        if (CLIPBOARD == null) {
            host.showToast("剪贴板为空，请先复制文件或目录");
            return false;
        }
        NodeGraph g = host.getLocalGraph();
        ProjectFileTree tree = g.getProjectTree();
        ProjectFileTree.Entry pasted = tree.pasteEntry(targetParentId, CLIPBOARD);
        if (pasted == null) return false;
        selectedEntryId = pasted.id;
        if (!pasted.folder && tree.switchActiveFile(g, pasted.id)) {
            host.onProjectFileSwitched();
        }
        host.syncGraphToServer();
        host.showToast((pasted.folder ? "已粘贴目录：" : "已粘贴文件：") + pasted.name);
        return true;
    }

    private String resolveTargetFolderId(ProjectFileTree tree) {
        ProjectFileTree.Entry sel = tree.findById(selectedEntryId);
        if (sel != null) {
            return sel.folder ? sel.id : sel.parentId;
        }
        ProjectFileTree.Entry active = tree.findById(tree.getActiveFileId());
        return active != null ? active.parentId : ProjectFileTree.ROOT_ID;
    }

    private void beginRenameSelected() {
        ProjectFileTree tree = host.getLocalGraph().getProjectTree();
        ProjectFileTree.Entry sel = tree.findById(selectedEntryId);
        if (sel == null) {
            sel = tree.findById(tree.getActiveFileId());
            if (sel != null) selectedEntryId = sel.id;
        }
        if (sel == null || renameBox == null) return;
        renamingEntryId = sel.id;
        renameBox.setValue(sel.name);
        renameBox.setVisible(true);
        renameBox.setFocused(true);
    }

    private void commitRename() {
        if (renamingEntryId == null || renameBox == null) return;
        String next = renameBox.getValue().trim();
        ProjectFileTree tree = host.getLocalGraph().getProjectTree();
        if (!next.isEmpty() && tree.renameEntry(renamingEntryId, next)) {
            host.syncGraphToServer();
            host.showToast("已重命名为：" + next);
        }
        cancelRename();
    }

    void cancelRename() {
        renamingEntryId = null;
        if (renameBox != null) {
            renameBox.setVisible(false);
            renameBox.setFocused(false);
        }
    }

    private int listTop() {
        return panelTop + 66;
    }

    private int listBottom() {
        return panelTop + panelHeight - (isRenaming() ? 24 : 4);
    }

    void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        // 标题栏
        gui.fill(panelLeft, panelTop, panelLeft + panelWidth, panelTop + 14, 0xFF3E2D1E);
        gui.drawString(font, "项目结构", panelLeft + 5, panelTop + 3, 0xFFF2D272, false);

        addFileBtn.render(gui, mouseX, mouseY, partialTick);
        addFolderBtn.render(gui, mouseX, mouseY, partialTick);
        copyBtn.render(gui, mouseX, mouseY, partialTick);
        pasteBtn.render(gui, mouseX, mouseY, partialTick);
        cloneBtn.render(gui, mouseX, mouseY, partialTick);
        renameBtn.render(gui, mouseX, mouseY, partialTick);
        deleteBtn.render(gui, mouseX, mouseY, partialTick);

        int top = listTop();
        int bot = listBottom();
        gui.fill(panelLeft + 3, top - 1, panelLeft + panelWidth - 3, bot, 0xFF1F2126);

        ProjectFileTree tree = host.getLocalGraph().getProjectTree();
        List<ProjectFileTree.VisibleRow> rows = tree.getVisibleRows();
        String activeId = tree.getActiveFileId();
        int maxScroll = Math.max(0, rows.size() * ROW_H - Math.max(1, bot - top));
        scroll = Math.max(0, Math.min(scroll, maxScroll));

        gui.enableScissor(panelLeft + 3, top, panelLeft + panelWidth - 3, bot);
        for (int i = 0; i < rows.size(); i++) {
            int ry = top + i * ROW_H - scroll;
            if (ry + ROW_H < top || ry > bot) continue;
            ProjectFileTree.VisibleRow vr = rows.get(i);
            ProjectFileTree.Entry e = vr.entry();
            boolean isActive = !e.folder && e.id.equals(activeId);
            boolean isSelected = e.id.equals(selectedEntryId);
            boolean hovered = mouseX >= panelLeft + 3 && mouseX <= panelLeft + panelWidth - 3
                    && mouseY >= Math.max(top, ry) && mouseY < Math.min(bot, ry + ROW_H);

            if (isActive) {
                gui.fill(panelLeft + 3, ry, panelLeft + panelWidth - 3, ry + ROW_H, 0xFF2F3B2E);
                gui.fill(panelLeft + 3, ry, panelLeft + 5, ry + ROW_H, 0xFF7BE09C);
            } else if (isSelected) {
                gui.fill(panelLeft + 3, ry, panelLeft + panelWidth - 3, ry + ROW_H, 0xFF343946);
            } else if (hovered) {
                gui.fill(panelLeft + 3, ry, panelLeft + panelWidth - 3, ry + ROW_H, 0xFF2B2E36);
            }

            int indent = 6 + Math.min(4, vr.depth()) * 9;
            String icon = e.folder ? (e.expanded ? "▼ " : "▶ ") : "• ";
            int iconCol = e.folder ? 0xFFD9A648 : (isActive ? 0xFF7BE09C : 0xFF8FB8E8);
            gui.drawString(font, icon, panelLeft + indent, ry + 4, iconCol, false);

            int textX = panelLeft + indent + font.width(icon);
            int maxW = Math.max(16, (panelLeft + panelWidth - 6) - textX);
            String name = font.plainSubstrByWidth(e.name, maxW);
            int nameCol = isActive ? 0xFFFFFFFF : (e.folder ? 0xFFE6CFA0 : 0xFFCFCAC0);
            gui.drawString(font, name, textX, ry + 4, nameCol, false);
        }
        gui.disableScissor();

        if (isRenaming()) {
            renameBox.render(gui, mouseX, mouseY, partialTick);
        }
    }

    boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (isRenaming()) {
            if (renameBox.mouseClicked(mouseX, mouseY, button)) {
                return true;
            }
            commitRename();
        }
        if (addFileBtn.mouseClicked(mouseX, mouseY, button)) return true;
        if (addFolderBtn.mouseClicked(mouseX, mouseY, button)) return true;
        if (copyBtn.mouseClicked(mouseX, mouseY, button)) return true;
        if (pasteBtn.mouseClicked(mouseX, mouseY, button)) return true;
        if (cloneBtn.mouseClicked(mouseX, mouseY, button)) return true;
        if (renameBtn.mouseClicked(mouseX, mouseY, button)) return true;
        if (deleteBtn.mouseClicked(mouseX, mouseY, button)) return true;

        int top = listTop();
        int bot = listBottom();
        if (mouseX >= panelLeft + 3 && mouseX <= panelLeft + panelWidth - 3
                && mouseY >= top && mouseY <= bot) {
            focused = true;
            NodeGraph g = host.getLocalGraph();
            ProjectFileTree tree = g.getProjectTree();
            List<ProjectFileTree.VisibleRow> rows = tree.getVisibleRows();
            int idx = (int) ((mouseY - top + scroll) / ROW_H);
            if (button == 0) {
                if (idx >= 0 && idx < rows.size()) {
                    ProjectFileTree.Entry e = rows.get(idx).entry();
                    selectedEntryId = e.id;
                    if (e.folder) {
                        tree.toggleExpand(e.id);
                        host.syncGraphToServer();
                    } else {
                        if (tree.switchActiveFile(g, e.id)) {
                            host.onProjectFileSwitched();
                            host.syncGraphToServer();
                            host.showToast("已切换电路文件：" + e.name);
                        }
                    }
                    return true;
                }
                return true;
            }
            if (button == 1) {
                List<TerminalContextMenuOverlay.MenuItem> items = new ArrayList<>();
                if (idx >= 0 && idx < rows.size()) {
                    ProjectFileTree.Entry e = rows.get(idx).entry();
                    selectedEntryId = e.id;
                    String pasteTarget = e.folder ? e.id : e.parentId;
                    items.add(new TerminalContextMenuOverlay.MenuItem("复制", this::copySelected));
                    if (CLIPBOARD != null) {
                        items.add(new TerminalContextMenuOverlay.MenuItem("粘贴", () -> pasteIntoFolder(pasteTarget)));
                    }
                    if (!e.folder) {
                        items.add(new TerminalContextMenuOverlay.MenuItem("智能克隆", this::cloneSelected));
                    } else {
                        items.add(new TerminalContextMenuOverlay.MenuItem("+ 新建文件", () -> createFileIn(e.id)));
                        items.add(new TerminalContextMenuOverlay.MenuItem("+ 新建目录", () -> createFolderIn(e.id)));
                    }
                    items.add(new TerminalContextMenuOverlay.MenuItem("重命名", this::beginRenameSelected));
                    items.add(new TerminalContextMenuOverlay.MenuItem("删除", this::deleteSelected));
                } else {
                    if (CLIPBOARD != null) {
                        items.add(new TerminalContextMenuOverlay.MenuItem("粘贴到根目录", () -> pasteIntoFolder(ProjectFileTree.ROOT_ID)));
                    }
                    items.add(new TerminalContextMenuOverlay.MenuItem("+ 新建文件", () -> createFileIn(ProjectFileTree.ROOT_ID)));
                    items.add(new TerminalContextMenuOverlay.MenuItem("+ 新建目录", () -> createFolderIn(ProjectFileTree.ROOT_ID)));
                }
                host.openContextMenu((int) mouseX, (int) mouseY, items);
                return true;
            }
        }
        return false;
    }

    boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (mouseX >= panelLeft && mouseX <= panelLeft + panelWidth
                && mouseY >= listTop() && mouseY <= listBottom()) {
            scroll -= (int) Math.round(delta * ROW_H * 2);
            return true;
        }
        return false;
    }

    boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (!isRenaming()) return false;
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            commitRename();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            cancelRename();
            return true;
        }
        return renameBox.keyPressed(keyCode, scanCode, modifiers);
    }

    boolean charTyped(char codePoint, int modifiers) {
        return isRenaming() && renameBox.charTyped(codePoint, modifiers);
    }
}
