package com.thenathe.lightwork.engine.charts;

import java.util.Arrays;

/**
 * The parts' times, put together to an average that can be read: over the last second, and new twice in it. Render thread
 * only.
 */
final class GpuTimes {
    private static final long HALF_A_SECOND = 500_000_000L;
    private static final double NANOS_IN_A_MILLISECOND = 1.0e6;
    private static final double NANOS_IN_A_SECOND = 1.0e9;

    /** The sums of the frames in half a second, by the index of a part. */
    private static final class Half {
        private double[] nanos = new double[128];
        private int frames;
        private long begun;

        private void add(GpuPart part, double time) {
            if (part.index() >= nanos.length) {
                nanos = Arrays.copyOf(nanos, Math.max(nanos.length * 2, part.index() + 1));
            }
            nanos[part.index()] += time;
        }

        private double of(GpuPart part) {
            return part.index() < nanos.length ? nanos[part.index()] : 0.0;
        }

        private void clear() {
            Arrays.fill(nanos, 0.0);
            frames = 0;
        }
    }

    private static Half before = new Half();
    private static Half now = new Half();
    private static GpuReport report = GpuReport.NOTHING;

    private GpuTimes() {
    }

    static GpuReport report() {
        return report;
    }

    /** @param parts what was open from each time on; what follows the last isn't the frame's any more */
    static void add(GpuPart[] parts, long[] times, double period, long frame) {
        add(parts, times, period, frame, System.nanoTime());
    }

    static void add(GpuPart[] parts, long[] times, double period, long frame, long clock) {
        if (now.frames == 0) {
            now.begun = clock;
        }
        for (int index = 0; index + 1 < times.length; index++) {
            now.add(parts[index], Math.max(0L, times[index + 1] - times[index]) * period);
        }
        now.frames++;
        if (clock - now.begun >= HALF_A_SECOND || report == GpuReport.NOTHING) {
            finishHalf(frame, clock);
        }
    }

    private static void finishHalf(long lastFrame, long clock) {
        double[] millis = new double[GpuPart.all().size()];
        int frames = before.frames + now.frames;
        for (GpuPart part : GpuPart.all()) {
            millis[part.index()] = (before.of(part) + now.of(part)) / frames / NANOS_IN_A_MILLISECOND;
        }
        long begun = before.frames > 0 ? before.begun : now.begun;
        report = new GpuReport(millis, frames, (clock - begun) / NANOS_IN_A_SECOND, lastFrame);
        Half oldest = before;
        before = now;
        now = oldest;
        now.clear();
    }

    static void forget() {
        before.clear();
        now.clear();
        report = GpuReport.NOTHING;
    }
}
