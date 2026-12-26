package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.gui.widget.CreateDisplayLinkGuiHelper;
import com.minecart.create_electronic_revolution.init.block.ModBlocks;
import com.minecart.create_electronic_revolution.init.blockentity.wireless.NetworkConnectorBlockEntity;
import com.minecart.create_electronic_revolution.init.item.ModItems;
import com.minecart.create_electronic_revolution.network.ModMessages;
import com.minecart.create_electronic_revolution.network.packet.UpdateNetworkConnectorPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 网络连接器配置界面（1:1 直接使用机械动力原生 {@code display_link.png} 贴图，227×162）：
 * <ul>
 *   <li>第一条原生凹槽（y=25）：信息来源（根据附着方块动态过滤）；</li>
 *   <li>第二条原生凹槽（y=46）：显示信息 / 具体指标（随信息来源联动）；</li>
 *   <li>第三条原生凹槽（y=67）：显示模式写入行号 / 数据刷新周期；</li>
 *   <li>下半区原生凹槽（y=104）：无线频段输入槽（无边框透明输入框直接贴合原版凹槽）。</li>
 * </ul>
 */
public class NetworkConnectorScreen extends Screen {

    private static final int PANEL_W = CreateDisplayLinkGuiHelper.NATIVE_W; // 227
    private static final int PANEL_H = CreateDisplayLinkGuiHelper.NATIVE_H; // 162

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

    private EditBox nameBox;

    private int srcIconX, srcIconY;
    private int dstIconX, dstIconY;
    private int barX, barW, barH;
    private int sourceBarY, metricBarY, thirdBarY, nameBarY;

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

    private static List<SourceGroup> buildCompatibleGroups(NetworkConnectorBlockEntity be) {
        List<SourceGroup> groups = new ArrayList<>();

        if (be.isModeRecommendedForAttached(NetworkConnectorBlockEntity.MODE_ACTUATE_DISPLAY)) {
            groups.add(new SourceGroup("显示屏 / 显示目标", List.of(
                    new MetricOption(NetworkConnectorBlockEntity.MODE_ACTUATE_DISPLAY, "写入显示文本 / 数值")
            ), true));
        }

        if (be.isModeRecommendedForAttached(NetworkConnectorBlockEntity.MODE_ACTUATE_SPEAKER)) {
            groups.add(new SourceGroup("工业音响", List.of(
                    new MetricOption(NetworkConnectorBlockEntity.MODE_ACTUATE_SPEAKER, "驱动音响广播 / 同步频道")
            ), true));
        }

        if (be.isModeRecommendedForAttached(NetworkConnectorBlockEntity.MODE_READ_CLUTCH_TRIPPED)) {
            groups.add(new SourceGroup("过应力离合器", List.of(
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_CLUTCH_TRIPPED, "读取熔断状态 (0/1)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_ACTUATE_CLUTCH_RESET, "软件复位离合器 (上升沿)")
            ), true));
        }

        if (be.isModeRecommendedForAttached(NetworkConnectorBlockEntity.MODE_READ_FIB_TURRET_COUNT)) {
            groups.add(new SourceGroup("FIB 炮塔防御系统", List.of(
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_FIB_TURRET_ENGAGING, "接敌 / 开火炮塔数"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_FIB_TURRET_COUNT, "范围内炮塔总数"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_FIB_TURRET_AMMO, "炮塔总剩余弹药"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_FIB_TURRET_HEAT, "最高炮管热量 (%)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_FIB_TURRET_ENERGY, "供电器 / 炮塔电量 (%)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_ACTUATE_FIB_TURRET_FIRE, "总控：自动开火开关 (0/1)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_ACTUATE_FIB_TURRET_ROCKET, "总控：允许发射导弹 (0/1)")
            ), true));
        }

        if (be.isModeRecommendedForAttached(NetworkConnectorBlockEntity.MODE_READ_RS_ITEMS_TOTAL)) {
            groups.add(new SourceGroup("精致存储网络 (RS)", List.of(
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_RS_ITEMS_TOTAL, "RS 全网物品总数"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_RS_ITEMS_TYPES, "RS 全网物品种类数"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_RS_FLUID_TOTAL, "RS 全网流体总量 (mB)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_RS_ENERGY_PCT, "RS 网络电量占比 (%)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_RS_ENERGY_USAGE, "RS 网络实时功耗 (FE/t)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_RS_CRAFTING_TASKS, "RS 进行中合成任务数"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_ACTUATE_RS_CANCEL_CRAFTING, "取消全部 RS 合成 (上升沿)")
            ), true));
        }

        if (be.isModeRecommendedForAttached(NetworkConnectorBlockEntity.MODE_ACTUATE_NETMUSIC_PLAY)) {
            groups.add(new SourceGroup("网络音乐机 (Net Music)", List.of(
                    new MetricOption(NetworkConnectorBlockEntity.MODE_ACTUATE_NETMUSIC_PLAY, "远程播放 / 停止 (0/1)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_ACTUATE_NETMUSIC_LOOP, "远程单曲循环开关 (0/1)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_NETMUSIC_PLAYING, "读取播放状态 (0/1)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_NETMUSIC_REMAINING, "当前歌曲剩余秒数 (s)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_NETMUSIC_HAS_CD, "是否装有唱片 (0/1)")
            ), true));
        }


        if (be.isModeRecommendedForAttached(NetworkConnectorBlockEntity.MODE_ACTUATE_SPEED_RPM)) {
            groups.add(new SourceGroup("转速控制器", List.of(
                    new MetricOption(NetworkConnectorBlockEntity.MODE_ACTUATE_SPEED_RPM, "调控目标转速 (RPM)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_SPEED_RPM, "读取当前转速 (RPM)")
            ), true));
        }

        boolean isDirStress = be.isAttachedDirectionalStressometer();
        boolean canStress = be.isModeRecommendedForAttached(NetworkConnectorBlockEntity.MODE_READ_STRESS_PCT);
        boolean canSpeed = be.isModeRecommendedForAttached(NetworkConnectorBlockEntity.MODE_READ_SPEED_RPM)
                && !be.isModeRecommendedForAttached(NetworkConnectorBlockEntity.MODE_ACTUATE_SPEED_RPM);
        if (isDirStress) {
            groups.add(new SourceGroup("单向应力表", List.of(
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_STRESS_USED, "箭头方向应力消耗 (su)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_STRESS_PCT, "方向消耗占比 (方向/总消耗 %)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_DIR_CAP_PCT, "方向占容量比 (方向/总容量 %)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_DIR_TOTAL_STRESS, "全网总应力消耗 (su)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_STRESS_CAPACITY, "全网总应力容量 (su)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_STRESS_REMAINING, "全网剩余应力 (su)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_OVERSTRESSED, "全网过载状态 (0/1)")
            ), true));
        } else if (canStress && !canSpeed) {
            groups.add(new SourceGroup("网络应力", List.of(
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_STRESS_PCT, "应力占比 (%)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_STRESS_CAPACITY, "总应力容量 (su)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_STRESS_USED, "已用应力 (su)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_STRESS_REMAINING, "剩余应力 (su)"),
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
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_STRESS_CAPACITY, "总应力容量 (su)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_STRESS_USED, "已用应力 (su)"),
                    new MetricOption(NetworkConnectorBlockEntity.MODE_READ_STRESS_REMAINING, "剩余应力 (su)"),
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

        this.srcIconX = leftPos + CreateDisplayLinkGuiHelper.SLOT_ICON_X;
        this.srcIconY = topPos + CreateDisplayLinkGuiHelper.SLOT_ROW1_Y;
        this.dstIconX = leftPos + CreateDisplayLinkGuiHelper.SLOT_ICON_X;
        this.dstIconY = topPos + CreateDisplayLinkGuiHelper.SLOT_BOT_Y;

        this.barX = leftPos + CreateDisplayLinkGuiHelper.SLOT_BAR_X;
        this.barW = CreateDisplayLinkGuiHelper.SLOT_BAR_W;
        this.barH = CreateDisplayLinkGuiHelper.SLOT_BAR_H;
        this.sourceBarY = topPos + CreateDisplayLinkGuiHelper.SLOT_ROW1_Y;
        this.metricBarY = topPos + CreateDisplayLinkGuiHelper.SLOT_ROW2_Y;
        this.thirdBarY = topPos + CreateDisplayLinkGuiHelper.SLOT_ROW3_Y;
        this.nameBarY = topPos + CreateDisplayLinkGuiHelper.SLOT_BOT_Y;

        this.nameBox = new EditBox(this.font, barX + 5, nameBarY + 5, barW - 10, 10, Component.literal("设备名称"));
        this.nameBox.setBordered(false);
        this.nameBox.setTextColor(0xFFF2F2F2);
        this.nameBox.setTextColorUneditable(0xFFC2C2C2);
        this.nameBox.setMaxLength(32);
        this.nameBox.setValue(connector.getCustomLabel());
        this.addRenderableWidget(this.nameBox);
    }

    private void saveAndClose() {
        String label = nameBox == null ? connector.getCustomLabel() : nameBox.getValue().trim();
        ModMessages.sendToServer(new UpdateNetworkConnectorPacket(
                connector.getBlockPos(),
                currentMetric().modeId(),
                connector.getFrequency(),
                label,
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
        if (nameBox != null) nameBox.tick();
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
        if (isIn(mouseX, mouseY, barX, sourceBarY, barW, barH)) {
            stepGroup(step);
            return true;
        }
        if (isIn(mouseX, mouseY, barX, metricBarY, barW, barH)) {
            stepMetric(step);
            return true;
        }
        if (isIn(mouseX, mouseY, barX, thirdBarY, barW, barH)) {
            stepThird(step);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (CreateDisplayLinkGuiHelper.isMouseOverNativeConfirm(leftPos, topPos, mouseX, mouseY)) {
                saveAndClose();
                return true;
            }
            if (isIn(mouseX, mouseY, barX, sourceBarY, barW, barH)) {
                stepGroup(1);
                return true;
            }
            if (isIn(mouseX, mouseY, barX, metricBarY, barW, barH)) {
                stepMetric(1);
                return true;
            }
            if (isIn(mouseX, mouseY, barX, thirdBarY, barW, barH)) {
                stepThird(1);
                return true;
            }
        } else if (button == 1) {
            if (isIn(mouseX, mouseY, barX, sourceBarY, barW, barH)) {
                stepGroup(-1);
                return true;
            }
            if (isIn(mouseX, mouseY, barX, metricBarY, barW, barH)) {
                stepMetric(-1);
                return true;
            }
            if (isIn(mouseX, mouseY, barX, thirdBarY, barW, barH)) {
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
        CreateDisplayLinkGuiHelper.drawNativeDisplayLink(
                gui, this.font, leftPos, topPos,
                "网络连接器", mouseX, mouseY, preview);

        // 1. 原生图标凹槽内渲染方块
        ItemStack attachedStack = connector.getAttachedBlockStack();
        CreateDisplayLinkGuiHelper.drawNativeSlotItem(gui, srcIconX, srcIconY, attachedStack);

        BlockPos bound = connector.getBoundTerminal();
        ItemStack terminalStack = bound != null ? new ItemStack(ModBlocks.CONTROL_TERMINAL.get()) : ItemStack.EMPTY;
        CreateDisplayLinkGuiHelper.drawNativeSlotItem(gui, dstIconX, dstIconY, terminalStack);

        // 2. 原生凹槽内绘制二级联动选项文字
        SourceGroup group = currentGroup();
        MetricOption metric = currentMetric();
        boolean isDisplayMode = metric.modeId() == NetworkConnectorBlockEntity.MODE_ACTUATE_DISPLAY;

        boolean hovSrc = isIn(mouseX, mouseY, barX, sourceBarY, barW, barH);
        CreateDisplayLinkGuiHelper.drawNativeSlotText(gui, this.font, barX, sourceBarY, barW, barH,
                group.title(), hovSrc, compatibleGroups.size() > 1 || group.dedicated());

        boolean hovMetric = isIn(mouseX, mouseY, barX, metricBarY, barW, barH);
        CreateDisplayLinkGuiHelper.drawNativeSlotText(gui, this.font, barX, metricBarY, barW, barH,
                metric.label(), hovMetric, group.metrics().size() > 1);

        boolean hovThird = isIn(mouseX, mouseY, barX, thirdBarY, barW, barH);
        String thirdText = isDisplayMode ? ("写入行号: " + LINE_LABELS[targetLine]) : REFRESH_LABELS[refreshIdx];
        CreateDisplayLinkGuiHelper.drawNativeSlotText(gui, this.font, barX, thirdBarY, barW, barH,
                thirdText, hovThird, true);

        // 设备名称空输入框提示（位于原生凹槽；内部 ID 全自动生成并对玩家隐藏）
        if (nameBox != null && nameBox.getValue().isEmpty() && !nameBox.isFocused()) {
            gui.drawString(this.font, "设备名称 (留空用方块名)", barX + 5, nameBarY + 5, 0xFFB0B0B0, false);
        }

        // 3. 底部浅灰确认栏状态文字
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
        gui.drawString(this.font, footerStatus, leftPos + 8, topPos + 143, footerCol, false);

        super.render(gui, mouseX, mouseY, partialTick);

        // 4. 机械动力原生风格悬停列表 Tooltip
        boolean hovName = isIn(mouseX, mouseY, barX, nameBarY, barW, barH);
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
        } else if (hovName && (nameBox == null || !nameBox.isFocused())) {
            gui.renderComponentTooltip(this.font, List.of(
                    Component.literal("§9设备名称"),
                    Component.literal("§7可随意重命名或与其他设备重名，不会断开程序连线"),
                    Component.literal("§8留空则默认显示附着方块名称")
            ), mouseX, mouseY);
        } else if (isIn(mouseX, mouseY, srcIconX, srcIconY, 18, 18)) {
            gui.renderComponentTooltip(this.font, List.of(
                    Component.literal("§7读取自:"),
                    Component.literal((group.dedicated() ? "§a" : "§c") + connector.getAttachedBlockName()),
                    Component.literal("§8连接的方块，右侧仅展示其兼容信息")
            ), mouseX, mouseY);
        } else if (isIn(mouseX, mouseY, dstIconX, dstIconY, 18, 18)) {
            List<Component> tip = bound == null
                    ? List.of(Component.literal("§c未绑定控制终端"), Component.literal("§8手持网络连接器右键控制终端再贴附"))
                    : List.of(Component.literal("§7绑定控制终端:"),
                    Component.literal(String.format("§a(%d, %d, %d)", bound.getX(), bound.getY(), bound.getZ())));
            gui.renderComponentTooltip(this.font, tip, mouseX, mouseY);
        } else if (CreateDisplayLinkGuiHelper.isMouseOverNativeConfirm(leftPos, topPos, mouseX, mouseY)) {
            gui.renderComponentTooltip(this.font, List.of(Component.literal("§a确认并保存配置")), mouseX, mouseY);
        }
    }
}
