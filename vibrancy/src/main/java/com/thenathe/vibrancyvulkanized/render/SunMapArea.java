package com.thenathe.vibrancyvulkanized.render;

import org.joml.Matrix4fc;
import org.joml.Vector3f;

/** What of the world is on the map of the sun. */
final class SunMapArea {
    /** How far models can stick out of the blocks they belong to, and more. */
    private static final float MARGIN = 2.0F;

    private SunMapArea() {
    }

    /**
     * Whether any of a box could be drawn into the map. {@code toMap} turns positions so that the map is what lies from -1 to 1
     * on each axis, which {@code sun_fisheye.glsl} doesn't change. The box has its lowest corner at x, y and z.
     */
    static boolean isTouchedBy(Matrix4fc toMap, float x, float y, float z, float sizeX, float sizeY, float sizeZ) {
        Vector3f min = new Vector3f();
        Vector3f max = new Vector3f();
        toMap.transformAab(x - MARGIN, y - MARGIN, z - MARGIN, x + sizeX + MARGIN, y + sizeY + MARGIN, z + sizeZ + MARGIN, min, max);
        return min.x < 1.0F && max.x > -1.0F && min.y < 1.0F && max.y > -1.0F && min.z < 1.0F && max.z > -1.0F;
    }
}
