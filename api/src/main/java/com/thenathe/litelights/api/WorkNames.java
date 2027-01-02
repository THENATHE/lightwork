package com.thenathe.litelights.api;

import net.minecraft.util.profiling.Profiler;
import net.minecraft.util.profiling.Zone;

/**
 * Names for the mod's own work in the game's profiler chart, which would show it as "unspecified" otherwise. They cost what
 * the game's own names cost, which is next to nothing while that chart is closed.
 */
public final class WorkNames {
    private static volatile boolean isOn = true;

    private WorkNames() {
    }

    /** By the row "Name Lightwork's work" in Optimizations. */
    public static void setOn(boolean on) {
        isOn = on;
    }

    /** What happens until it is closed goes by this name, and by its place in the one around it. */
    public static Zone zone(String name) {
        return isOn ? Profiler.get().zone(name) : Zone.INACTIVE;
    }

    public static void run(String name, Runnable work) {
        FrameLog.begin(name);
        try (Zone ignored = zone(name)) {
            work.run();
        } finally {
            FrameLog.end();
        }
    }
}
