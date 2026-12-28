package com.thenathe.litelights.render.gridrays;

import it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap;
import java.util.ArrayList;
import java.util.List;

/**
 * What a frame sends to the grid's table of sections, by the places of its columns. A place that is emptied and
 * filled in the same frame is sent once, as it ends up: the graphics card does the copies of a frame in any order,
 * or two at a time.
 */
final class TableWrites {
    /** Words of the table that lie next to each other. */
    record Piece(long firstWord, int[] words) {
    }

    private final Int2ObjectLinkedOpenHashMap<int[]> columns = new Int2ObjectLinkedOpenHashMap<>();
    private int places;
    private int wordsPerPlace;
    private boolean isNew;

    /** A new table, of which nothing was ever sent. */
    void start(int places, int wordsPerPlace) {
        columns.clear();
        this.places = places;
        this.wordsPerPlace = wordsPerPlace;
        isNew = true;
    }

    void empty(int place) {
        columns.put(place, new int[wordsPerPlace]);
    }

    void fill(int place, int[] words) {
        columns.put(place, words);
    }

    /** Everything since the last call. No two pieces have a word in common. */
    List<Piece> take() {
        List<Piece> pieces = new ArrayList<>();
        if (isNew) {
            int[] all = new int[places * wordsPerPlace];
            columns.forEach((int place, int[] words) -> System.arraycopy(words, 0, all, place * wordsPerPlace, wordsPerPlace));
            pieces.add(new Piece(0L, all));
        } else {
            columns.forEach((int place, int[] words) -> pieces.add(new Piece((long) place * wordsPerPlace, words)));
        }
        columns.clear();
        isNew = false;
        return pieces;
    }
}
