package com.minecart.create_electronic_revolution.gui.container.screen;

import com.minecart.create_electronic_revolution.Config;
import com.minecart.create_electronic_revolution.computer.graph.CreateFilterHelper;
import com.minecart.create_electronic_revolution.computer.graph.GraphNode;
import com.minecart.create_electronic_revolution.computer.graph.NodeType;
import com.minecart.create_electronic_revolution.computer.graph.SimpleChannelBus;
import com.minecart.create_electronic_revolution.init.blockentity.rack.ControlTerminalBlockEntity;
import com.minecart.create_electronic_revolution.wireless.WirelessNetworkManager;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * 控制终端节点与框选调整手柄渲染器：
 * 负责绘制单个计算节点（标题栏、引脚、参数行、内联物品槽、底部实时值）以及标签框/便签的 8 控制点调整浮层。
 */
final class TerminalNodeRenderer {

    private final ControlTerminalScreen s;

    TerminalNodeRenderer(ControlTerminalScreen screen) {
        this.s = screen;
    }

    /**
     * 缩放友好的节点文字绘制：在缩小视图（zoom < 0.85）时启用阴影并适当补偿字号，
     * 同时按像素宽度精确裁剪，避免中文笔画在低缩放下缺笔断字或溢出。
     */
    void drawNodeText(GuiGraphics gui, String text, int x, int y, int maxWorldW, int color, boolean rightAlign) {
        if (text == null || text.isEmpty() || maxWorldW <= 4) {
            return;
        }
        Font font = s.getScreenFont();
        float zoom = s.zoom;
        boolean shadow = zoom < 0.98F;
        float textScale = 1.0F;
        if (zoom < 0.85F) {
            textScale = Math.min(1.22F, 0.85F / Math.max(0.35F, zoom));
        }
        int availPx = Math.max(8, (int) Math.floor(maxWorldW / textScale));
        String clipped = font.width(text) > availPx
                ? font.plainSubstrByWidth(text, Math.max(4, availPx - 6)) + ".."
                : text;
        int tw = font.width(clipped);

        if (Math.abs(textScale - 1.0F) < 0.02F) {
            int dx = rightAlign ? (x - tw) : x;
            gui.drawString(font, clipped, dx, y, color, shadow);
        } else {
            gui.pose().pushPose();
            float drawX = rightAlign ? (x - tw * textScale) : x;
            float drawY = y - (textScale - 1.0F) * 4.0F;
            gui.pose().translate(drawX, drawY, 0.0F);
            gui.pose().scale(textScale, textScale, 1.0F);
            gui.drawString(font, clipped, 0, 0, color, shadow);
            gui.pose().popPose();
        }
    }

    void renderNode(GuiGraphics gui, GraphNode node, double liveValue, double[] multiVals,
                    boolean timingUnlocked, boolean logicMathWarn, double wxMouse, double wyMouse) {
        Font font = s.getScreenFont();
        int nx = node.x;
        int ny = node.y;
        int nh = s.getNodeHeight(node);
        int nodeW = ControlTerminalScreen.NODE_W;
        int headerH = ControlTerminalScreen.HEADER_H;
        int pinRowH = ControlTerminalScreen.PIN_ROW_H;
        int paramRowH = ControlTerminalScreen.PARAM_ROW_H;
        int footerH = ControlTerminalScreen.FOOTER_H;
        boolean selected = s.selectedNodeIds.contains(node.id);

        // 投影与外框
        gui.fill(nx + 2, ny + 2, nx + nodeW + 2, ny + nh + 2, 0x66000000);
        if (logicMathWarn) {
            gui.fill(nx - 2, ny - 2, nx + nodeW + 2, ny + nh + 2, 0xFFF5C842);
        } else if (selected) {
            gui.fill(nx - 2, ny - 2, nx + nodeW + 2, ny + nh + 2, ControlTerminalScreen.COL_SELECT_GOLD);
        }

        boolean isUpNode = ControlTerminalScreen.isRelationHighlightEnabled() && s.upstreamHighlightIds.contains(node.id);
        boolean isDownNode = ControlTerminalScreen.isRelationHighlightEnabled() && s.downstreamHighlightIds.contains(node.id);
        if (isUpNode && !selected) {
            gui.fill(nx - 2, ny - 2, nx + nodeW + 2, ny + nh + 2, 0xCC4CC9F0);
        } else if (isDownNode && !selected) {
            gui.fill(nx - 2, ny - 2, nx + nodeW + 2, ny + nh + 2, 0xCCFF9F1C);
        }
        int borderCol = logicMathWarn ? 0xFFFFE680
                : (selected ? 0xFFFFF0B0 : (isUpNode ? 0xFF4CC9F0 : (isDownNode ? 0xFFFF9F1C : ControlTerminalScreen.COL_WOOD_OUTER)));
        gui.fill(nx - 1, ny - 1, nx + nodeW + 1, ny + nh + 1, borderCol);
        gui.fill(nx, ny, nx + nodeW, ny + nh, 0xFF28292D);
        int headerCol = switch (node.type) {
            case SUB_INPUT -> 0xFF3E7A55;
            case SUB_OUTPUT -> 0xFF9C6434;
            case SUBGRAPH -> 0xFF8C5B38;
            default -> node.type.getCategory().getHeaderColor();
        };
        gui.fill(nx, ny, nx + nodeW, ny + headerH, headerCol);
        gui.fill(nx, ny + headerH - 1, nx + nodeW, ny + headerH, 0x44000000);

        String titleStr;
        if (node.hasFusedConstant()) {
            titleStr = node.getFusedDisplayTitle();
        } else if (node.type == NodeType.SUBGRAPH) {
            titleStr = (node.textParam == null || node.textParam.isBlank()) ? "封装模块" : node.textParam;
        } else if (node.type == NodeType.CONSTANT && node.textParam != null && !node.textParam.isBlank()) {
            titleStr = "常数: " + node.textParam;
        } else if (node.type == NodeType.UI_SWITCH && node.textParam != null && !node.textParam.isBlank()) {
            titleStr = "开关: " + node.textParam;
        } else if (node.type == NodeType.UI_BUTTON && node.textParam != null && !node.textParam.isBlank()) {
            titleStr = "按钮: " + node.textParam;
        } else {
            titleStr = Component.translatable(node.type.getTranslationKey()).getString();
        }
        String headerLabel = logicMathWarn ? ("⚠ " + titleStr) : titleStr;
        int headerMaxW = node.type == NodeType.OUTPUT_DISPLAY ? (nodeW - 44) : (nodeW - 26);
        drawNodeText(gui, headerLabel, nx + 4, ny + 4, headerMaxW, logicMathWarn ? 0xFFFFEB8A : 0xFFFFFFFF, false);

        if (node.type == NodeType.OUTPUT_DISPLAY) {
            int outCnt = node.getDisplayChannelCount();
            boolean hoverPlus = wxMouse >= nx + nodeW - 23 && wxMouse < nx + nodeW - 14
                    && wyMouse >= ny && wyMouse <= ny + headerH;
            gui.drawString(font, "+", nx + nodeW - 20, ny + 4, hoverPlus ? 0xFF7BE09C : 0xFFE6CFA0, false);
            if (outCnt > 0) {
                boolean hoverMinus = wxMouse >= nx + nodeW - 32 && wxMouse < nx + nodeW - 23
                        && wyMouse >= ny && wyMouse <= ny + headerH;
                gui.drawString(font, "-", nx + nodeW - 29, ny + 4, hoverMinus ? 0xFFFFA070 : 0xFFC5BFA8, false);
            }
        }

        if (node.type != NodeType.OUTPUT_DISPLAY) {
            boolean hoverHelp = wxMouse >= nx + nodeW - 24 && wxMouse < nx + nodeW - 14
                    && wyMouse >= ny && wyMouse <= ny + headerH;
            gui.drawString(font, "?", nx + nodeW - 20, ny + 4, hoverHelp ? 0xFFF2D272 : 0xFFD9CCB2, false);
        }

        boolean hoverDel = wxMouse >= nx + nodeW - 14 && wxMouse <= nx + nodeW
                && wyMouse >= ny && wyMouse <= ny + headerH;
        gui.drawString(font, "×", nx + nodeW - 9, ny + 4, hoverDel ? 0xFFFF4444 : 0xFFFFD8D0, false);

        double pinHitX = ControlTerminalScreen.PIN_HIT_RADIUS / s.zoom;
        double pinHitY = Math.min(ControlTerminalScreen.PIN_HIT_RADIUS / s.zoom, pinRowH * 0.5);

        String[] inNames = node.getInputNames();
        String[] outNames = node.getOutputNames();
        boolean showPerPinVal = outNames.length > 1 || node.type == NodeType.OUTPUT_DISPLAY;
        int inMaxW = showPerPinVal ? 42 : 52;
        for (int i = 0; i < inNames.length; i++) {
            int py = s.inputPinWorldY(node, i);
            boolean fused = s.isPinFused(node, i);
            if (fused) {
                gui.fill(nx + 4, py - 5, nx + 46, py + 5, 0xFF3E3122);
                drawNodeText(gui, inNames[i], nx + 6, py - 4, 38, 0xFFF2D272, false);
            } else {
                boolean hoverPin = Math.abs(wxMouse - nx) <= pinHitX && Math.abs(wyMouse - py) <= pinHitY;
                int typeCol = TerminalWireGeometry.pinSignalColor(node, false, i);
                int outer = hoverPin ? 0xFFFFFFFF : (s.wiringFromNodeId >= 0 ? 0xFF7BE0FF : typeCol);
                gui.fill(nx - 4, py - 4, nx + 4, py + 4, outer);
                gui.fill(nx - 2, py - 2, nx + 2, py + 2, hoverPin ? typeCol : 0xFF2B2D33);
                drawNodeText(gui, inNames[i], nx + 6, py - 4, inMaxW, 0xFFD8D4C8, false);
            }
        }

        boolean isDisplayNode = (node.type == NodeType.OUTPUT_DISPLAY);
        for (int i = 0; i < outNames.length; i++) {
            int py = s.outputPinWorldY(node, i);
            int px = s.outputPinWorldX(node);
            double pinVal = (multiVals != null && i < multiVals.length) ? multiVals[i] : liveValue;
            boolean activePin = Math.abs(pinVal) > 1e-4;
            boolean hoverPin = Math.abs(wxMouse - px) <= pinHitX && Math.abs(wyMouse - py) <= pinHitY;
            int typeCol = TerminalWireGeometry.pinSignalColor(node, true, i);
            int pinColor = hoverPin ? 0xFFFFFFFF : (activePin ? typeCol : ((typeCol & 0x00FFFFFF) | 0xB8000000));
            gui.fill(px - 4, py - 4, px + 4, py + 4, 0xFF1A1B1E);
            gui.fill(px - 3, py - 3, px + 3, py + 3, pinColor);
            String outLabel = isDisplayNode ? ("出" + (i + 1)) : (showPerPinVal ? (outNames[i] + ":" + TerminalWireGeometry.formatValue(pinVal)) : outNames[i]);
            int outCol = (showPerPinVal && !isDisplayNode) ? (activePin ? 0xFF7BE09C : 0xFFD8D4C8) : 0xFFEAE4D5;
            drawNodeText(gui, outLabel, px - 6, py - 4, isDisplayNode ? 22 : (showPerPinVal ? 62 : 52), outCol, true);
        }

        if (isDisplayNode) {
            int boxL = nx + 28;
            int boxR = nx + nodeW - (outNames.length > 0 ? 28 : 8);
            int boxT = ny + headerH + 3;
            int boxB = ny + nh - footerH - 3;
            gui.fill(boxL - 1, boxT - 1, boxR + 1, boxB + 1, 0xFF4C6355);
            gui.fill(boxL, boxT, boxR, boxB, 0xFF121815);
            String valTxt = TerminalWireGeometry.formatValue(liveValue);
            int valCol = Math.abs(liveValue) > 1e-4 ? 0xFF7BF2A4 : 0xFF8AA896;
            int tw = Math.min(boxR - boxL - 4, font.width(valTxt));
            int txMid = boxL + Math.max(2, (boxR - boxL - tw) / 2);
            int tyMid = boxT + Math.max(2, (boxB - boxT - 8) / 2);
            drawNodeText(gui, valTxt, txMid, tyMid, boxR - boxL - 4, valCol, false);
        }

        int rows = Math.max(1, Math.max(inNames.length, outNames.length));
        int paramY = ny + headerH + rows * pinRowH;
        if (s.hasParamRow(node.type)) {
            if (node.type == NodeType.CREATE_LINK_OUT || node.type == NodeType.CREATE_LINK_IN) {
                int halfW = (nodeW - 10) / 2;
                int sxA = nx + 4;
                int sxB = nx + 6 + halfW;
                boolean hovA = wxMouse >= sxA && wxMouse <= sxA + halfW && wyMouse >= paramY && wyMouse <= paramY + paramRowH;
                boolean hovB = wxMouse >= sxB && wxMouse <= sxB + halfW && wyMouse >= paramY && wyMouse <= paramY + paramRowH;
                gui.fill(sxA, paramY + 1, sxA + halfW, paramY + paramRowH - 1, hovA ? 0xFF454852 : 0xFF1E2024);
                gui.fill(sxB, paramY + 1, sxB + halfW, paramY + paramRowH - 1, hovB ? 0xFF454852 : 0xFF1E2024);
                String nameA = CreateFilterHelper.shortLabel(node.itemParamA);
                String nameB = CreateFilterHelper.shortLabel(node.itemParamB);
                gui.drawString(font, nameA, sxA + Math.max(2, (halfW - font.width(nameA)) / 2), paramY + 4, 0xFFE6CFA0, false);
                gui.drawString(font, nameB, sxB + Math.max(2, (halfW - font.width(nameB)) / 2), paramY + 4, 0xFFC5BFA8, false);
            } else {
                int pRowH = s.nodeParamRowHeight(node.type);
                boolean hoverParam = wxMouse >= nx + 4 && wxMouse <= nx + nodeW - 4
                        && wyMouse >= paramY && wyMouse <= paramY + pRowH;
                int paramBg = hoverParam ? 0xFF3A3C42 : 0xFF1E2024;
                gui.fill(nx + 4, paramY + 1, nx + nodeW - 4, paramY + pRowH - 1, paramBg);
                String paramText = formatParamRowText(node);
                if (ControlTerminalScreen.isItemSlotNode(node.type)) {
                    List<String> items = CreateFilterHelper.splitMulti(node.itemParamA);
                    int slotCount = 4;
                    int scroll = s.clampedItemScroll(node.id, items.size());
                    int remaining = Math.max(0, items.size() - scroll);
                    int shown = Math.min(slotCount, remaining);
                    for (int ii = 0; ii < slotCount; ii++) {
                        int sx = nx + 5 + ii * 20;
                        int sy = paramY + 2;
                        gui.fill(sx, sy, sx + 18, sy + 18, 0xFF3E2B1E);
                        gui.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0xFF7D5D43);
                        if (ii < shown) {
                            ItemStack icon = CreateFilterHelper.decodeDisplayStack(items.get(scroll + ii));
                            if (!icon.isEmpty()) {
                                gui.renderItem(icon, sx + 1, sy + 1);
                            }
                        } else if (ii == shown && scroll == 0) {
                            gui.drawString(font, "+", sx + 6, sy + 5, 0xFFE6CFA0, false);
                        }
                    }
                    if (items.size() > slotCount) {
                        String pageTxt = (scroll + 1) + "/" + items.size();
                        drawNodeText(gui, pageTxt, nx + 5 + slotCount * 20 + 2, paramY + 7, 26, 0xFFF2D272, false);
                    }
                } else {
                    int tw = Math.min(nodeW - 10, font.width(paramText));
                    drawNodeText(gui, paramText, nx + (nodeW - tw) / 2, paramY + 4, nodeW - 10, 0xFFE6CFA0, false);
                }
            }
        }

        // 底部实时值回显
        int footY = ny + nh - footerH;
        gui.fill(nx, footY, nx + nodeW, ny + nh, 0xFF1E2024);
        renderNodeFooter(gui, font, node, liveValue, multiVals, outNames, timingUnlocked, logicMathWarn, nx, footY, nodeW);
    }


    private String resolveLiveDeviceDisplayName(String freq) {
        if (freq == null || freq.isBlank()) return "";
        ControlTerminalBlockEntity netBe = s.getMenu().getBlockEntity();
        if (netBe == null) return "";
        for (WirelessNetworkManager.NetworkDeviceInfo dev : netBe.getNetworkDevices()) {
            if (freq.equals(dev.frequency())) {
                return dev.displayName();
            }
        }
        return "";
    }

    private String resolveDeviceGroupName(String freq) {
        if (freq == null || freq.isBlank()) return "";
        ControlTerminalBlockEntity netBe = s.getMenu().getBlockEntity();
        if (netBe == null) return "";
        for (WirelessNetworkManager.NetworkDeviceInfo dev : netBe.getNetworkDevices()) {
            if (freq.equals(dev.frequency()) || freq.equals(dev.label())) {
                java.util.UUID gid = s.getLocalGraph().getNetworkGroups().findGroupOfItem(dev.deviceKey());
                if (gid != null) {
                    com.minecart.create_electronic_revolution.computer.graph.GroupTreeData.GroupNode g =
                            s.getLocalGraph().getNetworkGroups().findGroup(gid);
                    if (g != null && g.name != null && !g.name.isBlank()) {
                        return g.name.trim();
                    }
                }
                if (dev.autoGroupName() != null && !dev.autoGroupName().isBlank()) {
                    return dev.autoGroupName().trim();
                }
                break;
            }
        }
        return "";
    }

    private String formatParamRowText(GraphNode node) {
        return switch (node.type) {
            case CONSTANT -> String.format("-  %.1f  +", node.paramA);
            case UI_BUTTON -> node.paramA > 0.5 ? "[ ● 已按下 (1) ]" : "[ ○ 点击触发 (0) ]";
            case UI_SWITCH -> node.paramA > 0.5 ? "[ ● 开 (1) ]" : "[ ○ 关 (0) ]";
            case TEXT_CONST -> {
                String t = (node.textParam == null || node.textParam.isEmpty()) ? "(点设文本)" : node.textParam;
                yield t.length() > 12 ? t.substring(0, 12) + ".." : t;
            }
            case AUDIO_VOICE_CASSIE -> {
                String t = (node.textParam == null || node.textParam.isEmpty()) ? "(默认警报词)" : node.textParam;
                yield t.length() > 12 ? t.substring(0, 12) + ".." : t;
            }
            case DELAY, PULSE -> String.format("-  %d刻  +", (int) Math.round(node.paramA));
            case CLOCK -> String.format("- 周期%d +", (int) Math.round(node.paramA));
            case SMOOTH -> String.format("- %.2f +", node.paramA);
            case PID -> String.format("Kp:%.2f Ki:%.2f", node.paramA, node.paramB);
            case COMPARE -> "[ " + node.getCompareSymbol() + " ] (点击切换)";
            case MAP -> node.getMapLabel();
            case CLAMP, HYSTERESIS -> String.format("[%.1f ~ %.1f]", node.paramA, node.paramB);
            case DISPLAY_CONFIG -> {
                String ch = (node.textParam == null || node.textParam.isEmpty()) ? "main" : node.textParam;
                yield "配置 @" + (ch.length() > 8 ? ch.substring(0, 8) + ".." : ch);
            }
            case SPEAKER_VOLUME, SPEAKER_TRACK, AUDIO_PLAY_IMPORT, BEACON_CONTROL, DISPLAY_WRITE, DISPLAY_BAR, DISPLAY_STATUS, DISPLAY_THEME, DISPLAY_CLEAR, GFX_PIXEL, GFX_RECT, GFX_LINE -> {
                String ch = (node.textParam == null || node.textParam.isEmpty()) ? "(点设频道)" : node.textParam;
                String lbl = "@" + ch;
                yield lbl.length() > 12 ? lbl.substring(0, 12) + ".." : lbl;
            }
            case DISPLAY_TEXT, DISPLAY_TITLE, GFX_TEXT, GFX_IMAGE -> {
                String raw = (node.textParam == null || node.textParam.isEmpty()) ? "频道|文本" : node.textParam;
                yield raw.length() > 12 ? raw.substring(0, 12) + ".." : raw;
            }
            case CHANNEL_IN, CHANNEL_OUT -> {
                String ch = (node.textParam == null || node.textParam.isEmpty()) ? "(点设名称)" : node.textParam;
                yield ch.length() > 11 ? ch.substring(0, 11) + ".." : ch;
            }
            case SPEAKER_BROADCAST -> {
                String ch = (node.textParam == null || node.textParam.isEmpty()) ? "alarm" : node.textParam;
                StringBuilder tags = new StringBuilder();
                if ((node.speakerFlags & SimpleChannelBus.FLAG_CHAT) != 0) tags.append("聊");
                if ((node.speakerFlags & SimpleChannelBus.FLAG_TITLE) != 0) tags.append("标");
                if ((node.speakerFlags & SimpleChannelBus.FLAG_SUBTITLE) != 0) tags.append("副");
                if ((node.speakerFlags & SimpleChannelBus.FLAG_TOP_BAR) != 0) tags.append("顶");
                String sfx = tags.isEmpty() ? "" : ("[" + tags + "]");
                yield "@" + ch + sfx;
            }
            case ITEM_PARAM, ITEM_TAG_PARAM -> {
                if (node.type == NodeType.ITEM_TAG_PARAM) {
                    yield (node.itemParamA == null || node.itemParamA.isBlank()) ? "点此设标签" : CreateFilterHelper.shortLabel(node.itemParamA);
                }
                yield (node.itemParamA == null || node.itemParamA.isBlank()) ? "点选物品" : "";
            }
            case STOCK_ITEM_COUNT -> {
                String ch = (node.textParam == null || node.textParam.isBlank()) ? "名称?" : node.textParam;
                yield (node.itemParamA == null || node.itemParamA.isBlank()) ? ("@" + ch) : "";
            }
            case NET_DEVICE_READ, NET_DEVICE_ACTUATE, STOCK_READ, STOCK_REQUEST, TRAIN_STATUS -> {
                // ID (textParam) 与显示名称 (label / itemParamA) 彻底分离：节点按 ID 通信，画布优先展示设备显示名称
                String freq = (node.textParam == null || node.textParam.isEmpty()) ? "" : node.textParam.trim();
                String liveLbl = resolveLiveDeviceDisplayName(freq);
                String cachedLbl = (node.itemParamA != null && !node.itemParamA.isEmpty()
                        && !CreateFilterHelper.isFilterParam(node.itemParamA)
                        && !node.itemParamA.contains(":")) ? node.itemParamA.trim() : "";
                String txt = !liveLbl.isEmpty() ? liveLbl
                        : (!cachedLbl.isEmpty() ? cachedLbl : (!freq.isEmpty() ? freq : "未指定设备"));
                String grpName = resolveDeviceGroupName(freq);
                if (!grpName.isEmpty()) {
                    String shortGrp = grpName.length() > 5 ? grpName.substring(0, 5) + ".." : grpName;
                    String full = "[" + shortGrp + "] " + txt;
                    yield full.length() > 15 ? full.substring(0, 15) + ".." : full;
                }
                yield txt.length() > 12 ? txt.substring(0, 12) + ".." : txt;
            }
            case VAR_GET, VAR_SET -> {
                String vn = (node.textParam == null || node.textParam.isEmpty()) ? "(点设变量)" : ("$" + node.textParam);
                yield vn.length() > 11 ? vn.substring(0, 11) + ".." : vn;
            }
            case SUB_INPUT, SUB_OUTPUT -> {
                String pn = (node.textParam == null || node.textParam.isEmpty()) ? "(点改端口名)" : ("端口: " + node.textParam);
                yield pn.length() > 11 ? pn.substring(0, 11) + ".." : pn;
            }
            case OUTPUT_DISPLAY -> String.format("-  通道:%d  +", node.getDisplayChannelCount());
            case SUBGRAPH -> "双击查看内部 (改名)";
            default -> "";
        };
    }

    private void renderNodeFooter(GuiGraphics gui, Font font, GraphNode node, double liveValue, double[] multiVals,
                                  String[] outNames, boolean timingUnlocked, boolean logicMathWarn,
                                  int nx, int footY, int nodeW) {
        if (node.type == NodeType.SUB_INPUT || node.type == NodeType.SUB_OUTPUT) {
            gui.drawString(font, node.type == NodeType.SUB_INPUT ? "外部输入引脚" : "外部输出引脚",
                    nx + 5, footY + 3, 0xFF9AC8A8, false);
        } else if (node.type.requiresTiming() && !timingUnlocked) {
            gui.drawString(font, "需紫水晶晶体管", nx + 6, footY + 3, 0xFFD28EFF, false);
        } else if (node.type == NodeType.CREATE_LINK_OUT || node.type == NodeType.CREATE_LINK_IN) {
            boolean active = Math.abs(liveValue) > 1e-4;
            gui.drawString(font, active ? "无线发射: 开(15)" : "无线发射: 关",
                    nx + 5, footY + 3, active ? 0xFF7BE09C : 0xFFAFA89C, false);
        } else if (logicMathWarn) {
            int mode = Config.SPEC.isLoaded() ? Config.EDITOR_LOGIC_MATH_MODE.get() : 0;
            String warnTxt = (mode == 2 ? "非布尔→0 | =" : "数学→0/1 | =") + TerminalWireGeometry.formatValue(liveValue);
            drawNodeText(gui, warnTxt, nx + 5, footY + 3, nodeW - 10, 0xFFF5C842, false);
        } else if (node.type == NodeType.OUTPUT_DISPLAY) {
            String hint = outNames.length == 0 ? "右上角 + 添加输出" : ("透传输出 ×" + outNames.length);
            drawNodeText(gui, hint, nx + 5, footY + 3, nodeW - 10, 0xFF9AC8A8, false);
        } else if (outNames.length > 1) {
            StringBuilder sb = new StringBuilder("输出: ");
            for (int i = 0; i < outNames.length; i++) {
                if (i > 0) sb.append(" | ");
                double pv = (multiVals != null && i < multiVals.length) ? multiVals[i] : (i == 0 ? liveValue : 0.0);
                sb.append(TerminalWireGeometry.formatValue(pv));
            }
            drawNodeText(gui, sb.toString(), nx + 5, footY + 3, nodeW - 10, 0xFF8CE09C, false);
        } else if (node.type == NodeType.ITEM_PARAM) {
            List<String> items = CreateFilterHelper.splitMulti(node.itemParamA);
            if (items.isEmpty()) {
                drawNodeText(gui, "未设物品", nx + 5, footY + 3, nodeW - 10, 0xFFF2C14E, false);
            } else {
                String txt = "已选 " + items.size() + " 项" + (items.size() > 4 ? " (滚轮)" : "");
                drawNodeText(gui, txt, nx + 5, footY + 3, nodeW - 10, 0xFF9AC8A8, false);
            }
        } else if (node.type == NodeType.ITEM_TAG_PARAM) {
            if (node.itemParamA == null || node.itemParamA.isBlank()) {
                drawNodeText(gui, "未设标签", nx + 5, footY + 3, nodeW - 10, 0xFFF2C14E, false);
            } else {
                drawNodeText(gui, "标签已设", nx + 5, footY + 3, nodeW - 10, 0xFF9AC8A8, false);
            }
        } else if (node.type == NodeType.STOCK_READ || node.type == NodeType.STOCK_REQUEST || node.type == NodeType.STOCK_ITEM_COUNT) {
            if (node.textParam == null || node.textParam.isBlank()) {
                drawNodeText(gui, "未填名称 (点此设置)", nx + 5, footY + 3, nodeW - 10, 0xFFF2C14E, false);
            } else {
                String stockFooter = node.type == NodeType.STOCK_REQUEST
                        ? ("名称:" + node.textParam)
                        : ("@" + node.textParam + " =" + TerminalWireGeometry.formatValue(liveValue));
                drawNodeText(gui, stockFooter, nx + 5, footY + 3, nodeW - 10, 0xFF9AC8A8, false);
            }
        } else if ((node.type == NodeType.NET_DEVICE_READ || node.type == NodeType.TRAIN_STATUS)
                && (node.textParam == null || node.textParam.isBlank())) {
            drawNodeText(gui, "未填名称", nx + 5, footY + 3, nodeW - 10, 0xFFF2C14E, false);
        } else {
            double displayVal = (node.type == NodeType.CONSTANT && Math.abs(liveValue) < 1e-6) ? node.paramA : liveValue;
            if (node.type == NodeType.NET_DEVICE_READ && Math.abs(displayVal) < 1e-6) {
                ControlTerminalBlockEntity netBe = s.getMenu().getBlockEntity();
                if (netBe != null) {
                    String wantFreq = (node.textParam == null ? "" : node.textParam.trim());
                    for (WirelessNetworkManager.NetworkDeviceInfo dev : netBe.getNetworkDevices()) {
                        if (dev.online() && !wantFreq.isEmpty() && wantFreq.equals(dev.frequency())) {
                            displayVal = dev.liveValue();
                            break;
                        }
                    }
                }
            }
            String valStr = (node.type == NodeType.PROBE ? "实时: " : "= ") + TerminalWireGeometry.formatValue(displayVal);
            int col = node.type == NodeType.PROBE
                    ? (Math.abs(displayVal) > 1e-4 ? 0xFF7BE09C : 0xFFE88672)
                    : 0xFFAFA89C;
            drawNodeText(gui, valStr, nx + 5, footY + 3, nodeW - 10, col, false);
        }
    }

    void renderAdjustOverlay(GuiGraphics gui, double wxMouse, double wyMouse) {
        int bx, by, bw, bh;
        if (s.adjustingLabelBox != null) {
            bx = s.adjustingLabelBox.x;
            by = s.adjustingLabelBox.y;
            bw = s.adjustingLabelBox.w;
            bh = s.adjustingLabelBox.h;
        } else if (s.adjustingStickyNote != null) {
            bx = s.adjustingStickyNote.x;
            by = s.adjustingStickyNote.y;
            bw = s.adjustingStickyNote.w;
            bh = s.adjustingStickyNote.h;
        } else {
            return;
        }

        int frameCol = 0xFFF2D272;
        gui.fill(bx - 1, by - 1, bx + bw + 1, by + 1, frameCol);
        gui.fill(bx - 1, by + bh - 1, bx + bw + 1, by + bh + 1, frameCol);
        gui.fill(bx - 1, by - 1, bx + 1, by + bh + 1, frameCol);
        gui.fill(bx + bw - 1, by - 1, bx + bw + 1, by + bh + 1, frameCol);

        int hovered = (s.activeAdjustHandle >= 0 && s.activeAdjustHandle < 8)
                ? s.activeAdjustHandle
                : TerminalWireGeometry.hitTestAdjustHandle(bx, by, bw, bh, wxMouse, wyMouse, s.zoom);
        int half = Math.max(3, (int) Math.round(3.5 / Math.max(0.45, s.zoom)));
        int[][] centers = TerminalWireGeometry.getAdjustHandleCenters(bx, by, bw, bh);
        for (int i = 0; i < centers.length; i++) {
            int cx = centers[i][0];
            int cy = centers[i][1];
            int fillCol = (i == hovered) ? 0xFFFFE57F : 0xFFFFFFFF;
            gui.fill(cx - half - 1, cy - half - 1, cx + half + 1, cy + half + 1, 0xFF1E1812);
            gui.fill(cx - half, cy - half, cx + half, cy + half, fillCol);
        }

        Font font = s.getScreenFont();
        String sizeLabel = bw + "×" + bh;
        int badgeW = font.width(sizeLabel) + 6;
        int badgeX = bx + bw - badgeW;
        int badgeY = by + bh + half + 3;
        gui.fill(badgeX - 1, badgeY - 1, badgeX + badgeW + 1, badgeY + 11, 0xCC1E1812);
        gui.drawString(font, sizeLabel, badgeX + 3, badgeY + 1, 0xFFF2D272, false);
    }
}
