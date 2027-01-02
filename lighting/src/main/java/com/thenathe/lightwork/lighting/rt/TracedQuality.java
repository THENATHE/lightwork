package com.thenathe.lightwork.lighting.rt;

import com.mojang.renderpearl.api.GpuFormat;
import com.thenathe.lightwork.lighting.LightingSettings;

/**
 * How much work goes into the light on a surface, and the stages that follow from it. A surface first gets the light of
 * lamps and the sun, then passes light on {@code passes} times, then sends rays in {@code rounds} rounds and is filtered.
 *
 * @param rounds times that {@link #RAYS_PER_ROUND} rays are sent from every texel, each time in other directions. More rays
 *         are more rounds and never a longer one, so that no single draw takes longer
 * @param passes times that light is passed on between surfaces before that. One less than the times it is reflected
 */
record TracedQuality(int rounds, int passes) {
    static final int RAYS_PER_ROUND = 16;
    static final int MIN_RAYS = 48;
    static final int MAX_RAYS = 768;
    static final int MAX_BOUNCES = 6;
    private static final int STANDARD_RAYS = 192;
    private static final int STANDARD_BOUNCES = 3;

    /** How brightly lamps and the sun shine on surfaces. */
    static final int LIGHT = 0;
    /** The first pass, or {@link #gather()} if there are none. */
    static final int BOUNCE = LIGHT + 1;

    /** Takes the rays of each texel and the times that light is reflected. */
    static TracedQuality of(int rays, int bounces) {
        return new TracedQuality(Math.clamp(rays, MIN_RAYS, MAX_RAYS) / RAYS_PER_ROUND, Math.clamp(bounces, 1, MAX_BOUNCES) - 1);
    }

    static TracedQuality fromSettings() {
        return of(Math.round(STANDARD_RAYS * LightingSettings.bounceRays),
                LightingSettings.bounces == LightingSettings.AUTOMATIC ? STANDARD_BOUNCES : LightingSettings.bounces);
    }

    int rays() {
        return rounds * RAYS_PER_ROUND;
    }

    int bounces() {
        return passes + 1;
    }

    /** The first round. After it there is something to show. */
    int gather() {
        return BOUNCE + passes;
    }

    int filter() {
        return gather() + rounds;
    }

    int done() {
        return filter() + 1;
    }

    /** What sections next to one have to be done with before it can go through {@code stage}. */
    int requiredStage(int stage) {
        return stage > gather() && stage < filter() ? gather() : stage;
    }

    /** Up to where the results of both are the same. */
    int commonStages(TracedQuality other) {
        return BOUNCE + Math.min(passes, other.passes);
    }

    /**
     * How many sections away from those that are lit anew the light they pass on is followed. What gets further is too little
     * to be seen, but with every further pass there is more of it.
     */
    int reach() {
        return Math.max(passes - 1, 1);
    }

    /** The same for sections where only blocks have changed and no lamps. */
    int reachOfBlocks() {
        return Math.max(passes - 2, 0);
    }

    /** The first stage in which light from {@code distance} sections away makes a difference. */
    int stageReachedFrom(int distance) {
        return Math.min(BOUNCE + distance - 1, gather());
    }

    /** What the textures of {@link SurfaceTracer} take up with that many passes. The number of rounds makes no difference. */
    static long textureBytes(int passes) {
        int floats = GpuFormat.RGBA16_FLOAT.blockSize();
        long pages = 2L * SurfaceTracer.ATLAS_SIZE * SurfaceTracer.ATLAS_SIZE * floats;
        // the direct light, one for each pass, and the colour
        long singles = (long) SurfaceTracer.SINGLE_WIDTH * SurfaceTracer.SINGLE_HEIGHT * ((1 + passes) * floats + GpuFormat.RGBA8_UNORM.blockSize());
        return pages + singles + (long) SurfaceTracer.ENTITY_WIDTH * SurfaceTracer.MAX_ENTITIES * floats;
    }
}
