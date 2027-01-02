package com.thenathe.lightwork.api;

import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;
import org.joml.Vector4fc;

/**
 * What shiny surfaces reflect of the sky and of the sun or moon. The lighting module draws it on near terrain and says here what
 * with, so that the water of far terrain can reflect the same.
 *
 * @param strength how strongly, 0 where nothing is reflected
 * @param above    the colour of the sky overhead
 * @param horizon  its colour where it meets the land
 * @param glow     that of the sunrise or sunset, with how much of it there is as the fourth part
 * @param light    the light of the sun or moon
 */
public record SkyReflections(float strength, Vector3fc above, Vector3fc horizon, Vector4fc glow, Vector3fc light) {
    public static final SkyReflections NONE = new SkyReflections(0.0f, new Vector3f(), new Vector3f(), new Vector4f(), new Vector3f());

    private static SkyReflections current = NONE;

    /** On the render thread. Stays until something else is shown. */
    public static void show(SkyReflections reflections) {
        current = reflections;
    }

    public static SkyReflections current() {
        return current;
    }

    /** Fills the four values of the shaders' {@code LightworkShine}. */
    public void write(Vector4f[] values) {
        values[0].set(above, strength);
        values[1].set(horizon, 0.0f);
        values[2].set(glow);
        values[3].set(light, 0.0f);
    }
}
