package com.impostor;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class MeetingManager {
    public enum Phase { NONE, DISCUSSION, VOTING, RESULT }

    public static final UUID SKIP = new UUID(0L, 0L);

    private final ImpostorPlugin plugin;
    private final GameManager game;

    public Phase phase = Phase.NONE;
    private int left;
    private int total;
    private final Map<UUID, ArmorStand> seats = new HashMap<>();
    private final Map<UUID, UUID> votes = new HashMap<>();
    private BossBar bar;
    private BukkitTask seatTask;

    public MeetingManager(ImpostorPlugin plugin, GameManager game) {
        this.plugin = plugin;
        this.game = game;
    }

    /** Returns an error message if a meeting can't start, otherwise null. */
    public String canStart(int players) {
        int seatCount = plugin.arena.seats.size();
        if (seatCount == 0) return "The meeting room is not set up yet (an admin must use /game addseat).";
        if (seatCount < players) {
            return "Not enough meeting seats (" + seatCount + " seats for " + players + " players).";
        }
        return null;
    }

    public void start(Player caller) {
        List<Player> players = game.alivePlayers();
        game.state = GameState.MEETING;
        phase = Phase.DISCUSSION;
        total = plugin.settings.discussionSeconds();
        left = total;
        votes.clear();

        List<Location> pool = new ArrayList<>(plugin.arena.seats);
        Collections.shuffle(pool);
        double yOff = plugin.settings.seatYOffset();
        int i = 0;
        for (Player p : players) {
            PlayerData d = game.data.get(p.getUniqueId());
            d.meetingReturn = p.getLocation().clone();
            Location seat = pool.get(i++);
            p.closeInventory();
            game.abilities.clearEffects(p);
            p.teleport(seat);
            Location standLoc = seat.clone().add(0, yOff, 0);
            ArmorStand stand = seat.getWorld().spawn(standLoc, ArmorStand.class, as -> {
                as.setVisible(false);
                as.setGravity(false);
                as.setInvulnerable(true);
                as.setSmall(true);
                as.setSilent(true);
                as.setPersistent(false);
            });
            stand.addPassenger(p);
            seats.put(p.getUniqueId(), stand);
        }

        game.hideTimerBar();
        bar = BossBar.bossBar(Component.text("Emergency Meeting", NamedTextColor.YELLOW), 1f,
                BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
        for (Player p : Bukkit.getOnlinePlayers()) p.showBossBar(bar);

        String sub = plugin.settings.revealCaller() ? caller.getName() + " called a meeting" : "Discuss who the impostor is";
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.showTitle(Title.title(Component.text("EMERGENCY MEETING", NamedTextColor.RED, TextDecoration.BOLD),
                    Component.text(sub, NamedTextColor.GRAY)));
        }
        Bukkit.broadcast(Component.text("Emergency meeting! Chat is open. Voting starts in "
                + GameManager.fmt(left) + ".", NamedTextColor.YELLOW));
        seatTask = Bukkit.getScheduler().runTaskTimer(plugin, this::enforceSeats, 5L, 5L);
    }

    private void enforceSeats() {
        double yOff = plugin.settings.seatYOffset();
        for (Map.Entry<UUID, ArmorStand> en : new ArrayList<>(seats.entrySet())) {
            Player p = Bukkit.getPlayer(en.getKey());
            ArmorStand st = en.getValue();
            if (p == null || !st.isValid()) continue;
            if (!st.getPassengers().contains(p)) {
                p.teleport(st.getLocation().clone().add(0, -yOff, 0));
                st.addPassenger(p);
            }
        }
    }

    /** Called once per second while the game is in the MEETING state. */
    public void tick() {
        if (phase == Phase.NONE) return;
        left--;
        updateBar();
        if (left > 0) return;
        switch (phase) {
            case DISCUSSION -> beginVoting();
            case VOTING -> tally();
            case RESULT -> finish();
            default -> {
            }
        }
    }

    private void updateBar() {
        if (bar == null) return;
        bar.progress(Math.max(0f, Math.min(1f, left / (float) Math.max(1, total))));
        switch (phase) {
            case DISCUSSION -> bar.name(Component.text("Discussion - voting in " + GameManager.fmt(left), NamedTextColor.YELLOW));
            case VOTING -> bar.name(Component.text("VOTE NOW - " + GameManager.fmt(left) + " left", NamedTextColor.RED));
            case RESULT -> bar.name(Component.text("Results", NamedTextColor.GREEN));
            default -> {
            }
        }
    }

    private void beginVoting() {
        phase = Phase.VOTING;
        total = plugin.settings.votingSeconds();
        left = total;
        votes.clear();
        bar.color(BossBar.Color.RED);
        for (Player p : game.alivePlayers()) openMenu(p);
        Bukkit.broadcast(Component.text("Voting has begun! Click a player's head, or Skip. "
                + "If you close the menu, use /vote or right-click your nether star.", NamedTextColor.RED));
    }

    private void openMenu(Player p) {
        p.openInventory(Guis.voteMenu(game, p));
    }

    public void reopenMenu(Player p) {
        if (phase != Phase.VOTING) return;
        if (votes.containsKey(p.getUniqueId())) {
            p.sendMessage(Component.text("You already voted.", NamedTextColor.GRAY));
            return;
        }
        openMenu(p);
    }

    public void castVote(Player p, UUID target) {
        if (phase != Phase.VOTING) return;
        PlayerData d = game.data.get(p.getUniqueId());
        if (d == null || !d.alive) return;
        if (votes.containsKey(p.getUniqueId())) {
            p.sendMessage(Component.text("You already voted.", NamedTextColor.GRAY));
            return;
        }
        if (!SKIP.equals(target)) {
            PlayerData td = game.data.get(target);
            if (td == null || !td.alive || target.equals(p.getUniqueId())) return;
        }
        votes.put(p.getUniqueId(), target);
        p.closeInventory();
        Bukkit.broadcast(Component.text(p.getName() + " has voted.", NamedTextColor.GRAY));
        if (votes.size() >= game.alivePlayers().size()) left = Math.min(left, 2);
    }

    private void tally() {
        Map<UUID, Integer> counts = new HashMap<>();
        int skips = 0;
        for (Map.Entry<UUID, UUID> e : votes.entrySet()) {
            PlayerData voter = game.data.get(e.getKey());
            if (voter == null || !voter.alive) continue;
            if (SKIP.equals(e.getValue())) {
                skips++;
            } else {
                PlayerData t = game.data.get(e.getValue());
                if (t != null && t.alive) counts.merge(e.getValue(), 1, Integer::sum);
            }
        }
        for (Player p : game.alivePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof Guis.Holder) p.closeInventory();
        }

        int top = 0;
        UUID topId = null;
        boolean tie = false;
        for (Map.Entry<UUID, Integer> en : counts.entrySet()) {
            int v = en.getValue();
            if (v > top) {
                top = v;
                topId = en.getKey();
                tie = false;
            } else if (v == top) {
                tie = true;
            }
        }

        StringBuilder sb = new StringBuilder("Votes: ");
        if (counts.isEmpty()) sb.append("none, ");
        for (Map.Entry<UUID, Integer> en : counts.entrySet()) {
            PlayerData t = game.data.get(en.getKey());
            sb.append(t == null ? "?" : t.name).append(" (").append(en.getValue()).append("), ");
        }
        sb.append("Skip (").append(skips).append(")");
        Bukkit.broadcast(Component.text(sb.toString(), NamedTextColor.GRAY));

        phase = Phase.RESULT;
        total = plugin.settings.resultSeconds();
        left = total;
        updateBar();

        if (topId != null && !tie && top > skips) {
            PlayerData ed = game.data.get(topId);
            Bukkit.broadcast(Component.text(ed.name + " was ejected.", NamedTextColor.RED, TextDecoration.BOLD));
            Player ej = Bukkit.getPlayer(topId);
            if (ej != null) game.eliminate(ej, DeathType.EJECTED);
            else game.eliminateOffline(ed, DeathType.EJECTED);
        } else {
            Bukkit.broadcast(Component.text("No one was ejected.", NamedTextColor.YELLOW));
        }
    }

    private void finish() {
        cleanup(true);
        if (game.state == GameState.MEETING) game.afterMeeting();
    }

    /** Called when a player is eliminated so they are not left sitting on a chair. */
    public void onPlayerGone(Player p) {
        ArmorStand st = seats.remove(p.getUniqueId());
        if (st != null) {
            st.removePassenger(p);
            st.remove();
        }
        votes.remove(p.getUniqueId());
    }

    /** Removes chairs, menus and the bar. With returnPlayers they go back to where they were. */
    public void cleanup(boolean returnPlayers) {
        if (seatTask != null) {
            seatTask.cancel();
            seatTask = null;
        }
        for (Map.Entry<UUID, ArmorStand> en : seats.entrySet()) {
            Player p = Bukkit.getPlayer(en.getKey());
            ArmorStand st = en.getValue();
            if (p != null) st.removePassenger(p);
            st.remove();
        }
        seats.clear();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof Guis.Holder) p.closeInventory();
            if (bar != null) p.hideBossBar(bar);
        }
        bar = null;
        for (PlayerData d : game.data.values()) {
            if (d.meetingReturn == null) continue;
            if (returnPlayers) {
                Player p = Bukkit.getPlayer(d.id);
                if (p != null) p.teleport(d.meetingReturn);
            }
            d.meetingReturn = null;
        }
        votes.clear();
        phase = Phase.NONE;
    }
}
