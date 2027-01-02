package com.thenathe.lightwork.engine.client;

import com.thenathe.lightwork.engine.core.Counter;

/** Lets a few explosions be heard each tick. A chain of TNT starts hundreds of the same sound, more than the game can play. */
public final class ExplosionSounds {
    private static final Counter PLAYED = Counter.of("client.explosion_sound_cap.played");
    private static final Counter SKIPPED = Counter.of("client.explosion_sound_cap.skipped");

    private long tick = Long.MIN_VALUE;
    private int played;

    public boolean isHeard(long gameTime) {
        if (!ClientRows.EXPLOSION_SOUND_CAP.isActive()) {
            return true;
        }
        boolean isHeard = isHeard(gameTime, ClientRows.EXPLOSION_SOUNDS_PER_TICK.get());
        (isHeard ? PLAYED : SKIPPED).add();
        return isHeard;
    }

    boolean isHeard(long gameTime, int limit) {
        if (gameTime != tick) {
            tick = gameTime;
            played = 0;
        }
        return played++ < limit;
    }
}
