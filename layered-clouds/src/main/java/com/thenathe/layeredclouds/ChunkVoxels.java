package com.thenathe.layeredclouds;

import java.util.Arrays;

/**
 * A chunk's boxes as the field gives them: for each column, which steps hold cloud and how stormy
 * it is, with a ring of columns from the chunks around it (the apron) so the faces on the chunk's
 * border know what is beside them.
 */
public final class ChunkVoxels {
    /** Columns along a side, the apron included. */
    public static final int SPAN = ChunkKey.CELLS + 2;

    final long[] low = new long[SPAN * SPAN];
    final long[] high = new long[SPAN * SPAN];
    /** How stormy each column is, 0 to 31. */
    final byte[] storm = new byte[SPAN * SPAN];
    /**
     * Which of the weather's clouds a column holds, for the field to tell its storminess again from the weather alone
     * ({@link LayeredField#darken}): nothing to do with what is drawn, so {@link #sameAs} leaves it out.
     */
    final byte[] weathered = new byte[SPAN * SPAN];

    /** The index of a column, with -1 and {@link ChunkKey#CELLS} the apron. */
    static int index(int x, int z) {
        return (x + 1) + (z + 1) * SPAN;
    }

    public boolean solid(int x, int step, int z) {
        int index = index(x, z);
        return StepBits.has(low[index], high[index], step);
    }

    public boolean anyIn(int x, int z) {
        int index = index(x, z);
        return (low[index] | high[index]) != 0L;
    }

    public int storm(int x, int z) {
        return storm[index(x, z)];
    }

    /** The highest step of cloud in a column, or -1 with none. */
    public int highest(int x, int z) {
        int index = index(x, z);
        return StepBits.highest(low[index], high[index]);
    }

    /**
     * The lowest step of cloud in a column (its underside), or -1 with none.
     *
     * @since 1.7.0
     */
    public int lowest(int x, int z) {
        int index = index(x, z);
        return StepBits.lowest(low[index], high[index]);
    }

    /** The top of the lowest run of cloud in a column, in steps, or -1 with none. */
    public int lowestRunTop(int x, int z) {
        int index = index(x, z);
        return StepBits.lowestRunTop(low[index], high[index]);
    }

    /** Whether nothing in the chunk itself (the apron aside) holds cloud. */
    public boolean emptyInside() {
        for (int z = 0; z < ChunkKey.CELLS; z++) {
            for (int x = 0; x < ChunkKey.CELLS; x++) {
                if (anyIn(x, z)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Whether two chunks hold the same cloud, apron and all (which faces are drawn depends on the apron too). */
    public boolean sameAs(ChunkVoxels other) {
        return Arrays.equals(low, other.low) && Arrays.equals(high, other.high) && Arrays.equals(storm, other.storm);
    }

    /**
     * Whether the change from another chunk to this one shows at once, as all of its boxes stay and are only lighter or
     * darker. A column that is no longer stormy at all keeps its storminess while the change is shown ({@link LayeredMesher}).
     */
    boolean onlyDarkerThan(ChunkVoxels before) {
        if (!Arrays.equals(low, before.low) || !Arrays.equals(high, before.high)) {
            return false;
        }
        for (int index = 0; index < storm.length; index++) {
            if (storm[index] == 0 && before.storm[index] != 0) {
                return false;
            }
        }
        return true;
    }

    void clear() {
        Arrays.fill(low, 0L);
        Arrays.fill(high, 0L);
        Arrays.fill(storm, (byte) 0);
        Arrays.fill(weathered, (byte) 0);
    }
}
