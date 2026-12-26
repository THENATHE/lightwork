package com.thenathe.litelights.config;

import com.thenathe.litelights.render.shadow.ShadowRedrawRules;

/**
 * The rules for a typed shadow map size (Detail: Custom): how a typed number is rounded, the
 * largest size allowed, the video memory a size takes and the mob map that goes with it. The
 * renderer reports the device's limit and the size really in use, so the settings row can show them.
 */
public final class ShadowMapSizes {
    /** Custom sizes are whole multiples of this. */
    public static final int STEP = 512;
    public static final int SMALLEST = STEP;
    /**
     * Never larger than this, whatever the device reports: some report 32768 or 65536 for depth
     * textures, and two maps that size would take 8 or 32 GiB. OpenGL drivers often don't refuse a
     * texture they can't really hold, so the size is held to one that a large card can.
     */
    public static final int LARGEST = 16384;
    private static final long BYTES_PER_TEXEL = 4L;
    /** The most that Automatic takes for the sun's textures. A player who wants more can type a size. */
    static final long MOST_AUTOMATIC_BYTES = 1L << 30;
    /** And never more than this part of the card's memory. */
    private static final int AUTOMATIC_SHARE_OF_CARD = 8;
    /** Automatic is as fine as this many texels to a block at least, also with a pack that has fewer. */
    static final int FEWEST_TEXELS_PER_BLOCK = 16;

    private static volatile int deviceLimit = LARGEST;
    private static volatile int inUse;
    private static volatile long cardBytes = Long.MAX_VALUE;
    private static volatile int packTexelsPerBlock = FEWEST_TEXELS_PER_BLOCK;

    private ShadowMapSizes() {
    }

    /**
     * A typed size as the map will be made: to the nearest multiple of {@link #STEP}, halves rounding
     * up (5000 becomes 5120, 5376 becomes 5632), then held between {@link #SMALLEST} and {@code largest}.
     */
    public static int round(long typed, int largest) {
        long nearest = Math.floorDiv(typed + STEP / 2, STEP) * STEP;
        return (int) Math.clamp(nearest, SMALLEST, Math.max(SMALLEST, largest));
    }

    /** {@link #round(long, int)} up to the largest size this device allows. */
    public static int round(long typed) {
        return round(typed, largestAllowed());
    }

    /** The largest custom size: {@link #LARGEST}, or the device's limit for depth textures when lower. */
    public static int largestAllowed() {
        return Math.max(SMALLEST, Math.min(LARGEST, deviceLimit) / STEP * STEP);
    }

    /**
     * The smallest map whose texels aren't larger than those of blocks' textures, for shadows up to {@code reach} blocks
     * away, or the largest that Automatic may use where that is smaller.
     *
     * <p>The map looks along the light without any perspective or warping, so its texels are the same size everywhere. They
     * have that size on what faces the light. On what the light grazes they are drawn out along its way, as shadows
     * themselves are: on flat ground by 1.4 with the sun 45 degrees up, and by 2 at 30 degrees.
     */
    static int automatic(int reach, int textures) {
        return Math.min(pixelAccurate(reach, texelsPerBlock()), largestAutomatic(textures));
    }

    static int pixelAccurate(int reach, int texelsPerBlock) {
        double texels = 2.0 * ShadowRedrawRules.coverageRadius(reach) * texelsPerBlock;
        return (int) Math.ceil(texels / STEP) * STEP;
    }

    static int largestAutomatic(int textures) {
        long bytes = Math.min(MOST_AUTOMATIC_BYTES, cardBytes / AUTOMATIC_SHARE_OF_CARD);
        int fitting = (int) Math.sqrt(bytes / (double) (textures * BYTES_PER_TEXEL)) / STEP * STEP;
        return Math.clamp(fitting, SMALLEST, largestAllowed());
    }

    static int texelsPerBlock() {
        return Math.max(FEWEST_TEXELS_PER_BLOCK, packTexelsPerBlock);
    }

    /** The sun map's video memory: two depth textures of four bytes a texel. */
    public static long sunMapBytes(int size) {
        return 2L * size * size * BYTES_PER_TEXEL;
    }

    /**
     * The mob map's size beside a sun map of this size, for mobs that cast shadows up to {@code reach} blocks away. It is
     * 2048 from 4096 up, and also from 2048 up where 1024 texels would be spread over more than 64 blocks: they would then
     * be larger than a texel of a mob's skin, and edges close to the camera would blur.
     */
    public static int mobMapSize(int sunMapSize, int reach) {
        boolean isFine = sunMapSize >= 4096 || sunMapSize >= 2048 && reach > 32;
        return isFine ? 2048 : 1024;
    }

    /** From the renderer once the device exists: the largest depth texture it can make. */
    public static void setDeviceLimit(int texels) {
        deviceLimit = texels;
    }

    /** From the renderer once the device exists: how much memory the card has of its own, in bytes. */
    public static void setCardMemory(long bytes) {
        cardBytes = bytes;
    }

    /** From the renderer: how many texels a block's texture has across. Returns whether that is another number than before. */
    public static boolean setPackTexelsPerBlock(int texels) {
        int before = packTexelsPerBlock;
        packTexelsPerBlock = texels;
        return packTexelsPerBlock != before;
    }

    /** From the renderer: the size of the sun map really made, 0 while there is none. */
    public static void setInUse(int size) {
        inUse = size;
    }

    public static int inUse() {
        return inUse;
    }
}
