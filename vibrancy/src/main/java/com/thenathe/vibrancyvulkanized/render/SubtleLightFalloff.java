package com.thenathe.vibrancyvulkanized.render;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * How much of a subtle light is left in its own block and in those that touch it. Two blocks away it is gone. The own block
 * always has all of it, wherever in there the light sits, so that a flame near a wall leans that way without getting weaker.
 */
public final class SubtleLightFalloff {
    /** The light's own block and all that touch it. Go through them by index to get each one's offset and strength. */
    public static final int BLOCKS = 27;

    private static final float RANGE = 2.0F;
    /** From the sides of a block that glows as a whole. From its middle that is the same distance. */
    private static final float BLOCK_RANGE = RANGE - 0.5F;

    private static final Vector3fc CENTER = new Vector3f(0.5F);
    private static final Map<Origin, SubtleLightFalloff> known = new ConcurrentHashMap<>();

    /** Of a light in the middle of its block. */
    public static final SubtleLightFalloff CENTERED = of(CENTER, false);

    private final float[] strengths = new float[BLOCKS];

    private record Origin(Vector3fc position, boolean isWholeBlock) {
    }

    private SubtleLightFalloff(Origin origin) {
        float own = strength(origin, 0, 0, 0);

        for (int index = 0; index < BLOCKS; index++) {
            strengths[index] = Math.min(strength(origin, offsetX(index), offsetY(index), offsetZ(index)) / own, 1.0F);
        }
    }

    /** {@code position} is where in its block the light sits, from 0 to 1. The same one every time for the same light. */
    public static SubtleLightFalloff of(Vector3fc position, boolean isWholeBlock) {
        // where in it doesn't matter when all of it glows
        return known.computeIfAbsent(new Origin(isWholeBlock ? CENTER : new Vector3f(position), isWholeBlock), SubtleLightFalloff::new);
    }

    private static float strength(Origin origin, int x, int y, int z) {
        if (origin.isWholeBlock) {
            return Math.max(0.0F, 1 - 0.5F * length(Math.abs(x), Math.abs(y), Math.abs(z)) / BLOCK_RANGE);
        }

        Vector3fc position = origin.position;
        return Math.max(0.0F, 1 - length(x + 0.5F - position.x(), y + 0.5F - position.y(), z + 0.5F - position.z()) / RANGE);
    }

    private static float length(float x, float y, float z) {
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    public static int offsetX(int index) {
        return index % 3 - 1;
    }

    public static int offsetY(int index) {
        return index / 3 % 3 - 1;
    }

    public static int offsetZ(int index) {
        return index / 9 - 1;
    }

    /** How much of the light is left at one of the {@link #BLOCKS}. */
    public float strengthAt(int index) {
        return strengths[index];
    }
}
