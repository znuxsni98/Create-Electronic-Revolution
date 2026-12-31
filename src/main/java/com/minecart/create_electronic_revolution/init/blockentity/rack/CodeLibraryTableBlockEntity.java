package com.minecart.create_electronic_revolution.init.blockentity.rack;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.minecart.create_electronic_revolution.gui.container.menu.CodeLibraryTableMenu;
import com.minecart.create_electronic_revolution.init.ModBlockEntities;
import com.minecart.create_electronic_revolution.init.item.custom.OldHardDriveItem;
import com.minecart.create_electronic_revolution.init.item.custom.ProgramDiskItem;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * 代码库工作台方块实体（机械动力蓝图桌双槽位风格）：
 * - 槽 0 为输入/上传盘槽，槽 1 为下载烧录完成输出槽；
 * - 真实分步进度条（按程序数据字节量计算写入/读取耗时，并非纯装饰）；
 * - 老旧硬盘（OldHardDriveItem）禁止上传，防止战利品预制盘被直接导出绕过；
 * - 文件存储在 <gameDir>/cer_code_library/*.json，方便跨存档/玩家分享。
 */
public class CodeLibraryTableBlockEntity extends BlockEntity implements MenuProvider {

    public static final int TASK_NONE = 0;
    public static final int TASK_UPLOAD = 1;
    public static final int TASK_DOWNLOAD = 2;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final ItemStackHandler inventory = new ItemStackHandler(2) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            // 若输入槽磁盘被取出则中止进行中的传输
            if (slot == 0 && getStackInSlot(0).isEmpty() && activeTask != TASK_NONE) {
                cancelTask("磁盘已取出，传输中止");
            }
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.getItem() instanceof ProgramDiskItem || stack.getItem() instanceof OldHardDriveItem;
        }
    };

    private int activeTask = TASK_NONE;
    private int progress = 0;
    private int maxProgress = 40;
    private String pendingFileName = "";
    private String pendingPayload = "";
    private String statusMessage = "请放入程序盘";

    private final ContainerData dataAccess = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> activeTask;
                case 1 -> progress;
                case 2 -> maxProgress;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            switch (index) {
                case 0 -> activeTask = value;
                case 1 -> progress = value;
                case 2 -> maxProgress = value;
            }
        }

        @Override
        public int getCount() {
            return 3;
        }
    };

    public CodeLibraryTableBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CODE_LIBRARY_TABLE.get(), pos, state);
    }

    public ItemStackHandler getInventory() { return inventory; }
    public ContainerData getDataAccess() { return dataAccess; }
    public String getStatusMessage() { return statusMessage; }

    public static Path getLibraryDir() {
        Path dir = FMLPaths.GAMEDIR.get().resolve("cer_code_library");
        try {
            Files.createDirectories(dir);
        } catch (Exception ignored) {}
        return dir;
    }

    public static List<String> listLibraryFiles() {
        List<String> out = new ArrayList<>();
        Path dir = getLibraryDir();
        try (Stream<Path> s = Files.list(dir)) {
            s.filter(Files::isRegularFile)
                    .map(p -> p.getFileName().toString())
                    .filter(n -> n.toLowerCase().endsWith(".json"))
                    .sorted(Comparator.naturalOrder())
                    .forEach(out::add);
        } catch (Exception ignored) {}
        return out;
    }

    public boolean startUpload(String rawName) {
        if (level == null || level.isClientSide) return false;
        ItemStack stack = inventory.getStackInSlot(0);
        if (stack.isEmpty()) {
            setStatus("左侧槽位为空，请先放入程序盘");
            return false;
        }
        if (stack.getItem() instanceof OldHardDriveItem) {
            setStatus("老旧硬盘受写保护，禁止上传至代码库");
            return false;
        }
        if (!(stack.getItem() instanceof ProgramDiskItem)) {
            setStatus("仅支持上传程序盘");
            return false;
        }
        CompoundTag graphTag = ProgramDiskItem.getGraphData(stack);
        if (graphTag == null || graphTag.isEmpty()) {
            setStatus("该程序盘为空，无法上传");
            return false;
        }
        String clean = sanitizeFileName(rawName);
        if (clean.isEmpty()) clean = "program_" + (System.currentTimeMillis() % 10000);
        if (!clean.endsWith(".json")) clean += ".json";

        JsonObject root = new JsonObject();
        root.addProperty("format", "cer_code_library_v1");
        root.addProperty("name", clean.substring(0, clean.length() - 5));
        root.addProperty("snbt", graphTag.toString());
        String serialized = GSON.toJson(root);

        this.pendingFileName = clean;
        this.pendingPayload = serialized;
        this.activeTask = TASK_UPLOAD;
        this.progress = 0;
        // 真实按数据大小决定传输耗时（20~120 tick，约 1~6 秒）
        this.maxProgress = Math.max(20, Math.min(120, 20 + serialized.length() / 120));
        setStatus("正在上传至 " + clean + "...");
        return true;
    }

    public boolean startDownload(String rawFileName) {
        if (level == null || level.isClientSide) return false;
        ItemStack stack = inventory.getStackInSlot(0);
        if (stack.isEmpty() || !(stack.getItem() instanceof ProgramDiskItem)) {
            setStatus("请在左侧槽位放入可写程序盘");
            return false;
        }
        String clean = sanitizeFileName(rawFileName);
        if (clean.isEmpty()) {
            setStatus("请先选择或输入一个 .json 代码文件");
            return false;
        }
        if (!clean.endsWith(".json")) clean += ".json";
        Path file = getLibraryDir().resolve(clean);
        if (!Files.isRegularFile(file)) {
            setStatus("找不到文件：" + clean);
            return false;
        }
        try {
            String raw = Files.readString(file, StandardCharsets.UTF_8);
            this.pendingFileName = clean;
            this.pendingPayload = raw;
            this.activeTask = TASK_DOWNLOAD;
            this.progress = 0;
            this.maxProgress = Math.max(20, Math.min(120, 20 + raw.length() / 120));
            setStatus("正在烧录 " + clean + " 到程序盘...");
            return true;
        } catch (Exception e) {
            setStatus("读取代码文件失败：" + e.getMessage());
            return false;
        }
    }

    public void serverTick() {
        if (level == null || level.isClientSide || activeTask == TASK_NONE) return;
        progress++;
        if (progress < maxProgress) return;

        int doneTask = activeTask;
        activeTask = TASK_NONE;
        progress = 0;
        if (doneTask == TASK_UPLOAD) {
            try {
                Path target = getLibraryDir().resolve(pendingFileName);
                Files.writeString(target, pendingPayload, StandardCharsets.UTF_8);
                setStatus("上传完成：" + pendingFileName);
            } catch (Exception e) {
                setStatus("上传写入失败：" + e.getMessage());
            }
        } else if (doneTask == TASK_DOWNLOAD) {
            ItemStack stack = inventory.getStackInSlot(0);
            if (stack.getItem() instanceof ProgramDiskItem) {
                try {
                    JsonObject obj = GSON.fromJson(pendingPayload, JsonObject.class);
                    if (obj != null && obj.has("snbt")) {
                        CompoundTag nbt = TagParser.parseTag(obj.get("snbt").getAsString());
                        ItemStack written = stack.copy();
                        written.setCount(1);
                        ProgramDiskItem.setGraphData(written, nbt);
                        String title = obj.has("name") ? obj.get("name").getAsString() : pendingFileName;
                        written.setHoverName(Component.literal("程序盘 [" + title + "]"));
                        // 像机械动力蓝图桌一样：右侧输出槽为空时自动将成品盘输出到右槽
                        if (inventory.getStackInSlot(1).isEmpty()) {
                            stack.shrink(1);
                            inventory.setStackInSlot(0, stack);
                            inventory.setStackInSlot(1, written);
                        } else {
                            inventory.setStackInSlot(0, written);
                        }
                        setStatus("烧录完成：" + pendingFileName);
                    } else {
                        setStatus("不支持的 JSON 格式（缺少 snbt 字段）");
                    }
                } catch (Exception e) {
                    setStatus("解析代码文件失败：" + e.getMessage());
                }
            } else {
                setStatus("程序盘已移除，下载取消");
            }
        }
        pendingPayload = "";
        setChanged();
    }

    private void cancelTask(String reason) {
        activeTask = TASK_NONE;
        progress = 0;
        pendingPayload = "";
        setStatus(reason);
    }

    private void setStatus(String msg) {
        this.statusMessage = msg == null ? "" : msg;
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private static String sanitizeFileName(String raw) {
        if (raw == null) return "";
        return raw.trim().replaceAll("[^a-zA-Z0-9_\\-.\\u4e00-\\u9fa5]", "");
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.create_electronic_revolution.code_library_table");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int cid, Inventory inv, Player player) {
        return new CodeLibraryTableMenu(cid, inv, this, dataAccess);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put("Inv", inventory.serializeNBT());
        tag.putString("Status", statusMessage);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("Inv")) {
            CompoundTag invTag = tag.getCompound("Inv");
            inventory.deserializeNBT(invTag);
            // 兼容旧存档单槽位 NBT，确保始终保持 2 槽位
            if (inventory.getSlots() < 2) {
                ItemStack s0 = inventory.getSlots() > 0 ? inventory.getStackInSlot(0).copy() : ItemStack.EMPTY;
                inventory.setSize(2);
                inventory.setStackInSlot(0, s0);
            }
        }
        statusMessage = tag.getString("Status");
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = super.getUpdateTag();
        saveAdditional(tag);
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
