package com.thenathe.layeredclouds;

import java.util.Arrays;

/**
 * Numbers by number, for a worker that fills and empties the same map over and over: nothing is made for an entry, and
 * emptying costs the same however much room there is. Entries can't be taken out one by one. One thread at a time.
 */
final class LongIntMap {
    /** What {@link #get} says where there is no entry. */
    static final int NONE = -1;
    private static final int FIRST_ROOM = 256;

    private long[] keys = new long[FIRST_ROOM];
    private int[] values = new int[FIRST_ROOM];
    /** The filling each place was last written in: an entry of an earlier one is an empty place. */
    private int[] writtenIn = new int[FIRST_ROOM];
    private int filling = 1;
    private int size;

    void clear() {
        size = 0;
        if (++filling == 0) {
            Arrays.fill(writtenIn, 0);
            filling = 1;
        }
    }

    int get(long key) {
        int place = placeOf(key);
        return writtenIn[place] == filling ? values[place] : NONE;
    }

    /** @param value 0 or more */
    void put(long key, int value) {
        int place = placeOf(key);
        if (writtenIn[place] != filling) {
            if (size >= keys.length / 2) {
                grow();
                place = placeOf(key);
            }
            size++;
            writtenIn[place] = filling;
            keys[place] = key;
        }
        values[place] = value;
    }

    /** Where a key is, or the empty place it would go. There always is one, as the map is never more than half full. */
    private int placeOf(long key) {
        int last = keys.length - 1;
        int place = (int) LayeredNoise.mix(key) & last;
        while (writtenIn[place] == filling && keys[place] != key) {
            place = place + 1 & last;
        }
        return place;
    }

    private void grow() {
        long[] oldKeys = keys;
        int[] oldValues = values;
        int[] oldWrittenIn = writtenIn;
        keys = new long[oldKeys.length * 2];
        values = new int[oldKeys.length * 2];
        writtenIn = new int[oldKeys.length * 2];
        for (int old = 0; old < oldKeys.length; old++) {
            if (oldWrittenIn[old] == filling) {
                int place = placeOf(oldKeys[old]);
                keys[place] = oldKeys[old];
                values[place] = oldValues[old];
                writtenIn[place] = filling;
            }
        }
    }
}
