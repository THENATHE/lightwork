package com.thenathe.litelights.api;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * How much of what a part of the mod reserves on the graphics card it really uses, for the profiler's memory lines. Only
 * those that hand out pieces of larger buffers or textures have to say it, under the label they create them with.
 */
public final class GraphicsMemoryUse {
    private static final Map<String, LongSupplier> USED = new ConcurrentHashMap<>();

    private GraphicsMemoryUse() {
    }

    /** {@code usedBytes} is asked on the render thread, about once a second while the profiler is on. */
    public static void report(String label, LongSupplier usedBytes) {
        USED.put(label, usedBytes);
    }

    /** For one that is gone. Does nothing if another has the label by now. */
    public static void forget(String label, LongSupplier usedBytes) {
        USED.remove(label, usedBytes);
    }

    /** The bytes in use by label. */
    public static Map<String, Long> all() {
        Map<String, Long> used = new TreeMap<>();
        USED.forEach((label, bytes) -> used.put(label, bytes.getAsLong()));
        return used;
    }
}
