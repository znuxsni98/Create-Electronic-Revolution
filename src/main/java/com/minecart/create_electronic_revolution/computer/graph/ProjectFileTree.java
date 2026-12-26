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

    public static class ClipboardEntry {
        public final String name;
        public final boolean folder;
        public final CompoundTag graphNbt;
        public final List<ClipboardEntry> children;

        public ClipboardEntry(String name, boolean folder, CompoundTag graphNbt, List<ClipboardEntry> children) {
            this.name = name;
            this.folder = folder;
            this.graphNbt = graphNbt == null ? new CompoundTag() : graphNbt.copy();
            this.children = children == null ? new ArrayList<>() : children;
        }

        public ClipboardEntry deepCopy() {
            List<ClipboardEntry> childCopies = new ArrayList<>(children.size());
            for (ClipboardEntry c : children) {
                childCopies.add(c.deepCopy());
            }
            return new ClipboardEntry(name, folder, graphNbt, childCopies);
        }
    }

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
        Entry dir = new Entry(allocateEntryId("dir_"), p, name, true);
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
        Entry file = new Entry(allocateEntryId("file_"), p, name, false);
        entries.add(file);
        if (!p.isEmpty()) {
            Entry parent = findById(p);
            if (parent != null) parent.expanded = true;
        }
        return file;
    }

    private String allocateEntryId(String prefix) {
        String id;
        do {
            id = prefix + (nextEntrySeq++);
        } while (findById(id) != null);
        return id;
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
     * 复制指定文件或整个目录子树为独立剪贴板快照（自动同步当前活动画布）。
     */
    @Nullable
    public ClipboardEntry copyEntry(@Nullable NodeGraph activeGraph, String sourceId) {
        ensureInitialized();
        if (sourceId == null || sourceId.isEmpty()) return null;
        if (activeGraph != null) {
            snapshotActiveFrom(activeGraph);
        }
        Entry src = findById(sourceId);
        if (src == null) return null;
        return buildClipboardTree(src, new HashSet<>());
    }

    private ClipboardEntry buildClipboardTree(Entry entry, Set<String> visited) {
        visited.add(entry.id);
        List<ClipboardEntry> childSnapshots = new ArrayList<>();
        if (entry.folder) {
            List<Entry> children = new ArrayList<>();
            for (Entry e : entries) {
                if (entry.id.equals(e.parentId) && !visited.contains(e.id)) {
                    children.add(e);
                }
            }
            children.sort(Comparator.comparing((Entry e) -> !e.folder).thenComparing(e -> e.name.toLowerCase()));
            for (Entry child : children) {
                childSnapshots.add(buildClipboardTree(child, visited));
            }
        }
        return new ClipboardEntry(entry.name, entry.folder, entry.folder ? new CompoundTag() : entry.graphNbt, childSnapshots);
    }

    /**
     * 将剪贴板中的文件或目录子树粘贴到目标目录下，重名时自动追加序号后缀。
     */
    @Nullable
    public Entry pasteEntry(@Nullable String targetParentId, @Nullable ClipboardEntry clipboard) {
        ensureInitialized();
        if (clipboard == null) return null;
        String p = (targetParentId == null || findById(targetParentId) == null || !findById(targetParentId).folder)
                ? ROOT_ID : targetParentId;
        Entry created = pasteRecursive(p, clipboard.deepCopy());
        if (!p.isEmpty()) {
            Entry parent = findById(p);
            if (parent != null) parent.expanded = true;
        }
        return created;
    }

    private Entry pasteRecursive(String parentId, ClipboardEntry clip) {
        String desiredName = (clip.name == null || clip.name.isBlank())
                ? (clip.folder ? "folder" : "circuit.cer")
                : clip.name.trim();
        if (!clip.folder && !desiredName.endsWith(".cer")) {
            desiredName = desiredName + ".cer";
        }
        String uniqueName = ensureUniqueName(parentId, desiredName, clip.folder);
        Entry created = new Entry(
                allocateEntryId(clip.folder ? "dir_" : "file_"),
                parentId,
                uniqueName,
                clip.folder
        );
        if (clip.folder) {
            created.expanded = true;
            entries.add(created);
            for (ClipboardEntry child : clip.children) {
                pasteRecursive(created.id, child);
            }
        } else {
            created.graphNbt = clip.graphNbt == null ? new CompoundTag() : clip.graphNbt.copy();
            entries.add(created);
        }
        return created;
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
        // 智能识别任意位置编号（支持 "子网1_有单向阀.cer" -> "子网4_有单向阀.cer" 以及 "net_1.cer" -> "net_2.cer"）
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(.*?)(\\d+)(.*)$").matcher(stem);
        String prefixPart;
        String suffixPart;
        int oldNum;
        if (m.matches()) {
            prefixPart = m.group(1);
            oldNum = Integer.parseInt(m.group(2));
            suffixPart = m.group(3);
        } else {
            prefixPart = stem + "_";
            oldNum = 1;
            suffixPart = "";
        }
        int nextNum = oldNum + 1;
        while (nextNum < 99) {
            String cand = prefixPart + nextNum + suffixPart + ".cer";
            boolean exists = findFileByName(cand) != null;
            if (!exists && prefixPart.equals("子网")) {
                // 避免与同编号其他子网冲突（如 子网3_无单向阀 存在时跳过 3）
                for (Entry e : entries) {
                    if (!e.folder && e.name.startsWith("子网" + nextNum + "_")) {
                        exists = true;
                        break;
                    }
                }
            }
            if (!exists) break;
            nextNum++;
        }
        String newName = prefixPart + nextNum + suffixPart + ".cer";
        Entry cloned = createFile(src.parentId, newName);
        if (src.graphNbt != null && !src.graphNbt.isEmpty()) {
            NodeGraph copyGraph = NodeGraph.fromNbt(src.graphNbt);
            String compactBase = prefixPart.replace("_", "");
            String oNum = Integer.toString(oldNum);
            String nNum = Integer.toString(nextNum);
            java.util.function.Function<String, String> remap = s -> {
                if (s == null || s.isEmpty()) return s;
                String r = s.replace("net" + oNum + ".", "net" + nNum + ".")
                            .replace("net" + oNum + "_", "net" + nNum + "_")
                            .replace("子网" + oNum, "子网" + nNum);
                if (!compactBase.isEmpty() && !compactBase.equals("子网") && !compactBase.equals("net")) {
                    r = r.replace(compactBase + oNum + ".", compactBase + nNum + ".")
                         .replace(compactBase + oNum + "_", compactBase + nNum + "_");
                }
                return r;
            };
            for (GraphNode n : copyGraph.getNodes()) {
                if (n.textParam != null && !n.textParam.isEmpty()) n.textParam = remap.apply(n.textParam);
                if (n.itemParamA != null && !n.itemParamA.isEmpty()) n.itemParamA = remap.apply(n.itemParamA);
            }
            for (NodeGraph.LabelBox lb : copyGraph.getLabelBoxes()) {
                if (lb.title != null) lb.title = remap.apply(lb.title);
            }
            for (NodeGraph.StickyNote sn : copyGraph.getStickyNotes()) {
                if (sn.text != null) sn.text = remap.apply(sn.text);
            }
            // 同步更新子网默认顺序变量，避免新克隆子网与原模板同序
            java.util.Map<String, Double> remappedVars = new java.util.LinkedHashMap<>();
            for (java.util.Map.Entry<String, Double> ve : copyGraph.getDeclaredVariables().entrySet()) {
                String newKey = remap.apply(ve.getKey());
                double newVal = newKey.endsWith("默认顺序") ? (double) nextNum : ve.getValue();
                remappedVars.put(newKey, newVal);
            }
            copyGraph.getDeclaredVariables().clear();
            copyGraph.getDeclaredVariables().putAll(remappedVars);
            cloned.graphNbt = copyGraph.toWorkingCanvasNbt();
        }
        return cloned;
    }
}
