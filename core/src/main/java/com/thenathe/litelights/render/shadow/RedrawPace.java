package com.thenathe.litelights.render.shadow;

/**
 * Spreads the redraws of a map that is drawn a number of times a second over the frames. They keep the number up where it
 * doesn't go into the frame rate evenly, and where there are fewer frames than that, each of them has a redraw.
 */
public final class RedrawPace {
    private boolean hasDrawn;
    private long nextNanos;
    private long frameNanos;

    /**
     * Call once in every frame.
     *
     * @param perSecond 0 for a map that is drawn in each frame
     * @return whether frames are so far apart that each one gets a redraw
     */
    public boolean coversEveryFrame(int perSecond, long now) {
        boolean isSlower = perSecond == 0 || hasDrawn && now - frameNanos >= interval(perSecond);
        frameNanos = now;
        return isSlower;
    }

    public boolean isDue(long now) {
        return !hasDrawn || now - nextNanos >= 0;
    }

    /** The map is drawn now, whether it was due or couldn't wait. */
    public void drawn(int perSecond, long now) {
        long interval = interval(perSecond);
        boolean isInTime = hasDrawn && now - nextNanos >= 0 && now - nextNanos < interval;
        nextNanos = (isInTime ? nextNanos : now) + interval;
        hasDrawn = true;
    }

    private static long interval(int perSecond) {
        return perSecond == 0 ? 0L : 1_000_000_000L / perSecond;
    }
}
