package com.thenathe.vibrancyvulkanized.render;

/** The most of something that was needed lately, so that a texture made for a crowd can shrink once the crowd has been gone for a while. */
public final class RecentPeak {
    /** The peak is remembered for at least this long, and at most twice as long. */
    public static final long WINDOW_NANOS = 10_000_000_000L;

    private int before;
    private int now;
    private long windowStart;
    private boolean started;

    /** Takes in what is needed in this frame, returns the most that was needed lately. */
    public int step(int needed, long nanos) {
        if (!started || nanos - windowStart >= WINDOW_NANOS) {
            before = started ? now : needed;
            now = 0;
            windowStart = nanos;
            started = true;
        }

        now = Math.max(now, needed);
        return Math.max(before, now);
    }
}
