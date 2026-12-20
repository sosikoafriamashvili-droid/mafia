package com.impostor;

import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

public class ChatListener implements Listener {
    private final ImpostorPlugin plugin;

    public ChatListener(ImpostorPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        GameManager g = plugin.game;
        if (g.state == GameState.IDLE) return;
        Player p = e.getPlayer();
        PlayerData d = g.data.get(p.getUniqueId());
        boolean dead = d == null || !d.alive;

        if (dead) {
            // Dead and ejected players can only talk to each other.
            e.viewers().removeIf(a -> {
                if (a instanceof Player v) {
                    PlayerData vd = g.data.get(v.getUniqueId());
                    return vd != null && vd.alive;
                }
                return false;
            });
            e.renderer(ChatRenderer.viewerUnaware((source, name, message) ->
                    Component.text("[DEAD] ", NamedTextColor.GRAY)
                            .append(name)
                            .append(Component.text(": ", NamedTextColor.GRAY))
                            .append(message)));
            return;
        }

        if (g.state == GameState.MEETING) return;
        if (g.state == GameState.SAFE && plugin.settings.chatInSafePhase()) return;

        e.setCancelled(true);
        p.sendMessage(Component.text("Chat is locked. You can talk during emergency meetings.", NamedTextColor.RED));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        GameManager g = plugin.game;
        if (g.state == GameState.IDLE) return;
        Player p = e.getPlayer();
        if (p.hasPermission("impostor.admin")) return;
        PlayerData d = g.data.get(p.getUniqueId());
        boolean dead = d == null || !d.alive;
        if (!dead && g.state == GameState.SAFE && plugin.settings.chatInSafePhase()) return;

        String msg = e.getMessage().trim();
        if (msg.startsWith("/")) msg = msg.substring(1);
        String label = msg.split("\\s+")[0].toLowerCase();
        int colon = label.indexOf(':');
        if (colon >= 0) label = label.substring(colon + 1);
        if (plugin.settings.blockedCommands().contains(label)) {
            e.setCancelled(true);
            p.sendMessage(Component.text("That command is disabled during the game.", NamedTextColor.RED));
        }
    }
}
