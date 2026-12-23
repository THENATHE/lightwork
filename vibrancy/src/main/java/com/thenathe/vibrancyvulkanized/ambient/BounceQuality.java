package com.thenathe.vibrancyvulkanized.ambient;

import com.thenathe.vibrancyvulkanized.VibrancySettings;

/** How many rays {@link BounceLight} follows from every block next to a surface, and how many times light is reflected. */
record BounceQuality(int rays, int bounces) {
    static final int MIN_RAYS = 24;
    static final int MAX_RAYS = 384;
    /** What the number of rays has to be a multiple of, so that every set of them is evenly spread. */
    static final int RAY_STEP = 24;
    static final int MAX_BOUNCES = 4;
    private static final int STANDARD_RAYS = 96;
    private static final int STANDARD_BOUNCES = 2;

    /**
     * The brightest light that can be stored, for each number of bounces. Every further one adds about four fifths of what
     * the last one did in a white room, and one byte has to do for all of it. With up to two a white wall over sunlit ground
     * nearly fits in. Less makes its tint weaker, and more makes what stands on sunlit grass brighter than ray tracing does.
     */
    private static final float[] BRIGHTEST = {0.36F, 0.36F, 0.42F, 0.53F};

    BounceQuality {
        rays = Math.clamp(rays, MIN_RAYS, MAX_RAYS) / RAY_STEP * RAY_STEP;
        bounces = Math.clamp(bounces, 1, MAX_BOUNCES);
    }

    static BounceQuality fromSettings() {
        return new BounceQuality(Math.round(STANDARD_RAYS * VibrancySettings.bounceRays),
                VibrancySettings.bounces == VibrancySettings.AUTOMATIC ? STANDARD_BOUNCES : VibrancySettings.bounces);
    }

    float brightest() {
        return BRIGHTEST[bounces - 1];
    }
}
