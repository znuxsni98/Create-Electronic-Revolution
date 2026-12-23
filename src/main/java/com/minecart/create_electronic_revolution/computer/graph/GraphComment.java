package com.minecart.create_electronic_revolution.computer.graph;

import net.minecraft.nbt.CompoundTag;

/**
 * 节点图注释元素（用于画布与老旧硬盘预制代码）：
 * - isBox = true：可调宽高的半透明区域标签框（顶部标题 + 框选逻辑分区）；
 * - isBox = false：紧凑文字便签标签。
 */
public class GraphComment {
    public int id;
    public int x;
    public int y;
    public int w;
    public int h;
    public String title;
    public String body;
    public int color;
    public boolean isBox;

    public GraphComment(int id, int x, int y, int w, int h, String title, String body, int color, boolean isBox) {
        this.id = id;
        this.x = x;
        this.y = y;
        this.w = Math.max(80, w);
        this.h = Math.max(28, h);
        this.title = title == null ? "" : title;
        this.body = body == null ? "" : body;
        this.color = color == 0 ? 0xFF3E6B89 : color;
        this.isBox = isBox;
    }

    public GraphComment copy() {
        return new GraphComment(id, x, y, w, h, title, body, color, isBox);
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Id", id);
        tag.putInt("X", x);
        tag.putInt("Y", y);
        tag.putInt("W", w);
        tag.putInt("H", h);
        tag.putString("Title", title);
        tag.putString("Body", body);
        tag.putInt("Color", color);
        tag.putBoolean("IsBox", isBox);
        return tag;
    }

    public static GraphComment fromNbt(CompoundTag tag) {
        return new GraphComment(
                tag.getInt("Id"),
                tag.getInt("X"),
                tag.getInt("Y"),
                tag.getInt("W"),
                tag.getInt("H"),
                tag.getString("Title"),
                tag.getString("Body"),
                tag.getInt("Color"),
                !tag.contains("IsBox") || tag.getBoolean("IsBox")
        );
    }
}
