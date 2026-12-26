package com.minecart.create_electronic_revolution.init.blockentity.frontend;

import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.minecart.create_electronic_revolution.init.block.custom.frontend.DirectionalStressometerBlock;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.kinetics.KineticNetwork;
import com.simibubi.create.content.kinetics.RotationPropagator;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * 单向应力表方块实体：
 * 沿 {@code FACING} 箭头方向对同一机械动力网络执行有向拓扑遍历（不回溯至表体后方），
 * 统计箭头方向支路的实际应力消耗（SU）及其占全网总消耗的百分比。
 */
public class DirectionalStressometerBlockEntity extends KineticBlockEntity implements IHaveGoggleInformation {

    private static final int MAX_SCAN_NODES = 1024;

    private float directionalStress = 0.0F;
    private float totalStress = 0.0F;
    private float networkCapacity = 0.0F;
    private float directionalSharePercent = 0.0F;

    private float dialState = 0.0F;
    private float prevDialState = 0.0F;
    private float shaftAngle = 0.0F;
    private float prevShaftAngle = 0.0F;
    private int scanTicker = 0;

    public DirectionalStressometerBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlockEntities.DIRECTIONAL_STRESSOMETER.get(), pos, state);
    }

    public DirectionalStressometerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public float calculateStressApplied() {
        return 0.0F;
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null) return;

        if (level.isClientSide) {
            prevShaftAngle = shaftAngle;
            shaftAngle = (shaftAngle + getSpeed() * 0.3F) % 360.0F;
            prevDialState = dialState;
            float target = Mth.clamp(directionalSharePercent / 100.0F, 0.0F, 1.0F);
            dialState += (target - dialState) * 0.22F;
            return;
        }

        if (++scanTicker >= 10) {
            scanTicker = 0;
            recomputeDirectionalStress();
        }
    }

    @Override
    public void updateFromNetwork(float maxStress, float currentStress, int networkSize) {
        super.updateFromNetwork(maxStress, currentStress, networkSize);
        if (!isRemoved() && level != null && !level.isClientSide && hasNetwork() && this.network != null) {
            recomputeDirectionalStress();
        }
    }

    public void recomputeDirectionalStress() {
        if (level == null || level.isClientSide) return;

        float nextDir = 0.0F;
        float nextTotal = 0.0F;
        float nextCap = 0.0F;
        float nextPct = 0.0F;

        if (hasNetwork() && this.network != null) {
            KineticNetwork net = getOrCreateNetwork();
            if (net != null) {
                nextTotal = Math.max(0.0F, net.calculateStress());
                nextCap = Math.max(0.0F, net.calculateCapacity());

                Direction facing = getBlockState().hasProperty(DirectionalStressometerBlock.FACING)
                        ? getBlockState().getValue(DirectionalStressometerBlock.FACING)
                        : Direction.NORTH;
                // 构建全网传播树无向邻接表（覆盖转速控制器↔大齿轮、传送带、链条传动等一切远距/非对称连接），并阻断经过自身方块位置
                Map<BlockPos, List<KineticBlockEntity>> treeAdj = new HashMap<>();
                Set<KineticBlockEntity> allNetNodes = new HashSet<>();
                if (net.members != null) allNetNodes.addAll(net.members.keySet());
                if (net.sources != null) allNetNodes.addAll(net.sources.keySet());
                for (KineticBlockEntity kbe : allNetNodes) {
                    if (kbe == null || kbe.source == null) continue;
                    BlockPos childPos = kbe.getBlockPos();
                    BlockPos parentPos = kbe.source;
                    if (childPos.equals(worldPosition) || parentPos.equals(worldPosition)) continue;
                    if (level.isLoaded(parentPos) && level.getBlockEntity(parentPos) instanceof KineticBlockEntity parentKbe
                            && this.network.equals(parentKbe.network)) {
                        treeAdj.computeIfAbsent(parentPos, k -> new ArrayList<>()).add(kbe);
                        treeAdj.computeIfAbsent(childPos, k -> new ArrayList<>()).add(parentKbe);
                    }
                }

                BlockPos entryPos = worldPosition.relative(facing);
                if (level.isLoaded(entryPos) && level.getBlockEntity(entryPos) instanceof KineticBlockEntity startKbe
                        && this.network.equals(startKbe.network)
                        && (RotationPropagator.isConnected(this, startKbe)
                            || RotationPropagator.isConnected(startKbe, this)
                            || worldPosition.equals(startKbe.source)
                            || entryPos.equals(this.source))) {

                    Set<BlockPos> visited = new HashSet<>();
                    Queue<KineticBlockEntity> queue = new ArrayDeque<>();
                    // 标记自身已访问，严格阻断遍历回流到箭头反方向
                    visited.add(worldPosition);
                    visited.add(entryPos);
                    queue.add(startKbe);

                    while (!queue.isEmpty() && visited.size() < MAX_SCAN_NODES) {
                        KineticBlockEntity cur = queue.poll();
                        if (cur == null || cur.isRemoved()) continue;
                        // 仅统计仍在 net.members 中的耗能节点，避免动力源（仅在 net.sources）或网络移除瞬间的空拆箱 NPE
                        Float baseStress = net.members != null ? net.members.get(cur) : null;
                        if (baseStress != null) {
                            float actualStress = baseStress * Math.abs(cur.getSpeed());
                            if (actualStress > 0.0F) {
                                nextDir += actualStress;
                            }
                        }

                        BlockPos curPos = cur.getBlockPos();
                        // 1) 沿 Create 官方网络传播树展开（完整穿透转速控制器、传送带、链条传动箱等）
                        List<KineticBlockEntity> treeNbs = treeAdj.get(curPos);
                        if (treeNbs != null) {
                            for (KineticBlockEntity nbKbe : treeNbs) {
                                BlockPos nbPos = nbKbe.getBlockPos();
                                if (!visited.contains(nbPos)) {
                                    visited.add(nbPos);
                                    queue.add(nbKbe);
                                }
                            }
                        }

                        // 2) 补充检查 18 邻域双向连接（涵盖环路与非树边，双向判定兼容转速控制器↔大齿轮）
                        for (int dx = -1; dx <= 1; dx++) {
                            for (int dy = -1; dy <= 1; dy++) {
                                for (int dz = -1; dz <= 1; dz++) {
                                    int manhattan = Math.abs(dx) + Math.abs(dy) + Math.abs(dz);
                                    if (manhattan == 0 || manhattan > 2) continue;
                                    BlockPos nbPos = curPos.offset(dx, dy, dz);
                                    if (visited.contains(nbPos) || !level.isLoaded(nbPos)) continue;
                                    BlockEntity nbBe = level.getBlockEntity(nbPos);
                                    if (nbBe instanceof KineticBlockEntity nbKbe
                                            && this.network.equals(nbKbe.network)
                                            && (RotationPropagator.isConnected(cur, nbKbe)
                                                || RotationPropagator.isConnected(nbKbe, cur))) {
                                        visited.add(nbPos);
                                        queue.add(nbKbe);
                                    }
                                }
                            }
                        }
                    }
                }

                if (nextTotal > 1e-4F) {
                    nextPct = Mth.clamp((nextDir / nextTotal) * 100.0F, 0.0F, 100.0F);
                } else {
                    nextPct = 0.0F;
                }
            }
        }

        boolean changed = Math.abs(nextDir - directionalStress) > 0.05F
                || Math.abs(nextTotal - totalStress) > 0.05F
                || Math.abs(nextCap - networkCapacity) > 0.05F
                || Math.abs(nextPct - directionalSharePercent) > 0.05F;
        if (changed) {
            this.directionalStress = nextDir;
            this.totalStress = nextTotal;
            this.networkCapacity = nextCap;
            this.directionalSharePercent = nextPct;
            setChanged();
            sendData();
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
    }

    public float getDirectionalStress() {
        return directionalStress;
    }

    public float getTotalStress() {
        return totalStress;
    }

    public float getNetworkCapacity() {
        return networkCapacity;
    }

    public float getDirectionalSharePercent() {
        return directionalSharePercent;
    }

    public float getDialState(float partialTick) {
        return Mth.lerp(partialTick, prevDialState, dialState);
    }

    public float getShaftAngle(float partialTick) {
        float diff = shaftAngle - prevShaftAngle;
        if (diff > 180.0F) diff -= 360.0F;
        if (diff < -180.0F) diff += 360.0F;
        return prevShaftAngle + diff * partialTick;
    }

    private static String dirLabel(Direction d) {
        return switch (d) {
            case NORTH -> "北";
            case SOUTH -> "南";
            case EAST -> "东";
            case WEST -> "西";
            case UP -> "上";
            case DOWN -> "下";
        };
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        Direction facing = getBlockState().hasProperty(DirectionalStressometerBlock.FACING)
                ? getBlockState().getValue(DirectionalStressometerBlock.FACING)
                : Direction.NORTH;
        tooltip.add(Component.literal("    ").append(
                Component.literal("单向应力表（监测方向: " + dirLabel(facing) + "）").withStyle(ChatFormatting.GOLD)));
        tooltip.add(Component.literal("    箭头方向应力消耗: ")
                .withStyle(ChatFormatting.GRAY)
                .append(Component.literal(DisplayMonitorBlockEntity.formatNum(directionalStress) + " SU")
                        .withStyle(ChatFormatting.AQUA)));
        String pctStr = String.format("%.1f%%", directionalSharePercent);
        ChatFormatting pctCol = directionalSharePercent >= 80.0F ? ChatFormatting.RED
                : (directionalSharePercent >= 50.0F ? ChatFormatting.YELLOW : ChatFormatting.GREEN);
        tooltip.add(Component.literal("    消耗应力占比: ")
                .withStyle(ChatFormatting.GRAY)
                .append(Component.literal(pctStr).withStyle(pctCol))
                .append(Component.literal(" (方向消耗/总消耗)").withStyle(ChatFormatting.DARK_GRAY)));
        tooltip.add(Component.literal("    全网总消耗 / 容量: ")
                .withStyle(ChatFormatting.GRAY)
                .append(Component.literal(DisplayMonitorBlockEntity.formatNum(totalStress) + " / "
                        + DisplayMonitorBlockEntity.formatNum(networkCapacity) + " SU")
                        .withStyle(ChatFormatting.WHITE)));
        return true;
    }

    @Override
    protected void write(CompoundTag tag, boolean clientPacket) {
        super.write(tag, clientPacket);
        tag.putFloat("DirStress", directionalStress);
        tag.putFloat("TotStress", totalStress);
        tag.putFloat("NetCap", networkCapacity);
        tag.putFloat("DirSharePct", directionalSharePercent);
    }

    @Override
    protected void read(CompoundTag tag, boolean clientPacket) {
        super.read(tag, clientPacket);
        directionalStress = tag.getFloat("DirStress");
        totalStress = tag.getFloat("TotStress");
        networkCapacity = tag.getFloat("NetCap");
        directionalSharePercent = tag.getFloat("DirSharePct");
    }
}
