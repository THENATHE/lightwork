package com.thenathe.headroom.meshterrain;

import java.util.Arrays;
import net.caffeinemc.mods.sodium.client.gpu.device.batch.MultiDrawBatch;
import net.caffeinemc.mods.sodium.client.gpu.device.context.DrawContext;
import org.lwjgl.system.MemoryUtil;

/**
 * Takes the draws that Sodium makes for the sections of a region, and cuts each into groups of up to {@link #QUADS} faces, in
 * the same order. A group is one word that {@code terrain.mesh} reads: its first vertex in Sodium's buffer, and from
 * bit {@link #COUNT_SHIFT} the number of faces less one.
 */
final class FaceGroups extends MultiDrawBatch {
    static final int QUADS = 32;
    static final int VERTEX_BYTES = 20;

    private static final int COUNT_SHIFT = 27;
    private static final int VERTICES_PER_QUAD = 4;
    private static final int INDICES_PER_QUAD = 6;

    private int[] words = new int[1024];
    private int count;
    private boolean fits;

    void begin() {
        clear();
        count = 0;
        fits = true;
    }

    // the offset only means something for faces with an order of their own, which only translucent ones have
    @Override
    public void put(int index, int elementCount, int baseVertex, long elementOffset) {
        int quads = elementCount / INDICES_PER_QUAD;
        if (elementCount % INDICES_PER_QUAD != 0 || baseVertex < 0 || baseVertex + (long) quads * VERTICES_PER_QUAD > 1L << COUNT_SHIFT) {
            fits = false;
            return;
        }
        if (count + quads / QUADS + 1 > words.length) {
            words = Arrays.copyOf(words, Math.max(words.length * 2, count + quads / QUADS + 1));
        }
        for (int quad = 0; quad < quads; quad += QUADS) {
            words[count++] = baseVertex + quad * VERTICES_PER_QUAD | Math.min(QUADS, quads - quad) - 1 << COUNT_SHIFT;
        }
    }

    int count() {
        return count;
    }

    /** False if a draw is not made of whole faces, or is further into the buffer than a group can say, which is 2.5 GiB. */
    boolean areComplete() {
        return fits;
    }

    /** To where the graphics card reads them. */
    void write(long address) {
        MemoryUtil.memIntBuffer(address, count).put(words, 0, count);
    }

    int[] toArray() {
        return Arrays.copyOf(words, count);
    }

    @Override
    public void draw(DrawContext context) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void delete() {
    }
}
