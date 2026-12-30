package com.thenathe.layeredclouds;

import java.util.Map;

/**
 * The underside of the clouds round a point, for the colour of a cloud's inside: a cloud is grey at its base and white
 * further up, so a camera that rises into one shouldn't be in the white at once. Like {@link LayeredInside} it is a number
 * that changes evenly as the point moves, across the steps of a ragged base as well, and holds outside a cloud too, up to
 * the face the point goes in by.
 *
 * @param near      how near the point is to an underside, or how far below one: 1 at it and under it, 0 from
 *                  {@link #RISE} blocks over it, and at the top of a cloud thinner than that
 * @param stepsOver how many steps of cloud lie over that underside, as {@link LayeredFaces#shade} counts them
 * @param storm     how stormy the clouds are there, 0 to 1
 * @since 1.9.1
 */
public record LayeredUnderside(float near, float stepsOver, float storm) {
    public static final LayeredUnderside NONE = new LayeredUnderside(0.0f, 0.0f, 0.0f);
    /** This far over its underside a cloud has its own colour again, in blocks. */
    static final double RISE = 24.0;
    /** The clouds within this many blocks count, the nearest ones the most. */
    static final double AROUND = 16.0;

    /** The underside of a build's clouds, of every level, round a point of cloud space. */
    public static LayeredUnderside around(LayeredBuild build, double cloudX, double overFloor, double cloudZ) {
        Sum sum = new Sum();
        for (LayeredLevels.Grid grid : LayeredLevels.GRIDS) {
            if (LayeredLevels.shown(grid.index(), build.levels()) && overFloor > grid.bottom() - AROUND && overFloor < grid.topBlocks() + AROUND) {
                sum.add(grid, grid.index() == 0 ? build.nearLow() : build.nearUpper(), cloudX, overFloor - grid.bottom(), cloudZ);
            }
        }
        return sum.near <= 0.0 ? NONE
            : new LayeredUnderside((float) (sum.near / sum.weight), (float) (sum.stepsOver / sum.near), (float) (sum.storm / sum.near));
    }

    /** This one while its build shows as much as {@code share} of the whole, and the rest of another. */
    public LayeredUnderside over(LayeredUnderside other, float share) {
        float mine = near * share;
        float both = mine + other.near * (1.0f - share);
        if (both <= 0.0f) {
            return NONE;
        }
        float part = mine / both;
        return new LayeredUnderside(both, other.stepsOver + (stepsOver - other.stepsOver) * part, other.storm + (storm - other.storm) * part);
    }

    private static final class Sum {
        double weight;
        double near;
        double stepsOver;
        double storm;

        void add(LayeredLevels.Grid grid, Map<ChunkKey, ChunkVoxels> chunks, double x, double overBottom, double z) {
            int cell = grid.cell();
            for (int cellZ = (int) Math.floor((z - AROUND) / cell); cellZ * cell < z + AROUND; cellZ++) {
                for (int cellX = (int) Math.floor((x - AROUND) / cell); cellX * cell < x + AROUND; cellX++) {
                    double dx = (cellX + 0.5) * cell - x;
                    double dz = (cellZ + 0.5) * cell - z;
                    double inReach = 1.0 - (dx * dx + dz * dz) / (AROUND * AROUND);
                    if (inReach <= 0.0) {
                        continue;
                    }
                    ChunkVoxels voxels = chunks.get(new ChunkKey(grid.index(), 0, Math.floorDiv(cellX, ChunkKey.CELLS), Math.floorDiv(cellZ, ChunkKey.CELLS)));
                    if (voxels != null) {
                        int index = ChunkVoxels.index(Math.floorMod(cellX, ChunkKey.CELLS), Math.floorMod(cellZ, ChunkKey.CELLS));
                        addColumn(voxels.low[index], voxels.high[index], voxels.storm[index] / 31.0, overBottom, inReach * inReach * cell * cell);
                    }
                }
            }
        }

        /** Each run of cloud in a column by itself: under one there may be open air, and then another cloud's top. */
        private void addColumn(long low, long high, double columnStorm, double overBottom, double columnWeight) {
            long leftLow = low;
            long leftHigh = high;
            while ((leftLow | leftHigh) != 0L) {
                int bottom = StepBits.lowest(leftLow, leftHigh);
                int top = StepBits.lowestRunTop(leftLow, leftHigh);
                leftLow &= ~StepBits.lowRange(bottom, top);
                leftHigh &= ~StepBits.highRange(bottom, top);
                double overUnderside = overBottom - bottom * LayeredLevels.STEP;
                double overTop = overBottom - top * LayeredLevels.STEP;
                double runWeight = columnWeight * (1.0 - LayeredFade.ease(Math.max(-overUnderside, overTop) / AROUND));
                double thickness = (top - bottom) * (double) LayeredLevels.STEP;
                double runNear = runWeight * (1.0 - LayeredFade.ease(overUnderside / Math.min(RISE, thickness)));
                weight += runWeight;
                near += runNear;
                stepsOver += runNear * StepBits.countFrom(low, high, bottom + 1);
                storm += runNear * columnStorm;
            }
        }
    }
}
