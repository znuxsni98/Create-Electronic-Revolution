package com.minecart.create_electronic_revolution.computer.graph;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 计算机内部项目结构树（类似 IDEA 项目目录）：支持文件夹与多电路文件（.cer），
 * 每个文件独立存储一份节点图快照，支持新建、重命名、删除、折叠与一键切换当前编辑电路。
 */
public class ProjectFileTree {

    public static final String ROOT_ID = "";

    public static class Entry {
        public String id;
        public String parentId;
        public String name;
        public boolean folder;
        public boolean expanded = true;
        public CompoundTag graphNbt = new CompoundTag();

        public Entry(String id, String parentId, String name, boolean folder) {
            this.id = id;
            this.parentId = parentId == null ? ROOT_ID : parentId;
            this.name = name;
            this.folder = folder;
        }

        public Entry copy() {
            Entry e = new Entry(id, parentId, name, folder);
            e.expanded = expanded;
            e.graphNbt = graphNbt == null ? new CompoundTag() : graphNbt.copy();
            return e;
        }
    }

    public record VisibleRow(Entry entry, int depth) {}

    private final List<Entry> entries = new ArrayList<>();
    private String activeFileId = "file_main";
    private int nextEntrySeq = 1;

    public ProjectFileTree() {
        ensureInitialized();
    }

    public void ensureInitialized() {
        if (entries.isEmpty()) {
            Entry src = new Entry("dir_src", ROOT_ID, "src", true);
            src.expanded = true;
            Entry main = new Entry("file_main", "dir_src", "main.cer", false);
            entries.add(src);
            entries.add(main);
            activeFileId = main.id;
            nextEntrySeq = 2;
        }
        if (findById(activeFileId) == null || findById(activeFileId).folder) {
            for (Entry e : entries) {
                if (!e.folder) {
                    activeFileId = e.id;
                    break;
                }
            }
        }
    }

    public List<Entry> getEntries() {
        return entries;
    }

    public String getActiveFileId() {
        ensureInitialized();
        return activeFileId;
    }

    public String getActiveFileName() {
        Entry e = findById(getActiveFileId());
        return e != null ? e.name : "main.cer";
    }

    @Nullable
    public Entry findFileByName(String rawName) {
        if (rawName == null || rawName.isBlank()) return null;
        String clean = rawName.trim();
        String withExt = clean.endsWith(".cer") ? clean : (clean + ".cer");
        for (Entry e : entries) {
            if (!e.folder && (e.name.equalsIgnoreCase(clean) || e.name.equalsIgnoreCase(withExt) || e.id.equals(clean))) {
                return e;
            }
        }
        return null;
    }

    @Nullable
    public Entry findById(String id) {
        if (id == null || id.isEmpty()) return null;
        for (Entry e : entries) {
            if (id.equals(e.id)) return e;
        }
        return null;
    }

    public Entry createFolder(String parentId, String rawName) {
        String p = (parentId == null || findById(parentId) == null || !findById(parentId).folder) ? ROOT_ID : parentId;
        String base = (rawName == null || rawName.isBlank()) ? ("folder_" + nextEntrySeq) : rawName.trim();
        String name = ensureUniqueName(p, base, true);
        Entry dir = new Entry("dir_" + (nextEntrySeq++), p, name, true);
        dir.expanded = true;
        entries.add(dir);
        if (!p.isEmpty()) {
            Entry parent = findById(p);
            if (parent != null) parent.expanded = true;
        }
        return dir;
    }

    public Entry createFile(String parentId, String rawName) {
        String p = (parentId == null || findById(parentId) == null || !findById(parentId).folder) ? ROOT_ID : parentId;
        String base = (rawName == null || rawName.isBlank()) ? ("circuit_" + nextEntrySeq + ".cer") : rawName.trim();
        if (!base.endsWith(".cer")) {
            base = base + ".cer";
        }
        String name = ensureUniqueName(p, base, false);
        Entry file = new Entry("file_" + (nextEntrySeq++), p, name, false);
        entries.add(file);
        if (!p.isEmpty()) {
            Entry parent = findById(p);
            if (parent != null) parent.expanded = true;
        }
        return file;
    }

    private String ensureUniqueName(String parentId, String desired, boolean folder) {
        Set<String> siblings = new HashSet<>();
        for (Entry e : entries) {
            if (parentId.equals(e.parentId)) {
                siblings.add(e.name);
            }
        }
        if (!siblings.contains(desired)) return desired;
        String stem = (!folder && desired.endsWith(".cer")) ? desired.substring(0, desired.length() - 4) : desired;
        String ext = (!folder && desired.endsWith(".cer")) ? ".cer" : "";
        for (int i = 2; i < 1000; i++) {
            String candidate = stem + "_" + i + ext;
            if (!siblings.contains(candidate)) return candidate;
        }
        return desired + "_" + nextEntrySeq;
    }

    public boolean renameEntry(String id, String newName) {
        Entry e = findById(id);
        if (e == null || newName == null || newName.isBlank()) return false;
        String clean = newName.trim();
        if (!e.folder && !clean.endsWith(".cer")) {
            clean = clean + ".cer";
        }
        e.name = clean;
        return true;
    }

    public void toggleExpand(String id) {
        Entry e = findById(id);
        if (e != null && e.folder) {
            e.expanded = !e.expanded;
        }
    }

    public boolean deleteEntry(String id, NodeGraph hostGraph) {
        Entry target = findById(id);
        if (target == null) return false;

        Set<String> toRemove = new HashSet<>();
        collectSubtreeIds(id, toRemove);

        int remainingFiles = 0;
        for (Entry e : entries) {
            if (!e.folder && !toRemove.contains(e.id)) {
                remainingFiles++;
            }
        }
        if (remainingFiles == 0) {
            return false; // 至少保留一个电路文件
        }

        boolean removingActive = toRemove.contains(activeFileId);
        entries.removeIf(e -> toRemove.contains(e.id));
        if (removingActive) {
            for (Entry e : entries) {
                if (!e.folder) {
                    activeFileId = e.id;
                    if (hostGraph != null) {
                        hostGraph.loadWorkingCanvasFromNbt(e.graphNbt);
                    }
                    break;
                }
            }
        }
        return true;
    }

    private void collectSubtreeIds(String id, Set<String> out) {
        if (!out.add(id)) return;
        for (Entry e : entries) {
            if (id.equals(e.parentId)) {
                collectSubtreeIds(e.id, out);
            }
        }
    }

    public void snapshotActiveFrom(NodeGraph hostGraph) {
        ensureInitialized();
        Entry active = findById(activeFileId);
        if (active != null && !active.folder && hostGraph != null) {
            active.graphNbt = hostGraph.toWorkingCanvasNbt();
        }
    }

    public boolean switchActiveFile(NodeGraph hostGraph, String targetFileId) {
        ensureInitialized();
        Entry target = findById(targetFileId);
        if (target == null || target.folder) return false;
        if (targetFileId.equals(activeFileId)) return false;

        snapshotActiveFrom(hostGraph);
        activeFileId = targetFileId;
        if (hostGraph != null) {
            hostGraph.loadWorkingCanvasFromNbt(target.graphNbt);
        }
        return true;
    }

    public List<VisibleRow> getVisibleRows() {
        ensureInitialized();
        List<VisibleRow> result = new ArrayList<>();
        appendChildren(ROOT_ID, 0, result);
        return result;
    }

    private void appendChildren(String parentId, int depth, List<VisibleRow> out) {
        List<Entry> children = new ArrayList<>();
        for (Entry e : entries) {
            if (parentId.equals(e.parentId)) {
                children.add(e);
            }
        }
        children.sort(Comparator.comparing((Entry e) -> !e.folder).thenComparing(e -> e.name.toLowerCase()));
        for (Entry child : children) {
            out.add(new VisibleRow(child, depth));
            if (child.folder && child.expanded) {
                appendChildren(child.id, depth + 1, out);
            }
        }
    }

    public CompoundTag toNbt() {
        ensureInitialized();
        CompoundTag tag = new CompoundTag();
        tag.putString("ActiveFile", activeFileId);
        tag.putInt("NextSeq", nextEntrySeq);
        ListTag list = new ListTag();
        for (Entry e : entries) {
            CompoundTag et = new CompoundTag();
            et.putString("Id", e.id);
            et.putString("Parent", e.parentId);
            et.putString("Name", e.name);
            et.putBoolean("Folder", e.folder);
            et.putBoolean("Expanded", e.expanded);
            if (!e.folder && e.graphNbt != null && !e.graphNbt.isEmpty()) {
                et.put("Graph", e.graphNbt.copy());
            }
            list.add(et);
        }
        tag.put("Entries", list);
        return tag;
    }

    public static ProjectFileTree fromNbt(CompoundTag tag) {
        ProjectFileTree tree = new ProjectFileTree();
        if (tag == null || tag.isEmpty()) {
            return tree;
        }
        tree.entries.clear();
        tree.activeFileId = tag.getString("ActiveFile");
        tree.nextEntrySeq = Math.max(1, tag.getInt("NextSeq"));
        ListTag list = tag.getList("Entries", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag et = list.getCompound(i);
            String id = et.getString("Id");
            if (id.isEmpty()) continue;
            Entry e = new Entry(id, et.getString("Parent"), et.getString("Name"), et.getBoolean("Folder"));
            e.expanded = !et.contains("Expanded") || et.getBoolean("Expanded");
            if (et.contains("Graph", Tag.TAG_COMPOUND)) {
                e.graphNbt = et.getCompound("Graph").copy();
            }
            tree.entries.add(e);
        }
        tree.ensureInitialized();
        return tree;
    }

    public ProjectFileTree copy() {
        ProjectFileTree copy = new ProjectFileTree();
        copy.entries.clear();
        for (Entry e : entries) {
            copy.entries.add(e.copy());
        }
        copy.activeFileId = activeFileId;
        copy.nextEntrySeq = nextEntrySeq;
        copy.ensureInitialized();
        return copy;
    }

    /**
     * 快速克隆电路文件模板，并自动递增文件名序号与替换节点频道/总线前缀（例如 net_1.cer -> net_4.cer，net1. -> net4.）。
     */
    @Nullable
    public Entry cloneFileWithSmartPrefix(NodeGraph activeGraph, String sourceId) {
        if (activeGraph == null || sourceId == null) return null;
        Entry src = findById(sourceId);
        if (src == null || src.folder) return null;
        // 先将当前活动画布回写到对应条目，保证克隆的是最新内容
        Entry active = findById(activeFileId);
        if (active != null && !active.folder) {
            active.graphNbt = activeGraph.toWorkingCanvasNbt();
        }
        String srcName = src.name;
        String stem = srcName.endsWith(".cer") ? srcName.substring(0, srcName.length() - 4) : srcName;
        // 提取尾部数字（例如 net_1 -> base="net_", num=1）
        int digitStart = stem.length();
        while (digitStart > 0 && Character.isDigit(stem.charAt(digitStart - 1))) {
            digitStart--;
        }
        String baseStem = digitStart < stem.length() ? stem.substring(0, digitStart) : (stem + "_");
        int oldNum = digitStart < stem.length() ? Integer.parseInt(stem.substring(digitStart)) : 1;
        int nextNum = oldNum + 1;
        while (findFileByName(baseStem + nextNum + ".cer") != null && nextNum < 99) {
            nextNum++;
        }
        String newName = baseStem + nextNum + ".cer";
        Entry cloned = createFile(src.parentId, newName);
        if (src.graphNbt != null && !src.graphNbt.isEmpty()) {
            NodeGraph copyGraph = NodeGraph.fromNbt(src.graphNbt);
            String compactBase = baseStem.replace("_", "");
            String oldP1 = compactBase + oldNum + ".";
            String newP1 = compactBase + nextNum + ".";
            String oldP2 = baseStem + oldNum + ".";
            String newP2 = baseStem + nextNum + ".";
            String oldP3 = compactBase + oldNum + "_";
            String newP3 = compactBase + nextNum + "_";
            for (GraphNode n : copyGraph.getNodes()) {
                if (n.textParam != null && !n.textParam.isEmpty()) {
                    String tp = n.textParam;
                    if (!compactBase.isEmpty()) {
                        tp = tp.replace(oldP1, newP1).replace(oldP3, newP3);
                    }
                    tp = tp.replace(oldP2, newP2);
                    n.textParam = tp;
                }
            }
            cloned.graphNbt = copyGraph.toWorkingCanvasNbt();
        }
        return cloned;
    }
}
