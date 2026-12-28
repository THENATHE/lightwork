package com.thenathe.litelights.render.gridrays;

import java.util.List;

/**
 * A mob in a few boxes in place of the one box the game gives it, for a shadow that reads as the mob: legs, a body
 * with arms and a head for whatever walks upright, and a long body on two pairs of legs with a head in front for
 * whatever walks on four. The measures are shares of the mob's own box, so that a baby or a giant gets its own, and
 * the boxes follow the way the body is turned. Nothing follows a pose: legs and arms hang straight.
 *
 * <p>A ray only knows boxes along the axes. A part that stands at an angle is as much wider as it has to be to hold
 * it, which is why a long part is cut into short ones along its length.
 */
public final class MoverShapes {
    /** How far parts that touch reach into one another: every box casts from a little inside its edges, which would leave a slit of light. */
    private static final float OVERLAP = 0.05f;

    private MoverShapes() {
    }

    /** The middle of a mob's box on the ground, and the directions its body faces and has to its side. */
    private record Stance(float x, float y, float z, float forwardX, float forwardZ) {
        static Stance of(MoverBoxes.Box box, float bodyYawDegrees) {
            double yaw = Math.toRadians(bodyYawDegrees);
            return new Stance((box.minX() + box.maxX()) * 0.5f, box.minY(), (box.minZ() + box.maxZ()) * 0.5f,
                (float) -Math.sin(yaw), (float) Math.cos(yaw));
        }

        /**
         * A part that is {@code ahead} of the middle and {@code aside} of it, and reaches {@code halfLength} along
         * the body and {@code halfWidth} across it, from {@code low} to {@code high} above the ground.
         */
        MoverBoxes.Box part(float ahead, float aside, float halfLength, float halfWidth, float low, float high) {
            // to the side is the way ahead turned a quarter: (forwardZ, -forwardX)
            float middleX = x + forwardX * ahead + forwardZ * aside;
            float middleZ = z + forwardZ * ahead - forwardX * aside;
            float reachX = Math.abs(forwardX) * halfLength + Math.abs(forwardZ) * halfWidth;
            float reachZ = Math.abs(forwardZ) * halfLength + Math.abs(forwardX) * halfWidth;
            return new MoverBoxes.Box(middleX - reachX, y + low, middleZ - reachZ, middleX + reachX, y + high, middleZ + reachZ);
        }
    }

    /** A player, a zombie, a villager: legs, a body with its arms in three parts side by side, and a head. */
    public static List<MoverBoxes.Box> upright(MoverBoxes.Box box, float bodyYawDegrees) {
        Stance stance = Stance.of(box, bodyYawDegrees);
        float width = Math.min(box.maxX() - box.minX(), box.maxZ() - box.minZ());
        float height = box.maxY() - box.minY();
        float halfDepth = width * 0.21f;
        float hips = height * 0.42f;
        float shoulders = height * 0.8f;
        // a player's arms make it one and a half times as wide as its box, and no mob's arms are longer than a player's
        float third = Math.min(width * 1.55f, width + 0.45f) / 3.0f;
        return List.of(
            stance.part(0.0f, 0.0f, halfDepth, width * 0.4f, 0.0f, hips + OVERLAP),
            stance.part(0.0f, -third, halfDepth, third * 0.5f + OVERLAP, hips, shoulders + OVERLAP),
            stance.part(0.0f, 0.0f, halfDepth, third * 0.5f + OVERLAP, hips, shoulders + OVERLAP),
            stance.part(0.0f, third, halfDepth, third * 0.5f + OVERLAP, hips, shoulders + OVERLAP),
            stance.part(0.0f, 0.0f, width * 0.4f, width * 0.4f, shoulders, height));
    }

    /** A cow, a pig, a horse, a wolf: a body in two parts one behind the other, a head in front and two pairs of legs. */
    public static List<MoverBoxes.Box> fourLegged(MoverBoxes.Box box, float bodyYawDegrees) {
        Stance stance = Stance.of(box, bodyYawDegrees);
        float width = Math.min(box.maxX() - box.minX(), box.maxZ() - box.minZ());
        float height = box.maxY() - box.minY();
        float halfLength = width * 0.65f;
        float halfWidth = width * 0.375f;
        float belly = height * 0.45f;
        float back = height * 0.95f;
        float legsAt = halfLength - width * 0.15f;
        return List.of(
            stance.part(halfLength * 0.5f, 0.0f, halfLength * 0.5f + OVERLAP, halfWidth, belly, back),
            stance.part(-halfLength * 0.5f, 0.0f, halfLength * 0.5f + OVERLAP, halfWidth, belly, back),
            stance.part(halfLength + width * 0.2f, 0.0f, width * 0.25f, width * 0.28f, height * 0.55f, height),
            stance.part(legsAt, 0.0f, width * 0.13f, halfWidth, 0.0f, belly + OVERLAP),
            stance.part(-legsAt, 0.0f, width * 0.13f, halfWidth, 0.0f, belly + OVERLAP));
    }
}
