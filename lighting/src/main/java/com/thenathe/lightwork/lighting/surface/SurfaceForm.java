package com.thenathe.lightwork.lighting.surface;

/**
 * What light makes of the relief of a texture by itself, wherever it comes from and is seen from: less of it gets to the
 * ground of a hollow and to the foot of a step than to an edge that stands free, and slopes catch what comes from the side
 * they lean to. That is what is left to see of depth when a face is looked at and lit straight on. Worked out here for each
 * texel, as the shader would have to look at all the texels around it.
 *
 * <p>Many textures are drawn with too little contrast to have heights of their own, such as stone. What is drawn on them
 * gets faint slopes. Textures of one colour and those that are only grain have none.
 *
 * @param light how much more light a texel gets than on a flat face, or less, as a part of it
 * @param alongU how much of the light from the side it rises to along u a texel loses, from -1 to 1
 * @param alongV the same along v
 */
record SurfaceForm(float[] light, float[] alongU, float[] alongV) {
    /** What {@link #light} is stored as a part of. */
    static final float MOST_LIGHT = 0.5F;

    private static final float HOLLOW = 0.08F;
    private static final float FOOT = 0.2F;
    private static final float EDGE = 0.12F;
    private static final float DIAGONAL = 0.7F;

    /** How high what is only drawn stands out, of the full depth. */
    private static final float DRAWN_HEIGHT = 0.14F;
    /** How far the brightness of a texture is spread, of its average, to be of one colour or to have something drawn on it. */
    private static final float ONE_COLOR = 0.012F;
    private static final float CONTRAST = 0.03F;
    /** How alike neighbours along u or v are if every texel is on its own, and if they belong together. */
    private static final float GRAIN = 0.2F;
    private static final float DRAWN = 0.4F;
    /** From how much more alike they are along one of the two on that what is drawn runs that way. */
    private static final float ONE_WAY = 0.25F;
    /** The slope that counts for half as much as one that could not be steeper. */
    private static final float HALF_STEEP = 0.35F;

    /**
     * @param heights from {@link SurfaceHeights} or a resource pack
     * @param brightness from 0 to 1 for each texel, NaN for holes
     */
    static SurfaceForm of(int width, int height, float[] heights, float[] brightness, SurfaceMaterial material) {
        float relief = Math.min(Math.abs(material.relief()), 1.0F);
        float[] drawn = drawn(width, height, heights, brightness, material);
        var level = new float[heights.length];

        for (int i = 0; i < level.length; i++) {
            level[i] = 1.0F - relief * (1.0F - heights[i]) + drawn[i] * relief * DRAWN_HEIGHT;
        }

        // in packs with a higher resolution edges are as wide as in others
        int step = Math.max(width / 16, 1);
        var form = new SurfaceForm(new float[level.length], new float[level.length], new float[level.length]);

        for (int i = 0; i < level.length; i++) {
            int x = i % width;
            int y = i / width;
            float higher = 0.0F;
            float lower = 0.0F;
            float weights = 0.0F;

            for (int n = 0; n < 9; n++) {
                float weight = n == 4 ? 0.0F : n % 2 == 0 ? DIAGONAL : 1.0F;
                float rise = SurfaceTexels.at(level, width, height, x + (n % 3 - 1) * step, y + (n / 3 - 1) * step) - level[i];
                higher += Math.max(rise, 0.0F) * weight;
                lower += Math.max(-rise, 0.0F) * weight;
                weights += weight;
            }

            form.light[i] = (lower * EDGE - higher * FOOT) / weights - relief * (1.0F - heights[i]) * HOLLOW;
            form.alongU[i] = steepness(SurfaceTexels.rise(level, width, height, x, y, step, 0));
            form.alongV[i] = steepness(SurfaceTexels.rise(level, width, height, x, y, 0, step));
        }

        return form;
    }

    /** Small steps count for more than their share, or they couldn't be seen beside joints. */
    private static float steepness(float rise) {
        return rise * (1.0F + HALF_STEEP) / (Math.abs(rise) + HALF_STEEP);
    }

    /** From -1 to 1, what a texture shows beside its heights. */
    private static float[] drawn(int width, int height, float[] heights, float[] brightness, SurfaceMaterial material) {
        var none = new float[brightness.length];

        if (material.shape() == SurfaceHeights.Shape.FLAT || material.relief() == 0.0F) {
            return none;
        }

        float average = 0.0F;

        for (float value : brightness) {
            average += value / brightness.length;
        }

        // plants, grates and windows have holes
        if (Float.isNaN(average)) {
            return none;
        }

        var contrast = new float[brightness.length];
        float[] left = SurfaceHeights.leftToSee(heights, material.kind());

        for (int i = 0; i < contrast.length; i++) {
            contrast[i] = (brightness[i] / Math.max(average, 0.05F) - 1.0F) * left[i];
        }

        var texture = new SurfaceHeights(width, height, false, material.kind());
        int step = Math.max(width / 16, 1);
        float across = texture.likeness(contrast, step, 0);
        float down = texture.likeness(contrast, 0, step);
        float strength = SurfaceTexels.smoothstep(ONE_COLOR, CONTRAST, spread(contrast))
                * SurfaceTexels.smoothstep(GRAIN, DRAWN, Math.max(across, down))
                * Math.signum(material.relief()) * material.kind().grain * material.strength();

        if (strength == 0.0F) {
            return none;
        }

        float[] smooth = contrast;

        if (across > down - ONE_WAY) {
            smooth = texture.blur(smooth, step, 0);
        }

        if (down > across - ONE_WAY) {
            smooth = texture.blur(smooth, 0, step);
        }

        float most = Math.max(spread(smooth) * 2.0F, 1e-4F);

        for (int i = 0; i < smooth.length; i++) {
            smooth[i] = Math.clamp(smooth[i] / most, -1.0F, 1.0F) * strength;
        }

        return smooth;
    }

    private static float spread(float[] values) {
        double squares = 0.0;

        for (float value : values) {
            squares += value * value;
        }

        return (float) Math.sqrt(squares / values.length);
    }
}
