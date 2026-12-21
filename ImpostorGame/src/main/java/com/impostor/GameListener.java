package com.impostor;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.UUID;

public class GameListener implements Listener {
    private final ImpostorPlugin plugin;

    public GameListener(ImpostorPlugin plugin) {
        this.plugin = plugin;
    }

    private GameManager game() {
        return plugin.game;
    }

    private Player attackerOf(EntityDamageByEntityEvent e) {
        Entity damager = e.getDamager();
        if (damager instanceof Player p) return p;
        if (damager instanceof Projectile pr && pr.getShooter() instanceof Player p) return p;
        return null;
    }

    // ------------------------------------------------------------------ combat

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        GameManager g = game();
        if (g.state == GameState.IDLE) return;
        if (!(e.getEntity() instanceof Player victim)) return;
        PlayerData vd = g.data.get(victim.getUniqueId());
        if (vd == null) return;

        Player attacker = attackerOf(e);
        if (attacker == null) return; // mobs, etc. are handled as normal damage

        PlayerData ad = g.data.get(attacker.getUniqueId());
        if (ad == null || !ad.alive || !vd.alive) {
            e.setCancelled(true);
            return;
        }
        if (g.state != GameState.ACTIVE) { // safe phase and meetings: no PvP
            e.setCancelled(true);
            return;
        }

        // Detective arrow: mark instead of damage.
        if (e.getDamager() instanceof AbstractArrow arrow
                && arrow.getPersistentDataContainer().has(Items.DET, PersistentDataType.BYTE)) {
            e.setCancelled(true);
            arrow.remove();
            if (ad.role == Role.DETECTIVE && vd.role != Role.DETECTIVE) {
                g.abilities.markTarget(attacker, victim);
            }
            return;
        }

        if (ad.role == Role.HERO && vd.role != Role.IMPOSTOR) {
            e.setCancelled(true);
            attacker.sendActionBar(Component.text("The Hero can only hurt impostors.", NamedTextColor.RED));
            return;
        }

        if (ad.role == Role.IMPOSTOR) {
            if (vd.role == Role.IMPOSTOR) {
                e.setCancelled(true);
                return;
            }
            boolean melee = e.getDamager() instanceof Player;
            String held = melee ? Items.id(attacker.getInventory().getItemInMainHand()) : null;
            boolean special = "mace".equals(held) || "axe".equals(held);
            if (plugin.settings.impostorWeaponOnly() && !special) {
                e.setCancelled(true);
                attacker.sendActionBar(Component.text("Only your mace or axe can hurt people.", NamedTextColor.RED));
                return;
            }
            if (special) {
                long now = System.currentTimeMillis();
                Long until = ad.cooldowns.get("weapon");
                if (until != null && until > now) {
                    e.setCancelled(true);
                    attacker.sendActionBar(Component.text("Your weapon is recharging: "
                            + GameManager.fmt((int) ((until - now + 999) / 1000)), NamedTextColor.RED));
                    return;
                }
                ad.cooldowns.put("weapon", now + plugin.settings.weaponCooldown() * 1000L);
                attacker.sendActionBar(Component.text("Hit! Your weapon recharges in "
                        + GameManager.fmt(plugin.settings.weaponCooldown()) + ".", NamedTextColor.GRAY));
            }
            g.abilities.onImpostorHit(attacker, victim);
            if (vd.role == Role.DETECTIVE) {
                e.setDamage(1000.0);
            }
            return;
        }

        if (!plugin.settings.innocentFriendlyFire() && vd.role != Role.IMPOSTOR) {
            e.setCancelled(true);
        }
    }

    /** Every would-be death is turned into an elimination (no respawn screen, no drops). */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFatal(EntityDamageEvent e) {
        GameManager g = game();
        if (g.state == GameState.IDLE) return;
        if (!(e.getEntity() instanceof Player p)) return;
        PlayerData d = g.data.get(p.getUniqueId());
        if (d == null || !d.alive) return;
        if (p.getHealth() - e.getFinalDamage() > 0) return;

        e.setCancelled(true);
        if (g.state == GameState.SAFE || g.state == GameState.MEETING) {
            p.setHealth(20.0);
            p.setFireTicks(0);
            if (g.state == GameState.SAFE) p.teleport(p.getWorld().getSpawnLocation());
            return;
        }
        g.eliminate(p, DeathType.KILLED);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAnyDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p && e.getFinalDamage() > 0 && game().state != GameState.IDLE) {
            game().abilities.onDamaged(p);
        }
    }

    /** Fallback in case something kills a player in a way the damage event did not catch. */
    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        GameManager g = game();
        if (g.state == GameState.IDLE) return;
        Player p = e.getEntity();
        PlayerData d = g.data.get(p.getUniqueId());
        if (d == null || !d.alive) return;
        e.deathMessage(null);
        e.setKeepInventory(true);
        e.getDrops().clear();
        e.setKeepLevel(true);
        e.setDroppedExp(0);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.isDead()) p.spigot().respawn();
            g.eliminate(p, DeathType.KILLED);
        });
    }

    // ------------------------------------------------------------------ detective arrows

    @EventHandler
    public void onShoot(EntityShootBowEvent e) {
        if (!(e.getEntity() instanceof Player)) return;
        if (!(e.getProjectile() instanceof AbstractArrow arrow)) return;
        ItemStack consumed = e.getConsumable();
        if (Items.is(consumed, "det_arrow")) {
            arrow.getPersistentDataContainer().set(Items.DET, PersistentDataType.BYTE, (byte) 1);
            arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        }
    }

    @EventHandler
    public void onProjectileHit(ProjectileHitEvent e) {
        if (e.getEntity() instanceof AbstractArrow arrow
                && arrow.getPersistentDataContainer().has(Items.DET, PersistentDataType.BYTE)
                && e.getHitEntity() == null) {
            arrow.remove();
        }
    }

    // ------------------------------------------------------------------ item use

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        String id = Items.id(e.getItem());
        if (id == null || game().state == GameState.IDLE) return;
        Player p = e.getPlayer();
        GameManager g = game();
        switch (id) {
            case "meeting" -> {
                e.setCancelled(true);
                g.voteCommand(p);
            }
            case "invis" -> {
                e.setCancelled(true);
                g.abilities.useInvisibility(p);
            }
            case "speed" -> {
                e.setCancelled(true);
                g.abilities.useSpeed(p);
            }
            case "blind" -> {
                e.setCancelled(true);
                p.sendActionBar(Component.text("Right-click a nearby player to blind them.", NamedTextColor.GRAY));
            }
            case "revive" -> {
                e.setCancelled(true);
                g.abilities.openReviveMenu(p);
            }
            default -> {
            }
        }
    }

    @EventHandler
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (game().state == GameState.IDLE) return;
        Player p = e.getPlayer();
        if (!Items.is(p.getInventory().getItemInMainHand(), "blind")) return;
        e.setCancelled(true);
        if (e.getRightClicked() instanceof Player target) {
            game().abilities.useBlind(p, target);
        }
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (game().state == GameState.IDLE) return;
        if (Items.id(e.getItemDrop().getItemStack()) != null) e.setCancelled(true);
    }

    // ------------------------------------------------------------------ menus

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (!(top.getHolder(false) instanceof Guis.Holder holder)) return;
        e.setCancelled(true);
        if (!top.equals(e.getClickedInventory())) return;
        ItemStack it = e.getCurrentItem();
        if (it == null || !it.hasItemMeta()) return;
        String raw = it.getItemMeta().getPersistentDataContainer().get(Items.TARGET, PersistentDataType.STRING);
        if (raw == null) return;
        UUID target;
        try {
            target = UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            return;
        }
        Player p = (Player) e.getWhoClicked();
        if (holder.type.equals("vote")) {
            game().meeting.castVote(p, target);
        } else if (holder.type.equals("revive")) {
            game().abilities.startRevive(p, target);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder(false) instanceof Guis.Holder) e.setCancelled(true);
    }

    // ------------------------------------------------------------------ join / quit

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        game().onJoin(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        game().onQuit(e.getPlayer());
    }
}
