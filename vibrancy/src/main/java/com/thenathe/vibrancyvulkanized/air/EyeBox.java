package com.thenathe.vibrancyvulkanized.air;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * What is between the eye and where the picture starts, relative to the camera's position. The game cuts off everything
 * closer than 0.05 blocks, and with a wide view the corners of that are further away, so a wall can be looked through there
 * from beside it. The eye isn't quite where the camera is either while the view bobs.
 */
record EyeBox(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
    /** For a matrix that nothing can be told from. */
    private static final float FALLBACK = 0.2F;

    static EyeBox of(Matrix4fc viewProjection) {
        Matrix4f inverse = viewProjection.invert(new Matrix4f());
        // where every line of sight begins, which has no place on the screen
        Vector4f eye = inverse.transform(new Vector4f(0.0F, 0.0F, 1.0F, 0.0F));
        Vector3f min = new Vector3f(eye.x / eye.w, eye.y / eye.w, eye.z / eye.w);
        Vector3f max = new Vector3f(min);

        for (int corner = 0; corner < 4; corner++) {
            // depth is reversed
            Vector3f start = inverse.transformProject(new Vector3f((corner & 1) * 2 - 1, (corner >> 1) * 2 - 1, 1.0F));
            min.min(start);
            max.max(start);
        }

        if (!min.isFinite() || !max.isFinite()) {
            return new EyeBox(-FALLBACK, -FALLBACK, -FALLBACK, FALLBACK, FALLBACK, FALLBACK);
        }

        return new EyeBox(min.x, min.y, min.z, max.x, max.y, max.z);
    }
}
