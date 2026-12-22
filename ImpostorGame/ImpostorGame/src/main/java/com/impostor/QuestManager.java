package com.impostor;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Five shared quests. Anyone's progress counts for everyone; finishing all of them ends the game. */
public class QuestManager {
    public static class Quest {
        public final String id;
        public final String label;
        public final int goal;
        public int count = 0;

        Quest(String id, String label, int goal) {
            this.id = id;
            this.label = label;
            this.goal = Math.max(1, goal);
        }

        public boolean done() {
            return count >= goal;
        }
    }

    private final ImpostorPlugin plugin;
    private final GameManager game;
    private final List<Quest> quests = new ArrayList<>();
    private final List<String> lastEntries = new ArrayList<>();
    private final Set<Location> placedObsidian = new HashSet<>();
    private Objective objective;

    public QuestManager(ImpostorPlugin plugin, GameManager game) {
        this.plugin = plugin;
        this.game = game;
    }

    public List<Quest> all() {
        return quests;
    }

    public void reset() {
        Settings s = plugin.settings;
        quests.clear();
        lastEntries.clear();
        placedObsidian.clear();
        quests.add(new Quest("hoes", "Craft diamond hoes", s.questGoal("hoes", 5, 1)));
        quests.add(new Quest("zombies", "Kill zombies", s.questGoal("zombies", 65, 2)));
        quests.add(new Quest("skeletons", "Kill skeletons", s.questGoal("skeletons", 50, 2)));
        quests.add(new Quest("spiders", "Kill spiders", s.questGoal("spiders", 45, 2)));
        quests.add(new Quest("obsidian", "Mine obsidian", s.questGoal("obsidian", 64, 2)));
    }

    public int doneCount() {
        int n = 0;
        for (Quest q : quests) {
            if (q.done()) n++;
        }
        return n;
    }

    public int total() {
        return quests.size();
    }

    public float fraction() {
        int goal = 0;
        int have = 0;
        for (Quest q : quests) {
            goal += q.goal;
            have += Math.min(q.count, q.goal);
        }
        return goal == 0 ? 0f : have / (float) goal;
    }

    public boolean allDone() {
        return !quests.isEmpty() && doneCount() == quests.size();
    }

    public boolean isPlacedObsidian(Location blockLocation) {
        return placedObsidian.contains(blockLocation);
    }

    public void markPlacedObsidian(Location blockLocation) {
        placedObsidian.add(blockLocation);
    }

    public void unmarkPlacedObsidian(Location blockLocation) {
        placedObsidian.remove(blockLocation);
    }

    // ------------------------------------------------------------------ sidebar

    public void showSidebar() {
        Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
        Objective old = sb.getObjective("impostor_quests");
        if (old != null) old.unregister();
        objective = sb.registerNewObjective("impostor_quests", Criteria.DUMMY,
                Component.text("Quests", NamedTextColor.GOLD));
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);
        refresh();
    }

    public void hideSidebar() {
        Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
        Objective old = sb.getObjective("impostor_quests");
        if (old != null) old.unregister();
        objective = null;
        lastEntries.clear();
        placedObsidian.clear();
    }

    private void refresh() {
        if (objective == null) return;
        Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
        for (String e : lastEntries) sb.resetScores(e);
        lastEntries.clear();
        for (Quest q : quests) {
            String line = (q.done() ? "\u00a7a\u2714 " : "\u00a7f") + q.label + " /" + q.goal;
            objective.getScore(line).setScore(q.count);
            lastEntries.add(line);
        }
    }

    public List<String> summaryLines() {
        List<String> lines = new ArrayList<>();
        for (Quest q : quests) {
            lines.add((q.done() ? "[done] " : "") + q.label + ": " + q.count + "/" + q.goal);
        }
        return lines;
    }

    // ------------------------------------------------------------------ progress

    public void add(String id, int amount) {
        if (game.state != GameState.ACTIVE || amount <= 0) return;
        for (Quest q : quests) {
            if (!q.id.equals(id)) continue;
            if (q.done()) return;
            q.count = Math.min(q.goal, q.count + amount);
            refresh();
            game.updateTimerBar();
            if (q.done()) {
                Bukkit.broadcast(Component.text("Quest complete: " + q.label + "!", NamedTextColor.GOLD));
            }
            if (allDone()) {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (game.state != GameState.IDLE) {
                        game.end(GameManager.Winner.INNOCENTS, "All quests are complete!");
                    }
                });
            }
            return;
        }
    }
}
