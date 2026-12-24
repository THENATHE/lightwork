package com.thenathe.litelights.render.feature.lightpost;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.thenathe.litelights.render.shadow.LightSpace;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LandingStepsTest {
    /** Texels of the largest map across its clip space. */
    private static final float TEXELS = 8192 / 2.0f;

    @Test
    @DisplayName("a step added on the map ends where the point beside it is, at every time of day")
    void stepsMatchPoints() {
        for (int degrees = 5; degrees <= 175; degrees += 5) {
            double angle = Math.toRadians(degrees);
            Vector3f light = new Vector3f((float) Math.cos(angle), (float) Math.sin(angle), 0.0f);
            LightSpace space = new LightSpace();
            space.set(light, new Vector3d(1000.3, 70.2, -2000.7), 192.0, 8192, 512.0f, true);
            Matrix4f toMap = space.cameraRelative(1000.3, 70.2, -2000.7, new Matrix4f());
            Vector4f[] steps = {new Vector4f(), new Vector4f()};
            LightPostFrame.setLandingSteps(toMap, new Vector4f(light, 0.0f), steps);

            Vector3f up = Math.abs(light.y) < 0.95f ? new Vector3f(0, 1, 0) : new Vector3f(1, 0, 0);
            Vector3f side = light.cross(up, new Vector3f()).normalize();
            Vector3f across = light.cross(side, new Vector3f());
            Vector3f place = new Vector3f(20.5f, -8.25f, 31.75f);
            compare(toMap, place, side, steps[0], degrees);
            compare(toMap, place, across, steps[1], degrees);
        }
    }

    private static void compare(Matrix4f toMap, Vector3f place, Vector3f direction, Vector4f step, int degrees) {
        Vector3f beside = toMap.transformPosition(place.fma(1.75f, direction, new Vector3f()));
        Vector3f stepped = toMap.transformPosition(place, new Vector3f()).add(step.x, step.y, step.z);
        assertEquals(beside.x * TEXELS, stepped.x * TEXELS, 0.01f, "x at " + degrees);
        assertEquals(beside.y * TEXELS, stepped.y * TEXELS, 0.01f, "y at " + degrees);
        assertEquals(beside.z, stepped.z, 1.0e-6f, "depth at " + degrees);
    }
}
