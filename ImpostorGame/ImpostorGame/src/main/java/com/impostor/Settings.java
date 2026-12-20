package com.impostor;

import org.bukkit.configuration.file.FileConfiguration;

import java.util.List;

public class Settings {
    private final ImpostorPlugin plugin;
    /** Test mode shortens every timer so features can be checked quickly. */
    public boolean test = false;

    public Settings(ImpostorPlugin plugin) {
        this.plugin = plugin;
    }

    private FileConfiguration c() {
        return plugin.getConfig();
    }

    private int i(String path, int def, int testVal) {
        return test ? testVal : c().getInt(path, def);
    }

    private int i(String path, int def) {
        return c().getInt(path, def);
    }

    private double d(String path, double def) {
        return c().getDouble(path, def);
    }

    private boolean b(String path, boolean def) {
        return c().getBoolean(path, def);
    }

    public boolean winChecks() {
        return !test;
    }

    public int minPlayers() {
        return test ? 1 : i("min-players", 6);
    }

    public int impostorCount() {
        return i("impostors", 2);
    }

    public int medicMinPlayers() {
        return test ? 1 : i("medic-min-players", 6);
    }

    public boolean medicEnabled() {
        return true;
    }

    public boolean clearInventoryOnStart() {
        return b("clear-inventory-on-start", false);
    }

    public boolean chatInSafePhase() {
        return b("chat-in-safe-phase", true);
    }

    public GameManager.Winner timeoutWinner() {
        String s = c().getString("timeout-winner", "impostors");
        return "innocents".equalsIgnoreCase(s) ? GameManager.Winner.INNOCENTS : GameManager.Winner.IMPOSTORS;
    }

    public boolean innocentFriendlyFire() {
        return b("innocents-can-hurt-innocents", true);
    }

    public int safeSeconds() {
        return i("safe-phase-seconds", 600, 15);
    }

    public int roundSeconds() {
        return i("round-seconds", 2700, 900);
    }

    public List<String> blockedCommands() {
        return c().getStringList("blocked-commands");
    }

    // Meetings
    public int meetingsPerPlayer() {
        return i("meeting.per-player", 2);
    }

    public int discussionSeconds() {
        return i("meeting.discussion-seconds", 120, 10);
    }

    public int votingSeconds() {
        return i("meeting.voting-seconds", 60, 15);
    }

    public int resultSeconds() {
        return i("meeting.result-seconds", 6, 4);
    }

    public int meetingCooldown() {
        return i("meeting.cooldown-seconds", 60, 3);
    }

    public double seatYOffset() {
        return d("meeting.seat-y-offset", -0.5);
    }

    public boolean revealCaller() {
        return b("meeting.reveal-caller", false);
    }

    // Combat
    public double impostorDamage() {
        return d("combat.impostor-damage", 7.0);
    }

    public int attackLockSeconds() {
        return i("combat.attack-lock-seconds", 10);
    }

    // Impostor abilities
    public int invisDuration() {
        return i("impostor.invisibility.duration", 30);
    }

    public int invisCooldown() {
        return i("impostor.invisibility.cooldown", 60, 10);
    }

    public int blindDuration() {
        return i("impostor.blind.duration", 8);
    }

    public int blindCooldown() {
        return i("impostor.blind.cooldown", 30, 5);
    }

    public double blindRange() {
        return d("impostor.blind.range", 4.5);
    }

    public int speedDuration() {
        return i("impostor.speed.duration", 90);
    }

    public int speedCooldown() {
        return i("impostor.speed.cooldown", 300, 20);
    }

    public int speedAmplifier() {
        return i("impostor.speed.amplifier", 1);
    }

    // Detective
    public int detectiveArrows() {
        return i("detective.arrows", 3);
    }

    public int markDelay() {
        return i("detective.mark-delay-seconds", 180, 15);
    }

    public int revealSeconds() {
        return i("detective.reveal-seconds", 15);
    }

    public double revealRadius() {
        return d("detective.reveal-radius", 15.0);
    }

    public boolean detectiveFeedback() {
        return b("detective.feedback", true);
    }

    // Medic
    public int reviveSeconds() {
        return i("medic.revive-seconds", 180, 20);
    }

    public double moveTolerance() {
        return d("medic.move-tolerance", 1.5);
    }

    public int reviveRetryCooldown() {
        return i("medic.retry-cooldown-seconds", 20, 3);
    }
}
