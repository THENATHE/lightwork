package com.thenathe.headroom.profiler;

import com.thenathe.headroom.core.HeadroomCore;
import com.thenathe.headroom.core.Optimization;
import com.thenathe.headroom.core.OptimizationGroup;

public final class ProfilerRows {
    /** Its hooks are only there when the game started with it on, so without it they cost nothing. */
    public static final Optimization PROFILER = Optimization.onOff("profiler.enabled", false)
            .side(Optimization.Side.BOTH)
            .in(OptimizationGroup.TOOLS)
            .clientMixins("profiler.FrameMixin", "profiler.RenderPassMixin")
            .needsRestart()
            .build();

    private ProfilerRows() {
    }

    public static void register(HeadroomCore core) {
        core.register(PROFILER);
    }
}
