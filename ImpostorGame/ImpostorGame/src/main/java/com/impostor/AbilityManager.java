package com.impostor;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class AbilityManager {
    private final ImpostorPlugin plugin;
    private final GameManager game;

    private BukkitTask displayTask;
    private final Map<UUID, TextDisplay> reveals = new HashMap<>();
    private final Set<String> invisNames = new HashSet<>();

    // Revive state
    private UUID reviveMedic;
    private UUID reviveTarget;
    private int reviveLeft;
    private int reviveTotal;
    private Location reviveSpot;
    private long reviveRetryAt = 0;
    private BossBar reviveBar;

    public AbilityManager(ImpostorPlugin plugin, GameManager game) {
        this.plugin = plugin;
        this.game = game;
    }

    public void start() {
        cleanup();
        displayTask = Bukkit.getScheduler().runTaskTimer(plugin, this::fastTick, 4L, 4L);
    }

    public void cleanup() {
        if (displayTask != null) {
            displayTask.cancel();
            displayTask = null;
        }
        for (TextDisplay td : reveals.values()) td.remove();
        reveals.clear();
        if (!invisNames.isEmpty()) {
            Team t = team();
            for (String n : invisNames) t.removeEntry(n);
            invisNames.clear();
        }
        if (reviveBar != null) {
            for (Player p : Bukkit.getOnlinePlayers()) p.hideBossBar(reviveBar);
            reviveBar = null;
        }
        reviveMedic = null;
        reviveTarget = null;
        reviveRetryAt = 0;
    }

    // ------------------------------------------------------------------ shared helpers

    private PlayerData ready(Player p, Role role) {
        if (game.state != GameState.ACTIVE) return null;
        PlayerData d = game.data.get(p.getUniqueId());
        if (d == null || !d.alive || d.role != role) return null;
        return d;
    }

    private boolean cooling(Player p, PlayerData d, String key) {
        long now = System.currentTimeMillis();
        Long until = d.cooldowns.get(key);
        if (until != null && until > now) {
            long s = (until - now + 999) / 1000;
            p.sendActionBar(Component.text("On cooldown: " + s + "s", NamedTextColor.RED));
            return true;
        }
        return false;
    }

    private void setCd(PlayerData d, String key, int seconds) {
        d.cooldowns.put(key, System.currentTimeMillis() + seconds * 1000L);
    }

    private Team team() {
        Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
        Team t = sb.getTeam("imp_invis");
        if (t == null) {
            t = sb.registerNewTeam("imp_invis");
            t.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.NEVER);
            t.setCanSeeFriendlyInvisibles(false);
        }
        return t;
    }

    public void lockAttacked(Player victim) {
        PlayerData d = game.data.get(victim.getUniqueId());
        if (d != null) d.attackedUntil = System.currentTimeMillis() + plugin.settings.attackLockSeconds() * 1000L;
    }

    public void onImpostorHit(Player attacker, Player victim) {
        lockAttacked(victim);
    }

    /** Removes vanish / blind / speed (used when a meeting starts). Cooldowns keep running. */
    public void clearEffects(Player p) {
        p.removePotionEffect(PotionEffectType.INVISIBILITY);
        p.removePotionEffect(PotionEffectType.BLINDNESS);
        p.removePotionEffect(PotionEffectType.SPEED);
        if (invisNames.remove(p.getName())) team().removeEntry(p.getName());
    }

    // ------------------------------------------------------------------ impostor abilities

    public void useInvisibility(Player p) {
        PlayerData d = ready(p, Role.IMPOSTOR);
        if (d == null || cooling(p, d, "invis")) return;
        int dur = plugin.settings.invisDuration();
        p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, dur * 20, 0, false, false, false));
        team().addEntry(p.getName());
        invisNames.add(p.getName());
        setCd(d, "invis", plugin.settings.invisCooldown());
        p.sendActionBar(Component.text("You are invisible for " + dur + "s. Your armor still shows!", NamedTextColor.GRAY));
    }

    public void useBlind(Player p, Player target) {
        PlayerData d = ready(p, Role.IMPOSTOR);
        if (d == null || cooling(p, d, "blind")) return;
        PlayerData td = game.data.get(target.getUniqueId());
        if (td == null || !td.alive || td.role == Role.IMPOSTOR) {
            p.sendActionBar(Component.text("You can't blind that player.", NamedTextColor.RED));
            return;
        }
        if (!p.getWorld().equals(target.getWorld())
                || p.getLocation().distance(target.getLocation()) > plugin.settings.blindRange()) {
            p.sendActionBar(Component.text("Too far away.", NamedTextColor.RED));
            return;
        }
        target.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, plugin.settings.blindDuration() * 20, 0, false, false, true));
        lockAttacked(target);
        setCd(d, "blind", plugin.settings.blindCooldown());
        p.sendActionBar(Component.text("You blinded " + target.getName() + ".", NamedTextColor.DARK_GRAY));
    }

    public void useSpeed(Player p) {
        PlayerData d = ready(p, Role.IMPOSTOR);
        if (d == null || cooling(p, d, "speed")) return;
        int dur = plugin.settings.speedDuration();
        p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, dur * 20, plugin.settings.speedAmplifier(), false, false, true));
        setCd(d, "speed", plugin.settings.speedCooldown());
        p.sendActionBar(Component.text("Speed boost for " + dur + "s!", NamedTextColor.WHITE));
    }

    // ------------------------------------------------------------------ detective

    public void markTarget(Player detective, Player target) {
        PlayerData td = game.data.get(target.getUniqueId());
        if (td == null || !td.alive) return;
        if (td.markSeconds > 0 || td.revealSeconds > 0) {
            detective.sendMessage(Component.text(target.getName() + " is already marked.", NamedTextColor.GRAY));
            return;
        }
        td.markSeconds = plugin.settings.markDelay();
        td.markedBy = detective.getUniqueId();
        td.seenBy.clear();
        detective.sendMessage(Component.text("You marked " + target.getName() + ". Their role will be shown to "
                + "nearby players in " + GameManager.fmt(td.markSeconds) + ".", NamedTextColor.AQUA));
        target.sendMessage(Component.text("You were hit by a strange arrow...", NamedTextColor.GRAY));
    }

    private void startReveal(PlayerData d) {
        Player t = Bukkit.getPlayer(d.id);
        d.markSeconds = -1;
        if (t == null || !d.alive) return;
        d.revealSeconds = plugin.settings.revealSeconds();
        d.seenBy.clear();
        Component text = Component.text("\u26A0 ", NamedTextColor.YELLOW)
                .append(Component.text(d.role.display.toUpperCase(), d.role.color, TextDecoration.BOLD));
        TextDisplay td = t.getWorld().spawn(t.getLocation().add(0, 2.4, 0), TextDisplay.class, disp -> {
            disp.text(text);
            disp.setBillboard(Display.Billboard.CENTER);
            disp.setVisibleByDefault(false);
            disp.setPersistent(false);
            disp.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                    new Vector3f(2f, 2f, 2f), new AxisAngle4f()));
        });
        reveals.put(d.id, td);
    }

    private void endReveal(PlayerData d) {
        d.revealSeconds = 0;
        TextDisplay td = reveals.remove(d.id);
        if (td != null) td.remove();
        if (plugin.settings.detectiveFeedback() && d.markedBy != null) {
            Player det = Bukkit.getPlayer(d.markedBy);
            if (det != null) {
                int n = d.seenBy.size();
                det.sendMessage(Component.text(d.name + "'s role was seen by " + n + " player"
                        + (n == 1 ? "" : "s") + ".", NamedTextColor.AQUA));
            }
        }
        d.markedBy = null;
    }

    // ------------------------------------------------------------------ medic

    public void openReviveMenu(Player medic) {
        PlayerData d = ready(medic, Role.MEDIC);
        if (d == null) return;
        if (d.reviveUsed) {
            medic.sendMessage(Component.text("You already used your revive.", NamedTextColor.RED));
            return;
        }
        if (reviveMedic != null) {
            medic.sendMessage(Component.text("A revive is already in progress.", NamedTextColor.RED));
            return;
        }
        long wait = reviveRetryAt - System.currentTimeMillis();
        if (wait > 0) {
            medic.sendMessage(Component.text("Wait " + ((wait + 999) / 1000) + "s before trying again.", NamedTextColor.RED));
            return;
        }
        List<PlayerData> targets = new ArrayList<>();
        for (PlayerData t : game.data.values()) {
            if (!t.alive && t.deathType == DeathType.KILLED && Bukkit.getPlayer(t.id) != null) targets.add(t);
        }
        if (targets.isEmpty()) {
            medic.sendMessage(Component.text("There is no one to revive.", NamedTextColor.RED));
            return;
        }
        medic.openInventory(Guis.reviveMenu(targets));
    }

    public void startRevive(Player medic, UUID target) {
        PlayerData d = ready(medic, Role.MEDIC);
        if (d == null || d.reviveUsed || reviveMedic != null) return;
        PlayerData td = game.data.get(target);
        if (td == null || td.alive || td.deathType != DeathType.KILLED) return;
        medic.closeInventory();
        reviveMedic = medic.getUniqueId();
        reviveTarget = target;
        reviveTotal = plugin.settings.reviveSeconds();
        reviveLeft = reviveTotal;
        reviveSpot = medic.getLocation().clone();
        reviveBar = BossBar.bossBar(Component.text("Someone is being revived!", NamedTextColor.LIGHT_PURPLE), 0f,
                BossBar.Color.PURPLE, BossBar.Overlay.PROGRESS);
        for (Player p : Bukkit.getOnlinePlayers()) p.showBossBar(reviveBar);
        medic.sendMessage(Component.text("Reviving... stay still for " + GameManager.fmt(reviveLeft)
                + ". Impostors can track you!", NamedTextColor.LIGHT_PURPLE));
        for (Player imp : game.alivePlayersWithRole(Role.IMPOSTOR)) {
            ensureTracker(imp);
            imp.sendMessage(Component.text("The medic has started a revive! Use your tracker to find them.", NamedTextColor.RED));
        }
    }

    private void ensureTracker(Player p) {
        if (!Items.has(p, "tracker")) game.give(p, Items.tracker());
    }

    private void cancelRevive(String reason, boolean retryDelay) {
        Player m = reviveMedic == null ? null : Bukkit.getPlayer(reviveMedic);
        if (m != null) m.sendMessage(Component.text(reason, NamedTextColor.RED));
        if (reviveBar != null) {
            for (Player p : Bukkit.getOnlinePlayers()) p.hideBossBar(reviveBar);
            reviveBar = null;
        }
        reviveMedic = null;
        reviveTarget = null;
        if (retryDelay) reviveRetryAt = System.currentTimeMillis() + plugin.settings.reviveRetryCooldown() * 1000L;
    }

    public void onDamaged(Player p) {
        if (reviveMedic != null && reviveMedic.equals(p.getUniqueId())) {
            cancelRevive("You were attacked! The revive was cancelled.", true);
        }
    }

    private void reviveTick() {
        if (reviveMedic == null) return;
        Player m = Bukkit.getPlayer(reviveMedic);
        PlayerData md = game.data.get(reviveMedic);
        if (m == null || md == null || !md.alive) {
            cancelRevive("The medic is gone.", false);
            return;
        }
        if (!m.getWorld().equals(reviveSpot.getWorld())
                || m.getLocation().distance(reviveSpot) > plugin.settings.moveTolerance()) {
            cancelRevive("You moved! The revive was cancelled.", true);
            return;
        }
        reviveLeft--;
        if (reviveBar != null) {
            reviveBar.progress(Math.max(0f, Math.min(1f, 1f - reviveLeft / (float) Math.max(1, reviveTotal))));
            reviveBar.name(Component.text("Someone is being revived: " + GameManager.fmt(reviveLeft), NamedTextColor.LIGHT_PURPLE));
        }
        m.sendActionBar(Component.text("Reviving... " + GameManager.fmt(reviveLeft) + " - don't move!", NamedTextColor.LIGHT_PURPLE));
        // Particle column that only impostors can see.
        for (Player imp : game.alivePlayersWithRole(Role.IMPOSTOR)) {
            if (!imp.getWorld().equals(reviveSpot.getWorld())) continue;
            for (int y = 0; y < 24; y += 2) {
                imp.spawnParticle(Particle.END_ROD, reviveSpot.clone().add(0, y, 0), 2, 0.15, 0.0, 0.15, 0.0);
            }
        }
        if (reviveLeft <= 0) completeRevive(m, md);
    }

    private void completeRevive(Player medic, PlayerData md) {
        Player t = reviveTarget == null ? null : Bukkit.getPlayer(reviveTarget);
        PlayerData td = reviveTarget == null ? null : game.data.get(reviveTarget);
        if (t == null || td == null || td.alive) {
            cancelRevive("The player you were reviving left.", false);
            return;
        }
        Location spot = reviveSpot.clone();
        td.alive = true;
        td.role = Role.HERO;
        td.deathType = null;
        td.meetingsLeft = 0;
        td.attackedUntil = 0;
        md.reviveUsed = true;
        game.heroActive = true;

        if (reviveBar != null) {
            for (Player p : Bukkit.getOnlinePlayers()) p.hideBossBar(reviveBar);
            reviveBar = null;
        }
        reviveMedic = null;
        reviveTarget = null;

        t.getPersistentDataContainer().remove(plugin.specKey);
        t.setGameMode(GameMode.SURVIVAL);
        t.teleport(spot);
        t.setHealth(20.0);
        t.setFoodLevel(20);
        Items.equipHero(t);
        plugin.voice.setDead(t.getUniqueId(), false);

        for (Player p : Bukkit.getOnlinePlayers()) Items.removeById(p, "meeting");
        Items.removeById(medic, "revive");

        Bukkit.broadcast(Component.text("A fallen player has returned as the HERO! Emergency meetings are now disabled.",
                NamedTextColor.GOLD, TextDecoration.BOLD));
        t.showTitle(Title.title(Component.text("HERO", NamedTextColor.GOLD, TextDecoration.BOLD),
                Component.text("Hunt down the impostors. You can only hurt them.", NamedTextColor.GRAY)));

        StringBuilder sb = new StringBuilder("Impostor locations: ");
        for (Player imp : game.alivePlayersWithRole(Role.IMPOSTOR)) {
            Location l = imp.getLocation();
            sb.append(imp.getName()).append(" (").append(l.getBlockX()).append(", ")
                    .append(l.getBlockY()).append(", ").append(l.getBlockZ()).append(")  ");
            ensureTracker(imp);
            imp.sendMessage(Component.text("The Hero has risen! Your tracker now points at them.", NamedTextColor.RED));
        }
        t.sendMessage(Component.text(sb.toString(), NamedTextColor.GOLD));
    }

    // ------------------------------------------------------------------ trackers

    private String arrow(Player from, Location to) {
        Location fl = from.getLocation();
        double dx = to.getX() - fl.getX();
        double dz = to.getZ() - fl.getZ();
        double toTarget = Math.toDegrees(Math.atan2(-dx, dz));
        double rel = toTarget - fl.getYaw();
        while (rel > 180) rel -= 360;
        while (rel < -180) rel += 360;
        String[] arrows = {"\u2191", "\u2197", "\u2192", "\u2198", "\u2193", "\u2199", "\u2190", "\u2196"};
        int idx = (int) Math.floorMod(Math.round(rel / 45.0), 8);
        return arrows[idx];
    }

    private void trackerTick() {
        Location target = null;
        String label = null;
        if (reviveMedic != null) {
            Player m = Bukkit.getPlayer(reviveMedic);
            if (m != null) {
                target = m.getLocation();
                label = "Medic";
            }
        } else if (game.heroActive) {
            for (Player h : game.alivePlayersWithRole(Role.HERO)) {
                target = h.getLocation();
                label = "Hero";
            }
        }
        List<Player> impostors = game.alivePlayersWithRole(Role.IMPOSTOR);
        if (target != null) {
            for (Player imp : impostors) {
                if (!imp.getWorld().equals(target.getWorld())) {
                    imp.sendActionBar(Component.text(label + ": unknown (different world)", NamedTextColor.RED));
                    continue;
                }
                ensureTracker(imp);
                imp.setCompassTarget(target);
                int dist = (int) imp.getLocation().distance(target);
                imp.sendActionBar(Component.text(label + ": " + dist + " blocks " + arrow(imp, target), NamedTextColor.RED));
            }
        }
        for (Player hero : game.alivePlayersWithRole(Role.HERO)) {
            Player nearest = null;
            double best = Double.MAX_VALUE;
            for (Player imp : impostors) {
                if (!imp.getWorld().equals(hero.getWorld())) continue;
                double ds = hero.getLocation().distanceSquared(imp.getLocation());
                if (ds < best) {
                    best = ds;
                    nearest = imp;
                }
            }
            if (nearest != null) {
                hero.setCompassTarget(nearest.getLocation());
                hero.sendActionBar(Component.text("Nearest impostor: " + (int) Math.sqrt(best) + " blocks "
                        + arrow(hero, nearest.getLocation()), NamedTextColor.GOLD));
            }
        }
    }

    // ------------------------------------------------------------------ ticking

    /** Once per second while the round is running (not during meetings). */
    public void secondTick() {
        for (PlayerData d : game.data.values()) {
            if (d.markSeconds > 0) {
                d.markSeconds--;
                if (d.markSeconds == 0) startReveal(d);
            } else if (d.revealSeconds > 0) {
                d.revealSeconds--;
                if (d.revealSeconds == 0) endReveal(d);
            }
        }
        reviveTick();
        trackerTick();
    }

    /** Every 4 ticks: keep reveal text above heads and decide who may see it. */
    private void fastTick() {
        Iterator<String> it = invisNames.iterator();
        while (it.hasNext()) {
            String n = it.next();
            Player p = Bukkit.getPlayerExact(n);
            if (p == null || !p.hasPotionEffect(PotionEffectType.INVISIBILITY)) {
                team().removeEntry(n);
                it.remove();
            }
        }
        if (reveals.isEmpty()) return;
        boolean visible = game.state == GameState.ACTIVE;
        double r = plugin.settings.revealRadius();
        for (Map.Entry<UUID, TextDisplay> en : reveals.entrySet()) {
            TextDisplay td = en.getValue();
            Player target = Bukkit.getPlayer(en.getKey());
            PlayerData d = game.data.get(en.getKey());
            if (target == null || d == null || !td.isValid()) continue;
            td.teleport(target.getLocation().add(0, 2.4, 0));
            for (Player v : Bukkit.getOnlinePlayers()) {
                if (v.getUniqueId().equals(en.getKey())) {
                    v.hideEntity(plugin, td);
                    continue;
                }
                PlayerData vd = game.data.get(v.getUniqueId());
                boolean show = visible && vd != null && vd.alive
                        && v.getWorld().equals(target.getWorld())
                        && v.getLocation().distanceSquared(target.getLocation()) <= r * r;
                if (show) {
                    v.showEntity(plugin, td);
                    d.seenBy.add(v.getUniqueId());
                } else {
                    v.hideEntity(plugin, td);
                }
            }
        }
    }

    // ------------------------------------------------------------------ cleanup on death

    public void onPlayerGone(Player p, PlayerData d) {
        if (p.getUniqueId().equals(reviveMedic)) cancelRevive("The medic died.", false);
        TextDisplay td = reveals.remove(p.getUniqueId());
        if (td != null) td.remove();
        d.markSeconds = -1;
        d.revealSeconds = 0;
        if (invisNames.remove(p.getName())) team().removeEntry(p.getName());
    }
}
