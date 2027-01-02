package com.thenathe.litelights.api;

import java.util.function.LongSupplier;

/**
 * How long new land may keep the render thread busy in one frame. Everything that has to be done there because chunks or
 * sections came in takes its time from the one budget, so that a frame in which a lot arrives isn't held up by all of it at once.
 *
 * <p>What doesn't fit is carried over, but never for more than {@link #MOST_FRAMES_WAITING} frames: each job also does a
 * {@link Part#hasRoom least number} of things whatever the time, which is enough to get through all that waits by then. Things
 * the player did, and anything that can't be drawn without, don't belong in here. All of it is on the render thread.
 */
public final class ArrivalBudget {
    /** Nothing waits for more frames than this. */
    public static final int MOST_FRAMES_WAITING = 8;
    /** Of the time frames usually take. */
    private static final double SHARE = 0.08;
    static final long LEAST_NANOS = 400_000L;
    static final long MOST_NANOS = 1_500_000L;
    /** A longer gap is a pause or a hitch and says nothing about the frames. */
    private static final long GAP_NANOS = 250_000_000L;
    /** Each frame moves the usual time by this much of the difference. */
    private static final double FOLLOW = 0.05;

    private static final ArrivalBudget SHARED = new ArrivalBudget(System::nanoTime);

    private final LongSupplier clock;
    private double usualNanos = 16_000_000;
    private long lastFrame;
    private int frame;
    private long left = LEAST_NANOS;

    ArrivalBudget(LongSupplier clock) {
        this.clock = clock;
    }

    /** The one that all modules take their time from. */
    public static ArrivalBudget shared() {
        return SHARED;
    }

    public void frameStarted() {
        long now = clock.getAsLong();
        long took = now - lastFrame;

        if (frame > 0 && took < GAP_NANOS) {
            usualNanos += (took - usualNanos) * FOLLOW;
        }

        lastFrame = now;
        frame++;
        left = Math.clamp((long) (usualNanos * SHARE), LEAST_NANOS, MOST_NANOS);
    }

    /** Counts the frames, to remember since when something waits. */
    public int frame() {
        return frame;
    }

    /** Whether something that waits since then can't wait any longer, for a job that doesn't go by what came first. */
    public boolean isOverdue(int since) {
        return frame - since >= MOST_FRAMES_WAITING;
    }

    /** What is left of this frame's time, in nanoseconds, or 0. */
    public long left() {
        return Math.max(0L, left);
    }

    /** For work that keeps to a time of its own: what it took isn't there for others any more. */
    public void spend(long nanos) {
        left -= nanos;
    }

    /**
     * Starts one job's part of the frame. It gets half of the time that is left, so that there is some for the jobs after it.
     *
     * @param waiting how many things wait
     * @param since the {@link #frame()} in which the first of them came
     */
    public Part begin(int waiting, int since) {
        int framesLeft = Math.max(1, MOST_FRAMES_WAITING - (frame - since));
        return new Part((waiting + framesLeft - 1) / framesLeft, left() / 2);
    }

    /** One job's part of a frame, from {@link #begin} until it is closed. */
    public final class Part implements AutoCloseable {
        private final int least;
        private final long nanos;
        private final long started = clock.getAsLong();
        private int done;

        private Part(int least, long nanos) {
            this.least = least;
            this.nanos = nanos;
        }

        /** Whether there is room for one thing more. Called before each, and true for those that can't wait any longer. */
        public boolean hasRoom() {
            if (done >= least && clock.getAsLong() - started >= nanos) {
                return false;
            }

            done++;
            return true;
        }

        @Override
        public void close() {
            spend(clock.getAsLong() - started);
        }
    }
}
