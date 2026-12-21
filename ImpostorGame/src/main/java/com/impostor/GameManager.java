package com.impostor;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class GameManager {
    public enum Winner { INNOCENTS, IMPOSTORS, NONE }

    public final ImpostorPlugin plugin;
    public GameState state = GameState.IDLE;
    public final Map<UUID, PlayerData> data = new LinkedHashMap<>();
    public final Map<UUID, Role> forcedRoles = new HashMap<>();
    public boolean heroActive = false;
    public final MeetingManager meeting;
    public final AbilityManager abilities;
    public final QuestManager quests;

    private int safeLeft;
    private long lastMeetingEnd = 0;
    private int weaponCounter = 0;
    private boolean maceFirst = true;
    private BukkitTask ticker;
    private BossBar timerBar;

    private World borderWorld;
    private Location oldBorderCenter;
    private double oldBorderSize = -1;

    public GameManager(ImpostorPlugin plugin) {
        this.plugin = plugin;
        this.meeting = new MeetingManager(plugin, this);
        this.abilities = new AbilityManager(plugin, this);
        this.quests = new QuestManager(plugin, this);
    }

    // ------------------------------------------------------------------ helpers

    public static String fmt(int seconds) {
        if (seconds < 0) seconds = 0;
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }

    public List<PlayerData> aliveData() {
        List<PlayerData> list = new ArrayList<>();
        for (PlayerData d : data.values()) {
            if (d.alive) list.add(d);
        }
        return list;
    }

    public List<Player> alivePlayers() {
        List<Player> list = new ArrayList<>();
        for (PlayerData d : data.values()) {
            if (!d.alive) continue;
            Player p = Bukkit.getPlayer(d.id);
            if (p != null) list.add(p);
        }
        return list;
    }

    public List<Player> alivePlayersWithRole(Role role) {
        List<Player> list = new ArrayList<>();
        for (PlayerData d : data.values()) {
            if (!d.alive || d.role != role) continue;
            Player p = Bukkit.getPlayer(d.id);
            if (p != null) list.add(p);
        }
        return list;
    }

    public boolean isAlive(UUID id) {
        PlayerData d = data.get(id);
        return d != null && d.alive;
    }

    private int count(Role r) {
        int n = 0;
        for (PlayerData d : data.values()) {
            if (d.role == r) n++;
        }
        return n;
    }

    public void give(Player p, ItemStack item) {
        Map<Integer, ItemStack> left = p.getInventory().addItem(item);
        for (ItemStack l : left.values()) {
            p.getWorld().dropItemNaturally(p.getLocation(), l);
        }
    }

    private void resetPlayer(Player p, boolean clearInventory) {
        p.getPersistentDataContainer().remove(plugin.specKey);
        p.setGameMode(GameMode.SURVIVAL);
        p.setHealth(20.0);
        p.setFoodLevel(20);
        p.setSaturation(20f);
        p.removePotionEffect(PotionEffectType.INVISIBILITY);
        p.removePotionEffect(PotionEffectType.BLINDNESS);
        p.removePotionEffect(PotionEffectType.SPEED);
        if (clearInventory) {
            p.getInventory().clear();
            p.getInventory().setArmorContents(new ItemStack[4]);
        }
    }

    private void markSpectator(Player p) {
        p.getPersistentDataContainer().set(plugin.specKey, PersistentDataType.BYTE, (byte) 1);
        p.setGameMode(GameMode.SPECTATOR);
    }

    private void wipe(Player p) {
        p.getInventory().clear();
        p.getInventory().setArmorContents(new ItemStack[4]);
        p.getInventory().setItemInOffHand(null);
        p.removePotionEffect(PotionEffectType.INVISIBILITY);
        p.removePotionEffect(PotionEffectType.BLINDNESS);
        p.removePotionEffect(PotionEffectType.SPEED);
        p.setFireTicks(0);
    }

    // ------------------------------------------------------------------ start / stop

    /** Returns an error message, or null on success. */
    public String start(boolean test) {
        if (state != GameState.IDLE) return "A game is already running.";
        plugin.settings.test = test;
        List<Player> players = new ArrayList<>(Bukkit.getOnlinePlayers());
        if (players.size() < plugin.settings.minPlayers()) {
            return "Need at least " + plugin.settings.minPlayers() + " players to start.";
        }
        data.clear();
        heroActive = false;
        for (Player p : players) {
            PlayerData d = new PlayerData(p.getUniqueId(), p.getName());
            d.meetingsLeft = plugin.settings.meetingsPerPlayer();
            data.put(p.getUniqueId(), d);
            resetPlayer(p, plugin.settings.clearInventoryOnStart());
        }
        applyBorder();
        state = GameState.SAFE;
        safeLeft = plugin.settings.safeSeconds();
        timerBar = BossBar.bossBar(Component.text("Safe time", NamedTextColor.GREEN), 1f,
                BossBar.Color.GREEN, BossBar.Overlay.PROGRESS);
        for (Player p : players) p.showBossBar(timerBar);
        Bukkit.broadcast(Component.text("A new game has started! You have " + fmt(safeLeft)
                + " of safe time to gear up. Roles are handed out when it ends.", NamedTextColor.GREEN));
        if (test) {
            Bukkit.broadcast(Component.text("(Test mode: short timers, win checks disabled.)", NamedTextColor.GRAY));
        }
        abilities.start();
        ticker = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
        return null;
    }

    private void tick() {
        switch (state) {
            case SAFE -> {
                safeLeft--;
                if (timerBar != null) {
                    timerBar.progress(clamp(safeLeft / (float) plugin.settings.safeSeconds()));
                    timerBar.name(Component.text("Safe time: " + fmt(safeLeft) + " - gear up!", NamedTextColor.GREEN));
                }
                if (safeLeft == 60 || safeLeft == 30 || safeLeft == 10) {
                    Bukkit.broadcast(Component.text("Roles are handed out in " + safeLeft + " seconds!", NamedTextColor.YELLOW));
                }
                if (safeLeft <= 0) beginRound();
            }
            case ACTIVE -> abilities.secondTick();
            case MEETING -> meeting.tick();
            default -> {
            }
        }
    }

    private static float clamp(float f) {
        return Math.max(0f, Math.min(1f, f));
    }

    private void beginRound() {
        assignRoles();
        weaponCounter = 0;
        maceFirst = Math.random() < 0.5;
        state = GameState.ACTIVE;
        quests.reset();
        quests.showSidebar();
        if (timerBar != null) timerBar.color(BossBar.Color.BLUE);
        updateTimerBar();
        List<String> impostorNames = new ArrayList<>();
        for (PlayerData d : data.values()) {
            if (d.role == Role.IMPOSTOR) impostorNames.add(d.name);
        }
        for (PlayerData d : data.values()) {
            Player p = Bukkit.getPlayer(d.id);
            if (p == null || !d.alive) continue;
            giveKit(p, d);
            announce(p, d);
            if (d.role == Role.IMPOSTOR) {
                p.sendMessage(Component.text("Impostors: " + String.join(", ", impostorNames), NamedTextColor.RED));
            }
        }
        Bukkit.broadcast(Component.text("The round has begun! Complete all 5 quests together to win. Chat is locked except during meetings.", NamedTextColor.RED));
    }

    private void assignRoles() {
        Settings s = plugin.settings;
        List<PlayerData> pool = new ArrayList<>();
        for (PlayerData d : data.values()) {
            Role forced = forcedRoles.get(d.id);
            if (forced != null) d.role = forced;
            else pool.add(d);
        }
        Collections.shuffle(pool);
        int impLeft = s.impostorCount() - count(Role.IMPOSTOR);
        boolean needDet = count(Role.DETECTIVE) == 0;
        boolean needMedic = s.medicEnabled() && data.size() >= s.medicMinPlayers() && count(Role.MEDIC) == 0;
        for (PlayerData d : pool) {
            if (impLeft > 0) {
                d.role = Role.IMPOSTOR;
                impLeft--;
            } else if (needDet) {
                d.role = Role.DETECTIVE;
                needDet = false;
            } else if (needMedic) {
                d.role = Role.MEDIC;
                needMedic = false;
            } else {
                d.role = Role.INNOCENT;
            }
        }
        forcedRoles.clear();
    }

    private void giveKit(Player p, PlayerData d) {
        if (!heroActive && d.meetingsLeft > 0) give(p, Items.meetingStar(d.meetingsLeft));
        switch (d.role) {
            case IMPOSTOR -> {
                boolean mace = (weaponCounter++ % 2 == 0) == maceFirst;
                give(p, mace ? Items.mace() : Items.axe());
                give(p, Items.invisibility());
                give(p, Items.blind());
                give(p, Items.speed());
            }
            case DETECTIVE -> {
                give(p, Items.detectiveBow());
                give(p, Items.detectiveArrows(plugin.settings.detectiveArrows()));
            }
            case MEDIC -> give(p, Items.reviveItem());
            default -> {
            }
        }
    }

    private void announce(Player p, PlayerData d) {
        String sub = switch (d.role) {
            case IMPOSTOR -> "Kill everyone. Don't get caught.";
            case DETECTIVE -> "Find the impostors. You die in one hit.";
            case MEDIC -> "You can revive one fallen player.";
            default -> "Survive and find the impostors.";
        };
        p.showTitle(Title.title(
                Component.text(d.role.display.toUpperCase(), d.role.color, TextDecoration.BOLD),
                Component.text(sub, NamedTextColor.GRAY),
                Title.Times.times(Duration.ofMillis(400), Duration.ofSeconds(4), Duration.ofMillis(800))));
        p.sendMessage(Component.text("You are the ", NamedTextColor.GRAY)
                .append(Component.text(d.role.display, d.role.color, TextDecoration.BOLD))
                .append(Component.text(". " + sub, NamedTextColor.GRAY)));
    }

    /** Admin tool: set a role now (during a game) or remember it for the next start. */
    public String forceRole(Player target, Role role) {
        if (state == GameState.IDLE || state == GameState.SAFE) {
            forcedRoles.put(target.getUniqueId(), role);
            return target.getName() + " will be " + role.display + " when roles are handed out.";
        }
        PlayerData d = data.get(target.getUniqueId());
        if (d == null) return target.getName() + " is not in this game.";
        d.role = role;
        giveKit(target, d);
        announce(target, d);
        return target.getName() + " is now " + role.display + ".";
    }

    // ------------------------------------------------------------------ meetings

    public void requestMeeting(Player p) {
        PlayerData d = data.get(p.getUniqueId());
        if (state == GameState.IDLE || d == null) {
            p.sendMessage(Component.text("No game is running.", NamedTextColor.RED));
            return;
        }
        if (!d.alive) return;
        if (state != GameState.ACTIVE) {
            p.sendMessage(Component.text("You can't call a meeting right now.", NamedTextColor.RED));
            return;
        }
        if (heroActive) {
            p.sendMessage(Component.text("Meetings are disabled: a Hero has risen.", NamedTextColor.RED));
            return;
        }
        if (System.currentTimeMillis() < d.attackedUntil) {
            p.sendMessage(Component.text("You can't call a meeting while you are under attack!", NamedTextColor.RED));
            return;
        }
        if (d.meetingsLeft <= 0) {
            p.sendMessage(Component.text("You have no meetings left.", NamedTextColor.RED));
            return;
        }
        long wait = lastMeetingEnd + plugin.settings.meetingCooldown() * 1000L - System.currentTimeMillis();
        if (wait > 0) {
            p.sendMessage(Component.text("Too soon after the last meeting. Wait " + ((wait + 999) / 1000) + "s.", NamedTextColor.RED));
            return;
        }
        String err = meeting.canStart(alivePlayers().size());
        if (err != null) {
            p.sendMessage(Component.text(err, NamedTextColor.RED));
            return;
        }
        d.meetingsLeft--;
        Items.refreshStar(p, d.meetingsLeft);
        meeting.start(p);
    }

    public void voteCommand(Player p) {
        PlayerData d = data.get(p.getUniqueId());
        if (state == GameState.MEETING && meeting.phase == MeetingManager.Phase.VOTING && d != null && d.alive) {
            meeting.reopenMenu(p);
            return;
        }
        requestMeeting(p);
    }

    public void afterMeeting() {
        state = GameState.ACTIVE;
        lastMeetingEnd = System.currentTimeMillis();
        if (timerBar != null) {
            for (Player p : Bukkit.getOnlinePlayers()) p.showBossBar(timerBar);
        }
        Bukkit.broadcast(Component.text("The meeting has ended. Chat is locked again.", NamedTextColor.GRAY));
    }

    /** During the round the top bar shows overall quest progress. */
    public void updateTimerBar() {
        if (timerBar == null || (state != GameState.ACTIVE && state != GameState.MEETING)) return;
        timerBar.progress(clamp(quests.fraction()));
        timerBar.name(Component.text("Quests: " + quests.doneCount() + "/" + quests.total() + " complete", NamedTextColor.AQUA));
    }

    public void hideTimerBar() {
        if (timerBar == null) return;
        for (Player p : Bukkit.getOnlinePlayers()) p.hideBossBar(timerBar);
    }

    // ------------------------------------------------------------------ deaths

    public void eliminate(Player p, DeathType type) {
        PlayerData d = data.get(p.getUniqueId());
        if (d == null || !d.alive) return;
        d.alive = false;
        d.deathType = type;
        abilities.onPlayerGone(p, d);
        meeting.onPlayerGone(p);
        wipe(p);
        markSpectator(p);
        plugin.voice.setDead(p.getUniqueId(), true);
        if (type == DeathType.EJECTED) {
            p.showTitle(Title.title(Component.text("EJECTED", NamedTextColor.RED, TextDecoration.BOLD),
                    Component.text("You are now a spectator.", NamedTextColor.GRAY)));
        } else {
            Bukkit.broadcast(Component.text(p.getName() + " died", NamedTextColor.RED));
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_DEATH, 1f, 1f);
            p.showTitle(Title.title(Component.text("YOU DIED", NamedTextColor.RED, TextDecoration.BOLD),
                    Component.text("You are now a spectator.", NamedTextColor.GRAY)));
        }
        checkWin();
    }

    /** Used when an ejected player is offline. */
    public void eliminateOffline(PlayerData d, DeathType type) {
        if (!d.alive) return;
        d.alive = false;
        d.deathType = type;
        plugin.voice.setDead(d.id, true);
        checkWin();
    }

    public void checkWin() {
        if (state != GameState.ACTIVE && state != GameState.MEETING) return;
        if (!plugin.settings.winChecks()) return;
        int imps = 0;
        int others = 0;
        for (PlayerData d : data.values()) {
            if (!d.alive) continue;
            if (d.role == Role.IMPOSTOR) imps++;
            else others++;
        }
        if (imps == 0) end(Winner.INNOCENTS);
        else if (others == 0) end(Winner.IMPOSTORS);
    }

    // ------------------------------------------------------------------ end

    public void end(Winner w) {
        end(w, null);
    }

    public void end(Winner w, String reason) {
        if (state == GameState.IDLE) return;
        if (ticker != null) {
            ticker.cancel();
            ticker = null;
        }
        meeting.cleanup(false);
        abilities.cleanup();
        quests.hideSidebar();
        if (timerBar != null) {
            for (Player p : Bukkit.getOnlinePlayers()) p.hideBossBar(timerBar);
            timerBar = null;
        }
        if (w == Winner.INNOCENTS) {
            Bukkit.broadcast(Component.text("INNOCENTS WIN! " + (reason != null ? reason : "Both impostors are dead."), NamedTextColor.GREEN, TextDecoration.BOLD));
        } else if (w == Winner.IMPOSTORS) {
            Bukkit.broadcast(Component.text("IMPOSTORS WIN!", NamedTextColor.RED, TextDecoration.BOLD));
        } else {
            Bukkit.broadcast(Component.text("The game was stopped.", NamedTextColor.YELLOW));
        }
        if (w != Winner.NONE) {
            Bukkit.broadcast(Component.text("Final roles:", NamedTextColor.GRAY));
            for (PlayerData d : data.values()) {
                Bukkit.broadcast(Component.text(" - " + d.name + ": ", NamedTextColor.GRAY)
                        .append(Component.text(d.role.display, d.role.color))
                        .append(Component.text(d.alive ? " (alive)" : " (dead)", NamedTextColor.DARK_GRAY)));
            }
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (w != Winner.NONE) {
                String text = w == Winner.INNOCENTS ? "INNOCENTS WIN" : "IMPOSTORS WIN";
                p.showTitle(Title.title(
                        Component.text(text, w == Winner.INNOCENTS ? NamedTextColor.GREEN : NamedTextColor.RED, TextDecoration.BOLD),
                        Component.empty()));
            }
            restorePlayer(p);
        }
        plugin.voice.clearAll();
        restoreBorder();
        data.clear();
        forcedRoles.clear();
        heroActive = false;
        state = GameState.IDLE;
    }

    public void shutdown() {
        end(Winner.NONE);
    }

    private void restorePlayer(Player p) {
        p.getPersistentDataContainer().remove(plugin.specKey);
        p.setGameMode(GameMode.SURVIVAL);
        Items.removeAllGameItems(p);
        p.removePotionEffect(PotionEffectType.INVISIBILITY);
        p.removePotionEffect(PotionEffectType.BLINDNESS);
        p.removePotionEffect(PotionEffectType.SPEED);
        p.setHealth(20.0);
        p.setFoodLevel(20);
        Location lobby = plugin.arena.lobby;
        if (lobby != null) p.teleport(lobby);
    }

    // ------------------------------------------------------------------ join / quit

    public void onQuit(Player p) {
        if (state == GameState.IDLE) return;
        PlayerData d = data.get(p.getUniqueId());
        if (d == null || !d.alive) return;
        if (state == GameState.SAFE) {
            data.remove(p.getUniqueId());
            return;
        }
        eliminate(p, DeathType.DISCONNECTED);
    }

    public void onJoin(Player p) {
        boolean flagged = p.getPersistentDataContainer().has(plugin.specKey, PersistentDataType.BYTE);
        if (state == GameState.IDLE) {
            if (flagged) restorePlayer(p);
            return;
        }
        PlayerData d = data.get(p.getUniqueId());
        if (d == null && state == GameState.SAFE) {
            d = new PlayerData(p.getUniqueId(), p.getName());
            d.meetingsLeft = plugin.settings.meetingsPerPlayer();
            data.put(p.getUniqueId(), d);
            resetPlayer(p, false);
            if (timerBar != null) p.showBossBar(timerBar);
            return;
        }
        if (d == null || !d.alive) {
            markSpectator(p);
            plugin.voice.setDead(p.getUniqueId(), true);
            p.sendMessage(Component.text("A game is in progress. You are spectating.", NamedTextColor.GRAY));
        }
        if (timerBar != null && state != GameState.MEETING) p.showBossBar(timerBar);
    }

    // ------------------------------------------------------------------ border

    private void applyBorder() {
        ArenaData a = plugin.arena;
        if (a.borderSize <= 0 || a.borderCenter == null || a.borderCenter.getWorld() == null) return;
        borderWorld = a.borderCenter.getWorld();
        WorldBorder wb = borderWorld.getWorldBorder();
        oldBorderCenter = wb.getCenter();
        oldBorderSize = wb.getSize();
        wb.setCenter(a.borderCenter);
        wb.setSize(a.borderSize);
    }

    private void restoreBorder() {
        if (borderWorld == null || oldBorderSize <= 0) return;
        WorldBorder wb = borderWorld.getWorldBorder();
        wb.setCenter(oldBorderCenter);
        wb.setSize(oldBorderSize);
        borderWorld = null;
        oldBorderSize = -1;
    }

    // ------------------------------------------------------------------ status

    public List<String> statusLines() {
        List<String> lines = new ArrayList<>();
        lines.add("State: " + state + (plugin.settings.test ? " (test mode)" : ""));
        lines.add("Seats set: " + plugin.arena.seats.size() + ", lobby set: " + (plugin.arena.lobby != null));
        if (state == GameState.ACTIVE || state == GameState.MEETING) {
            lines.addAll(quests.summaryLines());
        }
        if (state != GameState.IDLE) {
            for (PlayerData d : data.values()) {
                lines.add(" - " + d.name + ": " + d.role.display + (d.alive ? "" : " (dead)"));
            }
        }
        return lines;
    }
}
