package com.thenathe.lightwork.engine.charts;

import com.thenathe.lightwork.api.FrameLog;
import com.thenathe.lightwork.engine.core.RowStatus;
import org.jspecify.annotations.Nullable;

/**
 * The breakdown for a report. While the chart is on the screen that is what the chart shows. Otherwise somebody has to ask for
 * it with {@link #prepare} a moment before, and only for as long is it measured. Render thread only.
 */
public final class GpuBreakdown {
    /** After the last time it was asked for. */
    private static final long KEEPS_MEASURING_NANOS = 2_000_000_000L;
    /** Fewer seconds are too much at the mercy of single frames. */
    private static final double ENOUGH_SECONDS = 0.5;

    private static boolean isAskedFor;
    private static long measuresUntil;

    private GpuBreakdown() {
    }

    /** Starts to measure, or goes on with it. */
    public static void prepare() {
        isAskedFor = true;
        measuresUntil = System.nanoTime() + KEEPS_MEASURING_NANOS;
    }

    static boolean isMeasuring() {
        if (isAskedFor && System.nanoTime() - measuresUntil > 0) {
            isAskedFor = false;
        }
        return isAskedFor || FrameLog.isOn() || GpuChart.isMeasuring();
    }

    /** Whether the chart is on the screen, so that it is measured without being asked for. */
    public static boolean isShown() {
        return GpuChart.isMeasuring();
    }

    public static boolean isReady() {
        return report().seconds() >= ENOUGH_SECONDS;
    }

    public static GpuReport report() {
        return GpuTimes.report();
    }

    /** Why nothing can be measured, or null if it can. */
    public static @Nullable String problem() {
        RowStatus status = ChartRows.GPU_BREAKDOWN.status();
        return status instanceof RowStatus.On || status instanceof RowStatus.Off ? null : status.describe();
    }
}
