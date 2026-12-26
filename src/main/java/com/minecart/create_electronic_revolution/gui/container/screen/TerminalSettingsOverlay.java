package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.gui.widget.CreateStyleButton;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 控制终端编辑器设置弹窗（常规编辑器设置 + 自定义右键菜单配置）。
 */
final class TerminalSettingsOverlay {

    private static final int PANEL_W = 286;
    private static final int PANEL_H = 274;

    static final String[][] CONTEXT_MENU_OPTIONS = {
            {"label_box", "新建标签框"},
            {"sticky_note", "新建便签"},
            {"add_const", "添加常数"},
            {"var_panel", "变量管理面板"},
            {"var_get", "添加读取变量"},
            {"var_set", "添加写入变量"},
            {"module_ops", "封装模块操作"},
            {"routing_mode", "切换布线模式"},
            {"undo_redo", "撤销 / 重做"},
            {"open_settings", "打开界面设置"},
            {"node_focus", "定位居中节点"},
            {"node_select_rel", "选中上游/下游"},
            {"node_disconnect", "断开全部连线"}
    };

    private boolean open = false;
    private int activeTab = 0; // 0 = 常规设置, 1 = 右键菜单
    private int leftPos;
    private int topPos;
    private int imageWidth;
    private int imageHeight;
    private Runnable onStateChanged = () -> {};

    private CreateStyleButton tabGeneralBtn;
    private CreateStyleButton tabContextMenuBtn;

    // 常规设置按钮
    private CreateStyleButton mouseBtn;
    private CreateStyleButton fuseBtn;
    private CreateStyleButton wireColorBtn;
    private CreateStyleButton logicMathBtn;
    private CreateStyleButton signalPulseBtn;
    private CreateStyleButton relationBtn;
    private CreateStyleButton depthMinusBtn;
    private CreateStyleButton depthValueBtn;
    private CreateStyleButton depthPlusBtn;
    private CreateStyleButton replaceMismatchBtn;

    // 右键菜单自定义按钮
    private CreateStyleButton collapseBoxBtn;
    private final List<CreateStyleButton> contextOptionBtns = new ArrayList<>();
    private CreateStyleButton resetContextBtn;

    private CreateStyleButton closeBtn;

    void init(int leftPos, int topPos, int imageWidth, int imageHeight, Runnable onStateChanged) {
        this.leftPos = leftPos;
        this.topPos = topPos;
        this.imageWidth = imageWidth;
        this.imageHeight = imageHeight;
        this.onStateChanged = onStateChanged != null ? onStateChanged : () -> {};

        int sx = leftPos + (imageWidth - PANEL_W) / 2;
        int sy = topPos + (imageHeight - PANEL_H) / 2;

        this.tabGeneralBtn = new CreateStyleButton(sx + 10, sy + 24, 130, 17, Component.literal("常规设置"), b -> {
            this.activeTab = 0;
            refreshWidgets();
        }, CreateStyleButton.Style.WOOD);

        this.tabContextMenuBtn = new CreateStyleButton(sx + 146, sy + 24, 130, 17, Component.literal("右键菜单自定义"), b -> {
            this.activeTab = 1;
            refreshWidgets();
        }, CreateStyleButton.Style.WOOD);

        int gy = sy + 48;
        this.mouseBtn = new CreateStyleButton(sx + 136, gy, 138, 18, Component.empty(), b -> {
            if (Config.SPEC.isLoaded()) {
                Config.EDITOR_LEFT_DRAG_PANS.set(!Config.EDITOR_LEFT_DRAG_PANS.get());
                Config.SPEC.save();
            }
            refreshWidgets();
            this.onStateChanged.run();
        }, CreateStyleButton.Style.WOOD);

        this.fuseBtn = new CreateStyleButton(sx + 136, gy + 24, 138, 18, Component.empty(), b -> {
            if (Config.SPEC.isLoaded()) {
                Config.EDITOR_AUTO_FUSE_CONSTANT.set(!Config.EDITOR_AUTO_FUSE_CONSTANT.get());
                Config.SPEC.save();
            }
            refreshWidgets();
            this.onStateChanged.run();
        }, CreateStyleButton.Style.WOOD);

        this.wireColorBtn = new CreateStyleButton(sx + 136, gy + 48, 138, 18, Component.empty(), b -> {
            if (Config.SPEC.isLoaded()) {
                Config.EDITOR_OVERLAP_WIRE_COLOR.set(!Config.EDITOR_OVERLAP_WIRE_COLOR.get());
                Config.SPEC.save();
            }
            refreshWidgets();
            this.onStateChanged.run();
        }, CreateStyleButton.Style.WOOD);

        this.logicMathBtn = new CreateStyleButton(sx + 136, gy + 72, 138, 18, Component.empty(), b -> {
            if (Config.SPEC.isLoaded()) {
                int next = (Config.EDITOR_LOGIC_MATH_MODE.get() + 1) % 3;
                Config.EDITOR_LOGIC_MATH_MODE.set(next);
                Config.SPEC.save();
            }
            refreshWidgets();
            this.onStateChanged.run();
        }, CreateStyleButton.Style.WOOD);

        this.signalPulseBtn = new CreateStyleButton(sx + 136, gy + 96, 138, 18, Component.empty(), b -> {
            if (Config.SPEC.isLoaded()) {
                Config.EDITOR_SIGNAL_PULSES.set(!Config.EDITOR_SIGNAL_PULSES.get());
                Config.SPEC.save();
            }
            refreshWidgets();
            this.onStateChanged.run();
        }, CreateStyleButton.Style.WOOD);

        this.relationBtn = new CreateStyleButton(sx + 136, gy + 120, 138, 18, Component.empty(), b -> {
            if (Config.SPEC.isLoaded()) {
                Config.EDITOR_RELATION_HIGHLIGHT.set(!Config.EDITOR_RELATION_HIGHLIGHT.get());
                Config.SPEC.save();
            }
            refreshWidgets();
            this.onStateChanged.run();
        }, CreateStyleButton.Style.WOOD);

        this.depthMinusBtn = new CreateStyleButton(sx + 136, gy + 144, 24, 18, Component.literal("-"), b -> {
            if (Config.SPEC.isLoaded()) {
                int cur = Config.EDITOR_RELATION_DEPTH.get();
                int next = (cur <= 0) ? 12 : (cur - 1);
                Config.EDITOR_RELATION_DEPTH.set(next);
                Config.SPEC.save();
            }
            refreshWidgets();
            this.onStateChanged.run();
        }, CreateStyleButton.Style.WOOD);

        this.depthValueBtn = new CreateStyleButton(sx + 162, gy + 144, 86, 18, Component.empty(), b -> {
            if (Config.SPEC.isLoaded()) {
                int cur = Config.EDITOR_RELATION_DEPTH.get();
                Config.EDITOR_RELATION_DEPTH.set(cur == 0 ? 2 : 0);
                Config.SPEC.save();
            }
            refreshWidgets();
            this.onStateChanged.run();
        }, CreateStyleButton.Style.WOOD);

        this.depthPlusBtn = new CreateStyleButton(sx + 250, gy + 144, 24, 18, Component.literal("+"), b -> {
            if (Config.SPEC.isLoaded()) {
                int cur = Config.EDITOR_RELATION_DEPTH.get();
                int next = (cur >= 12) ? 0 : (cur + 1);
                Config.EDITOR_RELATION_DEPTH.set(next);
                Config.SPEC.save();
            }
            refreshWidgets();
            this.onStateChanged.run();
        }, CreateStyleButton.Style.WOOD);

        this.replaceMismatchBtn = new CreateStyleButton(sx + 136, gy + 168, 138, 18, Component.empty(), b -> {
            if (Config.SPEC.isLoaded()) {
                int next = (Config.EDITOR_REPLACE_MISMATCH_MODE.get() + 1) % 3;
                Config.EDITOR_REPLACE_MISMATCH_MODE.set(next);
                Config.SPEC.save();
            }
            refreshWidgets();
            this.onStateChanged.run();
        }, CreateStyleButton.Style.WOOD);

        // 右键菜单自定义页控件
        this.collapseBoxBtn = new CreateStyleButton(sx + 136, sy + 48, 138, 18, Component.empty(), b -> {
            if (Config.SPEC.isLoaded()) {
                Config.EDITOR_COLLAPSE_BOX_MENU.set(!Config.EDITOR_COLLAPSE_BOX_MENU.get());
                Config.SPEC.save();
            }
            refreshWidgets();
            this.onStateChanged.run();
        }, CreateStyleButton.Style.WOOD);

        this.contextOptionBtns.clear();
        int gridTop = sy + 74;
        int colW = 130;
        for (int i = 0; i < CONTEXT_MENU_OPTIONS.length; i++) {
            final String key = CONTEXT_MENU_OPTIONS[i][0];
            int col = i % 2;
            int row = i / 2;
            int bx = sx + 10 + col * (colW + 6);
            int by = gridTop + row * 20;
            CreateStyleButton optBtn = new CreateStyleButton(bx, by, colW, 17, Component.empty(), b -> {
                boolean cur = Config.isContextMenuItemVisible(key);
                Config.setContextMenuItemVisible(key, !cur);
                refreshWidgets();
                this.onStateChanged.run();
            }, CreateStyleButton.Style.WOOD);
            this.contextOptionBtns.add(optBtn);
        }

        this.resetContextBtn = new CreateStyleButton(sx + 10, sy + PANEL_H - 26, 78, 18, Component.literal("恢复默认"), b -> {
            Config.resetContextMenuConfig();
            refreshWidgets();
            this.onStateChanged.run();
        }, CreateStyleButton.Style.WOOD);

        this.closeBtn = new CreateStyleButton(sx + (PANEL_W - 66) / 2, sy + PANEL_H - 26, 66, 18, Component.literal("完成"), b -> {
            this.open = false;
            this.onStateChanged.run();
        }, CreateStyleButton.Style.BRASS);

        refreshWidgets();
    }

    boolean isOpen() {
        return open;
    }

    void open() {
        this.open = true;
        refreshWidgets();
    }

    void close() {
        this.open = false;
    }

    void toggle() {
        this.open = !this.open;
        if (this.open) {
            refreshWidgets();
        }
    }

    void refreshWidgets() {
        if (mouseBtn == null) return;
        tabGeneralBtn.setSelected(activeTab == 0);
        tabContextMenuBtn.setSelected(activeTab == 1);

        boolean leftPan = !Config.SPEC.isLoaded() || Config.EDITOR_LEFT_DRAG_PANS.get();
        boolean autoFuse = !Config.SPEC.isLoaded() || Config.EDITOR_AUTO_FUSE_CONSTANT.get();
        boolean overlapColor = !Config.SPEC.isLoaded() || Config.EDITOR_OVERLAP_WIRE_COLOR.get();
        int logicMathMode = Config.SPEC.isLoaded() ? Config.EDITOR_LOGIC_MATH_MODE.get() : 0;
        boolean signalPulses = !Config.SPEC.isLoaded() || Config.EDITOR_SIGNAL_PULSES.get();
        boolean relHighlight = !Config.SPEC.isLoaded() || Config.EDITOR_RELATION_HIGHLIGHT.get();
        int relDepth = Config.SPEC.isLoaded() ? Config.EDITOR_RELATION_DEPTH.get() : 0;
        int replaceMode = Config.SPEC.isLoaded() ? Config.EDITOR_REPLACE_MISMATCH_MODE.get() : 0;

        mouseBtn.setMessage(Component.literal(leftPan ? "左键移动 / 右键选择" : "左键选择 / 右键移动"));
        fuseBtn.setMessage(Component.literal(autoFuse ? "已开启" : "已关闭"));
        fuseBtn.setSelected(autoFuse);
        wireColorBtn.setMessage(Component.literal(overlapColor ? "已开启" : "已关闭"));
        wireColorBtn.setSelected(overlapColor);
        String logicLabel = switch (logicMathMode) {
            case 1 -> "静默转0/1 (无黄框)";
            case 2 -> "严格布尔 (仅0/1)";
            default -> "黄框提醒并转0/1";
        };
        logicMathBtn.setMessage(Component.literal(logicLabel));
        logicMathBtn.setSelected(logicMathMode == 0);
        signalPulseBtn.setMessage(Component.literal(signalPulses ? "已开启" : "已关闭"));
        signalPulseBtn.setSelected(signalPulses);
        relationBtn.setMessage(Component.literal(relHighlight ? "已开启" : "已关闭"));
        relationBtn.setSelected(relHighlight);
        depthValueBtn.setMessage(Component.literal(relDepth <= 0 ? "全部层数" : (relDepth + " 层")));
        depthValueBtn.setSelected(relDepth > 0);
        String replaceLabel = switch (replaceMode) {
            case 1 -> "强制替换并提醒";
            case 2 -> "只提醒";
            default -> "二次确认";
        };
        replaceMismatchBtn.setMessage(Component.literal(replaceLabel));
        replaceMismatchBtn.setSelected(replaceMode == 0);

        boolean collapseBox = !Config.SPEC.isLoaded() || Config.EDITOR_COLLAPSE_BOX_MENU.get();
        collapseBoxBtn.setMessage(Component.literal(collapseBox ? "默认折叠为 1 项" : "全部展开显示"));
        collapseBoxBtn.setSelected(collapseBox);

        for (int i = 0; i < contextOptionBtns.size() && i < CONTEXT_MENU_OPTIONS.length; i++) {
            String key = CONTEXT_MENU_OPTIONS[i][0];
            String label = CONTEXT_MENU_OPTIONS[i][1];
            boolean vis = Config.isContextMenuItemVisible(key);
            CreateStyleButton btn = contextOptionBtns.get(i);
            btn.setMessage(Component.literal((vis ? "✓ " : "✗ ") + label));
            btn.setSelected(vis);
        }
    }

    boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!open) return false;
        if (tabGeneralBtn.mouseClicked(mouseX, mouseY, button)
                || tabContextMenuBtn.mouseClicked(mouseX, mouseY, button)
                || closeBtn.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (activeTab == 0) {
            if (mouseBtn.mouseClicked(mouseX, mouseY, button)
                    || fuseBtn.mouseClicked(mouseX, mouseY, button)
                    || wireColorBtn.mouseClicked(mouseX, mouseY, button)
                    || logicMathBtn.mouseClicked(mouseX, mouseY, button)
                    || signalPulseBtn.mouseClicked(mouseX, mouseY, button)
                    || relationBtn.mouseClicked(mouseX, mouseY, button)
                    || depthMinusBtn.mouseClicked(mouseX, mouseY, button)
                    || depthValueBtn.mouseClicked(mouseX, mouseY, button)
                    || depthPlusBtn.mouseClicked(mouseX, mouseY, button)
                    || replaceMismatchBtn.mouseClicked(mouseX, mouseY, button)) {
                return true;
            }
        } else {
            if (collapseBoxBtn.mouseClicked(mouseX, mouseY, button)
                    || resetContextBtn.mouseClicked(mouseX, mouseY, button)) {
                return true;
            }
            for (CreateStyleButton btn : contextOptionBtns) {
                if (btn.mouseClicked(mouseX, mouseY, button)) {
                    return true;
                }
            }
        }
        int sx = leftPos + (imageWidth - PANEL_W) / 2;
        int sy = topPos + (imageHeight - PANEL_H) / 2;
        if (mouseX < sx || mouseX > sx + PANEL_W || mouseY < sy || mouseY > sy + PANEL_H) {
            open = false;
            onStateChanged.run();
        }
        return true;
    }

    boolean keyPressed(int keyCode) {
        if (!open) return false;
        if (keyCode == 256) {
            open = false;
            onStateChanged.run();
            return true;
        }
        return false;
    }

    void render(GuiGraphics gui, Font font, int mouseX, int mouseY, float partialTick) {
        if (!open) return;
        gui.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0x88000000);
        int sx = leftPos + (imageWidth - PANEL_W) / 2;
        int sy = topPos + (imageHeight - PANEL_H) / 2;

        gui.fill(sx - 2, sy - 2, sx + PANEL_W + 2, sy + PANEL_H + 2, ControlTerminalScreen.COL_WOOD_OUTER);
        gui.fill(sx - 1, sy - 1, sx + PANEL_W + 1, sy + PANEL_H + 1, ControlTerminalScreen.COL_WOOD_LIGHT);
        gui.fill(sx, sy, sx + PANEL_W, sy + PANEL_H, ControlTerminalScreen.COL_WOOD_PANEL);
        gui.fill(sx, sy, sx + PANEL_W, sy + 20, ControlTerminalScreen.COL_PARCHMENT_MID);
        gui.fill(sx, sy + 19, sx + PANEL_W, sy + 20, ControlTerminalScreen.COL_WOOD_OUTER);
        gui.drawString(font, "控制终端编辑器设置", sx + 10, sy + 6, 0xFF3A2618, false);

        tabGeneralBtn.render(gui, mouseX, mouseY, partialTick);
        tabContextMenuBtn.render(gui, mouseX, mouseY, partialTick);

        if (activeTab == 0) {
            int gy = sy + 53;
            gui.drawString(font, "鼠标操作方式:", sx + 12, gy, 0xFFF2E6D0, false);
            gui.drawString(font, "常数拖入融合:", sx + 12, gy + 24, 0xFFF2E6D0, false);
            gui.drawString(font, "重叠连线分色:", sx + 12, gy + 48, 0xFFF2E6D0, false);
            gui.drawString(font, "逻辑接收数学:", sx + 12, gy + 72, 0xFFF2E6D0, false);
            gui.drawString(font, "信号流动方块:", sx + 12, gy + 96, 0xFFF2E6D0, false);
            gui.drawString(font, "上下游关联高亮:", sx + 12, gy + 120, 0xFFF2E6D0, false);
            gui.drawString(font, "上下游关联层数:", sx + 12, gy + 144, 0xFFF2E6D0, false);
            gui.drawString(font, "替换接口不足:", sx + 12, gy + 168, 0xFFF2E6D0, false);

            mouseBtn.render(gui, mouseX, mouseY, partialTick);
            fuseBtn.render(gui, mouseX, mouseY, partialTick);
            wireColorBtn.render(gui, mouseX, mouseY, partialTick);
            logicMathBtn.render(gui, mouseX, mouseY, partialTick);
            signalPulseBtn.render(gui, mouseX, mouseY, partialTick);
            relationBtn.render(gui, mouseX, mouseY, partialTick);
            depthMinusBtn.render(gui, mouseX, mouseY, partialTick);
            depthValueBtn.render(gui, mouseX, mouseY, partialTick);
            depthPlusBtn.render(gui, mouseX, mouseY, partialTick);
            replaceMismatchBtn.render(gui, mouseX, mouseY, partialTick);
        } else {
            gui.drawString(font, "标签框/便签菜单:", sx + 12, sy + 53, 0xFFF2E6D0, false);
            collapseBoxBtn.render(gui, mouseX, mouseY, partialTick);
            for (CreateStyleButton btn : contextOptionBtns) {
                btn.render(gui, mouseX, mouseY, partialTick);
            }
            resetContextBtn.render(gui, mouseX, mouseY, partialTick);
        }

        closeBtn.render(gui, mouseX, mouseY, partialTick);
    }
}
