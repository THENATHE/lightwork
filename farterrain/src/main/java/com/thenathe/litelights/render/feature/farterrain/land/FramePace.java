package com.thenathe.litelights.render.feature.farterrain.land;

/**
 * How long far terrain's work on the render thread may take in this frame: a share of what frames
 * have taken lately, so slow frames, of which there are fewer, do more each. Whoever asks does at
 * least one piece of work whatever is left, so land always goes on arriving.
 */
final class FramePace {
    private static final double SHARE = 0.05;
    static final long LEAST_NANOS = 300_000L;
    static final long MOST_NANOS = 2_000_000L;
    /** A longer gap is a pause or a hitch and says nothing about the frames. */
    static final long GAP_NANOS = 250_000_000L;
    /** Each frame moves the usual time by this much of the difference. */
    private static final double FOLLOW = 0.05;

    private double usualNanos = 16_000_000;
    private long lastFrame;
    private boolean started;

    void frame(long now) {
        long took = now - lastFrame;
        if (started && took < GAP_NANOS) {
            usualNanos += (took - usualNanos) * FOLLOW;
        }
        lastFrame = now;
        started = true;
    }

    /** Whether frames are being drawn, or else nothing would do what waits for the next one. */
    boolean running(long now) {
        return started && now - lastFrame < GAP_NANOS;
    }

    long budgetNanos() {
        return Math.clamp((long) (usualNanos * SHARE), LEAST_NANOS, MOST_NANOS);
    }
}
