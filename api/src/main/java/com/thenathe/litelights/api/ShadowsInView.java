package com.thenathe.litelights.api;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;
import org.joml.Vector3fc;

/**
 * Whether the shadow of something can fall into the picture, for whoever decides if it is worth drawing into a shadow map. The
 * box of what casts it is drawn out away from the light, and that is compared with the sides of the view. The answer is only
 * ever wrong in one direction: what is behind a wall or under the ground counts as seen, but no shadow that is in the picture
 * is missed, in the air (sunbeams) as little as on the ground.
 */
public final class ShadowsInView {
    /** Left, right, bottom, top and what is behind the camera. How far one can see doesn't matter. */
    private static final int SIDES = 5;
    /** Blocks around the picture that count as part of it, as the camera still sways a little after this is asked. */
    private static final double MARGIN = 0.5;

    /** Pointing into the view, of length 1. */
    private final double[] normalX = new double[SIDES];
    private final double[] normalY = new double[SIDES];
    private final double[] normalZ = new double[SIDES];
    /** How far inside of each side the origin of the world is. */
    private final double[] offset = new double[SIDES];

    /** {@code viewProjection} is for places relative to the camera. */
    public void look(Matrix4fc viewProjection, Vec3 camera) {
        Matrix4fc matrix = viewProjection;
        side(0, matrix.m03() + matrix.m00(), matrix.m13() + matrix.m10(), matrix.m23() + matrix.m20(), camera);
        side(1, matrix.m03() - matrix.m00(), matrix.m13() - matrix.m10(), matrix.m23() - matrix.m20(), camera);
        side(2, matrix.m03() + matrix.m01(), matrix.m13() + matrix.m11(), matrix.m23() + matrix.m21(), camera);
        side(3, matrix.m03() - matrix.m01(), matrix.m13() - matrix.m11(), matrix.m23() - matrix.m21(), camera);
        side(4, matrix.m03(), matrix.m13(), matrix.m23(), camera);
    }

    /** All sides of a view in perspective meet in the camera. */
    private void side(int side, float x, float y, float z, Vec3 camera) {
        double length = Math.sqrt(x * x + y * y + z * z);
        normalX[side] = x / length;
        normalY[side] = y / length;
        normalZ[side] = z / length;
        offset[side] = MARGIN - (normalX[side] * camera.x + normalY[side] * camera.y + normalZ[side] * camera.z);
    }

    /** Whether the box itself can be in the picture. */
    public boolean sees(AABB box) {
        for (int side = 0; side < SIDES; side++) {
            if (farthestInside(side, box) < 0.0) {
                return false;
            }
        }

        return true;
    }

    /** For light that is the same everywhere, from the direction {@code toLight} of length 1. Shadows end after {@code length} blocks. */
    public boolean seesSunShadow(AABB box, Vector3fc toLight, double length) {
        for (int side = 0; side < SIDES; side++) {
            double inwards = -(normalX[side] * toLight.x() + normalY[side] * toLight.y() + normalZ[side] * toLight.z());

            if (farthestInside(side, box) + Math.max(inwards, 0.0) * length < 0.0) {
                return false;
            }
        }

        return true;
    }

    /** For a light in one place, whose shadows end where it does. */
    public boolean seesLampShadow(AABB box, double lightX, double lightY, double lightZ, double radius) {
        double distance = Math.sqrt(box.distanceToSqr(new Vec3(lightX, lightY, lightZ)));

        for (int side = 0; side < SIDES; side++) {
            double light = inside(side, lightX, lightY, lightZ);
            double nearest = farthestInside(side, box);
            // Shadows go on along the way from the light to the box, which gets them further into the view if the box is further
            // inside than the light. Nothing of them is further from the light than its radius.
            double stretched = nearest <= light ? nearest
                    : light + Math.min(radius, distance > 0.0 ? (nearest - light) * Math.max(radius / distance, 1.0) : radius);

            if (stretched < 0.0) {
                return false;
            }
        }

        return true;
    }

    private double inside(int side, double x, double y, double z) {
        return normalX[side] * x + normalY[side] * y + normalZ[side] * z + offset[side];
    }

    /** How far the corner that is furthest inside is from the side, below 0 if all of the box is outside. */
    private double farthestInside(int side, AABB box) {
        return inside(
                side,
                normalX[side] > 0.0 ? box.maxX : box.minX,
                normalY[side] > 0.0 ? box.maxY : box.minY,
                normalZ[side] > 0.0 ? box.maxZ : box.minZ);
    }
}
