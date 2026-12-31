package com.minecart.create_electronic_revolution.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraftforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 《网络音乐机（Net Music）》1.20.1 可选软兼容桥接层：
 * 通过反射安全适配唱片机方块实体（TileEntityMusicPlayer），未安装网络音乐机时零依赖零崩溃；
 * 安装后可直读播放状态、歌曲剩余秒数、是否装有唱片，并支持通过控制终端信号远程控制播放/停止与单曲循环开关。
 */
public final class NetMusicCompat {

    private static final String MUSIC_PLAYER_TE_CLASS = "com.github.tartaricacid.netmusic.tileentity.TileEntityMusicPlayer";
    private static final String MUSIC_CD_ITEM_CLASS = "com.github.tartaricacid.netmusic.item.ItemMusicCD";

    private NetMusicCompat() {}

    public static boolean isMusicPlayer(@Nullable BlockEntity be) {
        if (be == null) return false;
        String name = be.getClass().getName();
        return MUSIC_PLAYER_TE_CLASS.equals(name) || name.endsWith(".TileEntityMusicPlayer");
    }

    /** 读取唱片机当前是否正在播放（1.0 = 播放中，0.0 = 已停止）。 */
    public static double readIsPlaying(@Nullable BlockEntity be) {
        if (!isMusicPlayer(be)) return 0.0;
        Object playing = invokeNoArg(be, "isPlay");
        return (playing instanceof Boolean b && b) ? 1.0 : 0.0;
    }

    /** 读取当前播放歌曲的剩余秒数（由内部 tick 倒计时换算）。 */
    public static double readRemainingSeconds(@Nullable BlockEntity be) {
        if (!isMusicPlayer(be)) return 0.0;
        Object playing = invokeNoArg(be, "isPlay");
        if (!(playing instanceof Boolean b && b)) return 0.0;
        Object ticks = invokeNoArg(be, "getCurrentTime");
        if (ticks instanceof Number n) {
            return Math.max(0.0, n.intValue() / 20.0);
        }
        return 0.0;
    }

    /** 读取唱片机槽位中是否已放入音乐唱片（1.0 = 有唱片，0.0 = 空）。 */
    public static double readHasCd(@Nullable BlockEntity be) {
        if (!isMusicPlayer(be)) return 0.0;
        ItemStack cd = getCdStack(be);
        return cd.isEmpty() ? 0.0 : 1.0;
    }

    /**
     * 远程控制网络音乐机播放或停止：
     * - play = true：若未在播放且槽位有有效唱片，立即解析并向附近客户端下发播放；
     * - play = false：若正在播放，立即停止并同步状态。
     */
    public static boolean setPlaying(@Nullable Level level, @Nullable BlockEntity be, boolean play) {
        if (level == null || level.isClientSide || !isMusicPlayer(be)) return false;
        boolean currentlyPlaying = readIsPlaying(be) > 0.5;
        if (play) {
            if (currentlyPlaying) return false;
            ItemStack cd = getCdStack(be);
            if (cd.isEmpty()) return false;
            try {
                Class<?> cdCls = Class.forName(MUSIC_CD_ITEM_CLASS);
                Method getSongInfo = cdCls.getMethod("getSongInfo", ItemStack.class);
                Object songInfo = getSongInfo.invoke(null, cd);
                if (songInfo == null) return false;
                Method setPlayToClient = be.getClass().getMethod("setPlayToClient", songInfo.getClass());
                setPlayToClient.invoke(be, songInfo);
                return true;
            } catch (Throwable ignored) {
                return false;
            }
        } else {
            if (!currentlyPlaying) return false;
            try {
                Method setPlay = be.getClass().getMethod("setPlay", boolean.class);
                setPlay.invoke(be, false);
                try {
                    Method setCurrentTime = be.getClass().getMethod("setCurrentTime", int.class);
                    setCurrentTime.invoke(be, 0);
                } catch (Throwable ignored) {
                }
                invokeNoArg(be, "markDirty");
                return true;
            } catch (Throwable ignored) {
                return false;
            }
        }
    }

    /**
     * 远程切换网络音乐机的单曲循环开关（loop = true 表示开启循环，即方块属性 cycle_disable = false）。
     */
    public static boolean setLoopEnabled(@Nullable Level level, @Nullable BlockPos pos, @Nullable BlockEntity be, boolean loop) {
        if (level == null || level.isClientSide || pos == null || !isMusicPlayer(be)) return false;
        BlockState state = level.getBlockState(pos);
        for (Property<?> prop : state.getProperties()) {
            if (prop instanceof BooleanProperty bp && "cycle_disable".equals(bp.getName())) {
                boolean desiredDisable = !loop;
                if (state.getValue(bp) != desiredDisable) {
                    level.setBlock(pos, state.setValue(bp, desiredDisable), Block.UPDATE_ALL);
                    return true;
                }
                return false;
            }
        }
        return false;
    }

    private static ItemStack getCdStack(@Nullable BlockEntity be) {
        if (be == null) return ItemStack.EMPTY;
        Object inv = invokeNoArg(be, "getPlayerInv");
        if (inv instanceof IItemHandler handler && handler.getSlots() > 0) {
            return handler.getStackInSlot(0);
        }
        return ItemStack.EMPTY;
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
