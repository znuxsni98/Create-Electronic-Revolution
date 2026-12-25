package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.client.render.ClientDeviceLocator;
import com.minecart.create_electronic_revolution.gui.widget.CreateDisplayLinkGuiHelper;
import com.minecart.create_electronic_revolution.init.block.ModBlocks;
import com.minecart.create_electronic_revolution.init.blockentity.wireless.RadioHubBlockEntity;
import com.minecart.create_electronic_revolution.network.ModMessages;
import com.minecart.create_electronic_revolution.network.packet.RefreshRadioHubPacket;
import com.minecart.create_electronic_revolution.wireless.WirelessNetworkManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * 电波中枢配置与设备总览界面（基于机械动力原生 {@code display_link.png} 框架）：
 * <ul>
 *   <li>顶部展示绑定控制终端坐标、在线状态、扫描半径及「刷新」按钮；</li>
 *   <li>中部可滚动列表实时展示电波中枢扫描到的全部网络设备（类型、别名、频段、坐标、跳数与实时值）；</li>
 *   <li>点击「刷新」立即发包通知服务端重新吸附机柜并扫描无线网络，同步刷新列表。</li>
 * </ul>
 */
public class RadioHubScreen extends Screen {

    private static final int PANEL_W = CreateDisplayLinkGuiHelper.NATIVE_W; // 227px 原生宽度
    private static final int PANEL_H = 222;
    private static final int DIVIDER_Y = 66;
    private static final int ROW_H = 22;
    private static final int VISIBLE_ROWS = 5;

    private final RadioHubBlockEntity hub;
    private int leftPos;
    private int topPos;
    private int scrollOffset = 0;
    private int activeCategory = 0;
    private static final String[] HUB_CATEGORIES = {"全部", "采集", "控制", "仓储", "红石", "动力"};

    private int refreshBtnX, refreshBtnY, refreshBtnW, refreshBtnH;
    private int listX, listY, listW, listH;
    private int hostIconX, hostIconY;

    public RadioHubScreen(RadioHubBlockEntity hub) {
        super(Component.translatable("block.create_electronic_revolution.radio_hub"));
        this.hub = hub;
    }

    public static void open(RadioHubBlockEntity hub) {
        Minecraft.getInstance().setScreen(new RadioHubScreen(hub));
        // 打开界面时顺便请求服务端同步最新扫描结果
        ModMessages.sendToServer(new RefreshRadioHubPacket(hub.getBlockPos()));
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - PANEL_W) / 2;
        this.topPos = (this.height - PANEL_H) / 2;

        int innerL = leftPos + CreateDisplayLinkGuiHelper.TRIM_W + 6;
        int innerR = leftPos + PANEL_W - CreateDisplayLinkGuiHelper.TRIM_W - 6;

        this.hostIconX = innerL;
        this.hostIconY = topPos + 26;

        this.refreshBtnW = 46;
        this.refreshBtnH = 18;
        this.refreshBtnX = innerR - refreshBtnW;
        this.refreshBtnY = topPos + 27;

        this.listX = innerL;
        this.listY = topPos + DIVIDER_Y + 8;
        this.listW = innerR - innerL;
        this.listH = VISIBLE_ROWS * ROW_H;
        int tabX = innerL;
        int tabY = topPos + 49;
        int tabW = Math.max(30, (innerR - innerL - 10) / HUB_CATEGORIES.length - 2);
        for (int ci = 0; ci < HUB_CATEGORIES.length; ci++) {
            final int catIdx = ci;
            this.addRenderableWidget(new com.minecart.create_electronic_revolution.gui.widget.CreateStyleButton(
                    tabX + ci * (tabW + 2), tabY, tabW, 13,
                    Component.literal(HUB_CATEGORIES[ci]),
                    b -> {
                        activeCategory = catIdx;
                        scrollOffset = 0;
                    },
                    com.minecart.create_electronic_revolution.gui.widget.CreateStyleButton.Style.WOOD));
        }
    }

    private List<WirelessNetworkManager.NetworkDeviceInfo> filteredDevices() {
        List<WirelessNetworkManager.NetworkDeviceInfo> all = hub.getCachedDevices();
        if (activeCategory == 0) return all;
        List<WirelessNetworkManager.NetworkDeviceInfo> out = new java.util.ArrayList<>();
        for (WirelessNetworkManager.NetworkDeviceInfo dev : all) {
            String s = (dev.deviceType() == null ? "" : dev.deviceType()) + " " + (dev.label() == null ? "" : dev.label());
            boolean ok = switch (activeCategory) {
                case 1 -> s.contains("采集") || s.contains("表") || s.contains("读") || s.contains("传感") || s.contains("中继");
                case 2 -> s.contains("控") || s.contains("阀") || s.contains("驱动") || s.contains("显示") || s.contains("终端");
                case 3 -> s.contains("仓") || s.contains("包") || s.contains("货") || s.contains("箱") || s.contains("物流");
                case 4 -> s.contains("红石") || s.contains("频");
                case 5 -> s.contains("转速") || s.contains("应力") || s.contains("动力") || s.contains("马达");
                default -> true;
            };
            if (ok) out.add(dev);
        }
        return out;
    }

    private boolean isIn(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        List<WirelessNetworkManager.NetworkDeviceInfo> devices = filteredDevices();
        int maxScroll = Math.max(0, devices.size() - VISIBLE_ROWS);
        if (maxScroll > 0 && isIn(mouseX, mouseY, listX, listY, listW, listH)) {
            int step = delta > 0 ? -1 : 1;
            scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset + step));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (CreateDisplayLinkGuiHelper.isMouseOverConfirm(leftPos, topPos, PANEL_W, PANEL_H, mouseX, mouseY)) {
                this.onClose();
                return true;
            }
            if (isIn(mouseX, mouseY, refreshBtnX, refreshBtnY, refreshBtnW, refreshBtnH)) {
                ModMessages.sendToServer(new RefreshRadioHubPacket(hub.getBlockPos()));
                return true;
            }
            List<WirelessNetworkManager.NetworkDeviceInfo> devices = filteredDevices();
            int maxScroll = Math.max(0, devices.size() - VISIBLE_ROWS);
            int rowW = listW - (maxScroll > 0 ? 7 : 2);
            for (int i = 0; i < VISIBLE_ROWS; i++) {
                int idx = scrollOffset + i;
                if (idx >= devices.size()) break;
                int ry = listY + 1 + i * ROW_H;
                int locX = listX + rowW - 26;
                int locY = ry + 10;
                if (isIn(mouseX, mouseY, locX, locY, 24, 10)) {
                    WirelessNetworkManager.NetworkDeviceInfo dev = devices.get(idx);
                    String dName = (dev.frequency() != null && !dev.frequency().isBlank()) ? dev.frequency() : dev.label();
                    ClientDeviceLocator.locate(dev.pos(), dName);
                    this.onClose();
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256 || keyCode == 257 || keyCode == 335) {
            this.onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private static String deviceKindBadge(String kind) {
        return switch (kind) {
            case "connector" -> "[连]";
            case "terminal" -> "[终]";
            case "advanced" -> "[高]";
            case "relay" -> "[继]";
            default -> "[设]";
        };
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(gui);

        ItemStack preview = new ItemStack(ModBlocks.RADIO_HUB.get());
        CreateDisplayLinkGuiHelper.drawDisplayLinkFrame(
                gui, this.font, leftPos, topPos, PANEL_W, PANEL_H,
                "电波中枢 - 网络设备", DIVIDER_Y, 33, DIVIDER_Y + 20,
                mouseX, mouseY, preview);

        BlockPos bound = hub.getBoundTerminal();
        boolean online = hub.isHubOnline();
        int range = Config.SPEC.isLoaded() ? Config.RADIO_HUB_RANGE.get() : 96;
        List<WirelessNetworkManager.NetworkDeviceInfo> devices = filteredDevices();
        int maxScroll = Math.max(0, devices.size() - VISIBLE_ROWS);
        if (scrollOffset > maxScroll) scrollOffset = maxScroll;

        // 1. 顶部主机图标 + 状态摘要 + 刷新按钮
        CreateDisplayLinkGuiHelper.drawIconSlot(gui, hostIconX, hostIconY,
                bound != null ? new ItemStack(ModBlocks.CONTROL_TERMINAL.get()) : ItemStack.EMPTY);

        int infoX = hostIconX + 25;
        String hostLine = bound == null
                ? "未接入控制终端"
                : String.format("主机 (%d,%d,%d)", bound.getX(), bound.getY(), bound.getZ());
        gui.drawString(this.font, this.font.plainSubstrByWidth(hostLine, refreshBtnX - infoX - 4),
                infoX, topPos + 27, bound == null ? 0xFFFF8880 : 0xFFEAE4D5, true);

        String stateLine = bound == null
                ? "紧贴机柜或用连接器绑定"
                : String.format("%s | 半径 %d格", online ? "● 在线" : "○ 待机", range);
        gui.drawString(this.font, this.font.plainSubstrByWidth(stateLine, refreshBtnX - infoX - 4),
                infoX, topPos + 39, online ? 0xFF7BE09C : 0xFFE6C875, true);

        boolean hovRefresh = isIn(mouseX, mouseY, refreshBtnX, refreshBtnY, refreshBtnW, refreshBtnH);
        CreateDisplayLinkGuiHelper.drawScrollBar(gui, this.font, refreshBtnX, refreshBtnY, refreshBtnW, refreshBtnH,
                "↻ 刷新", hovRefresh, true);

        // 2. 设备列表凹槽容器
        gui.fill(listX - 1, listY - 1, listX + listW + 1, listY + listH + 1, 0xFF3A3A3A);
        gui.fill(listX, listY, listX + listW, listY + listH, 0xFF474747);

        WirelessNetworkManager.NetworkDeviceInfo hoveredDev = null;
        if (devices.isEmpty()) {
            String emptyTxt = bound == null ? "请先将电波中枢接入计算机机柜" : "当前范围内暂未扫描到无线设备";
            int ew = this.font.width(emptyTxt);
            gui.drawString(this.font, emptyTxt, listX + (listW - ew) / 2, listY + listH / 2 - 4, 0xFFC5BFA8, false);
        } else {
            int barReserve = maxScroll > 0 ? 6 : 0;
            int rowW = listW - 2 - barReserve;
            for (int i = 0; i < VISIBLE_ROWS; i++) {
                int idx = scrollOffset + i;
                if (idx >= devices.size()) break;
                WirelessNetworkManager.NetworkDeviceInfo dev = devices.get(idx);
                int ry = listY + 1 + i * ROW_H;
                boolean hovRow = isIn(mouseX, mouseY, listX + 1, ry, rowW, ROW_H - 2);
                if (hovRow) hoveredDev = dev;

                int rowBg = hovRow ? 0xFF6B6B6B : ((i & 1) == 0 ? 0xFF555555 : 0xFF4E4E4E);
                gui.fill(listX + 1, ry, listX + 1 + rowW, ry + ROW_H - 2, rowBg);
                gui.fill(listX + 1, ry + ROW_H - 2, listX + 1 + rowW, ry + ROW_H - 1, 0xFF3E3E3E);

                // 在线绿点 / 离线红点 + 设备图标
                int dotCol = dev.online() ? 0xFF6CE896 : 0xFFE86C6C;
                gui.fill(listX + 3, ry + 7, listX + 6, ry + 11, dotCol);
                ItemStack devIcon = ControlTerminalScreen.resolveDeviceIcon(dev);
                if (!devIcon.isEmpty()) {
                    gui.pose().pushPose();
                    gui.pose().translate(listX + 8, ry + 2, 0.0F);
                    gui.pose().scale(0.9F, 0.9F, 1.0F);
                    gui.renderItem(devIcon, 0, 0);
                    gui.pose().popPose();
                }

                // 第一行：名称 + 独立 ID
                String title = (dev.frequency() != null && !dev.frequency().isBlank()) ? dev.frequency() : dev.label();
                if (dev.frequency() != null && !dev.frequency().isBlank()) {
                    title += "  §8ID:" + dev.frequency();
                }
                gui.drawString(this.font, this.font.plainSubstrByWidth(title, rowW - 56),
                        listX + 25, ry + 2, 0xFFF2EFE8, false);

                // 右侧实时值
                String valStr = ControlTerminalScreen.formatValue(dev.liveValue());
                int vw = this.font.width(valStr);
                gui.drawString(this.font, valStr, listX + rowW - vw - 2, ry + 2,
                        dev.online() ? 0xFF8CE8A8 : 0xFFAAAAAA, false);

                // 第二行：坐标 + 跳数
                String sub = String.format("(%d, %d, %d)  %s",
                        dev.pos().getX(), dev.pos().getY(), dev.pos().getZ(),
                        dev.online() ? (dev.hops() + "跳") : "离线");
                gui.drawString(this.font, this.font.plainSubstrByWidth(sub, rowW - 56),
                        listX + 25, ry + 11, 0xFFB8B4AA, false);
                int locX = listX + rowW - 26;
                int locY = ry + 10;
                boolean locHov = isIn(mouseX, mouseY, locX, locY, 24, 10);
                gui.fill(locX, locY, locX + 24, locY + 10, locHov ? 0xFF3E8AA6 : 0xFF285566);
                gui.renderOutline(locX, locY, 24, 10, 0xFF66D9FF);
                gui.drawString(this.font, "定位", locX + 4, locY + 1, 0xFFE6FAFF, false);
            }

            // 滚动条
            if (maxScroll > 0) {
                int sbX = listX + listW - 5;
                gui.fill(sbX, listY + 1, sbX + 4, listY + listH - 1, 0xFF383838);
                int thumbH = Math.max(14, (listH - 2) * VISIBLE_ROWS / devices.size());
                int thumbY = listY + 1 + (listH - 2 - thumbH) * scrollOffset / maxScroll;
                gui.fill(sbX, thumbY, sbX + 4, thumbY + thumbH, 0xFFAEAEAE);
            }
        }

        // 3. 底部浅灰状态栏文字
        String footerTxt = String.format("已扫描设备: %d 台%s",
                devices.size(), maxScroll > 0 ? " (滚轮翻页)" : "");
        gui.drawString(this.font, footerTxt, leftPos + 8, topPos + PANEL_H - 16, 0xFF3E2614, false);

        super.render(gui, mouseX, mouseY, partialTick);

        // 4. Tooltip
        if (hovRefresh) {
            gui.renderComponentTooltip(this.font, List.of(
                    Component.literal("§e刷新无线网络"),
                    Component.literal("§7重新检测相连机柜并扫描范围内所有设备")
            ), mouseX, mouseY);
        } else if (hoveredDev != null) {
            gui.renderComponentTooltip(this.font, List.of(
                    Component.literal("§e" + hoveredDev.label()),
                    Component.literal("§7类型: §f" + hoveredDev.deviceType() + "  §7名称: §b" + (hoveredDev.label().isEmpty() ? "未命名" : hoveredDev.label()) + "  §8ID:" + (hoveredDev.frequency().isEmpty() ? "-" : hoveredDev.frequency())),
                    Component.literal(String.format("§7坐标: §f(%d, %d, %d)", hoveredDev.pos().getX(), hoveredDev.pos().getY(), hoveredDev.pos().getZ())),
                    Component.literal("§7状态: " + (hoveredDev.online() ? "§a在线 (" + hoveredDev.hops() + " 跳)" : "§c离线"))
            ), mouseX, mouseY);
        } else if (CreateDisplayLinkGuiHelper.isMouseOverConfirm(leftPos, topPos, PANEL_W, PANEL_H, mouseX, mouseY)) {
            gui.renderComponentTooltip(this.font, List.of(Component.literal("§a关闭界面")), mouseX, mouseY);
        }
    }
}
