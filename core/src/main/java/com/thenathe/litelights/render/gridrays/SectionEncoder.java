package com.thenathe.litelights.render.gridrays;

import java.util.Arrays;

/**
 * Turns the blocks of one chunk section into its record for the grid ({@link GridFormat}). One per worker thread:
 * {@link #start}, {@link #putSolid} or {@link #putSpecial} for every block that isn't air, then {@link #finish}.
 */
public final class SectionEncoder {
    /** {@link #finish} returns these for a section that needs no record. */
    public static final int[] ALL_EMPTY = new int[0];
    public static final int[] ALL_SOLID = new int[0];

    /** The section with a block of padding on every side, so that looking around a block never leaves the array. */
    private static final int PADDED = 18;
    private static final int LAYER = PADDED * PADDED;
    /** Further than any block of a section is from another. */
    private static final byte NOWHERE_NEAR = 64;
    /** The thirteen neighbours that come before a block when the section is gone through in order; the other thirteen are their opposites. */
    private static final int[] EARLIER = earlierNeighbours();

    /** How far each block is from the nearest one that isn't air, counting a step along a diagonal as one. */
    private final byte[] distance = new byte[PADDED * LAYER];
    private final int[] special = new int[GridFormat.BLOCKS / 32];
    /** The word of each special block by its place in the section; the record lists them in that order. */
    private final int[] entries = new int[GridFormat.BLOCKS];
    /** What each special block has for its four bits: {@link GridFormat#BLOCK_SPECIAL}, or leaves or a plant. */
    private final byte[] sorts = new byte[GridFormat.BLOCKS];
    private int solidCount;
    private int specialCount;
    private int sides;

    private static int[] earlierNeighbours() {
        int[] offsets = new int[13];
        int count = 0;
        for (int y = -1; y <= 1; y++) {
            for (int z = -1; z <= 1; z++) {
                for (int x = -1; x <= 1; x++) {
                    int offset = x + z * PADDED + y * LAYER;
                    if (offset < 0) {
                        offsets[count++] = offset;
                    }
                }
            }
        }
        return offsets;
    }

    private static int padded(int x, int y, int z) {
        return x + 1 + (z + 1) * PADDED + (y + 1) * LAYER;
    }

    public void start() {
        Arrays.fill(distance, NOWHERE_NEAR);
        Arrays.fill(special, 0);
        solidCount = 0;
        specialCount = 0;
        sides = 0;
    }

    public void putSolid(int x, int y, int z) {
        occupy(x, y, z);
        solidCount++;
    }

    /** A block with a kind. {@code entry} is its word, from {@link GridFormat#specialEntry}. */
    public void putSpecial(int x, int y, int z, int entry) {
        putSpecial(x, y, z, entry, GridFormat.BLOCK_SPECIAL);
    }

    /**
     * {@code sort} is what the block's four bits say: {@link GridFormat#BLOCK_SPECIAL}, or leaves or a plant. Another one at the
     * same place takes the place of the first.
     */
    public void putSpecial(int x, int y, int z, int entry, int sort) {
        occupy(x, y, z);
        int block = GridFormat.blockIndex(x, y, z);
        int bit = 1 << (block & 31);
        if ((special[block >> 5] & bit) == 0) {
            special[block >> 5] |= bit;
            specialCount++;
        }
        entries[block] = entry;
        sorts[block] = (byte) sort;
    }

    private void occupy(int x, int y, int z) {
        distance[padded(x, y, z)] = 0;
        sides |= atEdge(x, 0) | atEdge(y, 1) | atEdge(z, 2);
    }

    private static int atEdge(int coordinate, int axis) {
        return coordinate == 0 ? 1 << GridFormat.side(axis, false) : coordinate == 15 ? 1 << GridFormat.side(axis, true) : 0;
    }

    /**
     * Which of the section's six outermost layers have a block, a bit for each side as {@link GridFormat#side} counts
     * them. Rays that pass a section's edge closely want to know what is beyond it.
     */
    public int sides() {
        return sides;
    }

    public int[] finish() {
        if (specialCount == 0) {
            if (solidCount == 0) {
                return ALL_EMPTY;
            }
            if (solidCount == GridFormat.BLOCKS) {
                return ALL_SOLID;
            }
        }
        measureDistances();
        int[] record = new int[specialCount == 0 ? GridFormat.WORDS_WITHOUT_SPECIALS : GridFormat.ENTRIES_AT + specialCount];
        for (int block = 0; block < GridFormat.BLOCKS; block++) {
            int away = distance[padded(block & 15, block >> 8, block >> 4 & 15)];
            int value;
            if (away > 0) {
                value = GridFormat.FIRST_CLEAR + Math.min(away - 1, GridFormat.MOST_CLEAR);
            } else {
                value = (special[block >> 5] >>> (block & 31) & 1) != 0 ? sorts[block] : GridFormat.BLOCK_SOLID;
            }
            record[GridFormat.BLOCKS_AT + (block >> 3)] |= value << (block & 7) * 4;
        }
        if (specialCount == 0) {
            return record;
        }
        System.arraycopy(special, 0, record, GridFormat.SPECIAL_AT, special.length);
        int before = 0;
        for (int word = 0; word < special.length; word++) {
            record[GridFormat.RANKS_AT + (word >> 1)] |= before << ((word & 1) * 16);
            for (int bits = special[word]; bits != 0; bits &= bits - 1) {
                int block = word << 5 | Integer.numberOfTrailingZeros(bits);
                record[GridFormat.ENTRIES_AT + before++] = entries[block];
            }
        }
        return record;
    }

    /** Once through the section forwards and once backwards, each block taking one more than the least of its neighbours. */
    private void measureDistances() {
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                int at = padded(0, y, z);
                for (int x = 0; x < 16; x++, at++) {
                    int least = distance[at];
                    for (int offset : EARLIER) {
                        least = Math.min(least, distance[at + offset] + 1);
                    }
                    distance[at] = (byte) least;
                }
            }
        }
        for (int y = 15; y >= 0; y--) {
            for (int z = 15; z >= 0; z--) {
                int at = padded(15, y, z);
                for (int x = 15; x >= 0; x--, at--) {
                    int least = distance[at];
                    for (int offset : EARLIER) {
                        least = Math.min(least, distance[at - offset] + 1);
                    }
                    distance[at] = (byte) least;
                }
            }
        }
    }
}
