package com.thenathe.litelights.report;

/**
 * How long the last frames took, for the report that is copied from the settings screen or by its key (ReportText).
 * A frame counts while a world is shown, with or without a screen over it, from the start of one frame to the start
 * of the next: the settings screen is where rows are tried, so its frames are wanted. Only the render thread writes
 * and reads.
 */
public final class FrameTimes {
    /** Two seconds at 2,000 frames a second. */
    private static final int KEPT = 4096;
    private static final FrameTimes INSTANCE = new FrameTimes();

    private final long[] nanos = new long[KEPT];
    private int next;
    private int count;
    private long frameStart;
    private boolean frameCounts;
    private long lastEnd;

    /** The frames, oldest first, and when the last of them ended ({@code System.nanoTime}; 0 with no frames). */
    public record Sample(long[] nanos, long endedAt) {
    }

    public static FrameTimes get() {
        return INSTANCE;
    }

    /** At the start of every frame. {@code counts} is whether the frame that starts does: whether a world is shown. */
    public void frameStarting(long now, boolean counts) {
        if (frameCounts && counts) {
            nanos[next] = now - frameStart;
            next = (next + 1) % KEPT;
            count = Math.min(count + 1, KEPT);
            lastEnd = now;
        }
        frameStart = now;
        frameCounts = counts;
    }

    /** The newest frames that together took no longer than {@code spanNanos}. */
    public Sample last(long spanNanos) {
        int taken = 0;
        long total = 0;
        while (taken < count) {
            long frame = nanos[Math.floorMod(next - 1 - taken, KEPT)];
            if (total + frame > spanNanos) {
                break;
            }
            total += frame;
            taken++;
        }
        long[] frames = new long[taken];
        for (int i = 0; i < taken; i++) {
            frames[i] = nanos[Math.floorMod(next - taken + i, KEPT)];
        }
        return new Sample(frames, lastEnd);
    }
}
