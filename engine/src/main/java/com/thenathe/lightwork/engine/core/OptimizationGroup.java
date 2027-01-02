package com.thenathe.lightwork.engine.core;

/** The headings of the Optimizations page, in order. They go by what an optimization is about, not by the pages of the settings screen. */
public enum OptimizationGroup {
    RENDERING,
    SHADOWS_AND_LIGHT,
    TERRAIN_AND_CHUNKS,
    ENTITIES,
    WORLD_AND_MEMORY,
    NETWORK,
    INTERFACE,
    /** Check mode and the profiler, which make nothing faster. */
    TOOLS
}
