package com.impostor;

import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.inventory.ItemStack;

public class QuestListener implements Listener {
    private final ImpostorPlugin plugin;

    public QuestListener(ImpostorPlugin plugin) {
        this.plugin = plugin;
    }

    private boolean counts(Player p) {
        GameManager g = plugin.game;
        return g.state == GameState.ACTIVE && g.isAlive(p.getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCraft(CraftItemEvent e) {
        if (e.getRecipe().getResult().getType() != Material.DIAMOND_HOE) return;
        if (!(e.getWhoClicked() instanceof Player p) || !counts(p)) return;
        int amount = 1;
        if (e.isShiftClick()) {
            int min = Integer.MAX_VALUE;
            for (ItemStack it : e.getInventory().getMatrix()) {
                if (it != null && it.getType() != Material.AIR) min = Math.min(min, it.getAmount());
            }
            if (min != Integer.MAX_VALUE) amount = min;
        }
        plugin.game.quests.add("hoes", amount);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onKill(EntityDeathEvent e) {
        LivingEntity dead = e.getEntity();
        Player killer = dead.getKiller();
        if (killer == null || !counts(killer)) return;
        EntityType t = dead.getType();
        if (t == EntityType.ZOMBIE || t == EntityType.ZOMBIE_VILLAGER || t == EntityType.HUSK || t == EntityType.DROWNED) {
            plugin.game.quests.add("zombies", 1);
        } else if (t == EntityType.SKELETON || t == EntityType.STRAY || t == EntityType.BOGGED) {
            plugin.game.quests.add("skeletons", 1);
        } else if (t == EntityType.SPIDER || t == EntityType.CAVE_SPIDER) {
            plugin.game.quests.add("spiders", 1);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (e.getBlockPlaced().getType() == Material.OBSIDIAN && plugin.game.state != GameState.IDLE) {
            plugin.game.quests.markPlacedObsidian(e.getBlockPlaced().getLocation());
        }
    }

    /** Obsidian counts when it is mined with a tool that makes it drop, unless a player placed it. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (e.getBlock().getType() != Material.OBSIDIAN) return;
        Player p = e.getPlayer();
        if (plugin.game.state == GameState.IDLE) return;
        if (plugin.game.quests.isPlacedObsidian(e.getBlock().getLocation())) {
            plugin.game.quests.unmarkPlacedObsidian(e.getBlock().getLocation());
            return;
        }
        if (!counts(p)) return;
        if (e.getBlock().getDrops(p.getInventory().getItemInMainHand(), p).isEmpty()) return;
        plugin.game.quests.add("obsidian", 1);
    }
}
