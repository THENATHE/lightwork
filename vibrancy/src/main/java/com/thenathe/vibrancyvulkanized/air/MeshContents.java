package com.thenathe.vibrancyvulkanized.air;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.impl.CompactChunkVertex;
import org.jspecify.annotations.Nullable;

/** Reads from the finished mesh of a section what lights need to know about it, so that it holds for whatever put faces in there. */
final class MeshContents {
    private static final int VERTICES = 4;
    private static final int STRIDE = CompactChunkVertex.STRIDE;
    private static final int LIGHT = 16;
    /** What Sodium writes for a level of 0. */
    private static final int NO_LIGHT = 8;
    /** Positions have 20 bits for 32 blocks, which begin 8 before the section. */
    private static final float SCALE = 32.0F / (1 << 20);
    private static final float OFFSET = -8.0F;
    /** Further than faces are from the block they belong to by rounding. */
    private static final float EDGE = 0.01F;

    private MeshContents() {
    }

    /** Whether the sky gives light to any corner. The sun's shader has nothing to do without. */
    static boolean isSkylit(ByteBuffer vertices) {
        for (int start = 0; start + STRIDE <= vertices.limit(); start += STRIDE) {
            if ((vertices.get(start + LIGHT + 1) & 0xFF) > NO_LIGHT) {
                return true;
            }
        }

        return false;
    }

    /** Sets the bit of each block that a face is in or beside, in the order of {@link SectionAir}. Those outside count for the closest one inside. */
    static void addTouched(ByteBuffer vertices, long[] touched) {
        ByteBuffer data = vertices.duplicate().order(ByteOrder.nativeOrder());
        float[] min = new float[3];
        float[] max = new float[3];
        int[] first = new int[3];
        int[] last = new int[3];

        for (int start = 0; start + STRIDE * VERTICES <= data.limit(); start += STRIDE * VERTICES) {
            Arrays.fill(min, Float.MAX_VALUE);
            Arrays.fill(max, -Float.MAX_VALUE);

            for (int vertex = 0; vertex < VERTICES; vertex++) {
                int high = data.getInt(start + vertex * STRIDE);
                int low = data.getInt(start + vertex * STRIDE + 4);

                for (int axis = 0; axis < 3; axis++) {
                    int shift = axis * 10;
                    float position = ((high >>> shift & 0x3FF) << 10 | low >>> shift & 0x3FF) * SCALE + OFFSET;
                    min[axis] = Math.min(min[axis], position);
                    max[axis] = Math.max(max[axis], position);
                }
            }

            for (int axis = 0; axis < 3; axis++) {
                // a flat side touches the blocks on both sides of it, along the others it ends where the block does
                float edge = max[axis] - min[axis] <= 2.0F * EDGE ? EDGE : -EDGE;
                first[axis] = blockAt(min[axis] - edge);
                last[axis] = blockAt(max[axis] + edge);
            }

            for (int y = first[1]; y <= last[1]; y++) {
                for (int z = first[2]; z <= last[2]; z++) {
                    int row = y * SectionAir.SIZE + z;

                    for (int x = first[0]; x <= last[0]; x++) {
                        touched[row / 4] |= 1L << row % 4 * SectionAir.SIZE + x;
                    }
                }
            }
        }
    }

    private static int blockAt(float position) {
        return Math.clamp((int) Math.floor(position), 0, SectionAir.SIZE - 1);
    }

    static long[] touchedBy(@Nullable ByteBuffer vertices) {
        long[] touched = new long[SectionAir.SIZE * SectionAir.SIZE / 4];

        if (vertices != null) {
            addTouched(vertices, touched);
        }

        return touched;
    }
}
