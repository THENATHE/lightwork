package com.thenathe.litelights.render.feature.water;

/**
 * Where rain stops in each block column near the camera: the top of the highest block that blocks
 * motion or holds a fluid (vanilla's {@code MOTION_BLOCKING} heightmap, the same one vanilla's rain
 * is drawn down to). Kept beside the {@link FluidColumnGrid}, in the same wrapping square, and
 * uploaded to its own region of the fluid data texture, below the column map, so glass can tell
 * whether rain reaches the air in front of it without another texture unit (see
 * shaders/include/glass/exposure.glsl).
 *
 * <p>Texel: R and the low four bits of G the rain top in whole blocks above the level's lowest y,
 * plus one (12 bits, 0 = not known); for the puddles, the next three bits of G how many blocks further
 * down the ground is where only thin things such as a fence stand on it ({@link RainGaps}), and its top
 * bit set where what falls there is rain ({@link #setRains}); B and A are 0 here (the flow's, see {@link FluidFlowGrid#texelBits}). No Minecraft types here, so the packing is unit-tested on its
 * own.
 */
public final class RainTopGrid {
    public static final int SIZE = FluidColumnGrid.SIZE;
    private static final int WRAP = SIZE - 1;
    /** The deepest under a fence and the like that the ground can be noted. */
    static final int MOST_THIN = 7;
    /** A level is at most 4,064 blocks high. */
    private static final int HEIGHT_MASK = 0xFFF;
    private static final int THIN_SHIFT = 12;
    private static final int RAINS = 0x8000;

    private final int[] packed = new int[SIZE * SIZE];

    /** The packed value of a column whose rain stops at world height {@code rainTopY}. */
    public static int pack(int rainTopY, int minY) {
        return Math.clamp(rainTopY - minY + 1, 1, HEIGHT_MASK);
    }

    /** The packed value of such a column whose ground is {@code thin} blocks further down, under nothing but thin things. */
    public static int pack(int rainTopY, int minY, int thin) {
        return pack(rainTopY, minY) | Math.clamp(thin, 0, MOST_THIN) << THIN_SHIFT;
    }

    /** How many blocks under the rain's top the ground is, from a packed value. */
    public static int thin(int packedValue) {
        return packedValue >> THIN_SHIFT & MOST_THIN;
    }

    /** Whether a packed value comes from a loaded column. */
    public static boolean known(int packedValue) {
        return packedValue != 0;
    }

    /** The world height rain stops at, from a known packed value. */
    public static int rainTopY(int packedValue, int minY) {
        return (packedValue & HEIGHT_MASK) - 1 + minY;
    }

    /** Sets where rain stops in a column; whether rain is what falls there stays as it was noted. */
    public void set(int x, int z, int packedValue) {
        int index = (x & WRAP) + (z & WRAP) * SIZE;
        packed[index] = packedValue & ~RAINS | packed[index] & RAINS;
    }

    /** Notes whether rain falls on a known column in wet weather, rather than snow or nothing; returns whether that is news. */
    public boolean setRains(int x, int z, boolean rains) {
        int index = (x & WRAP) + (z & WRAP) * SIZE;
        int before = packed[index];
        packed[index] = before & ~RAINS | (rains ? RAINS : 0);
        return packed[index] != before;
    }

    public int get(int x, int z) {
        return packed[(x & WRAP) + (z & WRAP) * SIZE];
    }

    public void clearChunk(int chunkX, int chunkZ) {
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                packed[(chunkX * 16 + x & WRAP) + (chunkZ * 16 + z & WRAP) * SIZE] = 0;
            }
        }
    }

    /** The shader texel for a column, as 0xAABBGGRR (bytes R, G, B, A in little-endian order). */
    public int texel(int x, int z) {
        return get(x, z);
    }
}
