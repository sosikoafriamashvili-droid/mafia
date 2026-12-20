package com.impostor;

import org.bukkit.Location;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class PlayerData {
    public final UUID id;
    public final String name;
    public Role role = Role.INNOCENT;
    public boolean alive = true;
    public DeathType deathType;
    public int meetingsLeft;
    public long attackedUntil = 0;
    public boolean reviveUsed = false;
    public final Map<String, Long> cooldowns = new HashMap<>();

    // Detective mark (this player is the target)
    public int markSeconds = -1;      // -1 = not marked
    public int revealSeconds = 0;
    public UUID markedBy;
    public final Set<UUID> seenBy = new HashSet<>();

    // Meeting
    public Location meetingReturn;

    public PlayerData(UUID id, String name) {
        this.id = id;
        this.name = name;
    }
}
