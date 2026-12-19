package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.gui.widget.CreateStyleButton;

import com.minecart.create_electronic_revolution.computer.graph.GraphNode;
import com.minecart.create_electronic_revolution.computer.graph.GroupTreeData;
import com.minecart.create_electronic_revolution.computer.graph.NodeGraph;
import com.minecart.create_electronic_revolution.computer.graph.NodeType;
import com.minecart.create_electronic_revolution.init.blockentity.rack.ControlTerminalBlockEntity;
import com.minecart.create_electronic_revolution.wireless.WirelessNetworkManager;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import com.minecart.create_electronic_revolution.gui.widget.CreateStyleEditBox;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 统一分类分组管理浮层（支持 变量 / 封装模块 / 无线网络设备 三大标签 + 5 层折叠分组树）。
 */
final class TerminalGroupManagerOverlay {

    private static final int PANEL_W = 316;
    private static final int PANEL_H = 206;
    private static final int VISIBLE_ROWS = 6;

    private final ControlTerminalScreen host;

    private boolean open = false;
    private int activeTab = 0; // 0=变量, 1=封装, 2=网络
    private int listScroll = 0;

    private int leftPos;
    private int topPos;
    private int imageWidth;
    private int imageHeight;

    private CreateStyleButton tabVarBtn;
    private CreateStyleButton tabModBtn;
    private CreateStyleButton tabNetBtn;
    private CreateStyleButton addRootBtn;
    private EditBox nameBox;
    private EditBox valueBox;
    private CreateStyleEditBox searchBox;
    private CreateStyleButton createAssignBtn;
    private CreateStyleButton closeBtn;
    private final TerminalContextMenuOverlay listCtxMenu = new TerminalContextMenuOverlay();

    TerminalGroupManagerOverlay(ControlTerminalScreen host) {
        this.host = host;
    }

    void init(Font font, int leftPos, int topPos, int imageWidth, int imageHeight) {
        this.leftPos = leftPos;
        this.topPos = topPos;
        this.imageWidth = imageWidth;
        this.imageHeight = imageHeight;

        int vx = leftPos + (imageWidth - PANEL_W) / 2;
        int vy = topPos + (imageHeight - PANEL_H) / 2;

        this.tabVarBtn = new CreateStyleButton(vx + 8, vy + 23, 56, 16, Component.literal("变量分组"),
                b -> switchTab(0), CreateStyleButton.Style.WOOD);
        this.tabModBtn = new CreateStyleButton(vx + 68, vy + 23, 56, 16, Component.literal("封装分组"),
                b -> switchTab(1), CreateStyleButton.Style.WOOD);
        this.tabNetBtn = new CreateStyleButton(vx + 128, vy + 23, 56, 16, Component.literal("网络设备"),
                b -> switchTab(2), CreateStyleButton.Style.WOOD);
        this.addRootBtn = new CreateStyleButton(vx + 244, vy + 23, 64, 16, Component.literal("+ 新建组"), b -> {
            String name = nameBox.getValue().trim();
            GroupTreeData tree = activeTree();
            GroupTreeData.GroupNode created = tree.createGroup(null, name.isEmpty() ? null : name);
            if (created != null) {
                host.syncGraphToServer();
                host.rebuildPaletteButtons();
                host.showToast("已新建分组：" + created.name);
            }
        }, CreateStyleButton.Style.BRASS);

        this.nameBox = new CreateStyleEditBox(font, vx + 10, vy + 45, 114, 16, Component.literal("名称/组名")).withPlaceholder("名称 / 组名");
        this.nameBox.setMaxLength(24);
        this.nameBox.setValue("x");
        this.valueBox = new CreateStyleEditBox(font, vx + 130, vy + 45, 76, 16, Component.literal("数值")).withPlaceholder("数值");
        this.valueBox.setMaxLength(16);
        this.valueBox.setValue("0");
        this.createAssignBtn = new CreateStyleButton(vx + 212, vy + 44, 96, 18, Component.literal("创建 / 赋值变量"),
                b -> commitVariableCreateOrAssign(), CreateStyleButton.Style.BRASS);
        this.searchBox = new CreateStyleEditBox(font, vx + 188, vy + 61, 118, 14, Component.literal("搜索栏内"))
                .withPlaceholder("搜索本栏...");
        this.searchBox.setMaxLength(32);
        this.searchBox.setResponder(s -> this.listScroll = 0);
        this.closeBtn = new CreateStyleButton(vx + 124, vy + 183, 68, 18, Component.literal("关闭"), b -> {
            open = false;
            listCtxMenu.close();
            host.refreshSettingsWidgets();
        }, CreateStyleButton.Style.WOOD);

        switchTab(this.activeTab);
    }

    boolean isOpen() {
        return open;
    }

    int getActiveTab() {
        return activeTab;
    }

    void open(int tab) {
        this.open = true;
        switchTab(tab);
    }

    void close() {
        this.open = false;
        this.listCtxMenu.close();
    }

    void tick() {
        if (nameBox != null) {
            nameBox.tick();
        }
        if (valueBox != null) {
            valueBox.tick();
        }
        if (searchBox != null) {
            searchBox.tick();
        }
    }

    void switchTab(int tab) {
        this.activeTab = Math.max(0, Math.min(2, tab));
        this.listScroll = 0;
        if (tabVarBtn != null) tabVarBtn.setSelected(activeTab == 0);
        if (tabModBtn != null) tabModBtn.setSelected(activeTab == 1);
        if (tabNetBtn != null) tabNetBtn.setSelected(activeTab == 2);
        if (nameBox != null) {
            nameBox.setFocused(true);
            if (activeTab != 0 && "x".equals(nameBox.getValue())) {
                nameBox.setValue("");
            }
        }
        if (valueBox != null) {
            valueBox.setFocused(false);
        }
        if (searchBox != null) {
            searchBox.setFocused(false);
            searchBox.setValue("");
        }
        listCtxMenu.close();
    }

    private GroupTreeData activeTree() {
        NodeGraph localGraph = host.getLocalGraph();
        return switch (activeTab) {
            case 1 -> localGraph.getModuleGroups();
            case 2 -> localGraph.getNetworkGroups();
            default -> localGraph.getVariableGroups();
        };
    }

    private void commitVariableCreateOrAssign() {
        String name = nameBox.getValue().trim();
        if (name.isEmpty()) {
            host.showToast("请输入变量名");
            return;
        }
        double val = 0.0;
        try {
            String raw = valueBox.getValue().trim();
            if (!raw.isEmpty()) {
                val = Double.parseDouble(raw);
            }
        } catch (NumberFormatException e) {
            host.showToast("数值格式无效");
            return;
        }
        host.getLocalGraph().setVariable(name, val);
        host.syncGraphToServer();
        host.showToast("变量 $" + name + " = " + ControlTerminalScreen.formatValue(val));
    }

    private String searchQuery() {
        return searchBox == null ? "" : searchBox.getValue().trim().toLowerCase();
    }

    private List<GroupTreeData.FlatRow> collectFlatRows() {
        NodeGraph localGraph = host.getLocalGraph();
        String q = searchQuery();
        if (activeTab == 0) {
            List<String> keys = new ArrayList<>();
            java.util.Set<String> seen = new java.util.HashSet<>();
            for (Map.Entry<String, double[]> e : host.collectVariableEntries()) {
                String k = e.getKey();
                seen.add(k);
                if (q.isEmpty() || k.toLowerCase().contains(q)) {
                    keys.add(k);
                }
            }
            // 追加计算机中其他 .cer 文件里的变量，便于一键导入/读取/写入
            for (Map.Entry<String, String> e : host.collectOtherFileVariables().entrySet()) {
                String k = e.getKey();
                String fname = e.getValue() == null ? "" : e.getValue();
                if (!seen.contains(k) && (q.isEmpty() || k.toLowerCase().contains(q) || fname.toLowerCase().contains(q))) {
                    keys.add(k);
                }
            }
            return filterRowsIfSearching(localGraph.getVariableGroups().flatten(keys), q);
        }
        if (activeTab == 1) {
            List<String> keys = new ArrayList<>();
            for (GraphNode m : localGraph.getModuleLibrary()) {
                if (m.moduleId != null && !m.moduleId.isEmpty()) {
                    String title = (m.textParam == null ? "" : m.textParam).toLowerCase();
                    if (q.isEmpty() || title.contains(q) || m.moduleId.toLowerCase().contains(q)) {
                        keys.add(m.moduleId);
                    }
                }
            }
            return filterRowsIfSearching(localGraph.getModuleGroups().flatten(keys), q);
        }
        ControlTerminalBlockEntity be = host.getMenu().getBlockEntity();
        List<String> keys = new ArrayList<>();
        if (be != null) {
            for (WirelessNetworkManager.NetworkDeviceInfo d : be.getNetworkDevices()) {
                String lbl = d.label() == null ? "" : d.label().toLowerCase();
                String freq = d.frequency() == null ? "" : d.frequency().toLowerCase();
                if (q.isEmpty() || lbl.contains(q) || freq.contains(q)) {
                    keys.add(d.deviceKey());
                }
            }
        }
        return filterRowsIfSearching(localGraph.getNetworkGroups().flatten(keys), q);
    }

    private static List<GroupTreeData.FlatRow> filterRowsIfSearching(List<GroupTreeData.FlatRow> raw, String q) {
        if (q.isEmpty()) return raw;
        List<GroupTreeData.FlatRow> out = new ArrayList<>();
        for (GroupTreeData.FlatRow r : raw) {
            if (!r.isGroup() || r.groupItemCount() > 0) {
                out.add(r);
            }
        }
        return out;
    }

    boolean mouseScrolled(double delta) {
        if (!open) return false;
        int totalRows = collectFlatRows().size();
        int maxScroll = Math.max(0, totalRows - VISIBLE_ROWS);
        listScroll = Math.max(0, Math.min(maxScroll, listScroll + (delta > 0 ? -1 : 1)));
        return true;
    }

    boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!open) return false;
        if (listCtxMenu.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (addRootBtn.mouseClicked(mouseX, mouseY, button)
                || closeBtn.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (searchBox != null && searchBox.mouseClicked(mouseX, mouseY, button)) {
            searchBox.setFocused(true);
            nameBox.setFocused(false);
            valueBox.setFocused(false);
            return true;
        }
        if (nameBox.mouseClicked(mouseX, mouseY, button)) {
            nameBox.setFocused(true);
            valueBox.setFocused(false);
            if (searchBox != null) searchBox.setFocused(false);
            return true;
        }
        if (activeTab == 0 && valueBox.mouseClicked(mouseX, mouseY, button)) {
            valueBox.setFocused(true);
            nameBox.setFocused(false);
            if (searchBox != null) searchBox.setFocused(false);
            return true;
        }
        if (activeTab == 0 && createAssignBtn.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        int vx = leftPos + (imageWidth - PANEL_W) / 2;
        int vy = topPos + (imageHeight - PANEL_H) / 2;
        int listTop = vy + 78;
        if (button == 1 && mouseX >= vx + 8 && mouseX <= vx + PANEL_W - 8
                && mouseY >= listTop - 2 && mouseY <= listTop + 98) {
            openListContextMenu((int) mouseX, (int) mouseY);
            return true;
        }
        if (button == 0 && handleRowClick(mouseX, mouseY)) {
            return true;
        }
        if (mouseX < vx || mouseX > vx + PANEL_W || mouseY < vy || mouseY > vy + PANEL_H) {
            open = false;
            listCtxMenu.close();
            host.refreshSettingsWidgets();
        }
        return true;
    }

    private void openListContextMenu(int mx, int my) {
        GroupTreeData tree = activeTree();
        List<TerminalContextMenuOverlay.MenuItem> items = new ArrayList<>();
        items.add(new TerminalContextMenuOverlay.MenuItem("全部展开", () -> {
            tree.setAllCollapsed(false);
            host.rebuildPaletteButtons();
            host.showToast("已展开本栏全部分组");
        }));
        items.add(new TerminalContextMenuOverlay.MenuItem("全部折叠", () -> {
            tree.setAllCollapsed(true);
            host.rebuildPaletteButtons();
            host.showToast("已折叠本栏全部分组");
        }));
        if (searchBox != null && !searchBox.getValue().isEmpty()) {
            items.add(new TerminalContextMenuOverlay.MenuItem("清空搜索", () -> {
                searchBox.setValue("");
                listScroll = 0;
            }));
        }
        items.add(new TerminalContextMenuOverlay.MenuItem("+ 新建分组", () -> {
            GroupTreeData.GroupNode g = tree.createGroup(null, null);
            if (g != null) {
                host.syncGraphToServer();
                host.rebuildPaletteButtons();
                host.showToast("已新建分组：" + g.name);
            }
        }));
        listCtxMenu.open(mx, my, leftPos + imageWidth, topPos + imageHeight, items);
    }

    boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (!open) return false;
        if (listCtxMenu.keyPressed(keyCode)) return true;
        if (keyCode == 256) {
            if (searchBox != null && searchBox.isFocused() && !searchBox.getValue().isEmpty()) {
                searchBox.setValue("");
                return true;
            }
            open = false;
            host.refreshSettingsWidgets();
            return true;
        }
        if (searchBox != null && searchBox.isFocused()) {
            return searchBox.keyPressed(keyCode, scanCode, modifiers) || true;
        }
        if (keyCode == 257 || keyCode == 335) {
            if (activeTab == 0) {
                commitVariableCreateOrAssign();
            } else {
                String gname = nameBox.getValue().trim();
                GroupTreeData.GroupNode created = activeTree().createGroup(null, gname.isEmpty() ? null : gname);
                if (created != null) {
                    host.syncGraphToServer();
                    host.rebuildPaletteButtons();
                    host.showToast("已新建分组：" + created.name);
                }
            }
            return true;
        }
        if (nameBox.isFocused()) {
            return nameBox.keyPressed(keyCode, scanCode, modifiers) || true;
        }
        if (valueBox.isFocused()) {
            return valueBox.keyPressed(keyCode, scanCode, modifiers) || true;
        }
        return true;
    }

    boolean charTyped(char codePoint, int modifiers) {
        if (!open) return false;
        if (searchBox != null && searchBox.isFocused()) {
            return searchBox.charTyped(codePoint, modifiers);
        }
        if (nameBox.isFocused()) {
            return nameBox.charTyped(codePoint, modifiers);
        }
        if (valueBox.isFocused()) {
            return valueBox.charTyped(codePoint, modifiers);
        }
        return true;
    }

    private boolean handleRowClick(double mouseX, double mouseY) {
        int vx = leftPos + (imageWidth - PANEL_W) / 2;
        int vy = topPos + (imageHeight - PANEL_H) / 2;
        int listTop = vy + 78;
        int rowH = 16;
        List<GroupTreeData.FlatRow> rows = collectFlatRows();
        GroupTreeData tree = activeTree();
        NodeGraph localGraph = host.getLocalGraph();

        for (int i = 0; i < VISIBLE_ROWS; i++) {
            int idx = listScroll + i;
            if (idx >= rows.size()) break;
            int ry = listTop + i * rowH;
            if (mouseY >= ry && mouseY < ry + rowH - 1) {
                GroupTreeData.FlatRow row = rows.get(idx);
                if (row.isGroup() && row.group() != null) {
                    GroupTreeData.GroupNode grp = row.group();
                    if (mouseX >= vx + 194 && mouseX <= vx + 220) {
                        if (tree.getGroupDepth(grp.id) < GroupTreeData.MAX_DEPTH) {
                            String subName = nameBox.getValue().trim();
                            GroupTreeData.GroupNode sub = tree.createGroup(grp.id, subName.isEmpty() ? null : subName);
                            if (sub != null) {
                                host.syncGraphToServer();
                                host.rebuildPaletteButtons();
                                host.showToast("已建子组：" + sub.name);
                            }
                        } else {
                            host.showToast("已达最大 5 层嵌套深度");
                        }
                        return true;
                    }
                    if (mouseX >= vx + 224 && mouseX <= vx + 246) {
                        String newName = nameBox.getValue().trim();
                        if (!newName.isEmpty() && tree.renameGroup(grp.id, newName)) {
                            host.syncGraphToServer();
                            host.rebuildPaletteButtons();
                            host.showToast("组已改名为：" + newName);
                        } else {
                            nameBox.setValue(grp.name);
                            nameBox.setFocused(true);
                            host.showToast("请在输入框输入新组名后再点「名」");
                        }
                        return true;
                    }
                    if (mouseX >= vx + 250 && mouseX <= vx + 272) {
                        tree.ungroup(grp.id);
                        host.syncGraphToServer();
                        host.rebuildPaletteButtons();
                        host.showToast("已解散分组：" + grp.name);
                        return true;
                    }
                    if (mouseX >= vx + 276 && mouseX <= vx + 298) {
                        tree.deleteGroup(grp.id);
                        host.syncGraphToServer();
                        host.rebuildPaletteButtons();
                        host.showToast("已删除分组：" + grp.name);
                        return true;
                    }
                    tree.toggleCollapse(grp.id);
                    host.rebuildPaletteButtons();
                    return true;
                }

                String key = row.itemKey();
                if (key == null) return false;
                if (mouseX >= vx + 166 && mouseX <= vx + 190) {
                    String dest = tree.cycleItemGroup(key);
                    if (dest == null) {
                        host.showToast("请先点右上角「+ 新建组」创建分组");
                    } else {
                        host.syncGraphToServer();
                        host.rebuildPaletteButtons();
                        host.showToast("已移至：" + dest);
                    }
                    return true;
                }

                if (activeTab == 0) {
                    double curVal = 0.0;
                    for (Map.Entry<String, double[]> e : host.collectVariableEntries()) {
                        if (e.getKey().equals(key)) {
                            curVal = e.getValue()[1];
                            break;
                        }
                    }
                    if (mouseX >= vx + 194 && mouseX <= vx + 222) {
                        if (host.collectOtherFileVariables().containsKey(key)) {
                            host.getLocalGraph().setVariable(key, 0.0);
                            host.syncGraphToServer();
                            host.showToast("已导入变量 $" + key + " 到当前文件");
                            return true;
                        }
                        nameBox.setValue(key);
                        valueBox.setValue(ControlTerminalScreen.formatValue(curVal));
                        valueBox.setFocused(true);
                        nameBox.setFocused(false);
                        return true;
                    }
                    if (mouseX >= vx + 226 && mouseX <= vx + 248) {
                        host.spawnVarNodeFromManager(NodeType.VAR_GET, key);
                        return true;
                    }
                    if (mouseX >= vx + 252 && mouseX <= vx + 274) {
                        host.spawnVarNodeFromManager(NodeType.VAR_SET, key);
                        return true;
                    }
                    if (mouseX >= vx + 278 && mouseX <= vx + 300) {
                        localGraph.removeVariable(key);
                        host.syncGraphToServer();
                        host.showToast("已删除变量 $" + key);
                        return true;
                    }
                } else if (activeTab == 1) {
                    GraphNode mod = localGraph.findModule(key);
                    if (mod == null) return false;
                    if (mouseX >= vx + 194 && mouseX <= vx + 226) {
                        open = false;
                        host.refreshSettingsWidgets();
                        host.placeLibraryModuleOnCanvas(mod);
                        return true;
                    }
                    if (mouseX >= vx + 230 && mouseX <= vx + 262) {
                        open = false;
                        host.refreshSettingsWidgets();
                        host.openModuleEditor(mod.copy(), null);
                        return true;
                    }
                    if (mouseX >= vx + 266 && mouseX <= vx + 298) {
                        localGraph.removeModuleFromLibrary(key);
                        host.syncGraphToServer();
                        host.rebuildPaletteButtons();
                        host.showToast("已删除封装模块");
                        return true;
                    }
                } else {
                    ControlTerminalBlockEntity be = host.getMenu().getBlockEntity();
                    if (be == null) return false;
                    WirelessNetworkManager.NetworkDeviceInfo dev = null;
                    for (WirelessNetworkManager.NetworkDeviceInfo d : be.getNetworkDevices()) {
                        if (d.deviceKey().equals(key)) {
                            dev = d;
                            break;
                        }
                    }
                    if (dev == null) return false;
                    if (mouseX >= vx + 194 && mouseX <= vx + 242) {
                        host.spawnNetworkDeviceNode(NodeType.NET_DEVICE_READ, dev);
                        return true;
                    }
                    if (mouseX >= vx + 248 && mouseX <= vx + 298) {
                        host.spawnNetworkDeviceNode(NodeType.NET_DEVICE_ACTUATE, dev);
                        return true;
                    }
                }
            }
        }
        return false;
    }

    void render(GuiGraphics gui, Font font, int mouseX, int mouseY, float partialTick) {
        if (!open) return;
        gui.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0x88000000);
        int vx = leftPos + (imageWidth - PANEL_W) / 2;
        int vy = topPos + (imageHeight - PANEL_H) / 2;

        gui.fill(vx - 2, vy - 2, vx + PANEL_W + 2, vy + PANEL_H + 2, ControlTerminalScreen.COL_WOOD_OUTER);
        gui.fill(vx - 1, vy - 1, vx + PANEL_W + 1, vy + PANEL_H + 1, ControlTerminalScreen.COL_WOOD_LIGHT);
        gui.fill(vx, vy, vx + PANEL_W, vy + PANEL_H, ControlTerminalScreen.COL_WOOD_PANEL);
        gui.fill(vx, vy, vx + PANEL_W, vy + 20, ControlTerminalScreen.COL_PARCHMENT_MID);
        gui.fill(vx, vy + 19, vx + PANEL_W, vy + 20, ControlTerminalScreen.COL_WOOD_OUTER);
        String headerTitle = switch (activeTab) {
            case 1 -> "封装模块 — 分组管理（支持 5 层嵌套）";
            case 2 -> "网络设备 — 分组管理（读取信息 / 远程操作）";
            default -> "变量 — 管理与分组（创建 / 赋值 / 5 层分组）";
        };
        gui.drawString(font, headerTitle, vx + 10, vy + 6, 0xFF3A2618, false);

        String subHint = switch (activeTab) {
            case 1 -> "当前分类：封装模块库";
            case 2 -> "当前分类：无线网络设备";
            default -> "当前分类：变量列表";
        };
        gui.drawString(font, subHint, vx + 10, vy + 27, 0xFFE6CFA0, false);
        addRootBtn.render(gui, mouseX, mouseY, partialTick);

        nameBox.render(gui, mouseX, mouseY, partialTick);
        if (activeTab == 0) {
            valueBox.render(gui, mouseX, mouseY, partialTick);
            createAssignBtn.render(gui, mouseX, mouseY, partialTick);
        } else {
            gui.drawString(font, "← 输入组名后点「+ 新建组」或组行「++」「名」", vx + 130, vy + 49, 0xFFD9CCB2, false);
        }

        gui.drawString(font, "树形分组列表 (右键菜单)", vx + 10, vy + 64, 0xFFF2D272, false);
        if (searchBox != null) searchBox.render(gui, mouseX, mouseY, partialTick);
        int listTop = vy + 78;
        gui.fill(vx + 8, listTop - 2, vx + PANEL_W - 8, listTop + 98, ControlTerminalScreen.COL_WOOD_WELL);

        List<GroupTreeData.FlatRow> rows = collectFlatRows();
        GroupTreeData tree = activeTree();
        NodeGraph localGraph = host.getLocalGraph();
        if (rows.isEmpty()) {
            String emptyHint = switch (activeTab) {
                case 1 -> "暂无封装模块，可先新建分组或封装电路模块";
                case 2 -> "暂无无线设备（在机柜旁放置电波中枢自动扫描，或用网络连接器右键终端绑定）";
                default -> "暂无变量，请在上方输入名称与数值后点击「创建 / 赋值变量」";
            };
            gui.drawString(font, emptyHint, vx + 14, listTop + 40, 0xFFAFA89C, false);
        } else {
            int maxScroll = Math.max(0, rows.size() - VISIBLE_ROWS);
            if (listScroll > maxScroll) listScroll = maxScroll;

            Map<String, Double> varValMap = new HashMap<>();
            if (activeTab == 0) {
                for (Map.Entry<String, double[]> e : host.collectVariableEntries()) {
                    varValMap.put(e.getKey(), e.getValue()[1]);
                }
            }
            Map<String, String> otherFileVars = (activeTab == 0) ? host.collectOtherFileVariables() : Map.of();
            Map<String, WirelessNetworkManager.NetworkDeviceInfo> devMap = new HashMap<>();
            if (activeTab == 2 && host.getMenu().getBlockEntity() != null) {
                for (WirelessNetworkManager.NetworkDeviceInfo d : host.getMenu().getBlockEntity().getNetworkDevices()) {
                    devMap.put(d.deviceKey(), d);
                }
            }

            for (int i = 0; i < VISIBLE_ROWS; i++) {
                int idx = listScroll + i;
                if (idx >= rows.size()) break;
                int ry = listTop + i * 16;
                GroupTreeData.FlatRow row = rows.get(idx);
                int indent = Math.min(4, row.depth()) * 8;

                if (row.isGroup() && row.group() != null) {
                    GroupTreeData.GroupNode grp = row.group();
                    gui.fill(vx + 10, ry, vx + PANEL_W - 10, ry + 15, 0xFF4B3728);
                    gui.fill(vx + 10, ry, vx + 12, ry + 15, ControlTerminalScreen.COL_BRASS_ACCENT);
                    String gLabel = (grp.collapsed ? "▶ " : "▼ ") + grp.name + " (" + row.groupItemCount() + ")";
                    if (gLabel.length() > 18) gLabel = gLabel.substring(0, 18) + "..";
                    gui.drawString(font, gLabel, vx + 14 + indent, ry + 4, ControlTerminalScreen.COL_SELECT_GOLD, false);

                    boolean canSub = tree.getGroupDepth(grp.id) < GroupTreeData.MAX_DEPTH;
                    drawMiniPill(gui, font, vx + 194, ry + 1, 26, 13, "++", mouseX, mouseY, canSub ? 0xFF3E5E48 : 0xFF383838);
                    drawMiniPill(gui, font, vx + 224, ry + 1, 22, 13, "名", mouseX, mouseY, 0xFF5A4A30);
                    drawMiniPill(gui, font, vx + 250, ry + 1, 22, 13, "散", mouseX, mouseY, 0xFF4E4A66);
                    drawMiniPill(gui, font, vx + 276, ry + 1, 22, 13, "×", mouseX, mouseY, 0xFF6B3532);
                } else if (row.itemKey() != null) {
                    String key = row.itemKey();
                    gui.fill(vx + 10, ry, vx + PANEL_W - 10, ry + 15, (i % 2 == 0) ? 0xFF3A291F : 0xFF33241B);
                    drawMiniPill(gui, font, vx + 166, ry + 1, 24, 13, "组", mouseX, mouseY, 0xFF4C4338);

                    if (activeTab == 0) {
                        String otherSrc = otherFileVars.get(key);
                        if (otherSrc != null) {
                            String shortSrc = otherSrc.length() > 6 ? otherSrc.substring(0, 6) + ".." : otherSrc;
                            String label = "§b[" + shortSrc + "] §f$" + key;
                            gui.drawString(font, font.plainSubstrByWidth(label, 148 - indent), vx + 14 + indent, ry + 4, 0xFFD8E6F2, false);

                            drawMiniPill(gui, font, vx + 194, ry + 1, 28, 13, "导入", mouseX, mouseY, 0xFF3E6A66);
                            drawMiniPill(gui, font, vx + 226, ry + 1, 22, 13, "读", mouseX, mouseY, 0xFF3B5A47);
                            drawMiniPill(gui, font, vx + 252, ry + 1, 22, 13, "写", mouseX, mouseY, 0xFF475066);
                        } else {
                            double val = varValMap.getOrDefault(key, 0.0);
                            String label = "$" + key + " = " + ControlTerminalScreen.formatValue(val);
                            if (label.length() > 16) label = label.substring(0, 16) + "..";
                            gui.drawString(font, label, vx + 14 + indent, ry + 4, 0xFFF2E6D0, false);

                            drawMiniPill(gui, font, vx + 194, ry + 1, 28, 13, "赋值", mouseX, mouseY, 0xFF5A4530);
                            drawMiniPill(gui, font, vx + 226, ry + 1, 22, 13, "读", mouseX, mouseY, 0xFF3B5A47);
                            drawMiniPill(gui, font, vx + 252, ry + 1, 22, 13, "写", mouseX, mouseY, 0xFF475066);
                            drawMiniPill(gui, font, vx + 278, ry + 1, 22, 13, "删", mouseX, mouseY, 0xFF6B3532);
                        }
                    } else if (activeTab == 1) {
                        GraphNode mod = localGraph.findModule(key);
                        String title = (mod != null && mod.textParam != null && !mod.textParam.isBlank()) ? mod.textParam : "封装模块";
                        if (title.length() > 16) title = title.substring(0, 16) + "..";
                        gui.drawString(font, title, vx + 14 + indent, ry + 4, 0xFFE6CFA0, false);

                        drawMiniPill(gui, font, vx + 194, ry + 1, 32, 13, "放置", mouseX, mouseY, 0xFF3B5A47);
                        drawMiniPill(gui, font, vx + 230, ry + 1, 32, 13, "编辑", mouseX, mouseY, 0xFF5A4530);
                        drawMiniPill(gui, font, vx + 266, ry + 1, 32, 13, "删", mouseX, mouseY, 0xFF6B3532);
                    } else {
                        WirelessNetworkManager.NetworkDeviceInfo dev = devMap.get(key);
                        if (dev != null) {
                            int iconX = vx + 12 + indent;
                            gui.fill(iconX - 4, ry + 5, iconX - 1, ry + 9, dev.online() ? 0xFF6CE896 : 0xFFE86C6C);
                            net.minecraft.world.item.ItemStack devIcon = ControlTerminalScreen.resolveDeviceIcon(dev);
                            if (!devIcon.isEmpty()) {
                                gui.pose().pushPose();
                                gui.pose().translate(iconX, ry + 1, 0.0F);
                                gui.pose().scale(0.75F, 0.75F, 1.0F);
                                gui.renderItem(devIcon, 0, 0);
                                gui.pose().popPose();
                            }
                            String devName = (dev.label() != null && !dev.label().isBlank()) ? dev.label() : dev.deviceType();
                            String idSuffix = (dev.frequency() != null && !dev.frequency().isBlank() && !dev.frequency().equals(devName))
                                    ? (" §8#" + dev.frequency()) : "";
                            String valSuffix = " §7=" + ControlTerminalScreen.formatValue(dev.liveValue());
                            int maxTextW = Math.max(40, (vx + 162) - (iconX + 14));
                            String lbl = font.plainSubstrByWidth(devName + idSuffix + valSuffix, maxTextW);
                            gui.drawString(font, lbl, iconX + 14, ry + 4, dev.online() ? 0xFF9BE8B4 : 0xFFE89B90, false);

                            drawMiniPill(gui, font, vx + 194, ry + 1, 48, 13, "读信息", mouseX, mouseY, 0xFF3B5A47);
                            drawMiniPill(gui, font, vx + 248, ry + 1, 50, 13, "操作设备", mouseX, mouseY, 0xFF5A4530);
                        }
                    }
                }
            }
        }
        closeBtn.render(gui, mouseX, mouseY, partialTick);
        listCtxMenu.render(gui, font, mouseX, mouseY);
    }

    private static void drawMiniPill(GuiGraphics gui, Font font, int x, int y, int w, int h,
                                     String text, int mx, int my, int baseCol) {
        boolean hov = mx >= x && mx <= x + w && my >= y && my <= y + h;
        gui.fill(x, y, x + w, y + h, hov ? ControlTerminalScreen.COL_BRASS_ACCENT : baseCol);
        int tw = font.width(text);
        gui.drawString(font, text, x + (w - tw) / 2, y + 3, hov ? 0xFF2B1C14 : 0xFFF2E6D0, false);
    }
}
