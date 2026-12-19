package com.minecart.create_electronic_revolution.client.screen;

import com.minecart.create_electronic_revolution.content.wireless.NetworkConnectorBlockEntity;
import com.minecart.create_electronic_revolution.network.ModMessages;
import com.minecart.create_electronic_revolution.network.packet.UpdateNetworkConnectorPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * 网络连接器配置界面（参考机械动力 Display Link 显示连接器界面风格）：
 * 展示附着目标设备图标与绑定主机状态，支持点选采集/操作工作模式、编辑无线频段与自定义设备备注名。
 */
public class NetworkConnectorScreen extends Screen {

    private static final int PANEL_W = 286;
    private static final int PANEL_H = 234;

    private static final String[] READ_MODES = {
            "自动识别", "物品填充率%", "物品总数", "流体填充率%",
            "电量填充率%", "红石/比较器", "前方敌对数",
            "应力占用率%", "应力过载(0/1)", "当前转速RPM"
    };
    private static final int[] READ_MODE_IDS = {
            NetworkConnectorBlockEntity.MODE_AUTO_READ,
            NetworkConnectorBlockEntity.MODE_READ_ITEMS_PCT,
            NetworkConnectorBlockEntity.MODE_READ_ITEMS_COUNT,
            NetworkConnectorBlockEntity.MODE_READ_FLUID_PCT,
            NetworkConnectorBlockEntity.MODE_READ_ENERGY_PCT,
            NetworkConnectorBlockEntity.MODE_READ_REDSTONE,
            NetworkConnectorBlockEntity.MODE_READ_HOSTILES,
            NetworkConnectorBlockEntity.MODE_READ_STRESS_PCT,
            NetworkConnectorBlockEntity.MODE_READ_OVERSTRESSED,
            NetworkConnectorBlockEntity.MODE_READ_SPEED_RPM
    };
    private static final String[] ACTUATE_MODES = {
            "红石输出(0~15)", "开关门/拉杆", "调控转速(RPM)"
    };
    private static final int[] ACTUATE_MODE_IDS = {
            NetworkConnectorBlockEntity.MODE_ACTUATE_REDSTONE,
            NetworkConnectorBlockEntity.MODE_ACTUATE_TOGGLE,
            NetworkConnectorBlockEntity.MODE_ACTUATE_SPEED_RPM
    };
    private static final String[] PRESET_FREQS = {
            "link_1", "link_2", "stress_overload", "speed_ctrl", "alpha", "beta", "alarm"
    };

    private final NetworkConnectorBlockEntity connector;
    private int selectedMode;
    private int leftPos;
    private int topPos;

    private EditBox freqBox;
    private EditBox labelBox;

    public NetworkConnectorScreen(NetworkConnectorBlockEntity connector) {
        super(Component.translatable("block.create_electronic_revolution.network_connector"));
        this.connector = connector;
        this.selectedMode = connector.getMode();
    }

    public static void open(NetworkConnectorBlockEntity connector) {
        Minecraft.getInstance().setScreen(new NetworkConnectorScreen(connector));
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - PANEL_W) / 2;
        this.topPos = (this.height - PANEL_H) / 2;

        int x = leftPos;
        int y = topPos;

        this.freqBox = new EditBox(this.font, x + 58, y + 166, 134, 16, Component.literal("无线频段"));
        this.freqBox.setMaxLength(32);
        this.freqBox.setValue(connector.getFrequency());
        this.addRenderableWidget(this.freqBox);

        this.addRenderableWidget(new CreateStyleButton(x + 196, y + 165, 78, 18, Component.literal("切换预设频段"), b -> {
            String cur = freqBox.getValue().trim();
            int nextIdx = 0;
            for (int i = 0; i < PRESET_FREQS.length; i++) {
                if (PRESET_FREQS[i].equals(cur)) {
                    nextIdx = (i + 1) % PRESET_FREQS.length;
                    break;
                }
            }
            freqBox.setValue(PRESET_FREQS[nextIdx]);
        }, CreateStyleButton.Style.WOOD));

        this.labelBox = new EditBox(this.font, x + 58, y + 188, 216, 16, Component.literal("设备备注名"));
        this.labelBox.setMaxLength(32);
        this.labelBox.setValue(connector.getCustomLabel());
        this.addRenderableWidget(this.labelBox);

        this.addRenderableWidget(new CreateStyleButton(x + 68, y + 210, 72, 18, Component.literal("确认保存"), b -> {
            saveAndClose();
        }, CreateStyleButton.Style.BRASS));

        this.addRenderableWidget(new CreateStyleButton(x + 148, y + 210, 72, 18, Component.literal("取消"), b -> {
            this.onClose();
        }, CreateStyleButton.Style.WOOD));
    }

    private void saveAndClose() {
        String freq = freqBox.getValue().trim();
        if (freq.isEmpty()) {
            freq = "link_1";
        }
        String customLabel = labelBox.getValue().trim();
        ModMessages.sendToServer(new UpdateNetworkConnectorPacket(
                connector.getBlockPos(), selectedMode, freq, customLabel));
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

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            // 左侧采集模式按钮（0..6，2列排布）
            int rx = leftPos + 10;
            int ry = topPos + 72;
            for (int i = 0; i < READ_MODES.length; i++) {
                int col = i % 2;
                int row = i / 2;
                int bx = rx + col * 86;
                int by = ry + row * 17;
                if (mouseX >= bx && mouseX <= bx + 82 && mouseY >= by && mouseY <= by + 15) {
                    selectedMode = READ_MODE_IDS[i];
                    return true;
                }
            }
            // 右侧操作模式按钮
            int ax = leftPos + 188;
            int ay = topPos + 72;
            for (int i = 0; i < ACTUATE_MODES.length; i++) {
                int by = ay + i * 20;
                if (mouseX >= ax && mouseX <= ax + 88 && mouseY >= by && mouseY <= by + 17) {
                    selectedMode = ACTUATE_MODE_IDS[i];
                    return true;
                }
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
        int x = leftPos;
        int y = topPos;

        // 机械动力黄铜与羊皮纸外框
        gui.fill(x - 2, y - 2, x + PANEL_W + 2, y + PANEL_H + 2, ControlTerminalScreen.COL_WOOD_OUTER);
        gui.fill(x - 1, y - 1, x + PANEL_W + 1, y + PANEL_H + 1, ControlTerminalScreen.COL_BRASS_ACCENT);
        gui.fill(x, y, x + PANEL_W, y + PANEL_H, ControlTerminalScreen.COL_WOOD_PANEL);

        // 顶部标题栏
        gui.fill(x, y, x + PANEL_W, y + 21, ControlTerminalScreen.COL_PARCHMENT_MID);
        gui.fill(x, y + 20, x + PANEL_W, y + 21, ControlTerminalScreen.COL_WOOD_OUTER);
        gui.drawString(this.font, "网络连接器配置", x + 10, y + 7, 0xFF3A2618, false);

        boolean online = connector.isSignalOnline();
        BlockPos bound = connector.getBoundTerminal();
        String statusText;
        int statusCol;
        if (bound == null) {
            statusText = "○ 未绑定控制终端";
            statusCol = 0xFFB83B32;
        } else if (online) {
            statusText = "● 在线 (" + Math.max(0, connector.getLastHops()) + "跳)";
            statusCol = 0xFF287A42;
        } else {
            statusText = "○ 离线 / 超出范围";
            statusCol = 0xFFB85C28;
        }
        int sw = this.font.width(statusText);
        gui.drawString(this.font, statusText, x + PANEL_W - sw - 10, y + 7, statusCol, false);

        // 附着设备信息卡片（参考显示连接器顶部信息槽）
        gui.fill(x + 8, y + 26, x + PANEL_W - 8, y + 54, ControlTerminalScreen.COL_WOOD_WELL);
        gui.fill(x + 12, y + 30, x + 32, y + 50, 0xFF2B221B);
        ItemStack attachedStack = connector.getAttachedBlockStack();
        if (!attachedStack.isEmpty()) {
            gui.renderItem(attachedStack, x + 14, y + 32);
        }
        String devName = connector.getAttachedBlockName();
        gui.drawString(this.font, "附着设备: " + devName, x + 38, y + 31, 0xFFF2E6D0, false);
        String boundStr = bound == null
                ? "用网络连接器右键控制终端后再贴附绑定"
                : String.format("主机(%d,%d,%d)  |  实时值: %s",
                bound.getX(), bound.getY(), bound.getZ(), ControlTerminalScreen.formatValue(connector.getLiveValue()));
        gui.drawString(this.font, boundStr, x + 38, y + 43, 0xFFD9CCB2, false);

        // 工作模式选择区
        gui.drawString(this.font, "采集信息模式 (上传至频段):", x + 10, y + 60, 0xFF8CE0C8, false);
        gui.drawString(this.font, "操作设备模式:", x + 188, y + 60, 0xFFF2D272, false);

        int rx = x + 10;
        int ry = y + 72;
        for (int i = 0; i < READ_MODES.length; i++) {
            int col = i % 2;
            int row = i / 2;
            int bx = rx + col * 86;
            int by = ry + row * 17;
            drawModeOption(gui, bx, by, 82, 15, READ_MODES[i], selectedMode == READ_MODE_IDS[i], mouseX, mouseY, 0xFF2E4D46);
        }

        int ax = x + 188;
        int ay = y + 72;
        for (int i = 0; i < ACTUATE_MODES.length; i++) {
            int by = ay + i * 20;
            drawModeOption(gui, ax, by, 88, 17, ACTUATE_MODES[i], selectedMode == ACTUATE_MODE_IDS[i], mouseX, mouseY, 0xFF5A452B);
        }

        // 输入框标签
        gui.drawString(this.font, "无线频段:", x + 10, y + 170, 0xFFF2E6D0, false);
        gui.drawString(this.font, "设备备注:", x + 10, y + 192, 0xFFF2E6D0, false);

        super.render(gui, mouseX, mouseY, partialTick);
    }

    private void drawModeOption(GuiGraphics gui, int x, int y, int w, int h, String label,
                                boolean selected, int mx, int my, int activeFill) {
        boolean hov = mx >= x && mx <= x + w && my >= y && my <= y + h;
        int border = selected ? ControlTerminalScreen.COL_SELECT_GOLD : (hov ? ControlTerminalScreen.COL_BRASS_ACCENT : 0xFF221812);
        int fill = selected ? activeFill : (hov ? 0xFF4F3A2C : ControlTerminalScreen.COL_WOOD_WELL);
        gui.fill(x - 1, y - 1, x + w + 1, y + h + 1, border);
        gui.fill(x, y, x + w, y + h, fill);
        int tw = this.font.width(label);
        gui.drawString(this.font, label, x + (w - tw) / 2, y + (h - 8) / 2,
                selected ? 0xFFFFFFFF : 0xFFE6DEC8, false);
    }
}
