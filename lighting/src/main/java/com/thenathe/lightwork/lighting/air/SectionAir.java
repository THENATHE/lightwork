package com.thenathe.lightwork.lighting.air;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The pockets of air in a section: blocks light can pass that connect to each other inside of it. Only pockets that touch
 * the section's border are kept, any other is a room of its own. Never changes, so it can be made on any thread.
 */
public final class SectionAir {
    /** Whether light can't pass a block at all. */
    @FunctionalInterface
    public interface ClosedBlocks {
        boolean isClosed(int x, int y, int z);
    }

    public static final int SIZE = 16;
    /** Sides in pairs, so that the last bit is the difference to the opposite one: -X, +X, -Y, +Y, -Z, +Z. */
    public static final int SIDES = 6;
    /** In place of a pocket's number, for a block that light can't pass. */
    public static final int CLOSED = -1;

    private static final int WORDS = SIZE * SIZE / Long.SIZE;
    private static final long ROW = 0xFFFFL;

    /** What a thread works with, kept for the next section: in flight there are thousands a second. In front of the constants below, which need it. */
    private static final ThreadLocal<Scratch> SCRATCH = ThreadLocal.withInitial(Scratch::new);

    private static final class Scratch {
        final OpenRows rows = new OpenRows(SIZE, SIZE);
        /** The blocks that are in a pocket already. */
        final long[] known = new long[SIZE * SIZE];
    }

    /** A section that has nothing in it, or that nobody knows anything about. */
    public static final SectionAir OPEN = of((x, y, z) -> false);
    private static final SectionAir SOLID = of((x, y, z) -> true);

    /** 16 bits for each row along x, four rows in each long, z before y. */
    private final long[] open;
    /** For each pocket the blocks at each of the six sides, 256 bits each. */
    private final long[][] borders;
    /** For each pocket a bit for each side it is at. */
    private final byte[] sides;

    private SectionAir(long[] open, long[][] borders) {
        this.open = open;
        this.borders = borders;
        sides = new byte[borders.length];

        for (int pocket = 0; pocket < borders.length; pocket++) {
            for (int word = 0; word < SIDES * WORDS; word++) {
                sides[pocket] |= (byte) (borders[pocket][word] == 0L ? 0 : 1 << word / WORDS);
            }
        }
    }

    public static SectionAir of(ClosedBlocks blocks) {
        Scratch scratch = SCRATCH.get();
        OpenRows rows = scratch.rows;
        boolean isOpen = true;
        boolean isSolid = true;

        for (int y = 0; y < SIZE; y++) {
            for (int z = 0; z < SIZE; z++) {
                long row = 0L;

                for (int x = 0; x < SIZE; x++) {
                    if (!blocks.isClosed(x, y, z)) {
                        row |= 1L << x;
                    }
                }

                rows.open[y * SIZE + z] = row;
                isOpen &= row == ROW;
                isSolid &= row == 0L;
            }
        }

        // most sections are one or the other
        if (isOpen && OPEN != null) {
            return OPEN;
        }

        if (isSolid && SOLID != null) {
            return SOLID;
        }

        return new SectionAir(pack(rows.open), findPockets(rows, scratch.known));
    }

    private static long[] pack(long[] rows) {
        long[] packed = new long[rows.length / 4];

        for (int row = 0; row < rows.length; row++) {
            packed[row / 4] |= rows[row] << row % 4 * SIZE;
        }

        return packed;
    }

    private static long[][] findPockets(OpenRows rows, long[] known) {
        List<long[]> pockets = new ArrayList<>();
        Arrays.fill(known, 0L);

        for (int row = 0; row < known.length; row++) {
            int y = row / SIZE;
            int z = row % SIZE;
            boolean isAtSide = y == 0 || y == SIZE - 1 || z == 0 || z == SIZE - 1;
            long starts = isAtSide ? ROW : 1L | 1L << SIZE - 1;

            while (true) {
                long left = rows.open[row] & starts & ~known[row];

                if (left == 0L) {
                    break;
                }

                rows.forget();
                rows.reachFrom(Long.numberOfTrailingZeros(left), y, z);
                pockets.add(bordersOf(rows.reached));

                for (int i = 0; i < known.length; i++) {
                    known[i] |= rows.reached[i];
                }
            }
        }

        return pockets.toArray(long[][]::new);
    }

    /** Both blocks of a pair on either side of a border have the same bit in their sections. */
    private static long[] bordersOf(long[] rows) {
        long[] borders = new long[SIDES * WORDS];

        for (int y = 0; y < SIZE; y++) {
            for (int z = 0; z < SIZE; z++) {
                long row = rows[y * SIZE + z];
                int bit = y * SIZE + z;

                borders[bit / 64] |= (row & 1L) << bit % 64;
                borders[WORDS + bit / 64] |= (row >>> SIZE - 1 & 1L) << bit % 64;

                if (y == 0 || y == SIZE - 1) {
                    borders[(y == 0 ? 2 : 3) * WORDS + z / 4] |= row << z % 4 * SIZE;
                }

                if (z == 0 || z == SIZE - 1) {
                    borders[(z == 0 ? 4 : 5) * WORDS + y / 4] |= row << y % 4 * SIZE;
                }
            }
        }

        return borders;
    }

    /** How many pockets touch the border. */
    int count() {
        return borders.length;
    }

    boolean touches(int pocket, int side) {
        return (sides[pocket] >> side & 1) != 0;
    }

    /** Whether a pocket goes on in one of the section beyond {@code side}. */
    boolean connects(int pocket, int side, SectionAir beyond, int otherPocket) {
        // above the ground nearly all of them are
        if (this == OPEN && beyond == OPEN) {
            return true;
        }

        long[] border = borders[pocket];
        long[] other = beyond.borders[otherPocket];
        int start = side * WORDS;
        int otherStart = (side ^ 1) * WORDS;

        for (int i = 0; i < WORDS; i++) {
            if ((border[start + i] & other[otherStart + i]) != 0L) {
                return true;
            }
        }

        return false;
    }

    /** The 16 blocks along x, a bit for each that is open. */
    long row(int y, int z) {
        int row = y * SIZE + z;
        return open[row / 4] >>> row % 4 * SIZE & ROW;
    }

    boolean isClosed(int x, int y, int z) {
        return (row(y, z) >>> x & 1L) == 0L;
    }

    /** The number of the pocket a block is in, {@link #CLOSED}, or below that for one that doesn't touch the border. */
    int pocketAt(int x, int y, int z) {
        if (isClosed(x, y, z)) {
            return CLOSED;
        }

        if (this == OPEN) {
            return 0;
        }

        OpenRows rows = SCRATCH.get().rows;
        rows.forget();

        for (int row = 0; row < rows.open.length; row++) {
            rows.open[row] = row(row / SIZE, row % SIZE);
        }

        rows.reachFrom(x, y, z);
        long[] reached = bordersOf(rows.reached);

        for (int pocket = 0; pocket < borders.length; pocket++) {
            if (Arrays.equals(borders[pocket], reached)) {
                return pocket;
            }
        }

        for (int row = 0; row < rows.reached.length; row++) {
            if (rows.reached[row] != 0L) {
                return CLOSED - 1 - (row * SIZE + Long.numberOfTrailingZeros(rows.reached[row]));
            }
        }

        throw new IllegalStateException("An open block is in no pocket");
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof SectionAir air && Arrays.equals(open, air.open);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(open);
    }
}
