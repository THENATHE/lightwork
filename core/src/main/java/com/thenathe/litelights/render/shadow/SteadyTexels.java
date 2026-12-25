package com.thenathe.litelights.render.shadow;

import org.joml.Vector3d;

/**
 * Where the texels of a map lie whose light turns a little in every frame.
 *
 * <p>A map that is snapped to a grid from the middle of the world ({@link LightSpace}) keeps its texels
 * in place while the camera moves, but not while the light turns: ten thousand blocks out, a thousandth
 * of a degree moves that grid by more than a texel, and the edges of all shadows would flicker. This grid
 * turns around a place near the camera instead. When the camera has got too far from it, another place takes over, with
 * the grid as it lay in the last map.
 */
final class SteadyTexels {
    /** How far the camera gets from the place the grid turns around, in blocks. */
    private static final double LONGEST_WAY = 32.0;

    private final Vector3d pivot = new Vector3d();
    private final Vector3d lastRight = new Vector3d();
    private final Vector3d lastUp = new Vector3d();
    /** Where the grid's lines pass the pivot, from 0 to a texel. */
    private double phaseRight;
    private double phaseUp;
    private double texel;

    /** Moves {@code anchor}, the middle of the map, by less than a texel onto the grid. */
    void snap(Vector3d anchor, Vector3d right, Vector3d up, double blocksPerTexel) {
        if (texel != blocksPerTexel) {
            texel = blocksPerTexel;
            pivot.set(anchor);
            phaseRight = 0.0;
            phaseUp = 0.0;
        } else if (pivot.distanceSquared(anchor) > LONGEST_WAY * LONGEST_WAY) {
            phaseRight = wrapped(phaseRight - along(anchor, lastRight));
            phaseUp = wrapped(phaseUp - along(anchor, lastUp));
            pivot.set(anchor);
        }
        lastRight.set(right);
        lastUp.set(up);

        double backRight = wrapped(along(anchor, right) - phaseRight);
        double backUp = wrapped(along(anchor, up) - phaseUp);
        anchor.fma(-backRight, right).fma(-backUp, up);
    }

    /** How far a place is from the pivot in a direction. */
    private double along(Vector3d place, Vector3d direction) {
        return (place.x - pivot.x) * direction.x + (place.y - pivot.y) * direction.y + (place.z - pivot.z) * direction.z;
    }

    private double wrapped(double blocks) {
        return blocks - Math.floor(blocks / texel) * texel;
    }
}
