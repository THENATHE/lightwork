package com.thenathe.lightwork.engine.entity;

import java.util.Arrays;

/** What is left of a buffer to be copied without the pieces that nothing was written to. Those are told in the order they lie in. */
public final class FilledParts {
    /** A gap that isn't larger is copied along, as each copy more costs something too. */
    static final int SMALLEST_GAP = 1 << 14;

    /** Called with the start and the length of each part, in bytes. */
    public interface Part {
        void accept(int start, int length);
    }

    private final int size;
    private int[] gaps = new int[16];
    private int used;

    public FilledParts(int size) {
        this.size = size;
    }

    public void leaveOut(int start, int length) {
        if (used > 0 && gaps[used - 1] == start) {
            gaps[used - 1] = start + length;
            return;
        }
        dropSmall();
        if (used == gaps.length) {
            gaps = Arrays.copyOf(gaps, used * 2);
        }
        gaps[used++] = start;
        gaps[used++] = start + length;
    }

    private void dropSmall() {
        if (used > 0 && gaps[used - 1] - gaps[used - 2] <= SMALLEST_GAP) {
            used -= 2;
        }
    }

    public boolean isWhole() {
        dropSmall();
        return used == 0;
    }

    public void forEach(Part part) {
        dropSmall();
        int start = 0;
        for (int gap = 0; gap < used; gap += 2) {
            if (gaps[gap] > start) {
                part.accept(start, gaps[gap] - start);
            }
            start = gaps[gap + 1];
        }
        if (start < size) {
            part.accept(start, size - start);
        }
    }
}
