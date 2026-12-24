package com.thenathe.litelights.render.feature.weather;

/**
 * Lets a search that finds nothing rest. Drips and wall streaks are looked for in random columns
 * every tick, and on open land there is no eave or wall to find: after two seconds of nothing the
 * search runs one tick in five, until it finds something or the camera has moved on.
 */
final class SearchRest {
    static final int PATIENCE = 40;
    static final int RESTING_INTERVAL = 5;
    private static final double MOVED_ON = 4.0;

    private int emptySearches;
    private int restedTicks;
    private double x;
    private double z;

    /** Asked once a tick, with the camera's position. */
    boolean searchNow(double cameraX, double cameraZ) {
        if (Math.abs(cameraX - x) > MOVED_ON || Math.abs(cameraZ - z) > MOVED_ON) {
            x = cameraX;
            z = cameraZ;
            emptySearches = 0;
        }
        if (emptySearches < PATIENCE) {
            return true;
        }
        restedTicks++;
        if (restedTicks < RESTING_INTERVAL) {
            return false;
        }
        restedTicks = 0;
        return true;
    }

    /** What a search came to. One without attempts (a drizzle, nothing left in the budget) says nothing. */
    void searched(int attempts, int found) {
        if (found > 0) {
            emptySearches = 0;
        } else if (attempts > 0) {
            emptySearches++;
        }
    }
}
