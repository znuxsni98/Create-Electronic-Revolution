package com.minecart.create_electronic_revolution.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Property;
import java.util.Locale;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * 《机械动力：创意传动（Create: Connected）》可选软兼容桥接层：
 * 通过反射安全适配过应力耦合器（OverstressClutch）与动力电池（KineticBattery），
 * 玩家未安装创意传动时零崩溃，安装后可直读熔断状态、软件复位耦合器、读取电量并控制充/放电模式。
 */
public final class CreateConnectedCompat {

    private CreateConnectedCompat() {}

    public static boolean isOverstressClutch(@Nullable BlockEntity be) {
        if (be == null) return false;
        String name = be.getClass().getName().toLowerCase();
        return name.contains("overstressclutch") || name.contains("overstress_clutch");
    }

    public static boolean isKineticBattery(@Nullable BlockEntity be) {
        if (be == null) return false;
        String name = be.getClass().getName().toLowerCase();
        return name.contains("kineticbattery") || name.contains("kinetic_battery");
    }

    /**
     * 读取过应力耦合器是否已熔断断开：返回 1.0 表示已熔断断开，0.0 表示正常耦合。
     */
    public static double readClutchTripped(@Nullable Level level, @Nullable BlockPos pos, @Nullable BlockEntity be) {
        if (be == null) return 0.0;
        // 1. 优先检查 BlockState 中的枚举属性（Create: Connected 的 ClutchState: COUPLED / UNCOUPLED）与布尔属性
        if (level != null && pos != null) {
            BlockState st = level.getBlockState(pos);
            for (Property<?> prop : st.getProperties()) {
                if (prop instanceof EnumProperty<?> ep) {
                    String valName = st.getValue(ep).toString().toLowerCase(Locale.ROOT);
                    if (valName.contains("uncoupled") || valName.contains("tripped") || valName.contains("disconnected")) {
                        return 1.0;
                    }
                    if (valName.equals("coupled") || valName.equals("powered")) {
                        return 0.0;
                    }
                } else if (prop instanceof BooleanProperty bp) {
                    String pn = bp.getName().toLowerCase(Locale.ROOT);
                    if (pn.contains("uncoupled") || pn.contains("tripped") || pn.contains("overstressed")) {
                        return st.getValue(bp) ? 1.0 : 0.0;
                    }
                }
            }
        }
        // 2. 尝试调用 isUncoupled / isTripped / isCoupled 方法
        Boolean b = invokeBoolMethod(be, "isUncoupled", "isTripped", "isOverstressed");
        if (b != null) return b ? 1.0 : 0.0;
        Boolean coupled = invokeBoolMethod(be, "isCoupled");
        if (coupled != null) return coupled ? 0.0 : 1.0;
        // 3. 检查字段 state / uncoupled
        Boolean fieldVal = readBoolField(be, "uncoupled", "tripped");
        if (fieldVal != null) return fieldVal ? 1.0 : 0.0;
        return 0.0;
    }

    /**
     * 尝试软件复位过应力耦合器（即使原模组配置为仅手动复位，网络面板也可直接触发服务端复位）。
     */
    public static boolean resetOverstressClutch(@Nullable Level level, @Nullable BlockPos pos, @Nullable BlockEntity be) {
        if (level == null || level.isClientSide || pos == null || be == null || !isOverstressClutch(be)) {
            return false;
        }
        boolean acted = false;
        // 1. 尝试调用无参复位方法（含非 public 声明方法：reset / couple / engage / resetClutch）
        for (String mName : new String[]{"reset", "couple", "engage", "resetClutch"}) {
            Method m = findNoArgMethod(be.getClass(), mName);
            if (m != null) {
                try {
                    m.setAccessible(true);
                    m.invoke(be);
                    acted = true;
                    break;
                } catch (Exception ignored) {}
            }
        }
        // 2. 复位 BlockState 中的 ClutchState 枚举属性（UNCOUPLED -> COUPLED）或 uncoupled 布尔属性
        BlockState st = level.getBlockState(pos);
        for (Property<?> prop : st.getProperties()) {
            if (prop instanceof EnumProperty<?> ep) {
                String curName = st.getValue(ep).toString().toLowerCase(Locale.ROOT);
                if (curName.contains("uncoupled") || curName.contains("tripped") || curName.contains("disconnected")) {
                    BlockState updated = setEnumPropertyCoupled(st, ep);
                    if (updated != null && updated != st) {
                        level.setBlock(pos, updated, Block.UPDATE_ALL);
                        acted = true;
                        break;
                    }
                }
            } else if (prop instanceof BooleanProperty bp) {
                String pn = bp.getName().toLowerCase(Locale.ROOT);
                if ((pn.contains("uncoupled") || pn.contains("tripped")) && st.getValue(bp)) {
                    level.setBlock(pos, st.setValue(bp, false), Block.UPDATE_ALL);
                    acted = true;
                    break;
                }
            }
        }
        // 3. 尝试将 uncoupled / 倒计时等字段重置
        for (String bField : new String[]{"uncoupled", "tripped"}) {
            try {
                Field f = findField(be.getClass(), bField);
                if (f != null && f.getType() == boolean.class) {
                    f.setAccessible(true);
                    if (f.getBoolean(be)) {
                        f.setBoolean(be, false);
                        acted = true;
                    }
                }
            } catch (Exception ignored) {}
        }
        for (String iField : new String[]{"ticksUntilUncouple", "overstressedTicks", "uncoupleTimer", "delayTimer"}) {
            try {
                Field f = findField(be.getClass(), iField);
                if (f != null && f.getType() == int.class) {
                    f.setAccessible(true);
                    f.setInt(be, 0);
                }
            } catch (Exception ignored) {}
        }
        // 4. 重新接入 Create 动力学网络，确保旋转立即向子网传播
        if (acted) {
            BlockEntity currentBe = level.getBlockEntity(pos);
            if (currentBe == null) currentBe = be;
            if (currentBe instanceof KineticBlockEntity kbe) {
                kbe.detachKinetics();
                kbe.attachKinetics();
                kbe.updateSpeed = true;
                kbe.sendData();
            } else {
                invokeVoidMethod(currentBe, "sendData", "notifyUpdate", "attachKinetics");
            }
            currentBe.setChanged();
        }
        return acted;
    }

    @Nullable
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static BlockState setEnumPropertyCoupled(BlockState st, EnumProperty ep) {
        for (Object val : ep.getPossibleValues()) {
            String n = val.toString().toLowerCase(Locale.ROOT);
            if (n.equals("coupled") || n.equals("normal") || n.equals("engaged") || n.equals("closed")) {
                return st.setValue(ep, (Comparable) val);
            }
        }
        return null;
    }

    @Nullable
    private static Method findNoArgMethod(Class<?> cls, String name) {
        Class<?> cur = cls;
        while (cur != null && cur != Object.class) {
            try {
                return cur.getDeclaredMethod(name);
            } catch (NoSuchMethodException ignored) {
                cur = cur.getSuperclass();
            }
        }
        return null;
    }

    /**
     * 读取动力电池剩余电量百分比（0.0 ~ 100.0）。
     */
    public static double readBatteryChargePct(@Nullable BlockEntity be) {
        if (be == null || !isKineticBattery(be)) return 0.0;
        Double ratio = invokeDoubleMethod(be, "getChargeRatio", "getFillRatio", "getProgress");
        if (ratio != null) {
            return Math.max(0.0, Math.min(100.0, ratio <= 1.05 ? ratio * 100.0 : ratio));
        }
        Double stored = readNumericField(be, "stored", "charge", "energy", "storedStress");
        Double cap = readNumericField(be, "capacity", "maxCharge", "maxEnergy");
        if (stored != null && cap != null && cap > 0.0) {
            return Math.max(0.0, Math.min(100.0, (stored / cap) * 100.0));
        }
        return stored != null ? Math.max(0.0, Math.min(100.0, stored)) : 0.0;
    }

    /**
     * 软件控制动力电池充/放电模式（discharge=true 切放电，false 切充电/待机）。
     */
    public static boolean setBatteryDischargeMode(@Nullable Level level, @Nullable BlockPos pos,
                                                  @Nullable BlockEntity be, boolean discharge) {
        if (level == null || level.isClientSide || pos == null || be == null || !isKineticBattery(be)) {
            return false;
        }
        // 1. 尝试调用常见方法 setDischarging / setMode
        try {
            Method m = be.getClass().getMethod("setDischarging", boolean.class);
            m.invoke(be, discharge);
            be.setChanged();
            invokeVoidMethod(be, "sendData", "notifyUpdate");
            return true;
        } catch (Exception ignored) {}
        // 2. 尝试通过 Create ScrollOptionBehaviour 字段（常见名 mode / behavior）切换选项（0=充电, 1=放电）
        try {
            Field f = findField(be.getClass(), "mode");
            if (f != null) {
                f.setAccessible(true);
                Object behaviour = f.get(be);
                if (behaviour != null) {
                    Method setVal = behaviour.getClass().getMethod("setValue", int.class);
                    setVal.invoke(behaviour, discharge ? 1 : 0);
                    be.setChanged();
                    invokeVoidMethod(be, "sendData", "notifyUpdate");
                    return true;
                }
            }
        } catch (Exception ignored) {}
        return false;
    }

    @Nullable
    private static Boolean invokeBoolMethod(Object obj, String... names) {
        for (String name : names) {
            try {
                Method m = obj.getClass().getMethod(name);
                if (m.getReturnType() == boolean.class || m.getReturnType() == Boolean.class) {
                    return (Boolean) m.invoke(obj);
                }
            } catch (Exception ignored) {}
        }
        return null;
    }

    @Nullable
    private static Double invokeDoubleMethod(Object obj, String... names) {
        for (String name : names) {
            try {
                Method m = obj.getClass().getMethod(name);
                if (Number.class.isAssignableFrom(m.getReturnType()) || m.getReturnType().isPrimitive()) {
                    Object v = m.invoke(obj);
                    if (v instanceof Number n) return n.doubleValue();
                }
            } catch (Exception ignored) {}
        }
        return null;
    }

    private static void invokeVoidMethod(Object obj, String... names) {
        for (String name : names) {
            try {
                Method m = obj.getClass().getMethod(name);
                m.invoke(obj);
            } catch (Exception ignored) {}
        }
    }

    @Nullable
    private static Boolean readBoolField(Object obj, String... names) {
        for (String name : names) {
            Field f = findField(obj.getClass(), name);
            if (f != null && (f.getType() == boolean.class || f.getType() == Boolean.class)) {
                try {
                    f.setAccessible(true);
                    return (Boolean) f.get(obj);
                } catch (Exception ignored) {}
            }
        }
        return null;
    }

    @Nullable
    private static Double readNumericField(Object obj, String... names) {
        for (String name : names) {
            Field f = findField(obj.getClass(), name);
            if (f != null) {
                try {
                    f.setAccessible(true);
                    Object v = f.get(obj);
                    if (v instanceof Number n) return n.doubleValue();
                } catch (Exception ignored) {}
            }
        }
        return null;
    }

    @Nullable
    private static Field findField(Class<?> cls, String name) {
        Class<?> cur = cls;
        while (cur != null && cur != Object.class) {
            try {
                return cur.getDeclaredField(name);
            } catch (NoSuchFieldException e) {
                cur = cur.getSuperclass();
            }
        }
        return null;
    }
}
