package com.impostor;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

public class QuestCommand implements CommandExecutor {
    private final ImpostorPlugin plugin;

    public QuestCommand(ImpostorPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        GameManager g = plugin.game;
        if (g.state != GameState.ACTIVE && g.state != GameState.MEETING) {
            sender.sendMessage(Component.text("Quests start when the round begins.", NamedTextColor.GRAY));
            return true;
        }
        sender.sendMessage(Component.text("Quests (" + g.quests.doneCount() + "/" + g.quests.total() + " done):", NamedTextColor.GOLD));
        for (String line : g.quests.summaryLines()) {
            sender.sendMessage(Component.text(" - " + line, NamedTextColor.YELLOW));
        }
        return true;
    }
}
