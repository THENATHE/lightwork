package com.thenathe.lightwork.engine.client;

import net.minecraft.client.Minecraft;

/**
 * Terrain is smoothed by reading its textures at two sizes and mixing them. This has the graphics card read only the size that
 * fits better, half as much, for the sampler of the game's terrain alone. Lights and other passes with samplers of their own
 * keep theirs.
 */
public final class FastFiltering {
    /** Set around the making of the terrain's sampler. Samplers are only made on the render thread. */
    private static boolean isMakingTerrainSampler;

    private FastFiltering() {
    }

    /** Terrain gets a new sampler with the next frame. */
    public static void start() {
        ClientRows.FAST_FILTERING.onActiveChange(() -> Minecraft.getInstance().execute(() -> Minecraft.getInstance().levelExtractor.resetSampler()));
    }

    public static void makeTerrainSampler(boolean isStarting) {
        isMakingTerrainSampler = isStarting;
    }

    public static boolean readsOneSize() {
        return isMakingTerrainSampler && ClientRows.FAST_FILTERING.isActive();
    }
}
