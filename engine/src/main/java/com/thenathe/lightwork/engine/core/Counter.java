package com.thenathe.lightwork.engine.core;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

/**
 * Counts how much work was done or saved, for tests and the profiler. As long as nobody asked for counts, {@link #add} is
 * one field read. Keep counters in static fields, as looking one up by name is not for hot code.
 */
public final class Counter {
    private static final Map<String, Counter> COUNTERS = new ConcurrentHashMap<>();
    /** Not volatile on purpose. Another thread may start counting a moment late. */
    private static boolean isCounting;

    private final LongAdder count = new LongAdder();

    private Counter() {
    }

    /** The counter with this name, such as {@code client.sign_empty_lines.skipped}. */
    public static Counter of(String name) {
        return COUNTERS.computeIfAbsent(name, key -> new Counter());
    }

    public void add() {
        if (isCounting) {
            count.increment();
        }
    }

    public void add(long amount) {
        if (isCounting) {
            count.add(amount);
        }
    }

    public long get() {
        return count.sum();
    }

    /** Starts every counter from zero, or stops counting and keeps the counts. */
    public static void count(boolean on) {
        if (on) {
            COUNTERS.values().forEach(counter -> counter.count.reset());
        }
        isCounting = on;
    }

    /** For counts that take work to get, such as those made on the graphics card. */
    public static boolean isCounting() {
        return isCounting;
    }

    public static Map<String, Long> all() {
        Map<String, Long> counts = new TreeMap<>();
        COUNTERS.forEach((name, counter) -> counts.put(name, counter.get()));
        return counts;
    }
}
