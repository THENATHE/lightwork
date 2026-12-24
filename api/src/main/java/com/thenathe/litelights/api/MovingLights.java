package com.thenathe.litelights.api;

import org.jspecify.annotations.Nullable;

/**
 * Lights that move and that the renderer draws itself, such as a torch in a hand. They are in no chunk and not in the level's
 * light either, so what is lit by a light level and isn't terrain has to ask here for what they add to it. Any thread may ask.
 */
public final class MovingLights {
    /** Adds what these lights give a place to its light coordinates. */
    @FunctionalInterface
    public interface Source {
        int addTo(int lightCoords, double x, double y, double z);
    }

    private static volatile @Nullable Source source;

    private MovingLights() {
    }

    /** Null while there are none. */
    public static void show(@Nullable Source source) {
        MovingLights.source = source;
    }

    public static int addTo(int lightCoords, double x, double y, double z) {
        Source current = source;
        return current == null ? lightCoords : current.addTo(lightCoords, x, y, z);
    }
}
