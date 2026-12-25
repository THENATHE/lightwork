package com.thenathe.litelights.render.shadow;

import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * Decides when the cached sun shadow map has to be drawn again (PLAN section 3). Only three
 * things make it stale: the light has moved (by the player's {@link LightRule}), the camera has
 * left the area the map covers, or the caster geometry inside that area changed. Light-only chunk
 * rebuilds never reach this class, because the caster store compares geometry hashes first.
 */
public final class ShadowRedrawRules {
    /** The sun is redrawn after turning this far (degrees), unless the player sets another angle. */
    public static final double SUN_STEP_DEGREES = 0.5;

    /**
     * {@code TIMER}: the light moved and the timed redraw's interval has passed (Shadow redraw: Timed).
     * {@code VIEW_MOVED}: the map only holds what an earlier view could show shadows of (Realtime).
     */
    public enum Reason { NONE, FIRST_DRAW, LIGHT_MOVED, TIMER, CAMERA_MOVED, CASTERS_CHANGED, VIEW_MOVED }

    /**
     * How the light's movement redraws the map: once it has turned by an angle (by sun movement),
     * or once a time has passed since the last redraw finished (timed). Timed is the one rule here
     * that goes by time rather than by an event, at the player's request; it still waits for the
     * light to have moved at all, so a still sun (the daylight cycle off) never redraws by it.
     */
    public record LightRule(boolean timed, double stepCosine, long intervalNanos) {
        public static final LightRule DEFAULT = bySunMovement(SUN_STEP_DEGREES);

        public static LightRule bySunMovement(double degrees) {
            return new LightRule(false, Math.cos(Math.toRadians(degrees)), 0L);
        }

        public static LightRule timed(double seconds) {
            return new LightRule(true, 1.0, Math.round(seconds * 1.0e9));
        }

        /**
         * @param drawn the light the current map was drawn with
         * @param sinceRedrawFinished nanoseconds since the last redraw finished (for the timed rule)
         */
        public boolean due(Vector3fc drawn, Vector3fc light, long sinceRedrawFinished) {
            if (timed) {
                return hasMoved(drawn, light) && sinceRedrawFinished >= intervalNanos;
            }
            return dot(drawn, light) < stepCosine;
        }

        Reason reason() {
            return timed ? Reason.TIMER : Reason.LIGHT_MOVED;
        }
    }

    private ShadowRedrawRules() {
    }

    /**
     * How far around the camera the map reaches beyond the shadow distance, so the camera can move
     * a while before the map has to follow it.
     */
    public static double margin(int shadowDistance) {
        return Math.max(32.0, shadowDistance / 4.0);
    }

    /** Half the width of the square the map covers, in blocks. */
    public static double coverageRadius(int shadowDistance) {
        return shadowDistance + margin(shadowDistance);
    }

    /** The camera may drift this far from the map's centre before the map is redrawn around it. */
    public static double recenterDistance(int shadowDistance) {
        return margin(shadowDistance) * 0.5;
    }

    /** Changes this close to the camera (the player building) redraw almost at once. */
    public static final double NEAR_CHANGE_BLOCKS = 48.0;
    private static final long NEAR_CHANGE_DELAY_NANOS = 100_000_000L;
    /** Farther changes, mostly chunks streaming in, are gathered into at most one redraw every two seconds. */
    private static final long FAR_CHANGE_DELAY_NANOS = 2_000_000_000L;
    private static final long GLIDE_FAR_CHANGE_DELAY_NANOS = 250_000_000L;

    /**
     * Whether pending caster changes should redraw the map now.
     *
     * @param nearestChange distance from the camera to the nearest changed section in the map, or
     *                      infinity if nothing changed
     * @param sinceLastRedraw nanoseconds since the map was last redrawn for any reason
     */
    public static boolean casterChangeIsDue(double nearestChange, long sinceLastRedraw) {
        if (Double.isInfinite(nearestChange)) {
            return false;
        }
        long delay = nearestChange <= NEAR_CHANGE_BLOCKS ? NEAR_CHANGE_DELAY_NANOS : FAR_CHANGE_DELAY_NANOS;
        return sinceLastRedraw >= delay;
    }

    /**
     * The same for a map that shadows glide with, which is drawn often enough anyway: at once near the camera, and the changes
     * further away, as chunks stream in, four times a second.
     */
    public static boolean casterChangeIsDueForGlide(double nearestChange, long sinceLastRedraw) {
        return nearestChange <= NEAR_CHANGE_BLOCKS || !Double.isInfinite(nearestChange) && sinceLastRedraw >= GLIDE_FAR_CHANGE_DELAY_NANOS;
    }

    private static boolean hasMoved(Vector3fc drawn, Vector3fc light) {
        return drawn.x() != light.x() || drawn.y() != light.y() || drawn.z() != light.z();
    }

    private static double dot(Vector3fc a, Vector3fc b) {
        return (double) a.x() * b.x() + (double) a.y() * b.y() + (double) a.z() * b.z();
    }

    public static boolean cameraLeftArea(double anchorX, double anchorZ, double cameraX, double cameraZ, int shadowDistance) {
        double dx = cameraX - anchorX;
        double dz = cameraZ - anchorZ;
        double limit = recenterDistance(shadowDistance);
        return dx * dx + dz * dz > limit * limit;
    }

    /** {@link #decide(Vector3fc, Vector3fc, double, double, double, double, int, boolean, LightRule, long)} by sun movement at the default angle. */
    public static Reason decide(
        @Nullable Vector3fc drawn,
        Vector3fc light,
        double anchorX,
        double anchorZ,
        double cameraX,
        double cameraZ,
        int shadowDistance,
        boolean castersChanged
    ) {
        return decide(drawn, light, anchorX, anchorZ, cameraX, cameraZ, shadowDistance, castersChanged, LightRule.DEFAULT, 0L);
    }

    /**
     * @param drawn the light direction the current map was drawn with, or null if nothing is drawn
     * @param light the light direction now
     * @param lightRule when the light's movement calls for a redraw
     * @param sinceRedrawFinished nanoseconds since the last redraw finished
     */
    public static Reason decide(
        @Nullable Vector3fc drawn,
        Vector3fc light,
        double anchorX,
        double anchorZ,
        double cameraX,
        double cameraZ,
        int shadowDistance,
        boolean castersChanged,
        LightRule lightRule,
        long sinceRedrawFinished
    ) {
        if (drawn == null) {
            return Reason.FIRST_DRAW;
        }
        if (cameraLeftArea(anchorX, anchorZ, cameraX, cameraZ, shadowDistance)) {
            return Reason.CAMERA_MOVED;
        }
        if (lightRule.due(drawn, light, sinceRedrawFinished)) {
            return lightRule.reason();
        }
        if (castersChanged) {
            return Reason.CASTERS_CHANGED;
        }
        return Reason.NONE;
    }

    /**
     * The rule of Realtime: the map is drawn again in every frame in which it would come out differently, and rests
     * in all others.
     *
     * @param castersChanged whether any caster in the map has changed since it was drawn
     * @param lacksCasters whether the map was drawn for another view than this frame's and left out what that one couldn't show
     */
    public static Reason decideEveryFrame(
        @Nullable Vector3fc drawn,
        Vector3fc light,
        boolean cameraLeftArea,
        boolean castersChanged,
        boolean lacksCasters
    ) {
        if (drawn == null) {
            return Reason.FIRST_DRAW;
        }
        if (hasMoved(drawn, light)) {
            return Reason.LIGHT_MOVED;
        }
        if (cameraLeftArea) {
            return Reason.CAMERA_MOVED;
        }
        if (castersChanged) {
            return Reason.CASTERS_CHANGED;
        }
        return lacksCasters ? Reason.VIEW_MOVED : Reason.NONE;
    }
}
