package com.thenathe.vibrancyvulkanized.air;

import java.util.Arrays;

/**
 * Finds what is connected in a box of blocks, a row of up to 64 at a time. Rows lie along x and have a bit for each block.
 * The one of y and z is number {@code y * depth + z}. Not for several threads at once.
 */
final class OpenRows {
    private final int height;
    private final int depth;
    /** The blocks that can be passed. */
    final long[] open;
    final long[] reached;
    /** Every row is in here at most once. */
    private final int[] waiting;
    private final boolean[] isWaiting;
    private int first;
    private int waitingCount;

    OpenRows(int height, int depth) {
        this.height = height;
        this.depth = depth;
        open = new long[height * depth];
        reached = new long[height * depth];
        waiting = new int[height * depth];
        isWaiting = new boolean[height * depth];
    }

    void forget() {
        Arrays.fill(reached, 0L);
    }

    /** Adds a block to what is reached if it is open, and all that connects to it by the sides of blocks. */
    void reachFrom(int x, int y, int z) {
        if (y < 0 || z < 0 || y >= height || z >= depth) {
            return;
        }

        reach(y * depth + z, 1L << x);

        while (waitingCount > 0) {
            int row = waiting[first];
            first = (first + 1) % waiting.length;
            waitingCount--;
            isWaiting[row] = false;

            long blocks = reached[row];
            int rowZ = row % depth;

            if (rowZ > 0) {
                reach(row - 1, blocks);
            }

            if (rowZ < depth - 1) {
                reach(row + 1, blocks);
            }

            if (row >= depth) {
                reach(row - depth, blocks);
            }

            if (row < reached.length - depth) {
                reach(row + depth, blocks);
            }
        }
    }

    private void reach(int row, long blocks) {
        long added = blocks & open[row] & ~reached[row];

        if (added == 0L) {
            return;
        }

        reached[row] |= spread(added, open[row]);

        if (!isWaiting[row]) {
            isWaiting[row] = true;
            waiting[(first + waitingCount) % waiting.length] = row;
            waitingCount++;
        }
    }

    /** {@code blocks} and everything in the row that has no gap in {@code open} between itself and one of them. */
    static long spread(long blocks, long open) {
        long up = blocks & open;
        long down = up;
        long passUp = open;
        long passDown = open;

        for (int step = 1; step < 64; step *= 2) {
            up |= passUp & up << step;
            passUp &= passUp << step;
            down |= passDown & down >>> step;
            passDown &= passDown >>> step;
        }

        return up | down;
    }
}
