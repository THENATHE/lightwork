package com.thenathe.litelights.render.feature.clouds;

import java.util.Arrays;

/**
 * How deep in cloud each box of a window is, so that a line of sight can leap through the middle of a cloud and only has
 * to go step by step near its faces (include/clouds/near_clouds.glsl). A box has depth {@code n} when every box within
 * {@code n} columns along x and z, and within the same distance up and down, is cloud as well; one at a face has 0, as has
 * open air. Past the window's edge there is no cloud.
 */
final class CloudDepths {
    /** The deepest that is told apart: as far as the shaders follow a line of sight, in columns of two blocks. */
    static final int MOST = 16;

    private CloudDepths() {
    }

    /**
     * @param columns     how many columns the window has along x and along z, 64 at most
     * @param columnsHigh how many columns a step is as high as
     * @param boxes       1 where there is cloud, x first, then z, then height
     * @param before      the same of another build, whose cloud has to be there too, or null
     */
    static void work(int columns, int steps, int columnsHigh, byte[] boxes, byte[] before, byte[] depths) {
        Arrays.fill(depths, (byte) 0);
        // A bit for each box, a row of them along x in every long.
        long[] cloud = new long[columns * steps];
        for (int box = 0; box < columns * cloud.length; box++) {
            if (boxes[box] != 0 && (before == null || before[box] != 0)) {
                cloud[box / columns] |= 1L << box % columns;
            }
        }
        for (int depth = 1; depth <= MOST; depth++) {
            // The first of the columns that a step is as high as already takes a whole step up and down.
            long[] within = shrink(cloud, columns, steps, depth % columnsHigh == 1 % columnsHigh);
            boolean any = false;
            for (int row = 0; row < within.length; row++) {
                for (long left = within[row]; left != 0L; left &= left - 1L) {
                    depths[row * columns + Long.numberOfTrailingZeros(left)] = (byte) depth;
                    any = true;
                }
            }
            if (!any) {
                return;
            }
            cloud = within;
        }
    }

    /** The boxes with cloud on all sides, corners included, and above and below as well when asked. */
    private static long[] shrink(long[] cloud, int columns, int steps, boolean upAndDown) {
        long[] along = new long[cloud.length];
        for (int row = 0; row < cloud.length; row++) {
            along[row] = cloud[row] & cloud[row] << 1 & cloud[row] >>> 1;
        }
        long[] across = new long[cloud.length];
        for (int row = 0; row < cloud.length; row++) {
            int z = row % columns;
            across[row] = z == 0 || z == columns - 1 ? 0L : along[row - 1] & along[row] & along[row + 1];
        }
        if (!upAndDown) {
            return across;
        }
        long[] up = new long[cloud.length];
        for (int row = columns; row < cloud.length - columns; row++) {
            up[row] = across[row - columns] & across[row] & across[row + columns];
        }
        return up;
    }
}
