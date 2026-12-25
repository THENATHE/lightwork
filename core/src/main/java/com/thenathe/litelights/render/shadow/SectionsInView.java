package com.thenathe.litelights.render.shadow;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * Whether the shadow of a section can fall into the picture, like {@link com.thenathe.litelights.api.ShadowsInView} but
 * for thousands of sections a frame: all are the same size and in the same light, so what those two add
 * is worked out once for each side of the view.
 */
final class SectionsInView {
    /** Left, right, bottom, top and what is behind the camera. */
    private static final int SIDES = 5;
    /**
     * Blocks that a section counts as wider. Models stick out of their section, shadows are looked up a little beside
     * the place they are for, and where sunbeams land they are looked up around it.
     */
    static final double MARGIN = 4.0;

    private final double[] normalX = new double[SIDES];
    private final double[] normalY = new double[SIDES];
    private final double[] normalZ = new double[SIDES];
    /** What has to be added for the middle of a section to be at least 0 if any of its shadow is inside. */
    private final double[] offset = new double[SIDES];

    /**
     * @param viewProjection for places relative to the camera
     * @param toLight of length 1
     * @param length how far shadows go, in blocks
     */
    void look(Matrix4f viewProjection, Vector3d camera, Vector3f toLight, double length) {
        Matrix4f matrix = viewProjection;
        side(0, matrix.m03() + matrix.m00(), matrix.m13() + matrix.m10(), matrix.m23() + matrix.m20(), camera, toLight, length);
        side(1, matrix.m03() - matrix.m00(), matrix.m13() - matrix.m10(), matrix.m23() - matrix.m20(), camera, toLight, length);
        side(2, matrix.m03() + matrix.m01(), matrix.m13() + matrix.m11(), matrix.m23() + matrix.m21(), camera, toLight, length);
        side(3, matrix.m03() - matrix.m01(), matrix.m13() - matrix.m11(), matrix.m23() - matrix.m21(), camera, toLight, length);
        side(4, matrix.m03(), matrix.m13(), matrix.m23(), camera, toLight, length);
    }

    private void side(int side, float x, float y, float z, Vector3d camera, Vector3f toLight, double length) {
        double size = Math.sqrt(x * x + y * y + z * z);
        double inX = x / size;
        double inY = y / size;
        double inZ = z / size;
        double halfSection = (8.0 + MARGIN) * (Math.abs(inX) + Math.abs(inY) + Math.abs(inZ));
        double shadow = Math.max(-(inX * toLight.x + inY * toLight.y + inZ * toLight.z), 0.0) * length;
        normalX[side] = inX;
        normalY[side] = inY;
        normalZ[side] = inZ;
        offset[side] = halfSection + shadow - (inX * camera.x + inY * camera.y + inZ * camera.z);
    }

    /** For the middle of a section. */
    boolean seesShadowOf(double x, double y, double z) {
        for (int side = 0; side < SIDES; side++) {
            if (normalX[side] * x + normalY[side] * y + normalZ[side] * z + offset[side] < 0.0) {
                return false;
            }
        }
        return true;
    }
}
