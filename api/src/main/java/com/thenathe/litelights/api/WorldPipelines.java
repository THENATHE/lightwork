package com.thenathe.litelights.api;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

/**
 * Pipelines that a world is drawn with as soon as it appears, in the pass that draws the level. They are compiled on workers
 * while the world loads. Without this it happens from the second session on, as the first one shows which are needed.
 */
public final class WorldPipelines {
    private static final List<Supplier<List<RenderPipeline>>> EXPECTED = new CopyOnWriteArrayList<>();

    private WorldPipelines() {
    }

    /** Asked for on the render thread each time a world loads. Empty while the settings leave them unused. */
    public static void expect(Supplier<List<RenderPipeline>> pipelines) {
        EXPECTED.add(pipelines);
    }

    public static List<Supplier<List<RenderPipeline>>> expected() {
        return EXPECTED;
    }
}
