package com.minecart.create_electronic_revolution.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 整合包核心模组《FIB 炮塔防御》可选软兼容桥接层：
 * 通过反射安全适配炮塔供电器（TurretPowerSupplyBlockEntity）及周边炮塔实体（AbstractTurretEntity），
 * 未安装 FIB 模组时零依赖零崩溃；安装后可直读炮塔数量、接敌状态、总弹药、最高热量、电量占比，
 * 并可远程总控炮塔的自动开火开关与允许发射导弹开关。
 */
public final class FibTurretCompat {

    private static final String POWER_SUPPLY_CLASS = "com.fib.fib.init.blockentity.TurretPowerSupplyBlockEntity";
    private static final String TURRET_ENTITY_CLASS = "com.fib.fib.init.entity.custom.AbstractTurretEntity";
    private static final double SUPPLY_RADIUS = 12.0D;
    private static final double ADJACENT_TURRET_RADIUS = 3.5D;

    private static volatile Class<?> cachedTurretClass = null;
    private static volatile boolean turretClassLookedUp = false;

    private FibTurretCompat() {}

    public static boolean isTurretPowerSupply(@Nullable BlockEntity be) {
        if (be == null) return false;
        String name = be.getClass().getName();
        return POWER_SUPPLY_CLASS.equals(name) || name.endsWith(".TurretPowerSupplyBlockEntity");
    }

    public static boolean isFibTurretTarget(@Nullable Level level, @Nullable BlockPos targetPos, @Nullable BlockEntity targetBe) {
        if (isTurretPowerSupply(targetBe)) {
            return true;
        }
        return !findLinkedTurrets(level, targetPos, targetBe).isEmpty();
    }

    private static final ConcurrentHashMap<String, Optional<Method>> METHOD_CACHE = new ConcurrentHashMap<>();

    @Nullable
    private static Class<?> resolveTurretClass() {
        if (!turretClassLookedUp) {
            Class<?> found = null;
            try {
                found = Class.forName(TURRET_ENTITY_CLASS);
            } catch (Throwable ignored) {
                found = null;
            }
            cachedTurretClass = found;
            turretClassLookedUp = true;
        }
        return cachedTurretClass;
    }

    /**
     * 获取当前网络连接器关联的 FIB 炮塔实体列表：
     * - 贴附在炮塔供电器上时，扫描供电器 12 格供电半径内的全部炮塔；
     * - 贴附在普通方块上时，扫描周围 3.5 格内紧邻的炮塔实体。
     */
    public static List<Entity> findLinkedTurrets(@Nullable Level level, @Nullable BlockPos targetPos, @Nullable BlockEntity targetBe) {
        List<Entity> result = new ArrayList<>();
        if (level == null || targetPos == null) return result;
        Class<?> turretCls = resolveTurretClass();
        if (turretCls == null) return result;

        double radius = isTurretPowerSupply(targetBe) ? SUPPLY_RADIUS : ADJACENT_TURRET_RADIUS;
        AABB box = new AABB(targetPos).inflate(radius);
        for (Entity entity : level.getEntities((Entity) null, box, e -> e.isAlive() && turretCls.isInstance(e))) {
            if (entity.position().distanceToSqr(targetPos.getX() + 0.5, targetPos.getY() + 0.5, targetPos.getZ() + 0.5) <= radius * radius) {
                result.add(entity);
            }
        }
        return result;
    }

    /** 读取覆盖范围内炮塔总数。 */
    public static double readTurretCount(@Nullable Level level, @Nullable BlockPos targetPos, @Nullable BlockEntity targetBe) {
        return findLinkedTurrets(level, targetPos, targetBe).size();
    }

    /** 读取正在追踪/瞄准/开火接敌的炮塔数量。 */
    public static double readEngagingTurretCount(@Nullable Level level, @Nullable BlockPos targetPos, @Nullable BlockEntity targetBe) {
        int engaging = 0;
        for (Entity turret : findLinkedTurrets(level, targetPos, targetBe)) {
            Object target = invokeNoArg(turret, "getTargetEntity");
            if (target != null) {
                engaging++;
                continue;
            }
            Object state = invokeNoArg(turret, "getState");
            if (state != null) {
                Object tracks = invokeNoArg(state, "tracksTarget");
                if (tracks instanceof Boolean b && b) {
                    engaging++;
                }
            }
        }
        return engaging;
    }

    /** 读取范围内炮塔总弹药量。 */
    public static double readTotalAmmo(@Nullable Level level, @Nullable BlockPos targetPos, @Nullable BlockEntity targetBe) {
        int total = 0;
        for (Entity turret : findLinkedTurrets(level, targetPos, targetBe)) {
            Object count = invokeNoArg(turret, "ammoCount");
            if (count instanceof Number n) {
                total += Math.max(0, n.intValue());
            } else {
                Object synced = invokeNoArg(turret, "syncedAmmoCount");
                if (synced instanceof Number n2) {
                    total += Math.max(0, n2.intValue());
                }
            }
        }
        return total;
    }

    /** 读取范围内炮塔最高热量占比（0~100%）。 */
    public static double readMaxHeatPercent(@Nullable Level level, @Nullable BlockPos targetPos, @Nullable BlockEntity targetBe) {
        double maxPct = 0.0;
        for (Entity turret : findLinkedTurrets(level, targetPos, targetBe)) {
            Object heatObj = invokeNoArg(turret, "getHeat");
            Object maxHeatObj = invokeNoArg(turret, "maxHeat");
            if (heatObj instanceof Number h && maxHeatObj instanceof Number mh && mh.doubleValue() > 1e-6) {
                double pct = Math.max(0.0, Math.min(100.0, h.doubleValue() * 100.0 / mh.doubleValue()));
                if (pct > maxPct) {
                    maxPct = pct;
                }
            } else {
                Object overheated = invokeNoArg(turret, "isOverheated");
                if (overheated instanceof Boolean b && b) {
                    maxPct = 100.0;
                }
            }
        }
        return maxPct;
    }

    /** 读取炮塔供电器电量占比（若未贴附供电器，则读取附近炮塔平均电量占比 0~100%）。 */
    public static double readPowerPercent(@Nullable Level level, @Nullable BlockPos targetPos, @Nullable BlockEntity targetBe) {
        if (isTurretPowerSupply(targetBe)) {
            Object pct = invokeNoArg(targetBe, "getEnergyPercent");
            if (pct instanceof Number n) {
                return Math.max(0.0, Math.min(100.0, n.doubleValue()));
            }
        }
        List<Entity> turrets = findLinkedTurrets(level, targetPos, targetBe);
        if (turrets.isEmpty()) return 0.0;
        double sum = 0.0;
        int valid = 0;
        for (Entity turret : turrets) {
            Object ratio = invokeNoArg(turret, "getEnergyRatio");
            if (ratio instanceof Number n) {
                sum += Math.max(0.0, Math.min(1.0, n.doubleValue())) * 100.0;
                valid++;
            }
        }
        return valid > 0 ? (sum / valid) : 0.0;
    }

    /** 远程总控范围内炮塔的「自动开火」开关（true=开启自动开火，false=仅瞄准不开火）。 */
    public static void setAutoFireEnabled(@Nullable Level level, @Nullable BlockPos targetPos, @Nullable BlockEntity targetBe, boolean enabled) {
        if (level == null || level.isClientSide) return;
        for (Entity turret : findLinkedTurrets(level, targetPos, targetBe)) {
            Object settings = invokeNoArg(turret, "getSettings");
            if (settings != null && invokeBoolSetter(settings, "setAutoFire", enabled)) {
                invokeNoArg(turret, "setChanged");
            }
        }
    }

    /** 远程总控范围内炮塔的「允许发射导弹」开关。 */
    public static void setAllowRocketEnabled(@Nullable Level level, @Nullable BlockPos targetPos, @Nullable BlockEntity targetBe, boolean enabled) {
        if (level == null || level.isClientSide) return;
        for (Entity turret : findLinkedTurrets(level, targetPos, targetBe)) {
            Object settings = invokeNoArg(turret, "getSettings");
            if (settings != null && invokeBoolSetter(settings, "setAllowRocket", enabled)) {
                invokeNoArg(turret, "setChanged");
            }
        }
    }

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

    private static boolean invokeBoolSetter(Object target, String methodName, boolean value) {
        try {
            Class<?> cls = target.getClass();
            String key = cls.getName() + "#" + methodName + "(Z)";
            Optional<Method> opt = METHOD_CACHE.computeIfAbsent(key, k -> {
                try {
                    return Optional.of(cls.getMethod(methodName, boolean.class));
                } catch (Throwable ignored) {
                    return Optional.empty();
                }
            });
            if (opt.isEmpty()) return false;
            opt.get().invoke(target, value);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
