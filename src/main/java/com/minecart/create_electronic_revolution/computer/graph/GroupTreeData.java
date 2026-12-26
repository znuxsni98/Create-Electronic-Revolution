package com.minecart.create_electronic_revolution.computer.graph;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 通用 5 层嵌套树形分类分组数据模型（参考 FIB-mod 炮塔黑白名单 {@code TurretRuleTree}）：
 * <ul>
 *   <li>支持「根 → 1级组 → … → 5级组 → 条目」递归分组结构（最大深度 {@link #MAX_DEPTH} = 5）；</li>
 *   <li>支持新建分组、组内建子组、重命名、折叠/展开、解散分组（保留子项上移）与条目分组迁移；</li>
 *   <li>复用于变量管理、封装模块库与无线网络设备列表。</li>
 * </ul>
 */
public class GroupTreeData {

    public static final int MAX_DEPTH = 5;

    public static final class GroupNode {
        public final UUID id;
        public String name;
        public boolean collapsed;
        public final List<GroupNode> children = new ArrayList<>();
        public final List<String> itemKeys = new ArrayList<>();

        public GroupNode(UUID id, String name, boolean collapsed) {
            this.id = id;
            this.name = (name == null || name.isBlank()) ? "新建分组" : name.trim();
            this.collapsed = collapsed;
        }

        public static GroupNode create(String name) {
            return new GroupNode(UUID.randomUUID(), name, false);
        }

        public int countTotalItems(Set<String> validKeys) {
            int count = 0;
            for (String k : itemKeys) {
                if (validKeys.contains(k)) {
                    count++;
                }
            }
            for (GroupNode child : children) {
                count += child.countTotalItems(validKeys);
            }
            return count;
        }

        public CompoundTag toNbt() {
            CompoundTag tag = new CompoundTag();
            tag.putUUID("Id", id);
            tag.putString("Name", name);
            tag.putBoolean("Collapsed", collapsed);

            ListTag itemList = new ListTag();
            for (String key : itemKeys) {
                itemList.add(StringTag.valueOf(key));
            }
            tag.put("Items", itemList);

            ListTag childList = new ListTag();
            for (GroupNode child : children) {
                childList.add(child.toNbt());
            }
            tag.put("Children", childList);
            return tag;
        }

        public static GroupNode fromNbt(CompoundTag tag) {
            UUID id = tag.hasUUID("Id") ? tag.getUUID("Id") : UUID.randomUUID();
            GroupNode node = new GroupNode(id, tag.getString("Name"), tag.getBoolean("Collapsed"));
            ListTag itemList = tag.getList("Items", Tag.TAG_STRING);
            for (int i = 0; i < itemList.size(); i++) {
                String k = itemList.getString(i);
                if (!k.isEmpty() && !node.itemKeys.contains(k)) {
                    node.itemKeys.add(k);
                }
            }
            ListTag childList = tag.getList("Children", Tag.TAG_COMPOUND);
            for (int i = 0; i < childList.size(); i++) {
                node.children.add(fromNbt(childList.getCompound(i)));
            }
            return node;
        }

        public GroupNode copy() {
            GroupNode c = new GroupNode(id, name, collapsed);
            c.itemKeys.addAll(itemKeys);
            for (GroupNode child : children) {
                c.children.add(child.copy());
            }
            return c;
        }
    }

    public record FlatRow(boolean isGroup, int depth, @Nullable GroupNode group, @Nullable String itemKey, int groupItemCount) {}

    private final List<GroupNode> rootGroups = new ArrayList<>();
    /** 玩家手动归组/移出过的条目键：玩家分组优先级始终大于自动分组 */
    private final Set<String> manualKeys = new LinkedHashSet<>();
    /** 由中继器/控制台自动创建的分组名称集合 */
    private final Set<String> autoGroupNames = new LinkedHashSet<>();

    public List<GroupNode> getRootGroups() {
        return rootGroups;
    }

    public boolean isEmpty() {
        return rootGroups.isEmpty();
    }

    @Nullable
    public GroupNode findGroup(UUID id) {
        if (id == null) return null;
        return findGroupRec(rootGroups, id);
    }

    @Nullable
    private GroupNode findGroupRec(List<GroupNode> list, UUID id) {
        for (GroupNode g : list) {
            if (g.id.equals(id)) return g;
            GroupNode found = findGroupRec(g.children, id);
            if (found != null) return found;
        }
        return null;
    }

    public int getGroupDepth(UUID id) {
        return findDepthRec(rootGroups, id, 1);
    }

    private int findDepthRec(List<GroupNode> list, UUID id, int depth) {
        for (GroupNode g : list) {
            if (g.id.equals(id)) return depth;
            int d = findDepthRec(g.children, id, depth + 1);
            if (d > 0) return d;
        }
        return -1;
    }

    @Nullable
    public GroupNode createGroup(@Nullable UUID parentId, String name) {
        String clean = (name == null || name.isBlank()) ? ("分组 " + (collectAllGroups().size() + 1)) : name.trim();
        if (parentId == null) {
            GroupNode g = GroupNode.create(clean);
            rootGroups.add(g);
            return g;
        }
        int parentDepth = getGroupDepth(parentId);
        if (parentDepth <= 0 || parentDepth >= MAX_DEPTH) {
            return null;
        }
        GroupNode parent = findGroup(parentId);
        if (parent == null) return null;
        parent.collapsed = false;
        GroupNode g = GroupNode.create(clean);
        parent.children.add(g);
        return g;
    }

    public boolean renameGroup(UUID groupId, String newName) {
        GroupNode g = findGroup(groupId);
        if (g == null || newName == null || newName.isBlank()) return false;
        String oldName = g.name;
        g.name = newName.trim();
        autoGroupNames.remove(oldName);
        return true;
    }

    public void toggleCollapse(UUID groupId) {
        GroupNode g = findGroup(groupId);
        if (g != null) {
            g.collapsed = !g.collapsed;
        }
    }

    public void setAllCollapsed(boolean collapsed) {
        setAllCollapsedRec(rootGroups, collapsed);
    }

    private void setAllCollapsedRec(List<GroupNode> list, boolean collapsed) {
        for (GroupNode g : list) {
            g.collapsed = collapsed;
            setAllCollapsedRec(g.children, collapsed);
        }
    }

    /** 解散分组：子分组与条目上移至父级（或在根节点释放为未分组）。 */
    public boolean ungroup(UUID groupId) {
        return ungroupRec(rootGroups, null, groupId);
    }

    private boolean ungroupRec(List<GroupNode> siblings, @Nullable GroupNode parent, UUID targetId) {
        for (int i = 0; i < siblings.size(); i++) {
            GroupNode g = siblings.get(i);
            if (g.id.equals(targetId)) {
                siblings.remove(i);
                siblings.addAll(i, g.children);
                if (parent != null) {
                    for (String k : g.itemKeys) {
                        if (!parent.itemKeys.contains(k)) {
                            parent.itemKeys.add(k);
                        }
                    }
                }
                return true;
            }
            if (ungroupRec(g.children, g, targetId)) {
                return true;
            }
        }
        return false;
    }

    /** 删除分组（条目回到未分组，避免数据丢失）。 */
    public boolean deleteGroup(UUID groupId) {
        return deleteRec(rootGroups, groupId);
    }

    private boolean deleteRec(List<GroupNode> list, UUID targetId) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id.equals(targetId)) {
                list.remove(i);
                return true;
            }
            if (deleteRec(list.get(i).children, targetId)) {
                return true;
            }
        }
        return false;
    }

    public void removeItemEverywhere(String itemKey) {
        removeItemRec(rootGroups, itemKey);
    }

    private void removeItemRec(List<GroupNode> list, String itemKey) {
        for (GroupNode g : list) {
            g.itemKeys.remove(itemKey);
            removeItemRec(g.children, itemKey);
        }
    }

    public void assignItem(String itemKey, @Nullable UUID targetGroupId) {
        if (itemKey == null || itemKey.isEmpty()) return;
        manualKeys.add(itemKey);
        removeItemEverywhere(itemKey);
        if (targetGroupId != null) {
            GroupNode g = findGroup(targetGroupId);
            if (g != null) {
                g.itemKeys.add(itemKey);
                g.collapsed = false;
            }
        }
    }

    /**
     * 按中继器/控制台推荐的自动分组名同步条目：
     * 玩家手动分组（manualKeys 或已位于非自动组中）优先级严格大于自动分组，绝不被覆盖。
     */
    public boolean syncAutoGroups(java.util.Map<String, String> itemToAutoGroup) {
        if (itemToAutoGroup == null || itemToAutoGroup.isEmpty()) return false;
        boolean changed = false;
        for (java.util.Map.Entry<String, String> e : itemToAutoGroup.entrySet()) {
            String key = e.getKey();
            String desiredGroup = e.getValue() == null ? "" : e.getValue().trim();
            if (key == null || key.isEmpty() || manualKeys.contains(key)) {
                continue;
            }
            UUID curGroupId = findGroupOfItem(key);
            GroupNode curGroup = curGroupId != null ? findGroup(curGroupId) : null;
            if (curGroup != null && !autoGroupNames.contains(curGroup.name)) {
                // 已在玩家手动分组中，不覆盖
                continue;
            }
            if (desiredGroup.isEmpty()) {
                if (curGroup != null && autoGroupNames.contains(curGroup.name)) {
                    curGroup.itemKeys.remove(key);
                    changed = true;
                }
                continue;
            }
            if (curGroup != null && desiredGroup.equals(curGroup.name)) {
                continue;
            }
            if (curGroup != null) {
                curGroup.itemKeys.remove(key);
            }
            GroupNode target = findGroupByConsolePrefix(rootGroups, key);
            if (target == null) {
                target = findGroupByName(rootGroups, desiredGroup);
            }
            if (target == null && desiredGroup.startsWith("控制台:")) {
                String stripped = desiredGroup.substring(4).trim();
                if (!stripped.isEmpty()) {
                    target = findGroupByName(rootGroups, stripped);
                }
            }
            if (target == null) {
                target = GroupNode.create(desiredGroup);
                rootGroups.add(target);
                autoGroupNames.add(desiredGroup);
            }
            if (!target.itemKeys.contains(key)) {
                target.itemKeys.add(key);
            }
            changed = true;
        }
        // 清理已空且属于自动创建的分组
        if (rootGroups.removeIf(g -> autoGroupNames.contains(g.name) && g.itemKeys.isEmpty() && g.children.isEmpty())) {
            changed = true;
        }
        return changed;
    }

    @Nullable
    private GroupNode findGroupByConsolePrefix(List<GroupNode> list, String itemKey) {
        if (itemKey == null || !itemKey.startsWith("console:")) return null;
        int lastColon = itemKey.lastIndexOf(':');
        if (lastColon <= "console:".length()) return null;
        String prefix = itemKey.substring(0, lastColon + 1);
        return findGroupContainingPrefix(list, prefix);
    }

    @Nullable
    private GroupNode findGroupContainingPrefix(List<GroupNode> list, String prefix) {
        for (GroupNode g : list) {
            for (String k : g.itemKeys) {
                if (k != null && k.startsWith(prefix)) {
                    return g;
                }
            }
            GroupNode sub = findGroupContainingPrefix(g.children, prefix);
            if (sub != null) return sub;
        }
        return null;
    }

    @Nullable
    private GroupNode findGroupByName(List<GroupNode> list, String name) {
        for (GroupNode g : list) {
            if (name.equals(g.name)) return g;
            GroupNode sub = findGroupByName(g.children, name);
            if (sub != null) return sub;
        }
        return null;
    }

    @Nullable
    public UUID findGroupOfItem(String itemKey) {
        return findItemGroupRec(rootGroups, itemKey);
    }

    @Nullable
    private UUID findItemGroupRec(List<GroupNode> list, String itemKey) {
        for (GroupNode g : list) {
            if (g.itemKeys.contains(itemKey)) return g.id;
            UUID sub = findItemGroupRec(g.children, itemKey);
            if (sub != null) return sub;
        }
        return null;
    }

    public List<GroupNode> collectAllGroups() {
        List<GroupNode> out = new ArrayList<>();
        collectGroupsRec(rootGroups, out);
        return out;
    }

    private void collectGroupsRec(List<GroupNode> list, List<GroupNode> out) {
        for (GroupNode g : list) {
            out.add(g);
            collectGroupsRec(g.children, out);
        }
    }

    /** 将条目循环迁移到下一个分组（末尾后回到未分组）。 */
    @Nullable
    public String cycleItemGroup(String itemKey) {
        List<GroupNode> all = collectAllGroups();
        if (all.isEmpty()) {
            return null;
        }
        UUID cur = findGroupOfItem(itemKey);
        if (cur == null) {
            assignItem(itemKey, all.get(0).id);
            return all.get(0).name;
        }
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).id.equals(cur)) {
                if (i + 1 < all.size()) {
                    assignItem(itemKey, all.get(i + 1).id);
                    return all.get(i + 1).name;
                } else {
                    assignItem(itemKey, null);
                    return "未分组";
                }
            }
        }
        assignItem(itemKey, all.get(0).id);
        return all.get(0).name;
    }

    /** 展开为按树形顺序排列的渲染行（先渲染各分组及其内部条目，再渲染未分组条目）。 */
    public List<FlatRow> flatten(Collection<String> allValidKeys) {
        Set<String> validSet = new LinkedHashSet<>(allValidKeys);
        Set<String> placed = new LinkedHashSet<>();
        List<FlatRow> rows = new ArrayList<>();
        flattenRec(rootGroups, 0, validSet, placed, rows);
        for (String key : validSet) {
            if (!placed.contains(key)) {
                rows.add(new FlatRow(false, 0, null, key, 0));
            }
        }
        return rows;
    }

    private void flattenRec(List<GroupNode> list, int depth, Set<String> validSet, Set<String> placed, List<FlatRow> rows) {
        for (GroupNode g : list) {
            int count = g.countTotalItems(validSet);
            rows.add(new FlatRow(true, depth, g, null, count));
            // 无论折叠与否，标记该组（含子组）已归属的条目，避免折叠后条目跑到“未分组”里重复显示
            markPlacedRec(g, validSet, placed);
            if (!g.collapsed) {
                flattenRec(g.children, depth + 1, validSet, placed, rows);
                for (String k : g.itemKeys) {
                    if (validSet.contains(k)) {
                        rows.add(new FlatRow(false, depth + 1, g, k, 0));
                    }
                }
            }
        }
    }

    private void markPlacedRec(GroupNode g, Set<String> validSet, Set<String> placed) {
        for (String k : g.itemKeys) {
            if (validSet.contains(k)) {
                placed.add(k);
            }
        }
        for (GroupNode child : g.children) {
            markPlacedRec(child, validSet, placed);
        }
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        for (GroupNode g : rootGroups) {
            list.add(g.toNbt());
        }
        tag.put("Groups", list);
        if (!manualKeys.isEmpty()) {
            ListTag mk = new ListTag();
            for (String k : manualKeys) mk.add(StringTag.valueOf(k));
            tag.put("ManualKeys", mk);
        }
        if (!autoGroupNames.isEmpty()) {
            ListTag ag = new ListTag();
            for (String n : autoGroupNames) ag.add(StringTag.valueOf(n));
            tag.put("AutoGroupNames", ag);
        }
        return tag;
    }

    public static GroupTreeData fromNbt(CompoundTag tag) {
        GroupTreeData data = new GroupTreeData();
        if (tag == null) return data;
        ListTag list = tag.getList("Groups", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            data.rootGroups.add(GroupNode.fromNbt(list.getCompound(i)));
        }
        ListTag mk = tag.getList("ManualKeys", Tag.TAG_STRING);
        for (int i = 0; i < mk.size(); i++) {
            String k = mk.getString(i);
            if (!k.isEmpty()) data.manualKeys.add(k);
        }
        ListTag ag = tag.getList("AutoGroupNames", Tag.TAG_STRING);
        for (int i = 0; i < ag.size(); i++) {
            String n = ag.getString(i);
            if (!n.isEmpty()) data.autoGroupNames.add(n);
        }
        return data;
    }

    public GroupTreeData copy() {
        GroupTreeData c = new GroupTreeData();
        for (GroupNode g : rootGroups) {
            c.rootGroups.add(g.copy());
        }
        c.manualKeys.addAll(manualKeys);
        c.autoGroupNames.addAll(autoGroupNames);
        return c;
    }
}
