package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.gui.widget.CreateDisplayLinkGuiHelper;
import com.minecart.create_electronic_revolution.gui.widget.CreateStyleEditBox;
import com.minecart.create_electronic_revolution.init.block.ModBlocks;
import com.minecart.create_electronic_revolution.init.blockentity.wireless.NetworkConnectorBlockEntity;
import com.minecart.create_electronic_revolution.init.item.ModItems;
import com.minecart.create_electronic_revolution.network.ModMessages;
import com.minecart.create_electronic_revolution.network.packet.UpdateNetworkConnectorPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * 网络连接器配置界面（还原机械动力 Display Link 显示链接器布局）：
 * <ul>
 *   <li>顶部金黄标题栏 + 左右木纹边与左侧银灰信号流导管；</li>
 *   <li>上半区：附着方块图标槽 + 模式滚轮条（悬停展示机械动力风格列表，支持滚轮/点击切换）+ 刷新间隔/目标行号滚轮条；</li>
 *   <li>下半区：控制终端图标槽 + 机械动力羊皮纸频段输入框 + 备注/显示前缀输入框；</li>
 *   <li>底部浅灰状态栏 + 「✓」确认按钮 + 右下角 3D 网络连接器预览。</li>
 * </ul>
 */
public class NetworkConnectorScreen extends Screen {

    private static final int PANEL_W = 248;
    private static final int PANEL_H = 198;
    private static final int DIVIDER_Y = 108;

    private static final String[] ALL_MODE_NAMES = {
            "采集: 自动识别",
            "采集: 物品占比 %",
            "采集: 物品总数",
            "采集: 流体占比 %",
            "采集: 流体量 (mB)",
            "采集: 锅炉等级",
            "采集: 电量占比 %",
            "采集: 红石/比较器",
            "采集: 应力占比 %",
            "采集: 应力过载",
            "采集: 当前转速 (RPM)",
            "采集: 前方敌对生物",
            "操作: 红石输出 (0~15)",
            "操作: 开关门/拉杆",
            "操作: 调控转速 (RPM)",
            "操作: 显示面板/辉光管"
    };
    private static final int[] ALL_MODE_IDS = {
            NetworkConnectorBlockEntity.MODE_AUTO_READ,
            NetworkConnectorBlockEntity.MODE_READ_ITEMS_PCT,
            NetworkConnectorBlockEntity.MODE_READ_ITEMS_COUNT,
            NetworkConnectorBlockEntity.MODE_READ_FLUID_PCT,
            NetworkConnectorBlockEntity.MODE_READ_FLUID_AMOUNT,
            NetworkConnectorBlockEntity.MODE_READ_BOILER_LEVEL,
            NetworkConnectorBlockEntity.MODE_READ_ENERGY_PCT,
            NetworkConnectorBlockEntity.MODE_READ_REDSTONE,
            NetworkConnectorBlockEntity.MODE_READ_STRESS_PCT,
            NetworkConnectorBlockEntity.MODE_READ_OVERSTRESSED,
            NetworkConnectorBlockEntity.MODE_READ_SPEED_RPM,
            NetworkConnectorBlockEntity.MODE_READ_HOSTILES,
            NetworkConnectorBlockEntity.MODE_ACTUATE_REDSTONE,
            NetworkConnectorBlockEntity.MODE_ACTUATE_TOGGLE,
            NetworkConnectorBlockEntity.MODE_ACTUATE_SPEED_RPM,
            NetworkConnectorBlockEntity.MODE_ACTUATE_DISPLAY
    };

    private static final int[] REFRESH_VALUES = {5, 10, 20, 40, 80};
    private static final String[] REFRESH_LABELS = {
            "刷新: 5 刻 (极快)", "刷新: 10 刻 (较快)", "刷新: 20 刻 (1秒)", "刷新: 40 刻 (2秒)", "刷新: 80 刻 (4秒)"
    };
    private static final String[] LINE_LABELS = {
            "第 1 行", "第 2 行", "第 3 行", "第 4 行", "第 5 行", "第 6 行", "第 7 行", "第 8 行",
            "第 9 行", "第 10 行", "第 11 行", "第 12 行", "第 13 行", "第 14 行", "第 15 行", "第 16 行"
    };

    private final NetworkConnectorBlockEntity connector;
    private int modeIdx;
    private int refreshIdx;
    private int targetLine;

    private int leftPos;
    private int topPos;

    private CreateStyleEditBox freqBox;
    private CreateStyleEditBox labelBox;

    // 控件几何区
    private int modeBarX, modeBarY, modeBarW, modeBarH;
    private int refreshBarX, refreshBarY, refreshBarW, refreshBarH;
    private int lineBarX, lineBarY, lineBarW, lineBarH;
    private int srcIconX, srcIconY;
    private int dstIconX, dstIconY;

    public NetworkConnectorScreen(NetworkConnectorBlockEntity connector) {
        super(Component.translatable("block.create_electronic_revolution.network_connector"));
        this.connector = connector;
        this.modeIdx = findModeIndex(connector.getMode());
        this.targetLine = Math.max(0, Math.min(15, connector.getTargetLine()));
        this.refreshIdx = findRefreshIndex(connector.getRefreshInterval());
    }

    public static void open(NetworkConnectorBlockEntity connector) {
        Minecraft.getInstance().setScreen(new NetworkConnectorScreen(connector));
    }

    private static int findModeIndex(int modeId) {
        for (int i = 0; i < ALL_MODE_IDS.length; i++) {
            if (ALL_MODE_IDS[i] == modeId) return i;
        }
        return 0;
    }

    private static int findRefreshIndex(int ticks) {
        for (int i = 0; i < REFRESH_VALUES.length; i++) {
            if (REFRESH_VALUES[i] == ticks) return i;
        }
        return 2; // 默认 20 刻
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - PANEL_W) / 2;
        this.topPos = (this.height - PANEL_H) / 2;

        int innerL = leftPos + CreateDisplayLinkGuiHelper.TRIM_W + 8;
        int innerR = leftPos + PANEL_W - CreateDisplayLinkGuiHelper.TRIM_W - 8;

        // 上半区：源设备图标 + 模式条 + 刷新/行号条
        this.srcIconX = innerL;
        this.srcIconY = topPos + 31;

        int barL = innerL + 29;
        int barW = innerR - barL;

        this.modeBarX = barL;
        this.modeBarY = topPos + 31;
        this.modeBarW = barW;
        this.modeBarH = 20;

        this.refreshBarX = barL;
        this.refreshBarY = topPos + 57;
        this.refreshBarW = barW;
        this.refreshBarH = 18;

        this.lineBarX = barL;
        this.lineBarY = topPos + 81;
        this.lineBarW = barW;
        this.lineBarH = 18;

        // 下半区：控制终端图标 + 羊皮纸频段输入框 + 备注/显示前缀输入框
        this.dstIconX = innerL;
        this.dstIconY = topPos + DIVIDER_Y + 14;

        this.freqBox = new CreateStyleEditBox(this.font, barL, topPos + DIVIDER_Y + 12, barW, 18, Component.literal("无线频段"))
                .withPlaceholder("无线频段 (如 link_1 / stress)");
        this.freqBox.setMaxLength(32);
        this.freqBox.setValue(connector.getFrequency());
        this.addRenderableWidget(this.freqBox);

        this.labelBox = new CreateStyleEditBox(this.font, barL, topPos + DIVIDER_Y + 35, barW, 18, Component.literal("备注 / 前缀"))
                .withPlaceholder("设备别名或显示前缀 (可选)");
        this.labelBox.setMaxLength(32);
        this.labelBox.setValue(connector.getCustomLabel());
        this.addRenderableWidget(this.labelBox);
    }

    private void saveAndClose() {
        String freq = freqBox.getValue().trim();
        if (freq.isEmpty()) {
            freq = "link_1";
        }
        String customLabel = labelBox.getValue().trim();
        ModMessages.sendToServer(new UpdateNetworkConnectorPacket(
                connector.getBlockPos(),
                ALL_MODE_IDS[modeIdx],
                freq,
                customLabel,
                targetLine,
                REFRESH_VALUES[refreshIdx]));
        this.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (freqBox != null) freqBox.tick();
        if (labelBox != null) labelBox.tick();
    }

    private boolean isIn(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        int step = delta > 0 ? -1 : 1;
        if (isIn(mouseX, mouseY, modeBarX, modeBarY, modeBarW, modeBarH)) {
            modeIdx = Math.floorMod(modeIdx + step, ALL_MODE_IDS.length);
            return true;
        }
        if (isIn(mouseX, mouseY, refreshBarX, refreshBarY, refreshBarW, refreshBarH)) {
            refreshIdx = Math.floorMod(refreshIdx + step, REFRESH_VALUES.length);
            return true;
        }
        if (ALL_MODE_IDS[modeIdx] == NetworkConnectorBlockEntity.MODE_ACTUATE_DISPLAY
                && isIn(mouseX, mouseY, lineBarX, lineBarY, lineBarW, lineBarH)) {
            targetLine = Math.floorMod(targetLine + step, 16);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (CreateDisplayLinkGuiHelper.isMouseOverConfirm(leftPos, topPos, PANEL_W, PANEL_H, mouseX, mouseY)) {
                saveAndClose();
                return true;
            }
            if (isIn(mouseX, mouseY, modeBarX, modeBarY, modeBarW, modeBarH)) {
                modeIdx = (modeIdx + 1) % ALL_MODE_IDS.length;
                return true;
            }
            if (isIn(mouseX, mouseY, refreshBarX, refreshBarY, refreshBarW, refreshBarH)) {
                refreshIdx = (refreshIdx + 1) % REFRESH_VALUES.length;
                return true;
            }
            if (ALL_MODE_IDS[modeIdx] == NetworkConnectorBlockEntity.MODE_ACTUATE_DISPLAY
                    && isIn(mouseX, mouseY, lineBarX, lineBarY, lineBarW, lineBarH)) {
                targetLine = (targetLine + 1) % 16;
                return true;
            }
        } else if (button == 1) {
            if (isIn(mouseX, mouseY, modeBarX, modeBarY, modeBarW, modeBarH)) {
                modeIdx = Math.floorMod(modeIdx - 1, ALL_MODE_IDS.length);
                return true;
            }
            if (isIn(mouseX, mouseY, refreshBarX, refreshBarY, refreshBarW, refreshBarH)) {
                refreshIdx = Math.floorMod(refreshIdx - 1, REFRESH_VALUES.length);
                return true;
            }
            if (ALL_MODE_IDS[modeIdx] == NetworkConnectorBlockEntity.MODE_ACTUATE_DISPLAY
                    && isIn(mouseX, mouseY, lineBarX, lineBarY, lineBarW, lineBarH)) {
                targetLine = Math.floorMod(targetLine - 1, 16);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 257 || keyCode == 335) {
            saveAndClose();
            return true;
        }
        if (keyCode == 256) {
            this.onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(gui);

        ItemStack preview = new ItemStack(ModItems.NETWORK_CONNECTOR.get());
        CreateDisplayLinkGuiHelper.drawDisplayLinkFrame(
                gui, this.font, leftPos, topPos, PANEL_W, PANEL_H,
                "网络连接器", DIVIDER_Y, 38, DIVIDER_Y + 21,
                mouseX, mouseY, preview);

        // 1. 源设备图标槽 & 目标主机图标槽
        ItemStack attachedStack = connector.getAttachedBlockStack();
        CreateDisplayLinkGuiHelper.drawIconSlot(gui, srcIconX, srcIconY, attachedStack);

        BlockPos bound = connector.getBoundTerminal();
        ItemStack terminalStack = bound != null ? new ItemStack(ModBlocks.CONTROL_TERMINAL.get()) : ItemStack.EMPTY;
        CreateDisplayLinkGuiHelper.drawIconSlot(gui, dstIconX, dstIconY, terminalStack);

        // 2. 三个机械动力风格滚轮选择条
        int curModeId = ALL_MODE_IDS[modeIdx];
        boolean rec = connector.isModeRecommendedForAttached(curModeId);
        String modeLabel = (rec && curModeId != 0) ? ("★ " + ALL_MODE_NAMES[modeIdx]) : ALL_MODE_NAMES[modeIdx];
        boolean hovMode = isIn(mouseX, mouseY, modeBarX, modeBarY, modeBarW, modeBarH);
        CreateDisplayLinkGuiHelper.drawScrollBar(gui, this.font, modeBarX, modeBarY, modeBarW, modeBarH,
                modeLabel, hovMode, true);

        boolean hovRefresh = isIn(mouseX, mouseY, refreshBarX, refreshBarY, refreshBarW, refreshBarH);
        CreateDisplayLinkGuiHelper.drawScrollBar(gui, this.font, refreshBarX, refreshBarY, refreshBarW, refreshBarH,
                REFRESH_LABELS[refreshIdx], hovRefresh, true);

        boolean isDisplayMode = curModeId == NetworkConnectorBlockEntity.MODE_ACTUATE_DISPLAY;
        boolean hovLine = isDisplayMode && isIn(mouseX, mouseY, lineBarX, lineBarY, lineBarW, lineBarH);
        String lineText = isDisplayMode ? ("写入目标行: " + LINE_LABELS[targetLine]) : "目标行号 (仅显示面板模式有效)";
        CreateDisplayLinkGuiHelper.drawScrollBar(gui, this.font, lineBarX, lineBarY, lineBarW, lineBarH,
                lineText, hovLine, isDisplayMode);

        // 3. 底部浅灰状态栏文字（在线状态 / 实时数值）
        String footerStatus;
        int footerCol;
        if (connector.isPausedByRedstone()) {
            footerStatus = "⏸ 红石充能中：已暂停刷新";
            footerCol = 0xFF8B4513;
        } else if (bound == null) {
            footerStatus = "未绑定控制终端 (手持连接器右键终端)";
            footerCol = 0xFF9E2B25;
        } else if (connector.isSignalOnline()) {
            footerStatus = String.format("● 在线 (%d跳) | 实时值: %s",
                    Math.max(0, connector.getLastHops()),
                    ControlTerminalScreen.formatValue(connector.getLiveValue()));
            footerCol = 0xFF206B38;
        } else {
            footerStatus = "○ 离线或超出信号覆盖范围";
            footerCol = 0xFF9E4B1A;
        }
        gui.drawString(this.font, footerStatus, leftPos + 8, topPos + PANEL_H - 16, footerCol, false);

        // 渲染羊皮纸输入框等子控件
        super.render(gui, mouseX, mouseY, partialTick);

        // 4. 机械动力风格悬停 Tooltip
        if (hovMode) {
            String[] displayOpts = new String[ALL_MODE_NAMES.length];
            for (int i = 0; i < ALL_MODE_NAMES.length; i++) {
                boolean r = connector.isModeRecommendedForAttached(ALL_MODE_IDS[i]);
                displayOpts[i] = (r && ALL_MODE_IDS[i] != 0) ? ("★ " + ALL_MODE_NAMES[i]) : ALL_MODE_NAMES[i];
            }
            gui.renderComponentTooltip(this.font,
                    CreateDisplayLinkGuiHelper.buildScrollTooltip("工作模式 (★推荐)", displayOpts, modeIdx),
                    mouseX, mouseY);
        } else if (hovRefresh) {
            gui.renderComponentTooltip(this.font,
                    CreateDisplayLinkGuiHelper.buildScrollTooltip("数据刷新周期", REFRESH_LABELS, refreshIdx),
                    mouseX, mouseY);
        } else if (hovLine) {
            gui.renderComponentTooltip(this.font,
                    CreateDisplayLinkGuiHelper.buildScrollTooltip("显示面板写入行", LINE_LABELS, targetLine),
                    mouseX, mouseY);
        } else if (isIn(mouseX, mouseY, srcIconX, srcIconY, 20, 20)) {
            gui.renderComponentTooltip(this.font, List.of(
                    Component.literal("§7附着设备:"),
                    Component.literal("§e" + connector.getAttachedBlockName()),
                    Component.literal("§8滚轮调整右侧工作模式")
            ), mouseX, mouseY);
        } else if (isIn(mouseX, mouseY, dstIconX, dstIconY, 20, 20)) {
            List<Component> tip = bound == null
                    ? List.of(Component.literal("§c未绑定控制终端"), Component.literal("§8手持网络连接器右键终端再贴附"))
                    : List.of(Component.literal("§7绑定控制终端:"),
                    Component.literal(String.format("§a(%d, %d, %d)", bound.getX(), bound.getY(), bound.getZ())));
            gui.renderComponentTooltip(this.font, tip, mouseX, mouseY);
        } else if (CreateDisplayLinkGuiHelper.isMouseOverConfirm(leftPos, topPos, PANEL_W, PANEL_H, mouseX, mouseY)) {
            gui.renderComponentTooltip(this.font, List.of(Component.literal("§a确认并保存配置")), mouseX, mouseY);
        }
    }
}
