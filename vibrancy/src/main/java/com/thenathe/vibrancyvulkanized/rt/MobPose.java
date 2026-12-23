package com.thenathe.vibrancyvulkanized.rt;

import java.util.Arrays;
import org.lwjgl.system.MemoryUtil;

/**
 * The quads of a mob or another entity in one frame, in the form an acceleration structure is built from. Corners are in the
 * same steps as those of a {@link SectionMesh}, around the point where the entity stands. Quads that stop all light come
 * first and need nothing but their corners, the shader looks up the others.
 */
final class MobPose {
    /** The {@code MobQuad} struct of traced_mobs.glsl. */
    private static final int INTS_PER_SHADED_QUAD = 8;
    static final int SHADING_BYTES_PER_QUAD = INTS_PER_SHADED_QUAD * Integer.BYTES;
    private static final int VALUES_PER_QUAD = 12;

    /** What the shader does when a ray meets the quad, the same numbers as in traced_mobs.glsl. */
    static final int KIND_CUTOUT = 1;
    static final int KIND_TINT = 2;

    /** Steps that a corner can be off, a 256th of a block. Nobody sees that in a shadow, but standing still would never count as such without it. */
    private static final int TOLERANCE = 4;

    private short[] solidCorners = new short[0];
    private short[] otherCorners = new short[0];
    private int[] shading = new int[0];
    private int solidQuads;
    private int otherQuads;

    void clear() {
        solidQuads = 0;
        otherQuads = 0;
    }

    int solidQuads() {
        return solidQuads;
    }

    int otherQuads() {
        return otherQuads;
    }

    int quads() {
        return solidQuads + otherQuads;
    }

    int triangles() {
        return quads() * AccelerationStructures.TRIANGLES_PER_QUAD;
    }

    /** {@code corners} has x, y and z of all four in blocks. */
    void addSolid(float[] corners) {
        int start = solidQuads++ * VALUES_PER_QUAD;
        solidCorners = withRoomFor(solidCorners, start + VALUES_PER_QUAD);
        writeCorners(solidCorners, start, corners);
    }

    /** {@code texels} is the address of a texture with that size, {@code color} what it is multiplied with. */
    void addOther(float[] corners, float[] uvs, int color, long texels, int width, int height, int kind) {
        int quad = otherQuads++;
        int start = quad * VALUES_PER_QUAD;
        otherCorners = withRoomFor(otherCorners, start + VALUES_PER_QUAD);
        writeCorners(otherCorners, start, corners);

        int shade = quad * INTS_PER_SHADED_QUAD;
        if (shading.length < shade + INTS_PER_SHADED_QUAD) {
            shading = Arrays.copyOf(shading, Math.max(shading.length * 2, shade + 16 * INTS_PER_SHADED_QUAD));
        }
        for (int corner = 0; corner < 4; corner++) {
            int u = Math.round(Math.clamp(uvs[corner * 2], 0.0F, 1.0F) * 65535.0F);
            int v = Math.round(Math.clamp(uvs[corner * 2 + 1], 0.0F, 1.0F) * 65535.0F);
            shading[shade + corner] = u | v << 16;
        }
        shading[shade + 4] = (int) texels;
        shading[shade + 5] = (int) (texels >>> 32);
        shading[shade + 6] = color;
        shading[shade + 7] = width | height << 12 | kind << 24;
    }

    private static short[] withRoomFor(short[] corners, int length) {
        return corners.length >= length ? corners : Arrays.copyOf(corners, Math.max(corners.length * 2, length + 63 * VALUES_PER_QUAD));
    }

    private static void writeCorners(short[] target, int start, float[] corners) {
        for (int i = 0; i < VALUES_PER_QUAD; i++) {
            target[start + i] = (short) Math.clamp(Math.round(corners[i] * 1024.0F), -32767, 32767);
        }
    }

    /** Whether a structure of the other one still does for this. */
    boolean isSameAs(MobPose other) {
        return solidQuads == other.solidQuads
                && otherQuads == other.otherQuads
                && Arrays.equals(shading, 0, otherQuads * INTS_PER_SHADED_QUAD, other.shading, 0, otherQuads * INTS_PER_SHADED_QUAD)
                && areClose(solidCorners, other.solidCorners, solidQuads)
                && areClose(otherCorners, other.otherCorners, otherQuads);
    }

    private static boolean areClose(short[] corners, short[] others, int quads) {
        for (int i = 0; i < quads * VALUES_PER_QUAD; i++) {
            if (Math.abs(corners[i] - others[i]) > TOLERANCE) {
                return false;
            }
        }
        return true;
    }

    /** Writes {@link SectionMesh#POSITION_BYTES_PER_QUAD} for each quad, the solid ones first. */
    void writePositions(long target) {
        long others = writePositions(target, solidCorners, solidQuads);
        writePositions(others, otherCorners, otherQuads);
    }

    private static long writePositions(long target, short[] corners, int quads) {
        for (int corner = 0; corner < quads * 4; corner++, target += SectionMesh.BYTES_PER_CORNER) {
            MemoryUtil.memPutShort(target, corners[corner * 3]);
            MemoryUtil.memPutShort(target + 2, corners[corner * 3 + 1]);
            MemoryUtil.memPutShort(target + 4, corners[corner * 3 + 2]);
            MemoryUtil.memPutShort(target + 6, (short) 0);
        }
        return target;
    }

    /** Writes {@link #SHADING_BYTES_PER_QUAD} for each of {@link #otherQuads}. */
    void writeShading(long target) {
        for (int i = 0; i < otherQuads * INTS_PER_SHADED_QUAD; i++) {
            MemoryUtil.memPutInt(target + (long) i * Integer.BYTES, shading[i]);
        }
    }
}
