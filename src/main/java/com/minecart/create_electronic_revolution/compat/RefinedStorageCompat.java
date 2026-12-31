package com.minecart.create_electronic_revolution.compat;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 《精致存储（Refined Storage）》1.20.1 可选软兼容桥接层：
 * 通过反射安全访问任意 RS 网络节点方块实体（Controller / Grid / Disk Drive / Cable / Interface 等），
 * 未安装精致存储时零依赖零崩溃；安装后可直读全网物品总数、物品种类数、流体总量、网络电量占比、实时功耗、
 * 自动合成任务数，同步全网物品库存快照供控制终端按物品 ID 精确查询，并支持远程取消全部合成任务。
 */
public final class RefinedStorageCompat {

    private static final String RS_PKG_PREFIX = "com.refinedmods.refinedstorage.";

    private RefinedStorageCompat() {}

    public static boolean isRefinedStorageBlockEntity(@Nullable BlockEntity be) {
        if (be == null) return false;
        String clsName = be.getClass().getName();
        if (clsName.startsWith(RS_PKG_PREFIX)) {
            return true;
        }
        // 兼容第三方 RS 附属方块（含通过父类或父接口间接实现 INetworkNodeProxy）
        for (Class<?> cur = be.getClass(); cur != null && cur != Object.class; cur = cur.getSuperclass()) {
            if (implementsNetworkNodeProxy(cur)) {
                return true;
            }
        }
        return false;
    }

    private static boolean implementsNetworkNodeProxy(Class<?> cls) {
        for (Class<?> iface : cls.getInterfaces()) {
            if (iface.getName().endsWith(".INetworkNodeProxy") || implementsNetworkNodeProxy(iface)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 解析方块实体所在的 RS INetwork 实例（控制器直取 getNetwork()，普通节点通过 getNode().getNetwork()）。
     */
    @Nullable
    public static Object resolveNetwork(@Nullable BlockEntity be) {
        if (!isRefinedStorageBlockEntity(be)) return null;
        try {
            Object direct = invokeNoArg(be, "getNetwork");
            if (direct != null) {
                return direct;
            }
            Object node = invokeNoArg(be, "getNode");
            if (node != null) {
                return invokeNoArg(node, "getNetwork");
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 读取 RS 网络全网物品总数。 */
    public static double readTotalItemCount(@Nullable BlockEntity be) {
        Collection<?> entries = getItemStackEntries(resolveNetwork(be));
        if (entries == null) return 0.0;
        long total = 0L;
        for (Object entry : entries) {
            ItemStack stack = unwrapItemStack(entry);
            if (!stack.isEmpty()) {
                total += stack.getCount();
            }
        }
        return total;
    }

    /** 读取 RS 网络全网物品种类数。 */
    public static double readItemTypeCount(@Nullable BlockEntity be) {
        Collection<?> entries = getItemStackEntries(resolveNetwork(be));
        return entries == null ? 0.0 : entries.size();
    }

    /** 读取 RS 网络全网流体总量（mB）。 */
    public static double readTotalFluidAmount(@Nullable BlockEntity be) {
        Object net = resolveNetwork(be);
        if (net == null) return 0.0;
        Object cache = invokeNoArg(net, "getFluidStorageCache");
        if (cache == null) return 0.0;
        Object list = invokeNoArg(cache, "getList");
        if (list == null) return 0.0;
        Object stacksObj = invokeNoArg(list, "getStacks");
        if (!(stacksObj instanceof Collection<?> entries)) return 0.0;
        long total = 0L;
        for (Object entry : entries) {
            FluidStack fs = unwrapFluidStack(entry);
            if (!fs.isEmpty()) {
                total += fs.getAmount();
            }
        }
        return total;
    }

    /** 读取 RS 网络控制器电量占比（0~100%）。 */
    public static double readNetworkEnergyPercent(@Nullable BlockEntity be) {
        Object net = resolveNetwork(be);
        if (net == null) return 0.0;
        Object esObj = invokeNoArg(net, "getEnergyStorage");
        if (esObj instanceof IEnergyStorage es && es.getMaxEnergyStored() > 0) {
            return Math.max(0.0, Math.min(100.0, es.getEnergyStored() * 100.0 / es.getMaxEnergyStored()));
        }
        return 0.0;
    }

    /** 读取 RS 网络实时能耗（FE/t）。 */
    public static double readNetworkEnergyUsage(@Nullable BlockEntity be) {
        Object net = resolveNetwork(be);
        if (net == null) return 0.0;
        Object usage = invokeNoArg(net, "getEnergyUsage");
        return usage instanceof Number n ? n.doubleValue() : 0.0;
    }

    /** 读取 RS 网络当前正在进行的自动合成任务数。 */
    public static double readCraftingTaskCount(@Nullable BlockEntity be) {
        Object net = resolveNetwork(be);
        if (net == null) return 0.0;
        Object cm = invokeNoArg(net, "getCraftingManager");
        if (cm == null) return 0.0;
        Object tasks = invokeNoArg(cm, "getTasks");
        return tasks instanceof Collection<?> col ? col.size() : 0.0;
    }

    /** 远程取消 RS 网络中全部正在进行的自动合成任务。 */
    public static boolean cancelAllCraftingTasks(@Nullable BlockEntity be) {
        Object net = resolveNetwork(be);
        if (net == null) return false;
        Object cm = invokeNoArg(net, "getCraftingManager");
        if (cm == null) return false;
        try {
            Method cancel = cm.getClass().getMethod("cancel", java.util.UUID.class);
            cancel.invoke(cm, (Object) null);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * 导出 RS 全网物品库存快照（itemId -> 总数量），供控制终端的物品库存查询节点直接使用。
     */
    @Nullable
    public static Map<String, Double> collectStockSnapshot(@Nullable BlockEntity be) {
        Collection<?> entries = getItemStackEntries(resolveNetwork(be));
        if (entries == null) return null;
        Map<String, Double> counts = new HashMap<>();
        for (Object entry : entries) {
            ItemStack stack = unwrapItemStack(entry);
            if (stack.isEmpty() || stack.getCount() <= 0) continue;
            ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
            if (key != null) {
                counts.merge(key.toString(), (double) stack.getCount(), Double::sum);
            }
        }
        return counts;
    }

    @Nullable
    private static Collection<?> getItemStackEntries(@Nullable Object net) {
        if (net == null) return null;
        Object cache = invokeNoArg(net, "getItemStorageCache");
        if (cache == null) return null;
        Object list = invokeNoArg(cache, "getList");
        if (list == null) return null;
        Object stacksObj = invokeNoArg(list, "getStacks");
        return stacksObj instanceof Collection<?> col ? col : null;
    }

    private static ItemStack unwrapItemStack(@Nullable Object entry) {
        if (entry == null) return ItemStack.EMPTY;
        if (entry instanceof ItemStack is) return is;
        Object inner = invokeNoArg(entry, "getStack");
        return inner instanceof ItemStack is ? is : ItemStack.EMPTY;
    }

    private static FluidStack unwrapFluidStack(@Nullable Object entry) {
        if (entry == null) return FluidStack.EMPTY;
        if (entry instanceof FluidStack fs) return fs;
        Object inner = invokeNoArg(entry, "getStack");
        return inner instanceof FluidStack fs ? fs : FluidStack.EMPTY;
    }

    private static final ConcurrentHashMap<String, Optional<Method>> METHOD_CACHE = new ConcurrentHashMap<>();

    @Nullable
    private static Object invokeNoArg(Object target, String methodName) {
        try {
            Class<?> cls = target.getClass();
            String key = cls.getName() + "#" + methodName + "()";
            Optional<Method> opt = METHOD_CACHE.computeIfAbsent(key, k -> {
                try {
                    return Optional.of(cls.getMethod(methodName));
                } catch (Throwable ignored) {
                    return Optional.empty();
                }
            });
            return opt.isPresent() ? opt.get().invoke(target) : null;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
