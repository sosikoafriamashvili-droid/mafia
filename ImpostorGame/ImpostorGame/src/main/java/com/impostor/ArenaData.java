package com.impostor;

import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Saved map setup: meeting seats, lobby and world border. Stored in arena.yml. */
public class ArenaData {
    private final ImpostorPlugin plugin;
    private final File file;

    public Location lobby;
    public final List<Location> seats = new ArrayList<>();
    public Location borderCenter;
    public double borderSize = 0;

    public ArenaData(ImpostorPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "arena.yml");
    }

    public void load() {
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        lobby = yml.getLocation("lobby");
        seats.clear();
        List<?> list = yml.getList("seats");
        if (list != null) {
            for (Object o : list) {
                if (o instanceof Location l) seats.add(l);
            }
        }
        borderCenter = yml.getLocation("border.center");
        borderSize = yml.getDouble("border.size", 0);
    }

    public void save() {
        YamlConfiguration yml = new YamlConfiguration();
        yml.set("lobby", lobby);
        yml.set("seats", new ArrayList<>(seats));
        yml.set("border.center", borderCenter);
        yml.set("border.size", borderSize);
        try {
            plugin.getDataFolder().mkdirs();
            yml.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save arena.yml: " + e.getMessage());
        }
    }
}
