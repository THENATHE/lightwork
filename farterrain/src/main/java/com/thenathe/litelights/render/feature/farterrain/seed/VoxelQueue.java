package com.thenathe.litelights.render.feature.farterrain.seed;

/**
 * First in, first out, for spreading light. It keeps its size once it has grown, where fastutil's gives half of it back
 * each time it runs low and makes it anew for the next tile.
 */
final class VoxelQueue {
    private int[] values = new int[1 << 12];
    private int first;
    private int count;

    boolean isEmpty() {
        return count == 0;
    }

    void clear() {
        first = 0;
        count = 0;
    }

    void add(int value) {
        if (count == values.length) {
            int[] larger = new int[count * 2];
            int toEnd = count - first;
            System.arraycopy(values, first, larger, 0, toEnd);
            System.arraycopy(values, 0, larger, toEnd, first);
            values = larger;
            first = 0;
        }
        values[first + count & values.length - 1] = value;
        count++;
    }

    int take() {
        int value = values[first];
        first = first + 1 & values.length - 1;
        count--;
        return value;
    }
}
