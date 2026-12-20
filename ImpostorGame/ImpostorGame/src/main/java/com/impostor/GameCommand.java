package com.impostor;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class GameCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBS = List.of("start", "stop", "addseat", "clearseats", "seats",
            "setlobby", "setborder", "clearborder", "forcerole", "status");

    private final ImpostorPlugin plugin;

    public GameCommand(ImpostorPlugin plugin) {
        this.plugin = plugin;
    }

    private void say(CommandSender s, String text) {
        s.sendMessage(Component.text(text, NamedTextColor.YELLOW));
    }

    private void err(CommandSender s, String text) {
        s.sendMessage(Component.text(text, NamedTextColor.RED));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            say(sender, "Usage: /game <" + String.join("|", SUBS) + ">");
            return true;
        }
        GameManager g = plugin.game;
        ArenaData arena = plugin.arena;
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "start" -> {
                boolean test = args.length > 1 && args[1].equalsIgnoreCase("test");
                String e = g.start(test);
                if (e != null) err(sender, e);
            }
            case "stop" -> {
                if (g.state == GameState.IDLE) err(sender, "No game is running.");
                else g.end(GameManager.Winner.NONE);
            }
            case "addseat" -> {
                if (!(sender instanceof Player p)) {
                    err(sender, "Players only.");
                    return true;
                }
                arena.seats.add(p.getLocation().clone());
                arena.save();
                say(sender, "Seat #" + arena.seats.size() + " saved at your position and direction.");
            }
            case "clearseats" -> {
                arena.seats.clear();
                arena.save();
                say(sender, "All seats removed.");
            }
            case "seats" -> say(sender, arena.seats.size() + " seat(s) saved.");
            case "setlobby" -> {
                if (!(sender instanceof Player p)) {
                    err(sender, "Players only.");
                    return true;
                }
                arena.lobby = p.getLocation().clone();
                arena.save();
                say(sender, "Lobby set. Players are sent here when a game ends.");
            }
            case "setborder" -> {
                if (!(sender instanceof Player p) || args.length < 2) {
                    err(sender, "Stand in the centre of your map and use /game setborder <size in blocks>.");
                    return true;
                }
                try {
                    double size = Double.parseDouble(args[1]);
                    arena.borderCenter = p.getLocation().clone();
                    arena.borderSize = size;
                    arena.save();
                    say(sender, "World border will be " + size + " blocks wide, centred here, during games.");
                } catch (NumberFormatException ex) {
                    err(sender, "That is not a number.");
                }
            }
            case "clearborder" -> {
                arena.borderSize = 0;
                arena.borderCenter = null;
                arena.save();
                say(sender, "Game border removed.");
            }
            case "forcerole" -> {
                if (args.length < 3) {
                    err(sender, "Usage: /game forcerole <player> <role>");
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                Role role = Role.parse(args[2]);
                if (target == null || role == null) {
                    err(sender, "Unknown player or role (innocent, impostor, detective, medic, hero).");
                    return true;
                }
                say(sender, g.forceRole(target, role));
            }
            case "status" -> {
                for (String line : g.statusLines()) say(sender, line);
            }
            default -> say(sender, "Usage: /game <" + String.join("|", SUBS) + ">");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String s : SUBS) {
                if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
            }
        } else if (args.length == 2 && args[0].equalsIgnoreCase("start")) {
            out.add("test");
        } else if (args.length == 2 && args[0].equalsIgnoreCase("forcerole")) {
            for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
        } else if (args.length == 3 && args[0].equalsIgnoreCase("forcerole")) {
            for (Role r : Role.values()) out.add(r.name().toLowerCase(Locale.ROOT));
        }
        return out;
    }
}
