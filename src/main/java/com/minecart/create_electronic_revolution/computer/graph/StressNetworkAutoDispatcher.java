package com.minecart.create_electronic_revolution.computer.graph;

import com.mojang.logging.LogUtils;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 高级分级应力网络自动调度器（从通用节点图求值器 {@link GraphEvaluator} 中解耦拆分）：
 * 负责后台主网预算刷新、多子网优先级/动态优先级/防振荡分配、单向表 k 系数闭环估算及切负荷调度。
 */
final class StressNetworkAutoDispatcher {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final long ADJUST_INTERVAL_TICKS = 10L;
    private static final long SHED_HOLD_TICKS = 60L;
    private static final long HEARTBEAT_LOG_TICKS = 100L;
    private static final boolean DEBUG_LOG = false;

    private StressNetworkAutoDispatcher() {}

    static boolean shouldAutoDispatch(GraphEvaluator eval) {
        return eval.internalBus.containsKey("main.avail_budget")
                || eval.internalBus.containsKey("主网_安全预算");
    }

    /**
     * 当主网通过内部总线发布 "main.avail_budget" 时，自动发现项目树中 subnets 目录（或以「子网」/「net_」命名）的全部子网文件，
     * 按「有顺序 > 无顺序、冲突自动顺延」规则排序并依次传递剩余应力预算执行。
     * 玩家只需克隆任意子网文件并在子网内配置参数即可自动接入调度，无需修改主网调度文件。
     */
    private static boolean isRealSubnetEntry(ProjectFileTree.Entry e, Set<String> subnetFolderIds) {
        if (e == null || e.folder || e.name == null) return false;
        String lower = e.name.toLowerCase(java.util.Locale.ROOT);
        if (e.name.contains("排序") || lower.contains("sort")) return false;
        if (subnetFolderIds.contains(e.parentId)) return true;
        return e.name.matches("^子网\\d+.*") || lower.matches("^net_?\\d+.*");
    }

    /**
     * 当玩家在编辑器中切到某个子网标签页（含 file_input）查看或调试时，
     * 自动在后台继续运行项目中的主网调度文件（发布 main.avail_budget），并把当前激活子网纳入调度，
     * 同时将该子网的实时节点输出回填到主评估器，防止切到子网页后预算/总开关归零导致转速变 0。
     */
    static boolean tryEvaluateAsActiveSubnet(GraphEvaluator eval, Level level, NodeGraph graph, int incomingRedstone, boolean timingUnlocked) {
        if (graph == null) return false;
        boolean hasFileInput = false;
        boolean sendsMainBudget = false;
        for (GraphNode n : graph.getNodes()) {
            if (n.type == NodeType.FILE_INPUT) hasFileInput = true;
            if (n.type == NodeType.FILE_BUS_SEND && ("main.avail_budget".equals(n.textParam) || "主网_安全预算".equals(n.textParam))) sendsMainBudget = true;
        }
        if (!hasFileInput || sendsMainBudget) return false;

        ProjectFileTree tree = graph.getProjectTree();
        if (tree == null) return false;
        String activeId = tree.getActiveFileId();

        ProjectFileTree.Entry mainEntry = null;
        NodeGraph mainGraph = null;
        for (ProjectFileTree.Entry e : tree.getEntries()) {
            if (e == null || e.folder || e.id.equals(activeId)) continue;
            if (e.graphNbt == null || e.graphNbt.isEmpty()) continue;
            NodeGraph parsed = NodeGraph.fromNbt(e.graphNbt);
            for (GraphNode n : parsed.getNodes()) {
                if (n.type == NodeType.FILE_BUS_SEND && ("main.avail_budget".equals(n.textParam) || "主网_安全预算".equals(n.textParam))) {
                    mainEntry = e;
                    mainGraph = parsed;
                    break;
                }
            }
            if (mainEntry != null) break;
        }
        if (mainEntry == null || mainGraph == null) return false;

        // 1. 后台运行主网调度文件，保持 main.avail_budget 与 main.master_enable 实时刷新
        String mainKey = "auto_main_" + mainEntry.id;
        GraphEvaluator mainEval = eval.fileCallEvaluators.computeIfAbsent(mainKey, k -> new GraphEvaluator());
        mainEval.callDepth = 1;
        mainEval.rootProjectTree = tree;
        int mainHash = mainEntry.graphNbt.hashCode();
        Integer prevMainHash = eval.fileCallNbtHash.get(mainKey);
        if (prevMainHash == null || prevMainHash != mainHash || !mainEval.initialized) {
            mainEval.recompile(mainGraph);
            eval.fileCallNbtHash.put(mainKey, mainHash);
        }
        for (Map.Entry<String, Double> ve : mainGraph.getDeclaredVariables().entrySet()) {
            mainEval.variables.putIfAbsent(ve.getKey(), ve.getValue());
        }
        mainEval.evaluate(level, mainGraph, incomingRedstone, timingUnlocked);
        for (Map.Entry<String, Double> ve : mainEval.variables.entrySet()) {
            if (!isDispatcherInternalKey(ve.getKey())) {
                eval.variables.put(ve.getKey(), ve.getValue());
            }
        }
        eval.internalBus.putAll(mainEval.internalBus);

        // 2. 连同当前正在查看的子网标签页一起按顺位调度，并将当前子网的实时值回显到编辑器
        autoDispatchSubnets(eval, level, graph, incomingRedstone, timingUnlocked, true);
        eval.lastIncomingRedstone = incomingRedstone;
        eval.lastTimingUnlocked = timingUnlocked;
        eval.initialized = true;
        return true;
    }

    static void autoDispatchSubnets(GraphEvaluator eval, Level level, NodeGraph graph, int incomingRedstone, boolean timingUnlocked, boolean includeActive) {
        ProjectFileTree tree = eval.rootProjectTree != null ? eval.rootProjectTree : graph.getProjectTree();
        if (tree == null) return;
        String activeId = tree.getActiveFileId();
        Set<String> subnetFolderIds = new HashSet<>();
        for (ProjectFileTree.Entry e : tree.getEntries()) {
            if (e != null && e.folder && ("subnets".equalsIgnoreCase(e.name) || e.name.contains("子网"))) {
                subnetFolderIds.add(e.id);
            }
        }

        class SubnetCtx {
            final ProjectFileTree.Entry entry;
            final int index;
            final String prefix;
            final NodeGraph parsed;
            final boolean isActive;
            boolean enabled;
            boolean allowShutdown;
            boolean hasDir;
            double minRpm;
            double targetRpm;
            double effPrio;
            double meteredSu;
            double k;
            double prevRpm;
            boolean clutchTripped;
            boolean activeAfterShed;
            double assignedRpm;
            double assignedBudget;
            int finalOrder;

            SubnetCtx(ProjectFileTree.Entry e, int index, String prefix, NodeGraph parsed, boolean isActive) {
                this.entry = e;
                this.index = index;
                this.prefix = prefix;
                this.parsed = parsed;
                this.isActive = isActive;
            }
        }

        List<SubnetCtx> items = new ArrayList<>();
        int fallbackIdx = 1;
        for (ProjectFileTree.Entry e : tree.getEntries()) {
            if (e == null || e.folder) continue;
            boolean isActive = e.id.equals(activeId);
            if (isActive && !includeActive) continue;
            if (!isRealSubnetEntry(e, subnetFolderIds)) continue;
            NodeGraph sub;
            if (isActive) {
                sub = graph;
            } else {
                if (e.graphNbt == null || e.graphNbt.isEmpty()) continue;
                sub = NodeGraph.fromNbt(e.graphNbt);
            }
            int idx = fallbackIdx++;
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)").matcher(e.name);
            if (m.find()) {
                try { idx = Integer.parseInt(m.group(1)); } catch (NumberFormatException ignored) {}
            }
            String prefix = "net" + idx;
            SubnetCtx ctx = new SubnetCtx(e, idx, prefix, sub, isActive);

            // 读取子网参数（支持常数、开关、控制台设备节点、无线通道及任意前置逻辑连入「写入变量」）
            Map<String, Double> decl = sub.getDeclaredVariables();
            GraphEvaluator prevSubEval = eval.fileCallEvaluators.get("auto_sub_" + e.id);
            double vEn = readSubParam(level, sub, prevSubEval, decl, prefix, "启用", 1.0);
            double vUseSw = readSubParam(level, sub, prevSubEval, decl, prefix, "使用控制台开关", 0.0);
            double vTgt = readSubParam(level, sub, prevSubEval, decl, prefix, "目标转速", 256.0);
            double vMin = readSubParam(level, sub, prevSubEval, decl, prefix, "最小转速", 16.0);
            double vPrio = readSubParam(level, sub, prevSubEval, decl, prefix, "优先级",
                    readSubParam(level, sub, prevSubEval, decl, prefix, "默认顺序", 0.0));
            double vShut = readSubParam(level, sub, prevSubEval, decl, prefix, "可关闭", 1.0);
            double vHasDir = readSubParam(level, sub, prevSubEval, decl, prefix, "有单向表", e.name.contains("无单向") ? 0.0 : 1.0);

            String cnPre = "子网" + idx;
            double chEn = readChannelPair(level, cnPre + "_开关", prefix + ".enable");
            boolean hasChTgt = hasChannelPair(level, cnPre + "_目标转速", prefix + ".target_rpm");
            double chTgt = readChannelPair(level, cnPre + "_目标转速", prefix + ".target_rpm");
            boolean hasChMin = hasChannelPair(level, cnPre + "_最小转速", prefix + ".min_rpm");
            double chMin = readChannelPair(level, cnPre + "_最小转速", prefix + ".min_rpm");
            double chDynPrio = readChannelPair(level, cnPre + "_动态优先级", prefix + ".dyn_priority");
            double chMainOv = SimpleChannelBus.read(level, "main." + prefix + "_order");

            double rawTgt = hasChTgt ? chTgt : vTgt;
            double effMin = Math.max(0.0, Math.min(256.0, hasChMin ? chMin : vMin));
            boolean belowMinStop = rawTgt < 0.5 || (effMin > 0.5 && rawTgt + 1e-4 < effMin);
            ctx.enabled = !belowMinStop && ((vUseSw >= 0.5 ? chEn : vEn) >= 0.5);
            ctx.allowShutdown = vShut >= 0.5;
            ctx.hasDir = vHasDir >= 0.5;
            ctx.minRpm = ctx.enabled ? effMin : 0.0;
            ctx.targetRpm = ctx.enabled ? Math.max(ctx.minRpm, Math.max(0.0, Math.min(256.0, rawTgt))) : 0.0;
            double basePrio = chMainOv > 0.5 ? chMainOv : vPrio;
            ctx.effPrio = basePrio + chDynPrio;
            ctx.clutchTripped = readChannelPair(level, cnPre + "_离合器", prefix + ".clutch_tripped") >= 0.5
                    || isClutchTrippedFromGraph(level, sub);
            ctx.meteredSu = ctx.hasDir ? Math.max(0.0, readChannelPair(level, cnPre + "_单向表", prefix + ".stress_used")) : 0.0;
            ctx.prevRpm = eval.variables.getOrDefault("_sub_rpm_" + idx, 0.0);
            ctx.k = Math.max(0.05, eval.variables.getOrDefault("_sub_k_" + idx, 4.0));
            items.add(ctx);
        }
        if (items.isEmpty()) return;

        // 1. 估算并记忆每路负载系数 k (SU/RPM)：有单向表直读，无单向表按全网差值反推
        double totalUsed = readBusPair(eval, "主网_总已用", "main.total_used", readChannelPair(level, "主应力表_已用", "src_total.used"));
        boolean mainOver = readBusPair(eval, "主网_过载", "main.overstressed", readChannelPair(level, "主应力表_过载", "src_total.overstressed")) >= 0.5;
        double baseSu = Math.max(0.0, eval.variables.getOrDefault("主干固定负载SU", 0.0));
        // 若某「有单向表」子网未实际绑定单向表设备且读数为 0，则自动按无单向表参与全网差值反推，避免 k 永远停留在默认值不降速
        Set<Integer> meteredIdx = new HashSet<>();
        double meteredSum = 0.0;
        double unmeteredWeightSum = 0.0;
        for (SubnetCtx c : items) {
            boolean effMetered = c.hasDir && (c.meteredSu > 0.05 || hasBoundDirMeter(level, c.parsed, "子网" + c.index + "_单向表", c.prefix + ".stress_used"));
            if (effMetered) {
                meteredIdx.add(c.index);
                meteredSum += c.meteredSu;
            } else if (c.enabled) {
                unmeteredWeightSum += Math.max(1.0, Math.max(c.prevRpm, 1.0) * c.k);
            }
        }
        double unmeteredTotal = Math.max(0.0, totalUsed - meteredSum - baseSu);
        eval.internalBus.put("main.unmetered_su", unmeteredTotal);

        for (SubnetCtx c : items) {
            boolean effMetered = meteredIdx.contains(c.index);
            double unmeteredShare = 0.0;
            if (!effMetered && c.enabled && unmeteredWeightSum > 1e-6) {
                double w = Math.max(1.0, Math.max(c.prevRpm, 1.0) * c.k);
                unmeteredShare = unmeteredTotal * (w / unmeteredWeightSum);
            }
            double s = effMetered ? c.meteredSu : unmeteredShare;
            boolean freeze = mainOver || c.clutchTripped;
            if (c.prevRpm >= 1.0 && s > 0.05) {
                double kMeas = s / c.prevRpm;
                if (kMeas >= c.k) {
                    // 负载上升：即使在过载瞬间也立即吸收真实峰值，确保迅速降速
                    c.k = kMeas;
                } else if (!freeze) {
                    // 正常运行时缓慢衰减，防止间歇机器抽搐
                    c.k = c.k * 0.95 + kMeas * 0.05;
                }
            } else if (freeze && c.prevRpm >= 1.0 && s <= 0.05) {
                // 过载停转导致读数归零时自动 1.15x 保守退避，迫使降速脱困
                c.k = Math.min(4096.0, c.k * 1.15);
            } else if (!freeze && c.prevRpm < 1.0 && c.enabled && c.k > 4.0) {
                // 被切负荷停机后若玩家拆除了重负载，缓慢回落 k 以便自动重新试探启动，避免永久锁死在 0 RPM
                c.k = Math.max(4.0, c.k * 0.985);
            }
            c.k = Math.max(0.05, c.k);
            eval.variables.put("_sub_k_" + c.index, c.k);
        }

        // 2. 按有效优先级从高到低排序（同优先级按子网编号顺延）
        items.sort((a, b) -> {
            int cmp = Double.compare(b.effPrio, a.effPrio);
            if (cmp != 0) return cmp;
            return Integer.compare(a.index, b.index);
        });
        for (int i = 0; i < items.size(); i++) {
            items.get(i).finalOrder = i + 1;
        }

        double safeBudget = Math.max(0.0, readBusPair(eval, "主网_安全预算", "main.avail_budget", 0.0));
        double masterEn = readBusPair(eval, "主网_总开关", "main.master_enable", 1.0);
        boolean masterOn = masterEn >= 0.5;

        // 2.5 主网实际已用应力闭环纠偏（每 10 tick 调整一次，等待机械动力应力网络生效，杜绝积分过冲与来回关停）
        long nowTick = level != null ? level.getGameTime() : 0L;
        long lastAdjTick = eval.variables.getOrDefault("_main_adj_tick", -1000.0).longValue();
        double plannedManagedSu = 0.0;
        double runningMinNeed = 0.0;
        boolean anyRunningAboveMin = false;
        for (SubnetCtx c : items) {
            if (masterOn && c.enabled) {
                runningMinNeed += c.minRpm * c.k;
                if (c.prevRpm >= 1.0) {
                    plannedManagedSu += c.prevRpm * c.k;
                    if (c.prevRpm > c.minRpm + 1.0) {
                        anyRunningAboveMin = true;
                    }
                }
            }
        }
        double extSu = Math.max(baseSu, eval.variables.getOrDefault("_main_ext_su", baseSu));
        double rawExt = Math.max(baseSu, totalUsed - plannedManagedSu);
        boolean prevAnyShed = eval.variables.getOrDefault("_main_prev_shed", 0.0) >= 0.5;
        if (nowTick - lastAdjTick >= ADJUST_INTERVAL_TICKS || nowTick < lastAdjTick) {
            eval.variables.put("_main_adj_tick", (double) nowTick);
            if (mainOver) {
                double nextExt = Math.max(extSu, rawExt) + Math.max(32.0, safeBudget * 0.05);
                // 过载时若仍有子网高于最小转速，先限幅至不触发全员切负荷的上限，优先靠降速脱困；
                // 若下一个周期全员已压至最小转速仍过载，则放开上限按优先级逐级切负荷
                if (anyRunningAboveMin) {
                    double maxExtWithoutShed = Math.max(baseSu, safeBudget - runningMinNeed);
                    nextExt = Math.min(nextExt, maxExtWithoutShed);
                }
                extSu = Math.min(safeBudget, nextExt);
            } else if (totalUsed > safeBudget + 1.0) {
                double over = totalUsed - safeBudget;
                double nextExt = extSu;
                if (rawExt > extSu + 1.0) {
                    nextExt = extSu * 0.5 + rawExt * 0.5;
                } else if (plannedManagedSu <= safeBudget + 1.0) {
                    // 仅当受控子网理论应力已在安全预算内、但主网实测仍超标时，才温和上调外部扣减
                    nextExt = extSu + Math.max(over * 0.35, 16.0);
                }
                // 关键防过冲保护：只要还有子网高于最小转速，先通过降速消纳超额应力，绝不让 extSu 过冲导致误切负荷停机
                if (anyRunningAboveMin) {
                    double maxExtWithoutShed = Math.max(baseSu, safeBudget - runningMinNeed);
                    nextExt = Math.min(nextExt, maxExtWithoutShed);
                }
                extSu = Math.min(safeBudget, nextExt);
            } else if (totalUsed < safeBudget - 32.0 && !prevAnyShed) {
                // 仅在未处于切负荷保护且留有足够余量时缓慢释放预算扣减，避免振荡
                double targetExt = Math.min(extSu, rawExt);
                double headroom = safeBudget - totalUsed;
                double step = Math.min(extSu - targetExt, Math.min(headroom * 0.15, Math.max(64.0, safeBudget * 0.05)));
                extSu = Math.max(baseSu, extSu - step);
            } else if (totalUsed < safeBudget - 64.0 && prevAnyShed) {
                // 切负荷后若主网确实有较大余量，缓慢试探释放
                double headroom = safeBudget - totalUsed;
                double step = Math.min(extSu - baseSu, Math.min(headroom * 0.08, Math.max(32.0, safeBudget * 0.03)));
                extSu = Math.max(baseSu, extSu - step);
            }
            extSu = Math.max(baseSu, Math.min(safeBudget, extSu));
            eval.variables.put("_main_ext_su", extSu);
        }
        double effectiveBudget = Math.max(0.0, safeBudget - extSu);

        // 3. 阶段 1：保底 min_rpm + 切负荷滞回保护（停机后至少保持 60 tick，且需额外 15% 裕量才重新拉起，杜绝来回关停）
        double totalMinNeed = 0.0;
        for (SubnetCtx c : items) {
            boolean wasActive = eval.variables.getOrDefault("_sub_active_" + c.index, 1.0) >= 0.5;
            long shedUntil = eval.variables.getOrDefault("_sub_shed_until_" + c.index, -1000.0).longValue();
            boolean wantRun = masterOn && c.enabled;
            if (wantRun && !wasActive && c.allowShutdown && nowTick < shedUntil) {
                // 仍在切负荷冷静期内，暂不恢复
                c.activeAfterShed = false;
            } else {
                c.activeAfterShed = wantRun;
            }
            if (c.activeAfterShed) totalMinNeed += c.minRpm * c.k;
        }
        boolean anyShed = false;
        // 若某子网因冷静期仍保持停机，记为切负荷状态
        for (SubnetCtx c : items) {
            if (masterOn && c.enabled && !c.activeAfterShed) {
                anyShed = true;
            }
        }
        if (totalMinNeed > effectiveBudget + 1e-4) {
            for (int i = items.size() - 1; i >= 0 && totalMinNeed > effectiveBudget + 1e-4; i--) {
                SubnetCtx c = items.get(i);
                if (c.activeAfterShed && c.allowShutdown) {
                    c.activeAfterShed = false;
                    anyShed = true;
                    totalMinNeed -= c.minRpm * c.k;
                    eval.variables.put("_sub_shed_until_" + c.index, (double) (nowTick + SHED_HOLD_TICKS));
                }
            }
        } else {
            // 对刚过冷静期准备恢复的子网检查 15% 滞回裕量，防止一恢复立刻再次超预算
            for (SubnetCtx c : items) {
                boolean wasActive = eval.variables.getOrDefault("_sub_active_" + c.index, 1.0) >= 0.5;
                if (!wasActive && c.activeAfterShed && c.allowShutdown) {
                    double resumeNeed = totalMinNeed + c.minRpm * c.k * 0.15;
                    if (resumeNeed > effectiveBudget + 1e-4) {
                        c.activeAfterShed = false;
                        anyShed = true;
                        totalMinNeed -= c.minRpm * c.k;
                    }
                }
            }
        }
        eval.variables.put("_main_prev_shed", anyShed ? 1.0 : 0.0);
        SimpleChannelBus.write(level, "主网_切负荷警报", anyShed ? 1.0 : 0.0);

        double surplus = Math.max(0.0, effectiveBudget - totalMinNeed);
        for (SubnetCtx c : items) {
            c.assignedRpm = c.activeAfterShed ? c.minRpm : 0.0;
        }

        // 4. 阶段 2：按有效优先级分组注水分配余量
        //    - 未设优先级(全相同) -> 全部在同一组，同步提升，先达 target_rpm 即止，余量继续分给未达标路，全达标不分
        //    - 有明确静态/动态优先级 -> 高优先级组先拿满 target_rpm，余量再交给下一优先级组
        int pos = 0;
        while (pos < items.size() && surplus > 1e-4) {
            double tierPrio = items.get(pos).effPrio;
            List<SubnetCtx> tier = new ArrayList<>();
            while (pos < items.size() && Math.abs(items.get(pos).effPrio - tierPrio) < 0.01) {
                SubnetCtx c = items.get(pos++);
                if (c.activeAfterShed && c.targetRpm > c.assignedRpm + 1e-4) {
                    tier.add(c);
                }
            }
            // 同优先级组内精确多轮注水（同步提速，达标即停，余量续分）
            for (int pass = 0; pass < tier.size() && surplus > 1e-4; pass++) {
                double sumK = 0.0;
                for (SubnetCtx c : tier) {
                    if (c.targetRpm - c.assignedRpm > 1e-4) sumK += c.k;
                }
                if (sumK <= 1e-6) break;
                double delta = surplus / sumK;
                double spent = 0.0;
                for (SubnetCtx c : tier) {
                    double remH = c.targetRpm - c.assignedRpm;
                    if (remH <= 1e-4) continue;
                    double add = Math.min(remH, delta);
                    c.assignedRpm += add;
                    spent += add * c.k;
                }
                surplus = Math.max(0.0, surplus - spent);
            }
        }

        // 5. 计算每路精确配额并真正调用执行每个子网文件
        for (SubnetCtx c : items) {
            double flooredRpm = c.activeAfterShed ? Math.floor(Math.max(0.0, Math.min(256.0, c.assignedRpm))) : 0.0;
            if (c.activeAfterShed && c.prevRpm >= 1.0 && flooredRpm >= 1.0
                    && Math.abs(flooredRpm - c.prevRpm) <= 1.0
                    && Math.abs(flooredRpm - c.targetRpm) > 0.5
                    && Math.abs(flooredRpm - c.minRpm) > 0.5) {
                flooredRpm = c.prevRpm;
            }
            c.assignedBudget = flooredRpm * c.k;
            eval.variables.put("_sub_rpm_" + c.index, flooredRpm);

            String callKey = "auto_sub_" + c.entry.id;
            GraphEvaluator subEval = eval.fileCallEvaluators.computeIfAbsent(callKey, k -> new GraphEvaluator());
            subEval.callDepth = eval.callDepth + 1;
            subEval.rootProjectTree = tree;
            int nbtHash = c.isActive
                    ? (c.parsed.getNodes().size() * 31 + c.parsed.getWires().size())
                    : c.entry.graphNbt.hashCode();
            Integer prevHash = eval.fileCallNbtHash.get(callKey);
            if (c.isActive || prevHash == null || prevHash != nbtHash || !subEval.initialized) {
                subEval.recompile(c.parsed);
                eval.fileCallNbtHash.put(callKey, nbtHash);
            }
            Set<String> ownDeclared = c.parsed.getDeclaredVariables().keySet();
            for (Map.Entry<String, Double> ve : c.parsed.getDeclaredVariables().entrySet()) {
                subEval.variables.put(ve.getKey(), ve.getValue());
            }
            for (Map.Entry<String, Double> ve : eval.variables.entrySet()) {
                if (!ownDeclared.contains(ve.getKey()) && !isDispatcherInternalKey(ve.getKey())) {
                    subEval.variables.putIfAbsent(ve.getKey(), ve.getValue());
                }
            }
            subEval.internalBus.putAll(eval.internalBus);
            // 子网 file_input 引脚：[0]=最终顺位, [1]=本路分配到的精确应力预算(SU), [2]=当前估算负载系数k(SU/RPM), [3]=允许运行标志(0/1)
            subEval.fileCallArgs = new double[]{c.finalOrder, c.assignedBudget, c.k, c.activeAfterShed ? 1.0 : 0.0};
            subEval.fileCallResults = new double[]{flooredRpm, c.k, c.effPrio};
            subEval.evaluate(level, c.parsed, incomingRedstone, timingUnlocked);
            for (Map.Entry<String, Double> ve : subEval.variables.entrySet()) {
                if (!ownDeclared.contains(ve.getKey()) && !isDispatcherInternalKey(ve.getKey())) {
                    eval.variables.put(ve.getKey(), ve.getValue());
                }
            }
            eval.internalBus.putAll(subEval.internalBus);
            if (c.isActive) {
                eval.lastOutputs.clear();
                eval.lastOutputs.putAll(subEval.lastOutputs);
                eval.lastMultiOutputs.clear();
                eval.lastMultiOutputs.putAll(subEval.lastMultiOutputs);
                eval.activeCreateLinks.clear();
                eval.activeCreateLinks.putAll(subEval.activeCreateLinks);
                eval.lastRedstoneOutput = subEval.lastRedstoneOutput;
            }
            double actualRpm = c.activeAfterShed ? Math.max(0.0, Math.min(256.0, subEval.fileCallResults[0])) : 0.0;
            eval.variables.put("_sub_rpm_" + c.index, actualRpm);
            SimpleChannelBus.write(level, "显示_子网" + c.index + "顺位", c.finalOrder);
            SimpleChannelBus.write(level, "显示_子网" + c.index + "转速", actualRpm);
            SimpleChannelBus.write(level, "子网" + c.index + "_负载系数", c.k);
            SimpleChannelBus.write(level, "子网" + c.index + "_运行中", c.activeAfterShed ? 1.0 : 0.0);
            SimpleChannelBus.write(level, "main.disp_order" + c.index, c.finalOrder);
            SimpleChannelBus.write(level, "main.disp_rpm" + c.index, actualRpm);
            SimpleChannelBus.write(level, c.prefix + ".est_k", c.k);
            SimpleChannelBus.write(level, c.prefix + ".eff_prio", c.effPrio);
            // 若主网已不再过载、本子网允许运行但过应力离合器仍处于断开状态，每隔 30 tick 自动补发一次复位脉冲（直写实际绑定的离合复位设备频道）
            if (!mainOver && c.activeAfterShed && c.clutchTripped) {
                long lastRetry = eval.variables.getOrDefault("_sub_clutch_retry_" + c.index, -1000.0).longValue();
                if (nowTick - lastRetry >= 30L || nowTick < lastRetry) {
                    eval.variables.put("_sub_clutch_retry_" + c.index, (double) nowTick);
                    SimpleChannelBus.write(level, "子网" + c.index + "_离合复位", 1.0);
                    SimpleChannelBus.write(level, c.prefix + ".clutch_reset", 1.0);
                    for (String realResetCh : findClutchResetChannels(c.parsed)) {
                        SimpleChannelBus.write(level, realResetCh, 1.0);
                    }
                }
            }
            eval.variables.put("_sub_active_" + c.index, c.activeAfterShed ? 1.0 : 0.0);
        }

        // 6. 诊断日志（默认关闭；排查时可将 DEBUG_LOG 设为 true）
        if (!DEBUG_LOG) return;
        boolean stateChanged = (anyShed != prevAnyShed)
                || ((eval.variables.getOrDefault("_main_prev_over", 0.0) >= 0.5) != mainOver);
        eval.variables.put("_main_prev_over", mainOver ? 1.0 : 0.0);
        for (SubnetCtx c : items) {
            double newRpm = eval.variables.getOrDefault("_sub_rpm_" + c.index, 0.0);
            if (Math.abs(newRpm - c.prevRpm) >= 4.0 || (c.prevRpm >= 1.0) != (newRpm >= 1.0)) {
                stateChanged = true;
                break;
            }
        }
        long lastLogTick = eval.variables.getOrDefault("_main_last_log_tick", -1000.0).longValue();
        if (stateChanged || (nowTick - lastLogTick >= HEARTBEAT_LOG_TICKS && (totalUsed > 0.5 || anyShed || mainOver))) {
            eval.variables.put("_main_last_log_tick", (double) nowTick);
            StringBuilder sb = new StringBuilder(256);
            sb.append("[CER-StressDispatch] tick=").append(nowTick)
              .append(" used=").append(String.format(java.util.Locale.ROOT, "%.1f", totalUsed))
              .append(" safe=").append(String.format(java.util.Locale.ROOT, "%.1f", safeBudget))
              .append(" ext=").append(String.format(java.util.Locale.ROOT, "%.1f", extSu))
              .append(" eff=").append(String.format(java.util.Locale.ROOT, "%.1f", effectiveBudget))
              .append(" over=").append(mainOver ? 1 : 0)
              .append(" shed=").append(anyShed ? 1 : 0);
            for (SubnetCtx c : items) {
                double newRpm = eval.variables.getOrDefault("_sub_rpm_" + c.index, 0.0);
                sb.append(" | sub").append(c.index)
                  .append("[en=").append(c.enabled ? 1 : 0)
                  .append(",act=").append(c.activeAfterShed ? 1 : 0)
                  .append(",dir=").append(meteredIdx.contains(c.index) ? 1 : 0)
                  .append(",su=").append(String.format(java.util.Locale.ROOT, "%.0f", c.meteredSu))
                  .append(",k=").append(String.format(java.util.Locale.ROOT, "%.2f", c.k))
                  .append(",rpm=").append(String.format(java.util.Locale.ROOT, "%.0f->%.0f", c.prevRpm, newRpm))
                  .append(",min=").append(String.format(java.util.Locale.ROOT, "%.0f", c.minRpm))
                  .append(",tgt=").append(String.format(java.util.Locale.ROOT, "%.0f", c.targetRpm))
                  .append("]");
            }
            LOGGER.info(sb.toString());
        }
    }

    private static boolean isDispatcherInternalKey(String key) {
        return key != null && (key.startsWith("_sub_") || key.startsWith("_main_"));
    }

    private static boolean isOverloadRecoveryCall(GraphNode node) {
        if (node == null || node.type != NodeType.FILE_CALL || node.textParam == null) return false;
        String tp = node.textParam.trim().toLowerCase(java.util.Locale.ROOT);
        return tp.contains("过载恢复") || tp.contains("overload") || tp.contains("clutch");
    }

    private static boolean isClutchTrippedFromGraph(Level level, NodeGraph sub) {
        if (level == null || sub == null) return false;
        for (GraphNode n : sub.getNodes()) {
            if (!isOverloadRecoveryCall(n)) continue;
            for (GraphWire w : sub.getWires()) {
                if (!w.disconnected && w.toNodeId == n.id && w.toPin == 0) {
                    GraphNode src = sub.getNode(w.fromNodeId);
                    if (src != null && src.type == NodeType.NET_DEVICE_READ
                            && src.textParam != null && !src.textParam.isBlank()) {
                        if (SimpleChannelBus.read(level, src.textParam.trim()) >= 0.5) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    private static List<String> findClutchResetChannels(NodeGraph sub) {
        List<String> channels = new ArrayList<>();
        if (sub == null) return channels;
        Set<Integer> recoveryIds = new HashSet<>();
        for (GraphNode n : sub.getNodes()) {
            if (isOverloadRecoveryCall(n)) {
                recoveryIds.add(n.id);
            }
        }
        for (GraphWire w : sub.getWires()) {
            if (!w.disconnected && recoveryIds.contains(w.fromNodeId)) {
                GraphNode dst = sub.getNode(w.toNodeId);
                if (dst != null && dst.type == NodeType.NET_DEVICE_ACTUATE
                        && dst.textParam != null && !dst.textParam.isBlank()) {
                    String ch = dst.textParam.trim();
                    if (!channels.contains(ch)) {
                        channels.add(ch);
                    }
                }
            }
        }
        for (GraphNode n : sub.getNodes()) {
            if (n.type == NodeType.NET_DEVICE_ACTUATE && n.textParam != null && !n.textParam.isBlank()) {
                String ch = n.textParam.trim();
                String low = ch.toLowerCase(java.util.Locale.ROOT);
                if ((ch.contains("离合复位") || low.contains("clutch_reset")) && !channels.contains(ch)) {
                    channels.add(ch);
                }
            }
        }
        return channels;
    }

    private static boolean hasBoundDirMeter(Level level, NodeGraph sub, String cnChannel, String enChannel) {
        if (level == null || sub == null) return false;
        for (GraphNode n : sub.getNodes()) {
            if (n.type == NodeType.CHANNEL_OUT && n.textParam != null
                    && (cnChannel.equals(n.textParam.trim()) || enChannel.equals(n.textParam.trim()))) {
                for (GraphWire w : sub.getWires()) {
                    if (!w.disconnected && w.toNodeId == n.id && w.toPin == 0) {
                        GraphNode srcNode = sub.getNode(w.fromNodeId);
                        if (srcNode != null && srcNode.type == NodeType.NET_DEVICE_READ
                                && srcNode.textParam != null && !srcNode.textParam.isBlank()) {
                            String devKey = srcNode.textParam.trim();
                            if (!devKey.equals(cnChannel) && !devKey.equals(enChannel)
                                    && SimpleChannelBus.hasValue(level, devKey)) {
                                return true;
                            }
                        }
                    }
                }
            }
        }
        return false;
    }

    private static double readBusPair(GraphEvaluator eval, String cnKey, String enKey, double def) {
        if (eval.internalBus.containsKey(cnKey)) return eval.internalBus.get(cnKey);
        if (eval.internalBus.containsKey(enKey)) return eval.internalBus.get(enKey);
        return def;
    }

    private static boolean hasChannelPair(Level level, String cnKey, String enKey) {
        return SimpleChannelBus.hasValue(level, cnKey) || SimpleChannelBus.hasValue(level, enKey);
    }

    private static double readChannelPair(Level level, String cnKey, String enKey) {
        if (SimpleChannelBus.hasValue(level, cnKey)) return SimpleChannelBus.read(level, cnKey);
        if (SimpleChannelBus.hasValue(level, enKey)) return SimpleChannelBus.read(level, enKey);
        return 0.0;
    }

    private static double readSubParam(Level level, NodeGraph sub, GraphEvaluator prevSubEval,
                                       Map<String, Double> decl, String prefix, String suffix, double def) {
        if (sub != null) {
            for (GraphNode n : sub.getNodes()) {
                if (n.type == NodeType.VAR_SET && n.textParam != null
                        && (n.textParam.equals(prefix + "_" + suffix) || n.textParam.endsWith(suffix))) {
                    for (GraphWire w : sub.getWires()) {
                        if (!w.disconnected && w.toNodeId == n.id && w.toPin == 0) {
                            GraphNode srcNode = sub.getNode(w.fromNodeId);
                            if (srcNode == null) continue;
                            if (srcNode.type == NodeType.CONSTANT) {
                                return srcNode.paramA;
                            }
                            if (srcNode.type == NodeType.UI_SWITCH || srcNode.type == NodeType.UI_BUTTON) {
                                return srcNode.paramA > 0.5 ? 1.0 : 0.0;
                            }
                            if ((srcNode.type == NodeType.NET_DEVICE_READ || srcNode.type == NodeType.CHANNEL_IN)
                                    && srcNode.textParam != null && !srcNode.textParam.isBlank()) {
                                return SimpleChannelBus.read(level, srcNode.textParam.trim());
                            }
                            if (prevSubEval != null && prevSubEval.lastOutputs.containsKey(n.id)) {
                                return prevSubEval.lastOutputs.get(n.id);
                            }
                            if (prevSubEval != null && prevSubEval.variables.containsKey(n.textParam.trim())) {
                                return prevSubEval.variables.get(n.textParam.trim());
                            }
                        }
                    }
                }
            }
        }
        return readSubVar(decl, prefix, suffix, def);
    }

    private static double readSubVar(Map<String, Double> decl, String prefix, String suffix, double def) {
        if (decl == null) return def;
        Double exact = decl.get(prefix + "_" + suffix);
        if (exact != null) return exact;
        for (Map.Entry<String, Double> e : decl.entrySet()) {
            if (e.getKey() != null && e.getKey().endsWith(suffix) && e.getValue() != null) {
                return e.getValue();
            }
        }
        return def;
    }
}
