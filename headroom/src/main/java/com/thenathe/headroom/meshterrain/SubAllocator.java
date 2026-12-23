package com.thenathe.headroom.meshterrain;

import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/** Hands out parts of something with a size, such as a buffer, and puts parts that lie next to each other together again. */
final class SubAllocator {
    static final int NONE = -1;

    private final TreeMap<Integer, Integer> freeByStart = new TreeMap<>();
    /** The size in the upper half and the start in the lower, for finding the smallest that is large enough. */
    private final TreeSet<Long> freeBySize = new TreeSet<>();
    private int capacity;
    private int used;

    SubAllocator(int capacity) {
        grow(capacity);
    }

    /** Where the part begins, or {@link #NONE} if there is no gap for it. */
    int allocate(int size) {
        if (size <= 0) {
            throw new IllegalArgumentException("A part of " + size);
        }
        Long fitting = freeBySize.ceiling((long) size << 32);
        if (fitting == null) {
            return NONE;
        }
        int start = fitting.intValue();
        int gap = (int) (fitting >>> 32);
        removeGap(start, gap);
        if (gap > size) {
            addGap(start + size, gap - size);
        }
        used += size;
        return start;
    }

    void free(int start, int size) {
        Map.Entry<Integer, Integer> before = freeByStart.floorEntry(start);
        Map.Entry<Integer, Integer> after = freeByStart.higherEntry(start);
        if (size <= 0 || start + size > capacity || before != null && before.getKey() + before.getValue() > start
                || after != null && after.getKey() < start + size) {
            throw new IllegalArgumentException("Nothing was allocated from " + start + " to " + (start + size));
        }
        used -= size;
        int end = start + size;
        if (before != null && before.getKey() + before.getValue() == start) {
            removeGap(before.getKey(), before.getValue());
            start = before.getKey();
        }
        if (after != null && after.getKey() == end) {
            removeGap(after.getKey(), after.getValue());
            end += after.getValue();
        }
        addGap(start, end - start);
    }

    /** Adds room at the end. What was handed out stays where it is. */
    void grow(int newCapacity) {
        int added = newCapacity - capacity;
        if (added <= 0) {
            throw new IllegalArgumentException("From " + capacity + " to " + newCapacity);
        }
        int start = capacity;
        capacity = newCapacity;
        used += added;
        free(start, added);
    }

    int capacity() {
        return capacity;
    }

    int used() {
        return used;
    }

    private void addGap(int start, int size) {
        freeByStart.put(start, size);
        freeBySize.add((long) size << 32 | start);
    }

    private void removeGap(int start, int size) {
        freeByStart.remove(start);
        freeBySize.remove((long) size << 32 | start);
    }
}
