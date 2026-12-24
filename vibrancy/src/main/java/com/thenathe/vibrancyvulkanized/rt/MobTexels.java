package com.thenathe.vibrancyvulkanized.rt;

import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;

/** How opaque a mob's texture is where, to tell the parts that stop all light from those that rays have to look at. */
final class MobTexels {
    private static final float ROUNDING = 0.01F;

    final int width;
    final int height;
    private final byte[] alphas;
    private final Long2IntMap alphaRanges = new Long2IntOpenHashMap();

    /** {@code colors} have red in the lowest byte and alpha in the highest. */
    MobTexels(int width, int height, int[] colors) {
        this.width = width;
        this.height = height;
        alphas = new byte[colors.length];
        for (int i = 0; i < colors.length; i++) {
            alphas[i] = (byte) (colors[i] >>> 24);
        }
        alphaRanges.defaultReturnValue(-1);
    }

    /** The lowest alpha, from 0 to 1, in the rectangle around the four {@code uvs} of a quad. */
    float leastAlpha(float[] uvs) {
        return (alphaRange(uvs) & 0xFF) / 255.0F;
    }

    /** The highest one there. */
    float greatestAlpha(float[] uvs) {
        return (alphaRange(uvs) >>> 8) / 255.0F;
    }

    private int alphaRange(float[] uvs) {
        int minX = first(Math.min(Math.min(uvs[0], uvs[2]), Math.min(uvs[4], uvs[6])), width);
        int maxX = last(Math.max(Math.max(uvs[0], uvs[2]), Math.max(uvs[4], uvs[6])), width);
        int minY = first(Math.min(Math.min(uvs[1], uvs[3]), Math.min(uvs[5], uvs[7])), height);
        int maxY = last(Math.max(Math.max(uvs[1], uvs[3]), Math.max(uvs[5], uvs[7])), height);

        long key = minX | (long) maxX << 16 | (long) minY << 32 | (long) maxY << 48;
        int range = alphaRanges.get(key);
        if (range < 0) {
            int least = 255;
            int greatest = 0;
            for (int y = minY; y <= maxY; y++) {
                for (int x = minX; x <= maxX; x++) {
                    int alpha = alphas[y * width + x] & 0xFF;
                    least = Math.min(least, alpha);
                    greatest = Math.max(greatest, alpha);
                }
            }
            range = least | greatest << 8;
            alphaRanges.put(key, range);
        }
        return range;
    }

    private static int first(float coordinate, int size) {
        return Math.clamp((int) Math.floor(coordinate * size + ROUNDING), 0, size - 1);
    }

    private static int last(float coordinate, int size) {
        return Math.clamp((int) Math.ceil(coordinate * size - ROUNDING) - 1, 0, size - 1);
    }
}
