package com.thenathe.vibrancyvulkanized.air;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.impl.CompactChunkVertex;

/**
 * What the shadows of a section's mesh depend on, as one number for each eighth of the section. Two meshes with the same
 * numbers cast the same shadows, so nothing has to be drawn again when only light or shading changed. A face counts for each
 * eighth that any of it is in, those outside of the section for the closest one inside.
 */
public final class MeshPrint {
    public static final int CELLS = 8;
    /** In blocks. */
    public static final int CELL_SIZE = 8;

    static final MeshPrint EMPTY = new MeshPrint(new long[CELLS]);

    private static final int VERTICES = 4;
    private static final int STRIDE = CompactChunkVertex.STRIDE;
    private static final int COLOR = 8;
    private static final int TEXTURE = 12;
    /** Which texels are left out, right after the two bytes of light. */
    private static final int MATERIAL = 18;
    private static final int ALPHA_ONLY = 0xFF000000;

    private final long[] cells;

    private MeshPrint(long[] cells) {
        this.cells = cells;
    }

    /** {@code hasColor} is whether the shadows are coloured, which those of solid blocks aren't. */
    static MeshPrint of(Iterable<ByteBuffer> meshes, boolean hasColor) {
        long[] cells = new long[CELLS];
        boolean isEmpty = true;

        for (ByteBuffer mesh : meshes) {
            isEmpty &= mesh.limit() < STRIDE * VERTICES;
            add(mesh.duplicate().order(ByteOrder.nativeOrder()), hasColor ? -1 : ALPHA_ONLY, cells);
        }

        return isEmpty ? EMPTY : new MeshPrint(cells);
    }

    private static void add(ByteBuffer mesh, int colorMask, long[] cells) {
        for (int quad = 0; quad + STRIDE * VERTICES <= mesh.limit(); quad += STRIDE * VERTICES) {
            // The corners are added up, as the light decides which of them is the first. The order of faces doesn't matter either.
            long print = 0L;
            int touched = 0;
            int first = CELLS - 1;
            int last = 0;

            for (int start = quad; start < quad + STRIDE * VERTICES; start += STRIDE) {
                int high = mesh.getInt(start);
                int low = mesh.getInt(start + 4);
                long corner = mix((long) high << 32 | low & 0xFFFFFFFFL);
                corner = mix(corner ^ ((long) (mesh.getInt(start + COLOR) & colorMask) << 32 | mesh.getInt(start + TEXTURE) & 0xFFFFFFFFL));
                print += mix(corner ^ mesh.getShort(start + MATERIAL));

                int cell = cellAt(high);
                first &= cell;
                last |= cell;
            }

            for (int cell = first; cell <= last; cell++) {
                // the ones between the lowest and the highest corner on every axis
                if ((cell & first) == first && (cell | last) == last) {
                    touched |= 1 << cell;
                }
            }

            print = mix(print);

            for (int cell = 0; cell < CELLS; cell++) {
                if ((touched & 1 << cell) != 0) {
                    cells[cell] += print;
                }
            }
        }
    }

    /**
     * A bit for the upper half of each axis. The upper bits of a position count in 32nds of a block and begin 8 blocks before
     * the section.
     */
    private static int cellAt(int highPosition) {
        int cell = 0;

        for (int axis = 0; axis < 3; axis++) {
            if ((highPosition >>> axis * 10 & 0x3FF) >= 2 * CELL_SIZE * 32) {
                cell |= 1 << axis;
            }
        }

        return cell;
    }

    /** Spreads every bit over all of them. */
    private static long mix(long value) {
        long mixed = (value ^ value >>> 32) * 0x9E3779B97F4A7C15L;
        mixed = (mixed ^ mixed >>> 29) * 0xBF58476D1CE4E5B9L;
        return mixed ^ mixed >>> 32;
    }

    /** A bit for each eighth that isn't the same. The lowest bit of its number is for x, then come y and z. */
    int differencesTo(MeshPrint other) {
        int differences = 0;

        for (int cell = 0; cell < CELLS; cell++) {
            if (cells[cell] != other.cells[cell]) {
                differences |= 1 << cell;
            }
        }

        return differences;
    }

    boolean isEmpty() {
        return this == EMPTY;
    }

    @Override
    public String toString() {
        return Arrays.toString(cells);
    }
}
