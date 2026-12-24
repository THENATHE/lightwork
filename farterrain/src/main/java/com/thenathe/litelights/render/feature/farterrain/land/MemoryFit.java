package com.thenathe.litelights.render.feature.farterrain.land;

/**
 * Fits far land into its video memory: when all the land that should be drawn round the camera
 * wouldn't fit, every level begins nearer by the same share, so the land close by keeps the finest
 * detail and what gives way is spread by distance. Up to 2.0.0-alpha.2 the budget simply filled up:
 * whatever had a mesh kept it, near tiles that came later were refused, and their meshes were built
 * and thrown away again about every second.
 *
 * <p>Worked out from the tiles that will be drawn, not from what is in memory, so it settles
 * before meshes are built for nothing. The land behind the camera counts as much as the land in
 * front, as turning round must never wait for meshes (FarSelection).
 */
final class MemoryFit {
    /** Land wanting more of the budget than this has to give way: the rest is room for tiles replacing others. */
    static final double TOO_MUCH = 0.90;
    private static final double SHRUNK_TO = 0.80;
    /** Land wanting less than this gets its detail back; far under {@link #TOO_MUCH}, so it doesn't swing between the two. */
    static final double PLENTY = 0.60;
    private static final double GROWN_TO = 0.75;
    /** Detail never gives way further than this: three levels. */
    static final float LEAST = 0.125f;
    /** Meshes needed before their mean size says anything. */
    private static final int ENOUGH_MESHES = 48;
    private static final int ENOUGH_OF_A_LEVEL = 12;

    private final long[] bytes = new long[TileKey.MAX_LEVEL + 1];
    private final int[] meshes = new int[TileKey.MAX_LEVEL + 1];
    private float share = 1.0f;

    /** The part of the level distances land is drawn with now, 1 while all of it fits. */
    float share() {
        return share;
    }

    void forgetMeshes() {
        java.util.Arrays.fill(bytes, 0L);
        java.util.Arrays.fill(meshes, 0);
    }

    void mesh(int level, long meshBytes) {
        bytes[level] += meshBytes;
        meshes[level]++;
    }

    /**
     * Takes in how many tiles of each level the land would be drawn with at the present share.
     * Returns whether the share changed.
     */
    boolean fit(int[] tilesByLevel, long budgetBytes) {
        long needed = needed(tilesByLevel);
        if (needed < 0 || budgetBytes <= 0) {
            return false;
        }
        double of = (double) needed / budgetBytes;
        float before = share;
        // The tiles grow with the square of the level distances at the most.
        if (of > TOO_MUCH) {
            share = Math.max(LEAST, (float) (share * Math.sqrt(SHRUNK_TO / of)));
        } else if (of < PLENTY && share < 1.0f) {
            share = Math.min(1.0f, (float) (share * Math.sqrt(GROWN_TO / Math.max(of, 0.05))));
        }
        return share != before;
    }

    /** The bytes these tiles take, by the mean of the meshes there are of each level; -1 while there are too few to tell. */
    long needed(int[] tilesByLevel) {
        long allBytes = 0;
        int allMeshes = 0;
        for (int level = 0; level < bytes.length; level++) {
            allBytes += bytes[level];
            allMeshes += meshes[level];
        }
        if (allMeshes < ENOUGH_MESHES) {
            return -1;
        }
        double needed = 0.0;
        for (int level = 0; level < bytes.length; level++) {
            double mean = meshes[level] >= ENOUGH_OF_A_LEVEL ? (double) bytes[level] / meshes[level] : (double) allBytes / allMeshes;
            needed += tilesByLevel[level] * mean;
        }
        return (long) needed;
    }
}
