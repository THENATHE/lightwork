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

    /** Four rows of 16 blocks along x to a long, z before y, so that a whole section fits in these. */
    private static final int WORDS = GridFormat.BLOCKS / Long.SIZE;
    private static final int WORDS_PER_LAYER = WORDS / 16;
    /** Every block of a long's four rows but the last of each row. */
    private static final long ALL_BUT_LAST_IN_ROW = 0x7FFF7FFF7FFF7FFFL;
    /** The lowest bit of each block's four in a record. */
    private static final long LOWEST_OF_FOUR = 0x1111111111111111L;
    private static final int BITS_PER_BLOCK = 4;

    /** The blocks that aren't air, a bit for each. */
    private final long[] occupied = new long[WORDS];
    private final long[] reached = new long[WORDS];
    private final long[] grown = new long[WORDS];
    /** One bit of what each empty block has for its four, for all of them: the lowest bits come first. */
    private final long[][] clear = new long[BITS_PER_BLOCK][WORDS];
    private final int[] special = new int[GridFormat.BLOCKS / 32];
    /** The word of each special block by its place in the section; the record lists them in that order. */
    private final int[] entries = new int[GridFormat.BLOCKS];
    /** What each special block has for its four bits: {@link GridFormat#BLOCK_SPECIAL}, or leaves or a plant. */
    private final byte[] sorts = new byte[GridFormat.BLOCKS];
    private int solidCount;
    private int specialCount;
    private int sides;

    public void start() {
        Arrays.fill(occupied, 0L);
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
        int block = GridFormat.blockIndex(x, y, z);
        occupied[block >> 6] |= 1L << block;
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
        int[] record = new int[specialCount == 0 ? GridFormat.WORDS_WITHOUT_SPECIALS : GridFormat.ENTRIES_AT + specialCount];
        measureClearRoom();
        putClearRoom(record);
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
                // a block that is neither solid nor empty has nothing there yet, and solid ones keep their zero
                record[GridFormat.BLOCKS_AT + (block >> 3)] |= sorts[block] << (block & 7) * BITS_PER_BLOCK;
            }
        }
        return record;
    }

    /**
     * How far each empty block is from the nearest one that isn't, counting a step along a diagonal as one. What isn't air
     * grows by a block in every direction at a time, and what is reached with a step is as far away as there were steps.
     */
    private void measureClearRoom() {
        for (long[] bit : clear) {
            Arrays.fill(bit, 0L);
        }
        System.arraycopy(occupied, 0, reached, 0, WORDS);
        boolean isAllReached = false;
        for (int room = 0; room < GridFormat.MOST_CLEAR && !isAllReached; room++) {
            grow();
            isAllReached = true;
            for (int word = 0; word < WORDS; word++) {
                putClear(word, grown[word] & ~reached[word], GridFormat.FIRST_CLEAR + room);
                reached[word] = grown[word];
                isAllReached &= grown[word] == -1L;
            }
        }
        for (int word = 0; word < WORDS && !isAllReached; word++) {
            putClear(word, ~reached[word], GridFormat.FIRST_CLEAR + GridFormat.MOST_CLEAR);
        }
    }

    private void putClear(int word, long blocks, int value) {
        for (int bit = 0; bit < BITS_PER_BLOCK; bit++) {
            if ((value >> bit & 1) != 0) {
                clear[bit][word] |= blocks;
            }
        }
    }

    /** {@link #reached} with every block around it, in {@link #grown}: along x and z within each layer, then from layer to layer. */
    private void grow() {
        for (int layer = 0; layer < WORDS; layer += WORDS_PER_LAYER) {
            long before = 0L;
            long rows = alongRows(reached[layer]);
            for (int word = layer; word < layer + WORDS_PER_LAYER; word++) {
                long after = word + 1 < layer + WORDS_PER_LAYER ? alongRows(reached[word + 1]) : 0L;
                grown[word] = rows | rows << 16 | before >>> 48 | rows >>> 16 | after << 48;
                before = rows;
                rows = after;
            }
        }
        for (int column = 0; column < WORDS_PER_LAYER; column++) {
            long below = 0L;
            for (int word = column; word < WORDS; word += WORDS_PER_LAYER) {
                long here = grown[word];
                long above = word + WORDS_PER_LAYER < WORDS ? grown[word + WORDS_PER_LAYER] : 0L;
                grown[word] = below | here | above;
                below = here;
            }
        }
    }

    private static long alongRows(long rows) {
        return rows | (rows & ALL_BUT_LAST_IN_ROW) << 1 | rows >>> 1 & ALL_BUT_LAST_IN_ROW;
    }

    private void putClearRoom(int[] record) {
        for (int row = 0; row < GridFormat.BLOCKS / 16; row++) {
            long blocks = 0L;
            for (int bit = 0; bit < BITS_PER_BLOCK; bit++) {
                long ofRow = clear[bit][row >> 2] >>> (row & 3) * 16 & 0xFFFFL;
                blocks |= Long.expand(ofRow, LOWEST_OF_FOUR) << bit;
            }
            record[GridFormat.BLOCKS_AT + row * 2] = (int) blocks;
            record[GridFormat.BLOCKS_AT + row * 2 + 1] = (int) (blocks >>> 32);
        }
    }
}
