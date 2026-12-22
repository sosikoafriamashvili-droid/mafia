package com.impostor;

import org.bukkit.NamespacedKey;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

public class ImpostorPlugin extends JavaPlugin {
    public Settings settings;
    public ArenaData arena;
    public GameManager game;
    public VoiceHook voice = new VoiceHook.None();
    public NamespacedKey specKey;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        Items.init(this);
        specKey = new NamespacedKey(this, "spectating");
        settings = new Settings(this);
        arena = new ArenaData(this);
        arena.load();
        game = new GameManager(this);
        loadVoice();

        getServer().getPluginManager().registerEvents(new GameListener(this), this);
        getServer().getPluginManager().registerEvents(new ChatListener(this), this);
        getServer().getPluginManager().registerEvents(new QuestListener(this), this);

        GameCommand gameCommand = new GameCommand(this);
        getCommand("game").setExecutor(gameCommand);
        getCommand("game").setTabCompleter(gameCommand);
        getCommand("vote").setExecutor(new VoteCommand(this));
        getCommand("quests").setExecutor(new QuestCommand(this));
        getLogger().info("ImpostorGame enabled.");
    }

    @Override
    public void onDisable() {
        if (game != null && game.state != GameState.IDLE) game.shutdown();
    }

    /** Loads the Simple Voice Chat bridge if the plugin is installed and was compiled in. */
    private void loadVoice() {
        Plugin svc = getServer().getPluginManager().getPlugin("voicechat");
        if (svc == null) {
            getLogger().info("Simple Voice Chat not found: dead players will not get a separate voice group.");
            return;
        }
        try {
            Class<?> c = Class.forName("com.impostor.voice.SvcVoiceHook");
            voice = (VoiceHook) c.getConstructor(ImpostorPlugin.class).newInstance(this);
            getLogger().info("Simple Voice Chat hooked: dead players get their own voice group.");
        } catch (ClassNotFoundException e) {
            getLogger().info("Simple Voice Chat found, but this jar was built without voice support (see README).");
        } catch (Throwable t) {
            getLogger().warning("Could not hook Simple Voice Chat: " + t);
        }
    }
}
