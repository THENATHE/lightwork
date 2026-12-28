package com.thenathe.litelights.render.gridrays;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.ArrayDeque;

/**
 * Hands out room for section records in the pages of the grid. Records come in few sizes, so a freed one is kept
 * for the next of its size. Sizes are rounded up to {@link #STEP} words to make that likely.
 *
 * <p>A record that is replaced may still be read by a frame on its way to the screen, so its room is only
 * given out again {@link #FRAMES_UNTIL_REUSE} frames later.
 */
public final class GridPool {
    static final int STEP = 16;
    static final int FRAMES_UNTIL_REUSE = 4;

    private record Freed(int place, int words, long frame) {
    }

    private final Int2ObjectOpenHashMap<IntArrayList> freeBySize = new Int2ObjectOpenHashMap<>();
    private final ArrayDeque<Freed> waiting = new ArrayDeque<>();
    private int pages;
    private int nextInLastPage = GridFormat.PAGE_WORDS;
    private long frame;
    private long wordsInUse;

    static int rounded(int words) {
        return (words + STEP - 1) / STEP * STEP;
    }

    /** Which page a place is in, and how many words from the page's start. */
    public static int pageOf(int place) {
        return place >>> GridFormat.PAGE_BITS;
    }

    public static int offsetOf(int place) {
        return place & GridFormat.PAGE_WORDS - 1;
    }

    /** Where a record of this many words goes, for {@link #pageOf} and {@link #offsetOf}, or -1 if every page is full. */
    public int allocate(int words) {
        int size = rounded(words);
        wordsInUse += size;
        IntArrayList free = freeBySize.get(size);
        if (free != null && !free.isEmpty()) {
            return free.popInt();
        }
        if (nextInLastPage + size > GridFormat.PAGE_WORDS) {
            if (pages == GridFormat.MOST_PAGES) {
                wordsInUse -= size;
                return -1;
            }
            pages++;
            nextInLastPage = 0;
        }
        int place = pages - 1 << GridFormat.PAGE_BITS | nextInLastPage;
        nextInLastPage += size;
        return place;
    }

    public void free(int place, int words) {
        wordsInUse -= rounded(words);
        waiting.add(new Freed(place, rounded(words), frame));
    }

    public void endFrame() {
        frame++;
        while (!waiting.isEmpty() && frame - waiting.peek().frame() >= FRAMES_UNTIL_REUSE) {
            Freed freed = waiting.poll();
            freeBySize.computeIfAbsent(freed.words(), size -> new IntArrayList()).add(freed.place());
        }
    }

    /** How many pages have been started. Each needs a buffer before anything is written to it. */
    public int pages() {
        return pages;
    }

    public long bytesInUse() {
        return wordsInUse * Integer.BYTES;
    }

    public void clear() {
        freeBySize.clear();
        waiting.clear();
        pages = 0;
        nextInLastPage = GridFormat.PAGE_WORDS;
        wordsInUse = 0L;
    }
}
