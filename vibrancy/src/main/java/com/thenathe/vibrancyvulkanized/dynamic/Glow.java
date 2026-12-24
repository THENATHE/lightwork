package com.thenathe.vibrancyvulkanized.dynamic;

/**
 * The light of something that moves, as LambDynamicLights adds it to the game's: around a center, with less of it the further
 * away, through walls as well. {@code from} is where the light comes from as far as shadows go, such as the hand with the torch.
 */
record Glow(double x, double y, double z, double fromX, double fromY, double fromZ, int luminance) {
    /** How far the brightest reaches, in blocks. */
    static final float REACH = 7.75F;
    /** Levels per block, the same for all. */
    static final float FALLOFF = 15.0F / REACH;
    /** How close, in blocks, things in a heap are. */
    private static final double HEAP = 0.8;

    float levelAt(double atX, double atY, double atZ) {
        return Math.max(luminance - (float) distance(atX - x, atY - y, atZ - z) * FALLOFF, 0.0F);
    }

    /** How many blocks away nothing is left of it. */
    double reach() {
        return luminance / (double) FALLOFF;
    }

    float distanceTo(Glow other) {
        return (float) distance(other.x - x, other.y - y, other.z - z);
    }

    /** Whether {@code other} is nowhere more than {@code slack} levels brighter than this. */
    boolean outshines(Glow other, float slack) {
        return other.luminance + distanceTo(other) * FALLOFF <= luminance + slack;
    }

    /** Whether the two are in a heap, where neither may block the other. */
    boolean isBeside(Glow other) {
        return distance(other.fromX - fromX, other.fromY - fromY, other.fromZ - fromZ) < HEAP;
    }

    private static double distance(double x, double y, double z) {
        return Math.sqrt(x * x + y * y + z * z);
    }
}
