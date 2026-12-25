package com.thenathe.litelights.api;

/**
 * Which directions of the light a sun map is drawn for while the light turns. The map has two halves with a small step
 * between them. Shadows are blended from the one to the other as the light passes from the one to the other, and the half that
 * is left behind is then drawn again a step further on. That way they move in every frame, but the map is drawn no more
 * often than if they jumped from step to step.
 *
 * <p>They even move more smoothly than with a map drawn in every frame: that one has an edge jump from texel to texel, while
 * here it is the blend that takes it there.
 */
public final class SunGlide {
    public static final int NONE = -1;
    public static final int LEFT = 0;
    public static final int RIGHT = 1;

    /** A light that moved further than this from one frame to the next has jumped, in radians. */
    private static final float JUMP = (float) Math.toRadians(0.5);
    /** How long after it last moved the light counts as standing still. */
    private static final long REST_NANOSECONDS = 500_000_000L;

    private final float step;
    /** NaN for a half with nothing in it that could be used. */
    private final float[] angles = {Float.NaN, Float.NaN};

    private float lastAngle = Float.NaN;
    private long lastMovedNanoseconds;
    private boolean hasMoved;

    /**
     * @param stepDegrees how far the light moves between the two halves. The larger, the less there is to draw, and the wider
     *                    the edges of shadows that come from far away. It is best where such an edge moves by about a texel
     */
    public SunGlide(float stepDegrees) {
        step = (float) Math.toRadians(stepDegrees);
    }

    /** Whether the light has been on the move lately, asked once per frame. A change of the time by a command isn't that. */
    public boolean isTurning(float angle, long now) {
        float moved = Math.abs(angle - lastAngle);
        lastAngle = angle;

        if (moved > 0.0F && moved < JUMP) {
            hasMoved = true;
            lastMovedNanoseconds = now;
        } else if (now - lastMovedNanoseconds >= REST_NANOSECONDS) {
            hasMoved = false;
        }

        return hasMoved;
    }

    public float angleOf(int half) {
        return angles[half];
    }

    public boolean has(int half) {
        return !Float.isNaN(angles[half]);
    }

    /** What is in both halves doesn't look like the world any more. */
    public void forget() {
        angles[LEFT] = Float.NaN;
        angles[RIGHT] = Float.NaN;
    }

    /** Has the light stand still at an angle, which only takes one half. Returns whether it has to be drawn. */
    public boolean rest(float angle) {
        boolean isDrawn = angles[LEFT] == angle;
        angles[LEFT] = angle;
        angles[RIGHT] = Float.NaN;
        return !isDrawn;
    }

    /**
     * For a light that turns, once per frame. Returns the half to draw, for what {@link #angleOf} says now, or {@link #NONE}.
     *
     * @param canLookAhead whether a half may be drawn for where the light will be. Without it shadows stay behind for up to a
     *                     step, which saves work when both halves are about to be of no use anyway
     */
    public int follow(float angle, boolean canLookAhead) {
        if (has(LEFT) && has(RIGHT)) {
            int behind = angles[LEFT] < angles[RIGHT] ? LEFT : RIGHT;
            float ahead = angles[1 - behind];

            if (angle >= angles[behind] && angle <= ahead) {
                return NONE;
            }

            if (angle > ahead && angle <= ahead + step) {
                angles[behind] = ahead + step;
                return behind;
            }
        } else if (has(LEFT) || has(RIGHT)) {
            int only = has(LEFT) ? LEFT : RIGHT;

            if (angle >= angles[only] && angle <= angles[only] + step) {
                if (!canLookAhead) {
                    return NONE;
                }

                angles[1 - only] = angles[only] + step;
                return 1 - only;
            }
        }

        // It is somewhere else altogether, or turns by more than a step in a frame.
        forget();
        angles[LEFT] = angle;
        return LEFT;
    }

    /** How much of the shadows comes from the right half while the light is at an angle. */
    public float rightShare(float angle) {
        if (!has(RIGHT)) {
            return 0.0F;
        }

        if (!has(LEFT)) {
            return 1.0F;
        }

        return Math.clamp((angle - angles[LEFT]) / (angles[RIGHT] - angles[LEFT]), 0.0F, 1.0F);
    }
}
