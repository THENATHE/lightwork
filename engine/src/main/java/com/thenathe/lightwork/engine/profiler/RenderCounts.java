package com.thenathe.lightwork.engine.profiler;

import com.thenathe.lightwork.engine.core.Counter;

/** What a frame asks of the graphics API. A change of bindings has the next draw fill a new descriptor set. */
public final class RenderCounts {
    public static final Stage FRAME = Stage.of("client.frame");
    public static final Counter DRAWS = Counter.of("render.draw_calls");
    public static final Counter PIPELINES = Counter.of("render.pipeline_changes");
    public static final Counter BINDINGS = Counter.of("render.descriptor_sets");

    private RenderCounts() {
    }
}
