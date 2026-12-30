package com.thenathe.layeredclouds;

/**
 * The noise that roughens the puffs of the {@link FairClouds.Shapes#ONE_NINE} clouds: two octaves of smooth noise from
 * −1 to 1, worked out once over a square that repeats, and looked up from there. A large cloud reads it a few hundred
 * thousand times, and a look-up costs a small part of working the noise out. Each reader starts from a place of its own
 * in the square, so no two puffs show the same edge.
 */
final class PuffNoise {
    /** How many noise lengths the square is across before it repeats, and how many readings it keeps for each. */
    private static final int LENGTHS = 16;
    private static final int PER_LENGTH = 8;
    private static final int SPAN = LENGTHS * PER_LENGTH;
    private static final long SEED = 0x90FF5L;
    /** Two octaves of even noise gather round the middle; this spreads them over the whole of −1 to 1. */
    private static final double SPREAD = 2.0;

    /** Made once when the class loads, so worker threads only ever read it. */
    private static final float[] SQUARE = new float[SPAN * SPAN];

    static {
        for (int z = 0; z < SPAN; z++) {
            for (int x = 0; x < SPAN; x++) {
                double broad = repeating(SEED, x / (double) PER_LENGTH, z / (double) PER_LENGTH, LENGTHS);
                double fine = repeating(SEED + 1, x * 2.0 / PER_LENGTH, z * 2.0 / PER_LENGTH, LENGTHS * 2);
                double both = (broad + fine * 0.5) / 1.5;
                SQUARE[x + z * SPAN] = (float) Math.clamp((both * 2.0 - 1.0) * SPREAD, -1.0, 1.0);
            }
        }
    }

    private PuffNoise() {
    }

    /** The noise at a point, −1 to 1; {@code x} and {@code z} are in noise lengths. */
    static double at(double x, double z) {
        double column = x * PER_LENGTH;
        double row = z * PER_LENGTH;
        int floorX = (int) Math.floor(column);
        int floorZ = (int) Math.floor(row);
        double alongX = column - floorX;
        double alongZ = row - floorZ;
        int west = floorX & SPAN - 1;
        int east = floorX + 1 & SPAN - 1;
        int north = (floorZ & SPAN - 1) * SPAN;
        int south = (floorZ + 1 & SPAN - 1) * SPAN;
        double near = SQUARE[west + north] + (SQUARE[east + north] - SQUARE[west + north]) * alongX;
        double far = SQUARE[west + south] + (SQUARE[east + south] - SQUARE[west + south]) * alongX;
        return near + (far - near) * alongZ;
    }

    /** Where a reader with this seed starts in the square, along x, in noise lengths. */
    static double startX(long seed) {
        return (seed & 0xFFFF) * (LENGTHS / 65536.0);
    }

    /** The same along z. */
    static double startZ(long seed) {
        return (seed >>> 16 & 0xFFFF) * (LENGTHS / 65536.0);
    }

    private static double repeating(long seed, double x, double z, int every) {
        int cellX = (int) x;
        int cellZ = (int) z;
        double alongX = smooth(x - cellX);
        double alongZ = smooth(z - cellZ);
        double near = corner(seed, cellX, cellZ, every);
        near += (corner(seed, cellX + 1, cellZ, every) - near) * alongX;
        double far = corner(seed, cellX, cellZ + 1, every);
        far += (corner(seed, cellX + 1, cellZ + 1, every) - far) * alongX;
        return near + (far - near) * alongZ;
    }

    private static double corner(long seed, int x, int z, int every) {
        return LayeredNoise.unit(LayeredNoise.hash(seed, x % every, z % every));
    }

    private static double smooth(double t) {
        return t * t * (3.0 - 2.0 * t);
    }
}
