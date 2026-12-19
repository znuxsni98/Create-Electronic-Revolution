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

import java.util.ArrayList;
import java.util.List;

/**
 * 网络连接器配置界面（完整还原机械动力 Display Link 的上下文二级信息选择机制）：
 * <ul>
 *   <li>使用机械动力原生 {@code display_link.png} 贴图框架（227px 宽）；</li>
 *   <li>第一条滚轮栏（信息来源）：根据当前附着的真实方块动态过滤，仅列出该方块实际支持的来源/控制类别
 *       （如应力表仅显示「网络应力」与「基础红石」，草方块等无专用能力方块显示「非专用机械来源 / 红石」）；</li>
 *   <li>第二条滚轮栏（显示信息/具体指标）：随第一条选中的来源动态联动，仅显示该来源下的子指标
 *       （例如选中「网络应力」时仅在「应力占比 (%) / 应力过载 (0/1) / 当前转速 (RPM)」间滚动选择）；</li>
 *   <li>第三条滚轮栏：在显示面板写入模式下为「目标行号（第 1~16 行）」，其余模式下为「数据刷新周期」；</li>
 *   <li>下半区：目标控制终端图标槽 + 机械动力羊皮纸频段与备注输入框。</li>
 * </ul>
 */
public class NetworkConnectorScreen extends Screen {

    private static final int PANEL_W = CreateDisplayLinkGuiHelper.NATIVE_W; // 227px 原生宽度
    private static final int PANEL_H = 194;
    private static final int DIVIDER_Y = 104;

    private record MetricOption(int modeId, String label) {}

    private record SourceGroup(String title, List<MetricOption> metrics, boolean dedicated) {}

    private static final int[] REFRESH_VALUES = {5, 10, 20, 40, 80};
    private static final String[] REFRESH_LABELS = {
            "刷新周期: 5 刻 (0.25秒)", "刷新周期: 10 刻 (0.5秒)", "刷新周期: 20 刻 (1秒)",
            "刷新周期: 40 刻 (2秒)", "刷新周期: 80 刻 (4秒)"
    };
    private static final String[] LINE_LABELS = {
            "第 1 行", "第 2 行", "第 3 行", "第 4 行", "第 5 行", "第 6 行", "第 7 行", "第 8 行",
            "第 9 行", "第 10 行", "第 11 行", "第 12 行", "第 13 行", "第 14 行", "第 15 行", "第 16 行"
    };

    private final NetworkConnectorBlockEntity connector;
    private final List<SourceGroup> compatibleGroups;
    private int groupIdx;
    private int metricIdx;
    private int refreshIdx;
    private int targetLine;

    private int leftPos;
    private int topPos;

    private CreateStyleEditBox freqBox;
    private CreateStyleEditBox labelBox;

    private int sourceBarX, sourceBarY, sourceBarW, sourceBarH;
    private int metricBarX, metricBarY, metricBarW, metricBarH;
    private int thirdBarX, thirdBarY, thirdBarW, thirdBarH;
    private int srcIconX, srcIconY;
    private int dstIconX, dstIconY;

    public NetworkConnectorScreen(NetworkConnectorBlockEntity connector) {
        super(Component.translatable("block.create_electronic_revolution.network_connector"));
        this.connector = connector;
        this.compatibleGroups = buildCompatibleGroups(connector);
        this.targetLine = Math.max(0, Math.min(15, connector.getTargetLine()));
        this.refreshIdx = findRefreshIndex(connector.getRefreshInterval());
        locateInitialSelection(connector.getMode());
    }

    public static void open(NetworkConnectorBlockEntity connector) {
        Minecraft.getInstance().setScreen(new NetworkConnectorScreen(connector));
    }

    /**
     * 按机械动力 Display Link 逻辑，仅收集当前附着方块真正支持的信息来源与子指标。
     */
    private static List<SourceGroup> buildCompatibleGroups(NetworkConnectorBlockEntity be) {
        List<SourceGroup> groups = new ArrayList<>();

        if (be.isModeRecommendedForAttached(NetworkConnectorBlockEntity.MODE_ACTUATE_DISPLAY)) {
            groups.add(new SourceGroup("显示目标写入", List.of(
                    new MetricOption(NetworkConnectorBlockEntity.MODE_ACTUATE_DISPLAY, "写入显示文本 / 数值")
            ), true));
        }

        if (be.isModeRecommendedForAttached(NetworkConnectorBlockEntity.MODE_ACTUATE_SPEED_RPM)) {
            groups.add(new SourceGroup("转速控制器", List.of(
                    new MetricOption(NetworkConnectorBlockEntity.MODE_ACTUATE_SPEED_RPM, "调控目标转速 (RPM)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_SPEED_RPM, "读取当前转速 (RPM)")
            ), true));
        }

        boolean canStress = be.isModeRecommendedForAttached(NetworkConnectorBlockEntity.MODE_READ_STRESS_PCT);
        boolean canSpeed = be.isModeRecommendedForAttached(NetworkConnectorBlockEntity.MODE_READ_SPEED_RPM)
                && !be.isModeRecommendedForAttached(NetworkConnectorBlockEntity.MODE_ACTUATE_SPEED_RPM);
        if (canStress && !canSpeed) {
            groups.add(new SourceGroup("网络应力", List.of(
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_STRESS_PCT, "应力占比 (%)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_OVERSTRESSED, "应力过载状态 (0/1)")
            ), true));
        } else if (canSpeed && !canStress) {
            groups.add(new SourceGroup("机械转速", List.of(
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_SPEED_RPM, "当前转速 (RPM)")
            ), true));
        } else if (canStress && canSpeed) {
            groups.add(new SourceGroup("动力机械", List.of(
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_SPEED_RPM, "当前转速 (RPM)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_STRESS_PCT, "应力占比 (%)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_OVERSTRESSED, "应力过载状态 (0/1)")
            ), true));
        }

        if (be.isModeRecommendedForAttached(NetworkConnectorBlockEntity.MODE_READ_BOILER_LEVEL)) {
            groups.add(new SourceGroup("蒸汽锅炉状态", List.of(
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_BOILER_LEVEL, "锅炉等级"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_FLUID_PCT, "储液占比 (%)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_FLUID_AMOUNT, "储液量 (mB)")
            ), true));
        } else if (be.isModeRecommendedForAttached(NetworkConnectorBlockEntity.MODE_READ_FLUID_PCT)) {
            groups.add(new SourceGroup("流体储量", List.of(
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_FLUID_PCT, "储液占比 (%)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_FLUID_AMOUNT, "储液量 (mB)")
            ), true));
        }

        if (be.isModeRecommendedForAttached(NetworkConnectorBlockEntity.MODE_READ_ITEMS_PCT)) {
            groups.add(new SourceGroup("容器库存", List.of(
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_ITEMS_PCT, "物品占比 (%)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_ITEMS_COUNT, "物品总数")
            ), true));
        }

        if (be.isModeRecommendedForAttached(NetworkConnectorBlockEntity.MODE_ACTUATE_LOGISTICS_REQ)) {
            groups.add(new SourceGroup("仓储物流网络 (发包)", List.of(
                    new MetricOption(NetworkConnectorBlockEntity.MODE_ACTUATE_LOGISTICS_REQ, "触发红石发包器请求"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_STOCK_TOTAL, "物流网络总库存数"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_STOCK_TYPES, "物流网络物品种类数")
            ), true));
        } else if (be.isModeRecommendedForAttached(NetworkConnectorBlockEntity.MODE_READ_STOCK_TOTAL)) {
            groups.add(new SourceGroup("仓储物流网络", List.of(
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_STOCK_TOTAL, "物流网络总库存数"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_STOCK_TYPES, "物流网络物品种类数")
            ), true));
        }

        if (be.isModeRecommendedForAttached(NetworkConnectorBlockEntity.MODE_READ_TRAIN_STATE)) {
            groups.add(new SourceGroup("列车调度网络", List.of(
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_TRAIN_STATE, "列车到站 / 经过 (0/1)")
            ), true));
        }

        if (be.isModeRecommendedForAttached(NetworkConnectorBlockEntity.MODE_READ_ENERGY_PCT)) {
            groups.add(new SourceGroup("电力存储 (FE)", List.of(
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_ENERGY_PCT, "电量占比 (%)")
            ), true));
        }

        if (be.isModeRecommendedForAttached(NetworkConnectorBlockEntity.MODE_ACTUATE_TOGGLE)) {
            groups.add(new SourceGroup("开关 / 触发器", List.of(
                    new MetricOption(NetworkConnectorBlockEntity.MODE_ACTUATE_TOGGLE, "远程开关 / 触发"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_ACTUATE_REDSTONE, "红石信号输出 (0~15)")
            ), true));
        }

        // 通用红石/生物扫描组始终作为兜底项（若方块无任何专用能力，则标注为非专用来源）
        boolean hasDedicated = !groups.isEmpty();
        List<MetricOption> generic = new ArrayList<>();
        generic.add(new MetricOption(NetworkConnectorBlockEntity.MODE_READ_REDSTONE, "读取红石 / 比较器强度"));
        generic.add(new MetricOption(NetworkConnectorBlockEntity.MODE_ACTUATE_REDSTONE, "输出红石信号 (0~15)"));
        generic.add(new MetricOption(NetworkConnectorBlockEntity.MODE_READ_HOSTILES, "探测前方敌对生物数"));
        generic.add(new MetricOption(NetworkConnectorBlockEntity.MODE_AUTO_READ, "自动识别读取"));
        groups.add(new SourceGroup(hasDedicated ? "通用红石与环境" : "无专用来源 (红石/环境)", generic, hasDedicated));

        return groups;
    }

    private void locateInitialSelection(int currentModeId) {
        for (int g = 0; g < compatibleGroups.size(); g++) {
            List<MetricOption> ms = compatibleGroups.get(g).metrics();
            for (int m = 0; m < ms.size(); m++) {
                if (ms.get(m).modeId() == currentModeId) {
                    this.groupIdx = g;
                    this.metricIdx = m;
                    return;
                }
            }
        }
        this.groupIdx = 0;
        this.metricIdx = 0;
    }

    private static int findRefreshIndex(int ticks) {
        for (int i = 0; i < REFRESH_VALUES.length; i++) {
            if (REFRESH_VALUES[i] == ticks) return i;
        }
        return 2;
    }

    private SourceGroup currentGroup() {
        return compatibleGroups.get(Math.floorMod(groupIdx, compatibleGroups.size()));
    }

    private MetricOption currentMetric() {
        List<MetricOption> ms = currentGroup().metrics();
        return ms.get(Math.floorMod(metricIdx, ms.size()));
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - PANEL_W) / 2;
        this.topPos = (this.height - PANEL_H) / 2;

        int innerL = leftPos + CreateDisplayLinkGuiHelper.TRIM_W + 7;
        int innerR = leftPos + PANEL_W - CreateDisplayLinkGuiHelper.TRIM_W - 7;

        // 上半区：附着方块图标 + 信息来源条 + 具体指标条 + 刷新/行号条
        this.srcIconX = innerL;
        this.srcIconY = topPos + 27;

        int barL = innerL + 27;
        int barW = innerR - barL;

        this.sourceBarX = barL;
        this.sourceBarY = topPos + 27;
        this.sourceBarW = barW;
        this.sourceBarH = 19;

        this.metricBarX = barL;
        this.metricBarY = topPos + 51;
        this.metricBarW = barW;
        this.metricBarH = 19;

        this.thirdBarX = barL;
        this.thirdBarY = topPos + 75;
        this.thirdBarW = barW;
        this.thirdBarH = 18;

        // 下半区：目标控制终端图标 + 频段输入框 + 备注输入框
        this.dstIconX = innerL;
        this.dstIconY = topPos + DIVIDER_Y + 13;

        this.freqBox = new CreateStyleEditBox(this.font, barL, topPos + DIVIDER_Y + 11, barW, 18, Component.literal("无线频段"))
                .withPlaceholder("无线频段 (如 link_1 / stress)");
        this.freqBox.setMaxLength(32);
        this.freqBox.setValue(connector.getFrequency());
        this.addRenderableWidget(this.freqBox);

        this.labelBox = new CreateStyleEditBox(this.font, barL, topPos + DIVIDER_Y + 34, barW, 18, Component.literal("备注 / 前缀"))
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
                currentMetric().modeId(),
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

    private void stepGroup(int delta) {
        if (compatibleGroups.size() <= 1) return;
        groupIdx = Math.floorMod(groupIdx + delta, compatibleGroups.size());
        metricIdx = 0;
    }

    private void stepMetric(int delta) {
        List<MetricOption> ms = currentGroup().metrics();
        if (ms.size() <= 1) return;
        metricIdx = Math.floorMod(metricIdx + delta, ms.size());
    }

    private void stepThird(int delta) {
        if (currentMetric().modeId() == NetworkConnectorBlockEntity.MODE_ACTUATE_DISPLAY) {
            targetLine = Math.floorMod(targetLine + delta, 16);
        } else {
            refreshIdx = Math.floorMod(refreshIdx + delta, REFRESH_VALUES.length);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        int step = delta > 0 ? -1 : 1;
        if (isIn(mouseX, mouseY, sourceBarX, sourceBarY, sourceBarW, sourceBarH)) {
            stepGroup(step);
            return true;
        }
        if (isIn(mouseX, mouseY, metricBarX, metricBarY, metricBarW, metricBarH)) {
            stepMetric(step);
            return true;
        }
        if (isIn(mouseX, mouseY, thirdBarX, thirdBarY, thirdBarW, thirdBarH)) {
            stepThird(step);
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
            if (isIn(mouseX, mouseY, sourceBarX, sourceBarY, sourceBarW, sourceBarH)) {
                stepGroup(1);
                return true;
            }
            if (isIn(mouseX, mouseY, metricBarX, metricBarY, metricBarW, metricBarH)) {
                stepMetric(1);
                return true;
            }
            if (isIn(mouseX, mouseY, thirdBarX, thirdBarY, thirdBarW, thirdBarH)) {
                stepThird(1);
                return true;
            }
        } else if (button == 1) {
            if (isIn(mouseX, mouseY, sourceBarX, sourceBarY, sourceBarW, sourceBarH)) {
                stepGroup(-1);
                return true;
            }
            if (isIn(mouseX, mouseY, metricBarX, metricBarY, metricBarW, metricBarH)) {
                stepMetric(-1);
                return true;
            }
            if (isIn(mouseX, mouseY, thirdBarX, thirdBarY, thirdBarW, thirdBarH)) {
                stepThird(-1);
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
                "网络连接器", DIVIDER_Y, 34, DIVIDER_Y + 20,
                mouseX, mouseY, preview);

        // 1. 源设备图标槽 & 目标主机图标槽
        ItemStack attachedStack = connector.getAttachedBlockStack();
        CreateDisplayLinkGuiHelper.drawIconSlot(gui, srcIconX, srcIconY, attachedStack);

        BlockPos bound = connector.getBoundTerminal();
        ItemStack terminalStack = bound != null ? new ItemStack(ModBlocks.CONTROL_TERMINAL.get()) : ItemStack.EMPTY;
        CreateDisplayLinkGuiHelper.drawIconSlot(gui, dstIconX, dstIconY, terminalStack);

        // 2. 二级联动信息选择条（完全对照机械动力 Display Link）
        SourceGroup group = currentGroup();
        MetricOption metric = currentMetric();
        boolean isDisplayMode = metric.modeId() == NetworkConnectorBlockEntity.MODE_ACTUATE_DISPLAY;

        boolean hovSrc = isIn(mouseX, mouseY, sourceBarX, sourceBarY, sourceBarW, sourceBarH);
        CreateDisplayLinkGuiHelper.drawScrollBar(gui, this.font, sourceBarX, sourceBarY, sourceBarW, sourceBarH,
                group.title(), hovSrc, compatibleGroups.size() > 1 || group.dedicated());

        boolean hovMetric = isIn(mouseX, mouseY, metricBarX, metricBarY, metricBarW, metricBarH);
        CreateDisplayLinkGuiHelper.drawScrollBar(gui, this.font, metricBarX, metricBarY, metricBarW, metricBarH,
                metric.label(), hovMetric, group.metrics().size() > 1);

        boolean hovThird = isIn(mouseX, mouseY, thirdBarX, thirdBarY, thirdBarW, thirdBarH);
        String thirdText = isDisplayMode ? ("写入行号: " + LINE_LABELS[targetLine]) : REFRESH_LABELS[refreshIdx];
        CreateDisplayLinkGuiHelper.drawScrollBar(gui, this.font, thirdBarX, thirdBarY, thirdBarW, thirdBarH,
                thirdText, hovThird, true);

        // 3. 底部状态文字
        String footerStatus;
        int footerCol;
        if (connector.isPausedByRedstone()) {
            footerStatus = "⏸ 红石充能暂停中";
            footerCol = 0xFF8B4513;
        } else if (bound == null) {
            footerStatus = "未绑定终端 (右键控制终端)";
            footerCol = 0xFF9E2B25;
        } else if (connector.isSignalOnline()) {
            footerStatus = String.format("● 在线(%d跳) 值:%s",
                    Math.max(0, connector.getLastHops()),
                    ControlTerminalScreen.formatValue(connector.getLiveValue()));
            footerCol = 0xFF206B38;
        } else {
            footerStatus = "○ 离线或超出信号范围";
            footerCol = 0xFF9E4B1A;
        }
        gui.drawString(this.font, footerStatus, leftPos + 8, topPos + PANEL_H - 16, footerCol, false);

        super.render(gui, mouseX, mouseY, partialTick);

        // 4. 机械动力原生风格悬停列表 Tooltip
        if (hovSrc) {
            String[] opts = compatibleGroups.stream().map(SourceGroup::title).toArray(String[]::new);
            gui.renderComponentTooltip(this.font,
                    CreateDisplayLinkGuiHelper.buildScrollTooltip("读取自 / 信息来源", opts, groupIdx),
                    mouseX, mouseY);
        } else if (hovMetric) {
            String[] opts = group.metrics().stream().map(MetricOption::label).toArray(String[]::new);
            gui.renderComponentTooltip(this.font,
                    CreateDisplayLinkGuiHelper.buildScrollTooltip("显示信息", opts, metricIdx),
                    mouseX, mouseY);
        } else if (hovThird) {
            if (isDisplayMode) {
                gui.renderComponentTooltip(this.font,
                        CreateDisplayLinkGuiHelper.buildScrollTooltip("显示面板目标行", LINE_LABELS, targetLine),
                        mouseX, mouseY);
            } else {
                gui.renderComponentTooltip(this.font,
                        CreateDisplayLinkGuiHelper.buildScrollTooltip("数据刷新周期", REFRESH_LABELS, refreshIdx),
                        mouseX, mouseY);
            }
        } else if (isIn(mouseX, mouseY, srcIconX, srcIconY, 20, 20)) {
            gui.renderComponentTooltip(this.font, List.of(
                    Component.literal("§7读取自:"),
                    Component.literal((group.dedicated() ? "§a" : "§c") + connector.getAttachedBlockName()),
                    Component.literal("§8连接的方块，右侧仅展示其兼容信息")
            ), mouseX, mouseY);
        } else if (isIn(mouseX, mouseY, dstIconX, dstIconY, 20, 20)) {
            List<Component> tip = bound == null
                    ? List.of(Component.literal("§c未绑定控制终端"), Component.literal("§8手持网络连接器右键控制终端再贴附"))
                    : List.of(Component.literal("§7绑定控制终端:"),
                    Component.literal(String.format("§a(%d, %d, %d)", bound.getX(), bound.getY(), bound.getZ())));
            gui.renderComponentTooltip(this.font, tip, mouseX, mouseY);
        } else if (CreateDisplayLinkGuiHelper.isMouseOverConfirm(leftPos, topPos, PANEL_W, PANEL_H, mouseX, mouseY)) {
            gui.renderComponentTooltip(this.font, List.of(Component.literal("§a确认并保存配置")), mouseX, mouseY);
        }
    }
}
