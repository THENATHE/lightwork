package com.thenathe.lightwork.lighting.render;

import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import java.util.Arrays;
import java.util.List;

/**
 * Which part of the answers of the lamps' rays each lamp has ({@code lamp_answers.glsl}). A pixel has
 * {@link #MOST} parts, and two lamps can share one as long as there is no place that the light of both gets to:
 * no pixel asks for both then.
 */
final class LampSlots {
    /** With one bit for each lamp, in the two words a pixel has. */
    static final int MOST = 64;
    static final int NONE = -1;

    private LampSlots() {
    }

    /**
     * A slot for each lamp, given the cells its light gets to ({@link LampGrid#cellsOf}): the lowest that no lamp
     * before it has in any of those cells, or {@link #NONE} where every one is taken. Lamps that come first keep
     * what they would have without those after them.
     */
    static int[] assign(List<int[]> cellsOfLamps) {
        int[] before = new int[cellsOfLamps.size()];
        Arrays.fill(before, NONE);
        return assign(cellsOfLamps, before);
    }

    /**
     * The same for lamps of which some had a slot already, in {@code before}. Those keep theirs, so that what the rays
     * found for them stays true when a lamp comes or goes somewhere else. The others take what is left.
     */
    static int[] assign(List<int[]> cellsOfLamps, int[] before) {
        return assign(cellsOfLamps, before, cellsOfLamps.size());
    }

    /**
     * The same where only the first {@code certain} lamps need a slot. The others can do without, so they get what is
     * left by the first ones, those that are new among them included.
     */
    static int[] assign(List<int[]> cellsOfLamps, int[] before, int certain) {
        Int2LongOpenHashMap taken = new Int2LongOpenHashMap();
        int[] slots = new int[cellsOfLamps.size()];
        assign(cellsOfLamps, before, slots, 0, certain, taken);
        assign(cellsOfLamps, before, slots, certain, slots.length, taken);
        return slots;
    }

    private static void assign(List<int[]> cellsOfLamps, int[] before, int[] slots, int from, int to, Int2LongOpenHashMap taken) {
        boolean[] isKept = new boolean[slots.length];

        for (int lamp = from; lamp < to; lamp++) {
            int[] cells = cellsOfLamps.get(lamp);
            long used = 0L;

            for (int cell : cells) {
                used |= taken.get(cell);
            }

            // two that had the same slot can't have shared a cell, unless one of them has moved
            if (before[lamp] == NONE || (used >>> before[lamp] & 1L) != 0L) {
                continue;
            }

            slots[lamp] = before[lamp];
            isKept[lamp] = true;

            for (int cell : cells) {
                taken.put(cell, taken.get(cell) | 1L << before[lamp]);
            }
        }

        for (int lamp = from; lamp < to; lamp++) {
            if (isKept[lamp]) {
                continue;
            }

            int[] cells = cellsOfLamps.get(lamp);
            long used = 0L;

            for (int cell : cells) {
                used |= taken.get(cell);
            }

            if (used == -1L) {
                slots[lamp] = NONE;
                continue;
            }

            int slot = Long.numberOfTrailingZeros(~used);
            slots[lamp] = slot;

            for (int cell : cells) {
                taken.put(cell, taken.get(cell) | 1L << slot);
            }
        }
    }
}
