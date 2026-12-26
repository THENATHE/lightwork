package com.thenathe.vibrancyvulkanized.surface;

import com.thenathe.vibrancyvulkanized.SurfaceKind;

/**
 * What the shaders know about a surface, four bytes per texel of the block's texture: how steeply it rises along u and v,
 * roughness, and height. Slopes are worked out here and not in the shader, where the neighbours of a texel at the edge of a
 * sprite belong to another block. In smaller mip levels they average out, so relief is gone before it could shimmer.
 */
final class SurfaceTexels {
    /** Stands for no slope, and for the average height. */
    static final int MIDDLE = 128;
    static final int DEPTH_BYTES = 8;

    private static final float SLOPE = 3.0F;
    // of the heights that SurfaceHeights finds
    private static final float SHAPE_SLOPE = 0.2F;
    private static final float SHAPE_HEIGHT = 0.3F;
    /** How much of the texture's grain is left beside them, after it was blurred. */
    private static final float GRAIN = 0.35F;
    /** How much smoother the bright parts of a texture are than the dark ones. */
    private static final float POLISH = 0.5F;
    /** From this spread of its brightness on, in parts of the average, a texture is drawn with much contrast rather than on something rough. */
    private static final float MUCH_CONTRAST = 0.18F;
    /** Roughness of what a material texture marks as fully shiny, relative to the rest of the block. */
    private static final float SHINY = 0.4F;

    private SurfaceTexels() {
    }

    /** How steeply each texel rises along u and v. */
    record Slopes(float[] alongU, float[] alongV) {
    }

    /**
     * What is known about a surface besides the brightness of its texture, all of it null where nothing is.
     *
     * @param heights from {@link SurfaceHeights} or a resource pack
     * @param softness how much slopes are taken from those, from 0 to 1, and not from each texel's brightness
     */
    record Model(float[] heights, Slopes slopes, float[] roughness, float softness) {
        static final Model NONE = new Model(null, null, null, 0.0F);
    }

    static byte[] create(int width, int height, float[] brightness, float[] shine, SurfaceMaterial material) {
        return create(width, height, brightness, shine, material, Model.NONE);
    }

    /**
     * {@code brightness} has a value from 0 to 1 per texel, or NaN for a hole. {@code shine} is the block's material texture
     * in the same range, null if it has none.
     */
    static byte[] create(int width, int height, float[] brightness, float[] shine, SurfaceMaterial material, Model model) {
        float[] heights = heights(brightness, material.kind() != SurfaceKind.GIVEN);
        float[] leftToSee = model.softness == 0.0F ? null : SurfaceHeights.leftToSee(model.heights, material.kind());
        float[] grain = leftToSee == null ? null : blur(withoutHollows(heights, leftToSee), width, height);
        // bumps have the same size in packs with a higher resolution
        int step = Math.max(width / 16, 1);
        var texels = new byte[brightness.length * 4];

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int index = y * width + x;
                float own = Float.isNaN(heights[index]) ? 0.0F : heights[index];

                // most blocks continue on the other side
                float left = heightAt(heights, width, y, Math.floorMod(x - step, width), own);
                float right = heightAt(heights, width, y, Math.floorMod(x + step, width), own);
                float above = heightAt(heights, width, Math.floorMod(y - step, height), x, own);
                float below = heightAt(heights, width, Math.floorMod(y + step, height), x, own);

                float polished = material.roughness() * (1 - own * POLISH);
                float roughness = model.roughness != null ? model.roughness[index] : polished * (1 - (shine == null ? 0.0F : shine[index]) * (1 - SHINY));

                float slopeU = (right - left) * SLOPE * material.grain();
                float slopeV = (below - above) * SLOPE * material.grain();
                float level = own * 2 * material.grain();

                if (grain != null) {
                    float relief = Math.abs(material.relief());
                    // the ground of a joint is even, whatever its texels look like
                    float grainRelief = GRAIN * material.grain() * leftToSee[index];
                    slopeU = Math.clamp(slopeU, -1.0F, 1.0F) * (1 - model.softness);
                    slopeV = Math.clamp(slopeV, -1.0F, 1.0F) * (1 - model.softness);
                    level = Math.clamp(level, -1.0F, 1.0F) * (1 - model.softness);

                    if (model.slopes != null) {
                        slopeU += model.slopes.alongU[index] * relief * model.softness;
                        slopeV += model.slopes.alongV[index] * relief * model.softness;
                    } else {
                        slopeU += (rise(model.heights, width, height, x, y, step, 0) * SHAPE_SLOPE * relief
                                + rise(grain, width, height, x, y, step, 0) * SLOPE * grainRelief) * model.softness;
                        slopeV += (rise(model.heights, width, height, x, y, 0, step) * SHAPE_SLOPE * relief
                                + rise(grain, width, height, x, y, 0, step) * SLOPE * grainRelief) * model.softness;
                    }

                    level += ((model.heights[index] - 1.0F) * SHAPE_HEIGHT * relief + grain[index] * 2 * grainRelief) * model.softness;
                }

                texels[index * 4] = signed(slopeU);
                texels[index * 4 + 1] = signed(slopeV);
                texels[index * 4 + 2] = (byte) Math.round(Math.clamp(roughness, 0.0F, 1.0F) * 255);
                texels[index * 4 + 3] = signed(level);
            }
        }

        return texels;
    }

    /**
     * From -0.5 to 0.5 around the average, NaN for holes. Dark blocks have as much relief as pale ones, and if {@code isEvened}
     * those that are drawn with much contrast no more than others.
     */
    private static float[] heights(float[] brightness, boolean isEvened) {
        double sum = 0.0;
        int solid = 0;

        for (float value : brightness) {
            if (!Float.isNaN(value)) {
                sum += value;
                solid++;
            }
        }

        float average = solid == 0 ? 0.0F : (float) (sum / solid);
        var heights = new float[brightness.length];
        float squares = 0.0F;

        for (int i = 0; i < heights.length; i++) {
            float away = (brightness[i] - average) / Math.max(average, 0.1F);
            squares += Float.isNaN(away) ? 0.0F : away * away;
            heights[i] = away;
        }

        float contrast = solid == 0 ? 0.0F : (float) Math.sqrt(squares / solid);
        float scale = isEvened ? 0.5F * Math.min(MUCH_CONTRAST / Math.max(contrast, 1e-4F), 1.0F) : 0.5F;

        for (int i = 0; i < heights.length; i++) {
            heights[i] = Float.isNaN(heights[i]) ? Float.NaN : Math.clamp(heights[i] * scale, -0.5F, 0.5F);
        }

        return heights;
    }

    /** Holes don't count as deep, they have the height of the texel that is looked at. */
    private static float heightAt(float[] heights, int width, int y, int x, float own) {
        float height = heights[y * width + x];
        return Float.isNaN(height) ? own : height;
    }

    /** How much higher the texel ahead is than the one behind. */
    static float rise(float[] heights, int width, int height, int x, int y, int stepX, int stepY) {
        return at(heights, width, height, x + stepX, y + stepY) - at(heights, width, height, x - stepX, y - stepY);
    }

    /** Most blocks continue on the other side. */
    static float at(float[] values, int width, int height, int x, int y) {
        return values[Math.floorMod(y, height) * width + Math.floorMod(x, width)];
    }

    static float smoothstep(float from, float to, float value) {
        float part = Math.clamp((value - from) / (to - from), 0.0F, 1.0F);
        return part * part * (3 - 2 * part);
    }

    /** Hollows are in the shapes already. What is in them would make their edges twice as steep. */
    private static float[] withoutHollows(float[] heights, float[] shapes) {
        var level = new float[heights.length];

        for (int i = 0; i < level.length; i++) {
            level[i] = heights[i] * shapes[i];
        }

        return level;
    }

    /** Averages of three by three texels, weighted towards the middle. Holes are at the average height. */
    private static float[] blur(float[] heights, int width, int height) {
        int step = Math.max(width / 16, 1);
        var blurred = new float[heights.length];

        for (int i = 0; i < heights.length; i++) {
            for (int n = 0; n < 9; n++) {
                int x = Math.floorMod(i % width + (n % 3 - 1) * step, width);
                int y = Math.floorMod(i / width + (n / 3 - 1) * step, height);
                float value = heights[y * width + x];
                float weight = (n % 3 == 1 ? 0.5F : 0.25F) * (n / 3 == 1 ? 0.5F : 0.25F);
                blurred[i] += Float.isNaN(value) ? 0.0F : value * weight;
            }
        }

        return blurred;
    }

    /**
     * What {@code relief.glsl} follows the line of sight through, {@link #DEPTH_BYTES} for each texel: its height, its column
     * and row, and the powers of two that the sprite's width and height are, four bits each. Each of the first three is
     * followed by a part of the {@link SurfaceForm}: its light and its slopes along u and v. Null if there is nothing of either.
     * Of a surface that has only a form, or is of a size that can't be written like that, the size is 0 and the next byte 1.
     */
    static byte[] createDepth(int width, int height, float[] heights, float[] brightness, SurfaceMaterial material) {
        float relief = Math.min(Math.abs(material.relief()), 1.0F);
        SurfaceForm form = SurfaceForm.of(width, height, heights, brightness, material);
        var texels = new byte[heights.length * DEPTH_BYTES];
        boolean isFlat = true;
        boolean isPlain = true;

        for (int i = 0; i < heights.length; i++) {
            int texel = i * DEPTH_BYTES;
            float level = 1 - relief * (1 - heights[i]);
            isFlat &= level > 0.99F;
            texels[texel] = (byte) Math.round(level * 255);
            texels[texel + 1] = signed(form.light()[i] / SurfaceForm.MOST_LIGHT);
            texels[texel + 2] = (byte) (i % width);
            texels[texel + 3] = signed(form.alongU()[i]);
            texels[texel + 4] = (byte) (i / width);
            texels[texel + 5] = signed(form.alongV()[i]);
            texels[texel + 7] = 1;
            isPlain &= texels[texel + 1] == (byte) MIDDLE && texels[texel + 3] == (byte) MIDDLE && texels[texel + 5] == (byte) MIDDLE;
        }

        if (isFlat && isPlain) {
            return null;
        }

        if (!isFlat && width <= 256 && height <= 256 && Integer.bitCount(width) == 1 && Integer.bitCount(height) == 1) {
            for (int i = 0; i < heights.length; i++) {
                texels[i * DEPTH_BYTES + 6] = (byte) (Integer.numberOfTrailingZeros(width) << 4 | Integer.numberOfTrailingZeros(height));
            }
        }

        return texels;
    }

    private static byte signed(float value) {
        return (byte) (MIDDLE + Math.round(Math.clamp(value, -1.0F, 1.0F) * 127));
    }

    /** The next mip level. */
    static byte[] halve(int width, int height, byte[] texels) {
        int halfWidth = Math.max(width / 2, 1);
        int halfHeight = Math.max(height / 2, 1);
        var result = new byte[halfWidth * halfHeight * 4];

        for (int y = 0; y < halfHeight; y++) {
            for (int x = 0; x < halfWidth; x++) {
                int left = x * 2;
                int right = Math.min(left + 1, width - 1);
                int top = y * 2 * width;
                int bottom = Math.min(y * 2 + 1, height - 1) * width;

                for (int channel = 0; channel < 4; channel++) {
                    int sum = (texels[(top + left) * 4 + channel] & 0xFF)
                            + (texels[(top + right) * 4 + channel] & 0xFF)
                            + (texels[(bottom + left) * 4 + channel] & 0xFF)
                            + (texels[(bottom + right) * 4 + channel] & 0xFF);

                    result[(y * halfWidth + x) * 4 + channel] = (byte) ((sum + 2) / 4);
                }
            }
        }

        return result;
    }
}
