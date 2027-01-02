package com.thenathe.layeredclouds;

import java.util.Arrays;

/**
 * The columns clouds of puffs are filled into: a patch of a grid, each column's steps two longs
 * ({@link StepBits}), so a column may hold several runs of cloud with open air between them. Everything here works on
 * whole columns of bits at once.
 */
final class PuffColumns {
    /** The billows on the tops and the sag of the undersides: how long the noise is, in boxes. */
    private static final double SURFACE_CELLS = 4.5;
    /** Tidying is left out where it would take more than this share of a small cloud. */
    private static final double MOST_TIDIED = 0.4;
    /** How many boxes the upper and lower edges of an upright stretch are cut back at most. */
    private static final int STAIR_PASSES = 2;
    private static final int[] SIDE_X = {-1, 1, 0, 0};
    private static final int[] SIDE_Z = {0, 0, -1, 1};

    final int minX;
    final int minZ;
    final int width;
    final int depth;
    /** The columns' steps, in arrays that may be longer than the patch is. */
    final long[] low;
    final long[] high;
    private final int columns;
    /** The grid's cells, which the noise is measured in, and how wide a column is, in blocks. */
    private final int cell;
    private final int box;
    private final int mostSteps;
    private final long seed;

    /**
     * @param cell      a grid's cells, in blocks
     * @param scale     how many of them a column is wide, as a far chunk's are
     * @param minX      the first column, in columns
     * @param mostSteps the step no cloud reaches past
     */
    PuffColumns(int cell, int scale, int minX, int minZ, int width, int depth, int mostSteps, long seed) {
        this(cell, scale, minX, minZ, width, depth, mostSteps, seed, Room.ofThread(width * depth));
    }

    /** In arrays another patch was filled into before, which is gone with this. */
    PuffColumns(int cell, int scale, int minX, int minZ, int width, int depth, int mostSteps, long seed, Room room) {
        this.cell = cell;
        box = cell * scale;
        this.minX = minX;
        this.minZ = minZ;
        this.width = width;
        this.depth = depth;
        this.mostSteps = mostSteps;
        this.seed = seed;
        low = room.low;
        high = room.high;
        columns = width * depth;
        Arrays.fill(low, 0, columns, 0L);
        Arrays.fill(high, 0, columns, 0L);
    }

    /** What a patch of so many columns, or fewer, is filled into. */
    static final class Room {
        private static final ThreadLocal<Room> OF_THREAD = ThreadLocal.withInitial(() -> new Room(0));

        private final long[] low;
        private final long[] high;

        Room(int columns) {
            low = new long[columns];
            high = new long[columns];
        }

        /** The calling thread's own, for a patch that is read before the thread fills another. */
        private static Room ofThread(int columns) {
            Room room = OF_THREAD.get();
            if (room.low.length < columns) {
                room = new Room(columns);
                OF_THREAD.set(room);
            }
            return room;
        }
    }

    /** Steps by column for the time a patch is evened out, each at least as long as it has columns and with anything in it. */
    private static final class Work {
        private static final ThreadLocal<Work> OF_THREAD = ThreadLocal.withInitial(Work::new);

        private long[] low = new long[0];
        private long[] high = low;
        private long[] otherLow = low;
        private long[] otherHigh = low;

        static Work with(int columns) {
            Work work = OF_THREAD.get();
            if (work.low.length < columns) {
                work.low = new long[columns];
                work.high = new long[columns];
                work.otherLow = new long[columns];
                work.otherHigh = new long[columns];
            }
            return work;
        }
    }

    /**
     * Fills a puff in.
     *
     * @param billow how far the noise lifts and lowers its top, in steps
     * @param sag    how far another lifts and lowers its underside, in steps
     */
    void add(Puff puff, double billow, double sag) {
        // A thin puff takes less of both, or the noise would cut it up.
        double topNoise = billow * Math.min(1.0, puff.up() / (LayeredLevels.STEP * 2.5));
        double bottomNoise = sag * Math.min(1.0, 0.35 + puff.down() / (LayeredLevels.STEP * 4.0));
        fill(puff, topNoise, bottomNoise, true);
    }

    /** Takes a puff's boxes out: a bite of dry air. */
    void bite(Puff puff) {
        fill(puff, 0.0, 0.0, false);
    }

    private void fill(Puff puff, double topNoise, double bottomNoise, boolean cloud) {
        Puff.Reader reader = puff.reader(cell);
        double reach = puff.reach();
        int fromX = Math.max(0, columnOf(puff.x() - reach) - minX);
        int toX = Math.min(width - 1, columnOf(puff.x() + reach) - minX);
        int fromZ = Math.max(0, columnOf(puff.z() - reach) - minZ);
        int toZ = Math.min(depth - 1, columnOf(puff.z() + reach) - minZ);
        for (int z = fromZ; z <= toZ; z++) {
            for (int x = fromX; x <= toX; x++) {
                if (!reader.reads((minX + x + 0.5) * box, (minZ + z + 0.5) * box)) {
                    continue;
                }
                double lifted = topNoise == 0.0 ? 0.0 : topNoise * surfaceNoise(x, z, 0);
                double sagged = bottomNoise == 0.0 ? 0.0 : bottomNoise * surfaceNoise(x, z, 32);
                int bottom = Math.clamp(Math.round(reader.bottom / LayeredLevels.STEP + sagged), 0, mostSteps - 1);
                int top = Math.clamp(Math.round(reader.top / LayeredLevels.STEP + lifted), bottom + 1, mostSteps);
                int index = x + z * width;
                if (cloud) {
                    fillRun(index, bottom, top);
                } else {
                    low[index] &= ~StepBits.lowRange(bottom, top);
                    high[index] &= ~StepBits.highRange(bottom, top);
                }
            }
        }
    }

    void fillRun(int index, int bottom, int top) {
        low[index] |= StepBits.lowRange(bottom, top);
        high[index] |= StepBits.highRange(bottom, top);
    }

    /** The cloud's own surface noise at a column, −1 to 1, from the part of its seed {@code bits} up. */
    double surfaceNoise(int x, int z, int bits) {
        double perBlock = 1.0 / (SURFACE_CELLS * cell);
        return PuffNoise.at((minX + x + 0.5) * box * perBlock + PuffNoise.startX(seed >>> bits),
            (minZ + z + 0.5) * box * perBlock + PuffNoise.startZ(seed >>> bits));
    }

    /**
     * Hollows the underside under a tower, where the air rises: deepest under its middle.
     *
     * @param steps how deep at most; a column keeps at least {@code thinnest} steps over the hollow
     */
    void hollow(double x, double z, double radius, double steps, int thinnest) {
        int fromX = Math.max(0, columnOf(x - radius) - minX);
        int toX = Math.min(width - 1, columnOf(x + radius) - minX);
        int fromZ = Math.max(0, columnOf(z - radius) - minZ);
        int toZ = Math.min(depth - 1, columnOf(z + radius) - minZ);
        for (int row = fromZ; row <= toZ; row++) {
            for (int column = fromX; column <= toX; column++) {
                double dx = ((minX + column + 0.5) * box - x) / radius;
                double dz = ((minZ + row + 0.5) * box - z) / radius;
                double inside = 1.0 - dx * dx - dz * dz;
                int index = column + row * width;
                if (inside <= 0.0 || (low[index] | high[index]) == 0L) {
                    continue;
                }
                int bottom = StepBits.lowest(low[index], high[index]);
                int top = StepBits.lowestRunTop(low[index], high[index]);
                int lift = (int) Math.round(steps * inside + 0.5 * surfaceNoise(column, row, 16));
                int raised = Math.min(bottom + lift, top - thinnest);
                if (raised > bottom) {
                    low[index] &= ~StepBits.lowRange(bottom, raised);
                    high[index] &= ~StepBits.highRange(bottom, raised);
                }
            }
        }
    }

    /**
     * Evens the cloud out, a column of bits at a time:
     * <ol>
     *   <li>the upper and lower edges of upright stretches three steps high and more are cut back, so a wall ends in
     *   stairs;</li>
     *   <li>a box with fewer than four of its eight neighbours in its own step goes, and then one with fewer than two beside
     *   it: a knob on a summit, a square corner, a lone column. A hole with cloud on all four sides is filled, and so is a
     *   slit one step high;</li>
     *   <li>only the largest piece joined through faces is kept, so the cloud is one piece whatever its puffs and bites
     *   did.</li>
     * </ol>
     */
    void finish() {
        for (int pass = 0; pass < STAIR_PASSES; pass++) {
            cutStairs();
        }
        // Not in the array that tidying works in.
        Work work = Work.with(columns);
        System.arraycopy(low, 0, work.otherLow, 0, columns);
        System.arraycopy(high, 0, work.otherHigh, 0, columns);
        long boxes = count();
        tidyOutlines();
        if (count() < boxes * (1.0 - MOST_TIDIED)) {
            System.arraycopy(work.otherLow, 0, low, 0, columns);
            System.arraycopy(work.otherHigh, 0, high, 0, columns);
        }
        for (int index = 0; index < columns; index++) {
            closeSlits(index);
        }
        keepLargestPiece();
    }

    /** The second of {@link #finish}'s steps, without the slits: a column's boxes depend on those three columns round it. */
    void tidyOutlines() {
        dropKnobs(low);
        dropKnobs(high);
        for (int pass = 0; pass < 2; pass++) {
            tidy(low);
            tidy(high);
        }
    }

    /** Takes the top box off every upright stretch of three with open air over it, and the lowest off one with air under it. */
    private void cutStairs() {
        Work work = Work.with(columns);
        long[] cutLow = work.low;
        long[] cutHigh = work.high;
        Arrays.fill(cutLow, 0, columns, 0L);
        Arrays.fill(cutHigh, 0, columns, 0L);
        for (int z = 0; z < depth; z++) {
            for (int x = 0; x < width; x++) {
                int index = x + z * width;
                long columnLow = low[index];
                long columnHigh = high[index];
                if ((columnLow | columnHigh) == 0L) {
                    continue;
                }
                long topsLow = columnLow & ~(columnLow >>> 1 | columnHigh << 63);
                long topsHigh = columnHigh & ~(columnHigh >>> 1);
                long bottomsLow = columnLow & ~(columnLow << 1);
                long bottomsHigh = columnHigh & ~(columnHigh << 1 | columnLow >>> 63);
                for (int side = 0; side < 4; side++) {
                    int besideX = x + SIDE_X[side];
                    int besideZ = z + SIDE_Z[side];
                    long openLow = columnLow & ~at(low, besideX, besideZ);
                    long openHigh = columnHigh & ~at(high, besideX, besideZ);
                    long underLow = openLow << 1 & openLow << 2;
                    long underHigh = (openHigh << 1 | openLow >>> 63) & (openHigh << 2 | openLow >>> 62);
                    long overLow = (openLow >>> 1 | openHigh << 63) & (openLow >>> 2 | openHigh << 62);
                    long overHigh = openHigh >>> 1 & openHigh >>> 2;
                    cutLow[index] |= openLow & (topsLow & underLow | bottomsLow & overLow);
                    cutHigh[index] |= openHigh & (topsHigh & underHigh | bottomsHigh & overHigh);
                }
            }
        }
        for (int index = 0; index < columns; index++) {
            low[index] &= ~cutLow[index];
            high[index] &= ~cutHigh[index];
        }
    }

    private long at(long[] steps, int x, int z) {
        return x < 0 || z < 0 || x >= width || z >= depth ? 0L : steps[x + z * width];
    }

    private void closeSlits(int index) {
        long over = low[index] >>> 1 | high[index] << 63;
        long under = high[index] << 1 | low[index] >>> 63;
        long closedLow = over & low[index] << 1;
        long closedHigh = high[index] >>> 1 & under;
        low[index] |= closedLow;
        high[index] |= closedHigh;
    }

    /** Keeps the boxes with at least four of their eight neighbours, counted for all the steps of a column at once. */
    private void dropKnobs(long[] steps) {
        long[] before = Work.with(columns).low;
        System.arraycopy(steps, 0, before, 0, columns);
        for (int z = 0; z < depth; z++) {
            for (int x = 0; x < width; x++) {
                long here = before[x + z * width];
                if (here == 0L) {
                    continue;
                }
                long a = at(before, x - 1, z - 1);
                long b = at(before, x, z - 1);
                long c = at(before, x + 1, z - 1);
                long d = at(before, x - 1, z);
                long e = at(before, x + 1, z);
                long f = at(before, x - 1, z + 1);
                long g = at(before, x, z + 1);
                long h = at(before, x + 1, z + 1);
                // Each step's count in binary: three sums of three, what each carries over is a two.
                long onesFirst = a ^ b ^ c;
                long onesSecond = d ^ e ^ f;
                long onesThird = g ^ h ^ onesFirst;
                long twosFirst = twoOfThree(a, b, c);
                long twosSecond = twoOfThree(d, e, f);
                long twosThird = twoOfThree(g, h, onesFirst);
                long twosFourth = onesSecond & onesThird;
                steps[x + z * width] = here & twoOfFour(twosFirst, twosSecond, twosThird, twosFourth);
            }
        }
    }

    /** Keeps the boxes with two side neighbours at least, and fills the holes with four. */
    private void tidy(long[] steps) {
        long[] before = Work.with(columns).low;
        System.arraycopy(steps, 0, before, 0, columns);
        for (int z = 0; z < depth; z++) {
            for (int x = 0; x < width; x++) {
                long west = at(before, x - 1, z);
                long east = at(before, x + 1, z);
                long north = at(before, x, z - 1);
                long south = at(before, x, z + 1);
                steps[x + z * width] = before[x + z * width] & twoOfFour(west, east, north, south) | west & east & north & south;
            }
        }
    }

    private static long twoOfThree(long a, long b, long c) {
        return a & b | c & (a | b);
    }

    private static long twoOfFour(long a, long b, long c, long d) {
        return a & b | c & d | (a | b) & (c | d);
    }

    private long count() {
        long boxes = 0;
        for (int index = 0; index < columns; index++) {
            boxes += Long.bitCount(low[index]) + Long.bitCount(high[index]);
        }
        return boxes;
    }

    /** Drops every box not joined through faces to the piece with the most boxes. */
    private void keepLargestPiece() {
        Work work = Work.with(columns);
        long[] leftLow = work.low;
        long[] leftHigh = work.high;
        long[] pieceLow = work.otherLow;
        long[] pieceHigh = work.otherHigh;
        System.arraycopy(low, 0, leftLow, 0, columns);
        System.arraycopy(high, 0, leftHigh, 0, columns);
        Arrays.fill(pieceLow, 0, columns, 0L);
        Arrays.fill(pieceHigh, 0, columns, 0L);
        long most = 0;
        long left = count();
        Arrays.fill(low, 0, columns, 0L);
        Arrays.fill(high, 0, columns, 0L);
        for (int start = 0; start < columns && left > most; start++) {
            while ((leftLow[start] | leftHigh[start]) != 0L) {
                long boxes = takePiece(leftLow, leftHigh, start, pieceLow, pieceHigh);
                left -= boxes;
                boolean largest = boxes > most;
                if (largest) {
                    most = boxes;
                }
                for (int index = 0; index < columns; index++) {
                    if (largest) {
                        low[index] = pieceLow[index];
                        high[index] = pieceHigh[index];
                    }
                    pieceLow[index] = 0L;
                    pieceHigh[index] = 0L;
                }
            }
        }
    }

    /**
     * Moves the piece holding a column's lowest run from the boxes left into {@code pieceLow} and {@code pieceHigh}: from
     * column to column, each time every run the piece touches, whole.
     *
     * @return how many boxes it has
     */
    private long takePiece(long[] leftLow, long[] leftHigh, int start, long[] pieceLow, long[] pieceHigh) {
        int[] open = new int[256];
        int waiting = 0;
        long boxes = 0;
        int bottom = StepBits.lowest(leftLow[start], leftHigh[start]);
        int top = StepBits.lowestRunTop(leftLow[start], leftHigh[start]);
        pieceLow[start] = StepBits.lowRange(bottom, top);
        pieceHigh[start] = StepBits.highRange(bottom, top);
        leftLow[start] &= ~pieceLow[start];
        leftHigh[start] &= ~pieceHigh[start];
        boxes += top - bottom;
        open[waiting++] = start;
        while (waiting > 0) {
            int index = open[--waiting];
            int x = index % width;
            int z = index / width;
            for (int side = 0; side < 4; side++) {
                int nextX = x + SIDE_X[side];
                int nextZ = z + SIDE_Z[side];
                if (nextX < 0 || nextZ < 0 || nextX >= width || nextZ >= depth) {
                    continue;
                }
                int next = nextX + nextZ * width;
                long touchedLow = leftLow[next] & pieceLow[index];
                long touchedHigh = leftHigh[next] & pieceHigh[index];
                if ((touchedLow | touchedHigh) == 0L) {
                    continue;
                }
                while ((touchedLow | touchedHigh) != 0L) {
                    int step = StepBits.lowest(touchedLow, touchedHigh);
                    int from = StepBits.runBottom(leftLow[next], leftHigh[next], step);
                    int to = StepBits.runTop(leftLow[next], leftHigh[next], step);
                    long runLow = StepBits.lowRange(from, to);
                    long runHigh = StepBits.highRange(from, to);
                    pieceLow[next] |= runLow;
                    pieceHigh[next] |= runHigh;
                    leftLow[next] &= ~runLow;
                    leftHigh[next] &= ~runHigh;
                    touchedLow &= ~runLow;
                    touchedHigh &= ~runHigh;
                    boxes += to - from;
                }
                if (waiting == open.length) {
                    open = Arrays.copyOf(open, open.length * 2);
                }
                open[waiting++] = next;
            }
        }
        return boxes;
    }

    /** Which column a point is in. */
    private int columnOf(double block) {
        return (int) Math.floor(block / box);
    }
}
