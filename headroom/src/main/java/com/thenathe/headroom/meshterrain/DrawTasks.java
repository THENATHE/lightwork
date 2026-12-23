package com.thenathe.headroom.meshterrain;

import java.util.Arrays;

/**
 * What the draw of one region and terrain pass is made of: where the region is, and one entry for each task group, which
 * looks at up to {@link #MESHLETS} meshlets of one section.
 */
final class DrawTasks {
    static final int MESHLETS = 64;
    static final int WORDS = 4;
    static final int HEADER_WORDS = 4;

    private int[] words = new int[HEADER_WORDS + 256 * WORDS];
    private int size;
    private int meshletCount;

    /** Starts over, for the region that begins at this block. */
    void begin(int originX, int originY, int originZ) {
        words[0] = originX;
        words[1] = originY;
        words[2] = originZ;
        size = HEADER_WORDS;
        meshletCount = 0;
    }

    /** {@code baseVertex} is where the section's mesh begins in Sodium's buffer, {@code firstMeshlet} the first to draw in ours. */
    void add(int section, int baseVertex, int firstMeshlet, int count) {
        meshletCount += count;
        for (int first = 0; first < count; first += MESHLETS) {
            if (size + WORDS > words.length) {
                words = Arrays.copyOf(words, words.length * 2);
            }
            words[size++] = baseVertex;
            words[size++] = firstMeshlet + first;
            words[size++] = Math.min(MESHLETS, count - first);
            words[size++] = section;
        }
    }

    /** The meshlets of those directions in {@code facings}, a bit for each of Sodium's. */
    void addSection(int section, int baseVertex, int firstMeshlet, Meshlets meshlets, int facings) {
        int[] segments = meshlets.segments();
        int start = 0;
        int end = 0;
        for (int i = 0; i < segments.length; i += 2) {
            boolean isVisible = (facings >>> segments[i + 1] & 1) != 0;
            if (!isVisible) {
                add(section, baseVertex, firstMeshlet + start, end - start);
                start = segments[i];
            }
            end = segments[i];
        }
        add(section, baseVertex, firstMeshlet + start, end - start);
    }

    int count() {
        return (size - HEADER_WORDS) / WORDS;
    }

    int meshletCount() {
        return meshletCount;
    }

    int[] toArray() {
        return Arrays.copyOf(words, size);
    }
}
