package com.thenathe.headroom.meshterrain;

import org.jspecify.annotations.Nullable;

/** One of the game's pipelines, which keeps the one with mesh shaders that draws like it for as long as it lives. */
public interface SourcePipeline {
    /** Null if it isn't one for terrain, or can't be done with mesh shaders. Made with the first call, unless it was already. */
    @Nullable MeshPipeline headroom$meshPipeline();
}
