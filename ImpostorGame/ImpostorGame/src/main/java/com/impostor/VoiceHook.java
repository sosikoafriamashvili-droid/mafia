package com.impostor;

import java.util.UUID;

/** Optional bridge to Simple Voice Chat. The default does nothing. */
public interface VoiceHook {
    void setDead(UUID id, boolean dead);

    void clearAll();

    class None implements VoiceHook {
        @Override
        public void setDead(UUID id, boolean dead) {
        }

        @Override
        public void clearAll() {
        }
    }
}
