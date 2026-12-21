package com.impostor;

import net.kyori.adventure.text.format.NamedTextColor;

public enum Role {
    INNOCENT("Innocent", NamedTextColor.GREEN),
    IMPOSTOR("Impostor", NamedTextColor.RED),
    DETECTIVE("Detective", NamedTextColor.AQUA),
    MEDIC("Medic", NamedTextColor.LIGHT_PURPLE),
    HERO("Hero", NamedTextColor.GOLD);

    public final String display;
    public final NamedTextColor color;

    Role(String display, NamedTextColor color) {
        this.display = display;
        this.color = color;
    }

    public static Role parse(String s) {
        for (Role r : values()) {
            if (r.name().equalsIgnoreCase(s)) return r;
        }
        return null;
    }
}
