package com.thenathe.layeredclouds;

import com.thenathe.layeredclouds.LayeredBodies.Random;

/**
 * The anvil of a mature thunderstorm in the {@link FairClouds.Shapes#ONE_NINE} clouds: spread from the head of the tallest
 * tower, far downwind and a little upwind, thick at the tower and thinning to a single step at its tip, so its underside
 * climbs outward. The tower's head stands out over it as a dome.
 *
 * @param x        where the tower meets it, in cloud space
 * @param top      how high its top lies at the tower, in blocks over the floor
 * @param downwind how far it reaches downwind, in blocks
 * @param upwind   how far upwind
 * @param aside    how far to each side
 * @param steps    how many steps thick it is at the tower
 */
record StormAnvil(double x, double z, double top, double downwind, double upwind, double aside, double windX, double windZ, int steps, long seed) {
    private static final int CELL = LayeredLevels.grid(0).cell();
    /** How far its ragged edge wanders in and out, as a share of its reach. */
    private static final double RAGGED = 0.2;
    /** The tower's head stands this many steps over the anvil. */
    private static final double DOME_STEPS = 3.0;
    /** It droops this many steps from the tower to its tip. */
    private static final double DROOP_STEPS = 1.5;
    /** How far the lumps on its two sides stand out, in steps. */
    private static final double LUMP_STEPS = 0.9;

    /**
     * @param summit the tower's head
     * @param radius the storm's radius, in blocks
     * @param spread how far the anvil has spread, 0 to 1
     */
    static StormAnvil over(Puff summit, double radius, double spread, double windX, double windZ, Random random) {
        double reach = radius * random.between(0.72, 0.9) * (0.7 + 0.3 * spread);
        return new StormAnvil(summit.x(), summit.z(), summit.y() + summit.up() - DOME_STEPS * LayeredLevels.STEP, reach * 1.5, reach * 0.6, reach * 0.85,
            windX, windZ, 4 + (int) Math.round(2.0 * spread), random.nextLong());
    }

    /** The furthest it reaches from a point, in blocks. */
    double reach(double fromX, double fromZ) {
        return Math.hypot(x - fromX, z - fromZ) + downwind * (1.0 + RAGGED);
    }

    StormAnvil drawnIn(double middleX, double middleZ, double scale) {
        return scale == 1.0 ? this : new StormAnvil(middleX + (x - middleX) * scale, middleZ + (z - middleZ) * scale, top, downwind * scale,
            upwind * scale, aside * scale, windX, windZ, steps, seed);
    }

    void fill(PuffColumns columns) {
        double noisePerBlock = 1.0 / Math.max(CELL * 3.4, aside * 0.45);
        for (int row = 0; row < columns.depth; row++) {
            for (int column = 0; column < columns.width; column++) {
                double dx = (columns.minX + column + 0.5) * CELL - x;
                double dz = (columns.minZ + row + 0.5) * CELL - z;
                double along = dx * windX + dz * windZ;
                double across = (dz * windX - dx * windZ) / aside;
                along /= along > 0.0 ? downwind : upwind;
                double distance = Math.sqrt(along * along + across * across);
                if (distance >= 1.0 + RAGGED) {
                    continue;
                }
                distance /= 1.0 + RAGGED * PuffNoise.at(dx * noisePerBlock + PuffNoise.startX(seed), dz * noisePerBlock + PuffNoise.startZ(seed));
                if (distance >= 1.0) {
                    continue;
                }
                double thickness = 1.0 + (steps - 1.0) * (1.0 - distance);
                double upper = top / LayeredLevels.STEP - DROOP_STEPS * distance + LUMP_STEPS * columns.surfaceNoise(column, row, 0);
                double lower = upper - thickness + LUMP_STEPS * (1.0 - distance) * columns.surfaceNoise(column, row, 32);
                int highest = Math.max((int) Math.round(upper), 1);
                columns.fillRun(column + row * columns.width, Math.clamp((int) Math.round(lower), 0, highest - 1), highest);
            }
        }
    }
}
