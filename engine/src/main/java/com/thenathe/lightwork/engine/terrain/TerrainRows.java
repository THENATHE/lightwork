package com.thenathe.lightwork.engine.terrain;

import com.thenathe.lightwork.engine.core.EngineCore;
import com.thenathe.lightwork.engine.core.Optimization;
import com.thenathe.lightwork.engine.core.OptimizationGroup;
import com.thenathe.lightwork.engine.core.StandDown;

/** How land is loaded that is further away than the game's own usually is. */
public final class TerrainRows {
    /**
     * Far terrain copies loaded chunks and hands finished land to the graphics card on the render thread, as much of it as
     * there is. This gives that a share of each frame, and the rest waits for the next ones. The land is the same.
     */
    public static final Optimization FAR_PACING = Optimization.onOff("terrain.far_pacing", true)
            .in(OptimizationGroup.TERRAIN_AND_CHUNKS)
            .build();

    /**
     * Render distances above 32, in singleplayer and on servers that send that much. C2ME does that too. Only in the game: a
     * dedicated server keeps its limit.
     */
    public static final Optimization LONG_DISTANCE = Optimization.onOff("terrain.long_distance", true)
            .in(OptimizationGroup.TERRAIN_AND_CHUNKS)
            .givesWay(StandDown.to("c2me", "C2ME"), StandDown.clashesWith("moonrise", "Moonrise", "Moonrise loads chunks in its own way"))
            .clientMixins("client.distance.PlayerTicketsMixin", "client.distance.RenderDistanceRangeMixin",
                    "client.distance.ServerViewDistanceMixin", "client.distance.TaskPrioritiesMixin")
            .needsRestart()
            .build();

    /**
     * With ScalableLux, Sodium at times never hears of some of the chunks of the first world after the game starts, and they stay
     * missing ({@link MissingChunks}). It goes away once that is repaired there.
     */
    public static final Optimization MISSING_CHUNKS = Optimization.onOff("terrain.missing_chunks", true)
            .in(OptimizationGroup.TERRAIN_AND_CHUNKS)
            .needs("scalablelux", "ScalableLux")
            .needs("sodium", "Sodium", "0.9.4")
            .mixins("client.chunks.SectionManagerAccessor", "client.chunks.WorldRendererAccessor")
            .readyWhileOff()
            .build();

    private TerrainRows() {
    }

    public static void register(EngineCore core) {
        core.register(FAR_PACING, LONG_DISTANCE, MISSING_CHUNKS);
    }
}
