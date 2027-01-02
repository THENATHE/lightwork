package com.thenathe.lightwork.engine.profiler;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A stretch of work whose time is added up, such as one server tick. Time whole groups and never single items. While the
 * profiler sleeps, {@link #begin} and {@link #end} are one check each.
 *
 * <pre>
 * long begun = STAGE.begin();
 * try {
 *     work();
 * } finally {
 *     STAGE.end(begun);
 * }
 * </pre>
 */
public final class Stage {
    /** Since the last {@link #take}. */
    public record Times(long count, long totalNanos, long longestNanos) {
    }

    private static final Map<String, Stage> STAGES = new ConcurrentHashMap<>();

    private long count;
    private long totalNanos;
    private long longestNanos;

    private Stage() {
    }

    /** The stage with this name. Keep it in a static field. */
    public static Stage of(String name) {
        return STAGES.computeIfAbsent(name, key -> new Stage());
    }

    /** The time now, or 0 while the profiler sleeps. */
    public long begin() {
        return Profiler.isAwake() ? System.nanoTime() : 0;
    }

    public void end(long begun) {
        if (begun != 0) {
            add(System.nanoTime() - begun);
        }
    }

    synchronized void add(long nanos) {
        count++;
        totalNanos += nanos;
        longestNanos = Math.max(longestNanos, nanos);
    }

    synchronized Times take() {
        Times times = new Times(count, totalNanos, longestNanos);
        count = 0;
        totalNanos = 0;
        longestNanos = 0;
        return times;
    }

    static Map<String, Times> takeAll() {
        Map<String, Times> times = new TreeMap<>();
        STAGES.forEach((name, stage) -> times.put(name, stage.take()));
        return times;
    }
}
