package com.impostor.voice;

import com.impostor.ImpostorPlugin;
import com.impostor.VoiceHook;
import de.maxhenkel.voicechat.api.BukkitVoicechatService;
import de.maxhenkel.voicechat.api.Group;
import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.PlayerConnectedEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import org.bukkit.Bukkit;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Puts dead / ejected players into an isolated Simple Voice Chat group:
 * they hear only each other, and the living cannot hear them.
 * Only compiled when building with -PwithVoice.
 */
public class SvcVoiceHook implements VoicechatPlugin, VoiceHook {
    private final ImpostorPlugin plugin;
    private VoicechatServerApi api;
    private Group deadGroup;
    private final Set<UUID> dead = ConcurrentHashMap.newKeySet();

    public SvcVoiceHook(ImpostorPlugin plugin) {
        this.plugin = plugin;
        BukkitVoicechatService service = Bukkit.getServicesManager().load(BukkitVoicechatService.class);
        if (service != null) service.registerPlugin(this);
    }

    @Override
    public String getPluginId() {
        return "impostor_game";
    }

    @Override
    public void initialize(VoicechatApi voicechatApi) {
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(VoicechatServerStartedEvent.class, e -> api = e.getVoicechat());
        registration.registerEvent(PlayerConnectedEvent.class, e -> {
            VoicechatConnection c = e.getConnection();
            if (c != null && dead.contains(c.getPlayer().getUuid())) c.setGroup(group());
        });
    }

    private Group group() {
        if (deadGroup == null && api != null) {
            deadGroup = api.groupBuilder()
                    .setPersistent(false)
                    .setName("Dead")
                    .setType(Group.Type.ISOLATED)
                    .build();
        }
        return deadGroup;
    }

    @Override
    public void setDead(UUID id, boolean isDead) {
        if (isDead) dead.add(id);
        else dead.remove(id);
        if (api == null) return;
        VoicechatConnection c = api.getConnectionOf(id);
        if (c == null) return;
        c.setGroup(isDead ? group() : null);
    }

    @Override
    public void clearAll() {
        if (api != null) {
            for (UUID id : dead) {
                VoicechatConnection c = api.getConnectionOf(id);
                if (c != null) c.setGroup(null);
            }
        }
        dead.clear();
        deadGroup = null;
    }
}
