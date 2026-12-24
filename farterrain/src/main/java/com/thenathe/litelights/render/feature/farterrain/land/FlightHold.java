package com.thenathe.litelights.render.feature.farterrain.land;

/**
 * Whether seed generation keeps to one worker for now: while the camera flies fast, or while many
 * chunks wait to be stored. Both mean the game has land of its own to load, build and store, and
 * land predicted ahead of a fast flight is soon left behind. One worker and not none, so the fill
 * never stops.
 */
final class FlightHold {
    /** Blocks a second, level: past flying in creative (11) and about its sprint (22), so an elytra or a sprint in the air. */
    static final double FAST = 20.0;
    /** Further than this in one reading is a teleport, not a flight. */
    private static final double JUMP_BLOCKS = 256.0;
    /** Chunks waiting for the store before the fill makes way: half of what may wait (FarLandSession.MAX_WAITING_COPIES). */
    static final int MANY_WAITING = 128;
    private static final long READING_MILLIS = 500L;
    /** How long the hold outlasts its cause, so slowing for a turn doesn't bring every worker back. */
    static final long LINGER_MILLIS = 2_000L;

    private double lastX = Double.NaN;
    private double lastZ;
    private long lastReading;
    private long heldUntil;

    /** Once a frame; returns whether the fill is held back. */
    boolean step(double x, double z, int chunksWaiting, long now) {
        if (chunksWaiting >= MANY_WAITING) {
            heldUntil = now + LINGER_MILLIS;
        }
        if (Double.isNaN(lastX) || now - lastReading >= READING_MILLIS) {
            double moved = Double.isNaN(lastX) ? 0.0 : Math.hypot(x - lastX, z - lastZ);
            double seconds = (now - lastReading) / 1000.0;
            if (moved < JUMP_BLOCKS && moved > FAST * seconds) {
                heldUntil = now + LINGER_MILLIS;
            }
            lastX = x;
            lastZ = z;
            lastReading = now;
        }
        return now < heldUntil;
    }
}
