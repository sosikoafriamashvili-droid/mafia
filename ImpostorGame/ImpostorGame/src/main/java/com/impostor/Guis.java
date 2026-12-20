package com.impostor;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;

public final class Guis {
    private Guis() {
    }

    /** Marks an inventory as one of ours. type is "vote" or "revive". */
    public static final class Holder implements InventoryHolder {
        public final String type;
        private Inventory inventory;

        Holder(String type) {
            this.type = type;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private static ItemStack head(PlayerData d, String lore) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        meta.setOwningPlayer(Bukkit.getOfflinePlayer(d.id));
        meta.displayName(Items.c(d.name, NamedTextColor.YELLOW));
        meta.lore(List.of(Items.c(lore, NamedTextColor.GRAY)));
        meta.getPersistentDataContainer().set(Items.TARGET, PersistentDataType.STRING, d.id.toString());
        head.setItemMeta(meta);
        return head;
    }

    public static Inventory voteMenu(GameManager game, Player viewer) {
        Holder holder = new Holder("vote");
        Inventory inv = Bukkit.createInventory(holder, 54, Component.text("Who is the impostor?"));
        holder.inventory = inv;
        int slot = 0;
        for (PlayerData d : game.aliveData()) {
            if (d.id.equals(viewer.getUniqueId())) continue;
            if (slot >= 53) break;
            inv.setItem(slot++, head(d, "Click to vote"));
        }
        ItemStack skip = new ItemStack(Material.BARRIER);
        var meta = skip.getItemMeta();
        meta.displayName(Items.c("Skip vote", NamedTextColor.RED));
        meta.getPersistentDataContainer().set(Items.TARGET, PersistentDataType.STRING, MeetingManager.SKIP.toString());
        skip.setItemMeta(meta);
        inv.setItem(53, skip); // bottom-right corner
        return inv;
    }

    public static Inventory reviveMenu(List<PlayerData> targets) {
        Holder holder = new Holder("revive");
        Inventory inv = Bukkit.createInventory(holder, 54, Component.text("Who do you revive?"));
        holder.inventory = inv;
        int slot = 0;
        for (PlayerData d : targets) {
            if (slot >= 54) break;
            inv.setItem(slot++, head(d, "Click to start reviving"));
        }
        return inv;
    }
}
