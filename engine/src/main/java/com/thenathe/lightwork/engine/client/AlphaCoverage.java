package com.thenathe.lightwork.engine.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.thenathe.lightwork.engine.core.Counter;
import net.minecraft.util.ARGB;

/**
 * How much of a texture with holes is solid, which the game works out up to six times for each of its smaller sizes. It looks at
 * 16 points between every four pixels. Where those four are all well above or all well below the limit, so are the points, and
 * most of a texture is like that. The other places are done the game's way, so the sum comes out the same to the last bit.
 */
public final class AlphaCoverage {
    private static final Counter SHORT = Counter.of("client.mipmaps.cells_skipped");
    private static final Counter LONG = Counter.of("client.mipmaps.cells_sampled");
    /** Far more than the weights of a point can be off by when they are added up. */
    private static final float MARGIN = 0.001f;
    private static final int SAMPLES = 4;

    private AlphaCoverage() {
    }

    public static float measure(NativeImage image, float limit, float scale) {
        return measure(image.getPixels(), image.getWidth(), image.getHeight(), limit, scale);
    }

    static float measure(int[] pixels, int width, int height, float limit, float scale) {
        float[] scaled = new float[256];
        for (int alpha = 0; alpha < scaled.length; alpha++) {
            scaled[alpha] = Math.clamp(ARGB.alphaFloat(alpha << 24) * scale, 0.0f, 1.0f);
        }
        float coverage = 0;
        int sampled = 0;
        for (int y = 0; y < height - 1; y++) {
            for (int x = 0; x < width - 1; x++) {
                int index = y * width + x;
                float topLeft = scaled[pixels[index] >>> 24];
                float topRight = scaled[pixels[index + 1] >>> 24];
                float bottomLeft = scaled[pixels[index + width] >>> 24];
                float bottomRight = scaled[pixels[index + width + 1] >>> 24];
                if (Math.min(Math.min(topLeft, topRight), Math.min(bottomLeft, bottomRight)) > limit + MARGIN) {
                    coverage += 1.0f;
                } else if (Math.max(Math.max(topLeft, topRight), Math.max(bottomLeft, bottomRight)) >= limit - MARGIN) {
                    coverage += sample(topLeft, topRight, bottomLeft, bottomRight, limit);
                    sampled++;
                }
            }
        }
        LONG.add(sampled);
        SHORT.add((width - 1) * (height - 1) - sampled);
        return coverage / ((width - 1) * (height - 1));
    }

    private static float sample(float topLeft, float topRight, float bottomLeft, float bottomRight, float limit) {
        float solid = 0;
        for (int row = 0; row < SAMPLES; row++) {
            float down = (row + 0.5f) / SAMPLES;
            for (int column = 0; column < SAMPLES; column++) {
                float right = (column + 0.5f) / SAMPLES;
                float alpha = topLeft * (1.0f - right) * (1.0f - down) + topRight * right * (1.0f - down) + bottomLeft * (1.0f - right) * down
                    + bottomRight * right * down;
                if (alpha > limit) {
                    solid++;
                }
            }
        }
        return solid / (SAMPLES * SAMPLES);
    }
}
