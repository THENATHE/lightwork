package com.thenathe.lightwork.engine.profiler;

import com.thenathe.lightwork.engine.core.EngineCore;
import com.thenathe.lightwork.engine.core.Optimization;
import com.thenathe.lightwork.engine.core.OptimizationGroup;

public final class ProfilerRows {
    /** Its hooks are only there when the game started with it on, so without it they cost nothing. */
    public static final Optimization PROFILER = Optimization.onOff("profiler.enabled", false)
            .side(Optimization.Side.BOTH)
            .in(OptimizationGroup.TOOLS)
            .clientMixins("profiler.DeviceMixin", "profiler.FrameMixin", "profiler.RenderPassMixin")
            .needsRestart()
            .build();

    /** What goes to and comes from each player, in a file of its own. */
    public static final Optimization NETWORK = Optimization.onOff("profiler.network", false)
            .side(Optimization.Side.BOTH)
            .in(OptimizationGroup.TOOLS)
            .mixins("server.network.TrafficMixin")
            .needsRestart()
            .partOf(PROFILER)
            .build();

    private ProfilerRows() {
    }

    public static void register(EngineCore core) {
        core.register(PROFILER, NETWORK);
    }
}
