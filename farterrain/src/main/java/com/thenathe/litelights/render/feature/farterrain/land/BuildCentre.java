package com.thenathe.litelights.render.feature.farterrain.land;

/**
 * The point far land is built round, which isn't always the camera. How finely a tile is wanted goes by its distance from
 * here, so while this stays, no new land is wanted.
 *
 * <ul>
 * <li>It hangs behind the camera as on a rope: it stays until the camera is further away than the slack, and is then
 * pulled along by as much as is missing. Walking about in one place wants nothing new, wherever in the circle that is,
 * and a journey moves it as smoothly as the camera.</li>
 * <li>While the camera moves fast it goes ahead of it instead, so the land the player will reach comes first. Once it
 * slows down this is put where it is, with the whole slack round it again.</li>
 * </ul>
 */
final class BuildCentre {
    /** Blocks a second, level: past flying in creative (11) and about its sprint (22), so an elytra, a sprint in the air or a boat on ice. */
    static final double FAST = 20.0;
    /** Not fast again until under this, so speed that comes and goes round the limit doesn't switch every moment. */
    static final double NO_LONGER_FAST = 12.0;
    /** And until it was under it this long: slowing for a turn is no landing. */
    static final long LINGER_MILLIS = 2_000L;
    /** While fast, this far ahead of the camera: the time land takes to be predicted and shown... */
    private static final double LEAD_SECONDS = 3.0;
    /** ...but no further than this, or the land beside the camera would go coarser. */
    static final double MOST_LEAD = 128.0;
    /** Further than this in one reading is a teleport, not a flight. */
    private static final double JUMP_BLOCKS = 256.0;
    private static final long READING_MILLIS = 500L;

    private double x = Double.NaN;
    private double z;
    private double readX;
    private double readZ;
    private long readAt;
    private double speedX;
    private double speedZ;
    private boolean fast;
    private long fastUntil;

    /**
     * Once a frame; {@code slack} is how far the camera may go from here before this moves, {@code goesAhead} whether it
     * goes ahead of a camera that moves fast.
     */
    void step(double cameraX, double cameraZ, double slack, boolean goesAhead, long now) {
        if (Double.isNaN(x)) {
            place(cameraX, cameraZ, now);
            return;
        }
        if (Math.hypot(cameraX - readX, cameraZ - readZ) > JUMP_BLOCKS) {
            place(cameraX, cameraZ, now);
            return;
        }
        boolean wasFast = fast;
        if (now - readAt >= READING_MILLIS) {
            readSpeed(cameraX, cameraZ, now);
        }
        if (fast && goesAhead) {
            double speed = Math.hypot(speedX, speedZ);
            double lead = speed == 0.0 ? 0.0 : Math.min(LEAD_SECONDS, MOST_LEAD / speed);
            x = cameraX + speedX * lead;
            z = cameraZ + speedZ * lead;
            return;
        }
        if (wasFast && !fast) {
            x = cameraX;
            z = cameraZ;
            return;
        }
        double away = Math.hypot(cameraX - x, cameraZ - z);
        if (away > slack) {
            double pulled = (away - slack) / away;
            x += (cameraX - x) * pulled;
            z += (cameraZ - z) * pulled;
        }
    }

    private void place(double cameraX, double cameraZ, long now) {
        x = cameraX;
        z = cameraZ;
        readX = cameraX;
        readZ = cameraZ;
        readAt = now;
        speedX = 0.0;
        speedZ = 0.0;
        fast = false;
    }

    private void readSpeed(double cameraX, double cameraZ, long now) {
        double seconds = (now - readAt) / 1000.0;
        double nowX = (cameraX - readX) / seconds;
        double nowZ = (cameraZ - readZ) / seconds;
        readX = cameraX;
        readZ = cameraZ;
        readAt = now;
        double speed = Math.hypot(nowX, nowZ);
        if (speed > (fast ? NO_LONGER_FAST : FAST)) {
            fast = true;
            fastUntil = now + LINGER_MILLIS;
            speedX = nowX;
            speedZ = nowZ;
        } else if (now >= fastUntil) {
            fast = false;
        }
    }

    double x() {
        return x;
    }

    double z() {
        return z;
    }

    boolean movingFast() {
        return fast;
    }

    /** How far this is from the camera, across the ground. */
    double from(double cameraX, double cameraZ) {
        return Math.hypot(cameraX - x, cameraZ - z);
    }
}
