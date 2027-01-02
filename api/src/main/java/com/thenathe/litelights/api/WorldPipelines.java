package com.thenathe.litelights.api;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.GpuFormat;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * Pipelines that a world is drawn with, in the pass that draws the level or in one of their own. They are compiled on workers
 * while the world loads. Without this it happens from the second session on, as the first one shows which are needed.
 */
public final class WorldPipelines {
    private static final List<Supplier<List<RenderPipeline>>> EXPECTED = new CopyOnWriteArrayList<>();

    private static final List<Supplier<List<InOwnPass>>> EXPECTED_IN_OWN_PASS = new CopyOnWriteArrayList<>();

    /** A pipeline of a pass without depth. {@code target} is null if that is the picture or one of {@link RenderPasses#halfFloatTarget}. */
    public record InOwnPass(RenderPipeline pipeline, @Nullable GpuFormat target) {
    }

    private WorldPipelines() {
    }

    /** Asked for on the render thread each time a world loads. Empty while the settings leave them unused. */
    public static void expect(Supplier<List<RenderPipeline>> pipelines) {
        EXPECTED.add(pipelines);
    }

    public static List<Supplier<List<RenderPipeline>>> expected() {
        return EXPECTED;
    }

    /** The same for passes over the whole screen, before or after the level's own. */
    public static void expectInOwnPass(Supplier<List<InOwnPass>> pipelines) {
        EXPECTED_IN_OWN_PASS.add(pipelines);
    }

    public static List<Supplier<List<InOwnPass>>> expectedInOwnPass() {
        return EXPECTED_IN_OWN_PASS;
    }
}
