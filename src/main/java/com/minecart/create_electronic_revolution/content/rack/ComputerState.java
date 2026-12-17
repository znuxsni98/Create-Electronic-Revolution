package com.minecart.create_electronic_revolution.content.rack;

/**
 * 计算机运行状态枚举。
 */
public enum ComputerState {
    OFFLINE(0, "gui.create_electronic_revolution.state.offline", false, 0xAAAAAA),
    BOOTING(1, "gui.create_electronic_revolution.state.booting", true, 0xFFCC44),
    RUNNING(2, "gui.create_electronic_revolution.state.running", true, 0x55FF77),
    FAULT_NO_POWER(3, "gui.create_electronic_revolution.state.fault_no_power", false, 0xFF5555),
    FAULT_NO_CPU(4, "gui.create_electronic_revolution.state.fault_no_cpu", false, 0xFF7744);

    private final int id;
    private final String translationKey;
    private final boolean active;
    private final int color;

    ComputerState(int id, String translationKey, boolean active, int color) {
        this.id = id;
        this.translationKey = translationKey;
        this.active = active;
        this.color = color;
    }

    public int getId() {
        return id;
    }

    public String getTranslationKey() {
        return translationKey;
    }

    public boolean isActive() {
        return active;
    }

    public int getColor() {
        return color;
    }

    public static ComputerState byId(int id) {
        for (ComputerState value : values()) {
            if (value.id == id) {
                return value;
            }
        }
        return OFFLINE;
    }
}
