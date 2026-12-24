package com.thenathe.vibrancyvulkanized.render;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

class SunMapAreaTest {
    private static final float REACH = 256.0F;

    /** As SkyLight makes it, with the light this many degrees above the horizon. */
    private static Matrix4f lightFrom(float degrees) {
        return new Matrix4f().rotationX((float) -Math.toRadians(degrees)).rotateY((float) Math.toRadians(90)).scale(1.0F / REACH);
    }

    private static boolean hasRegion(Matrix4f light, float x, float y, float z) {
        return SunMapArea.isTouchedBy(light, x, y, z, 128, 64, 128);
    }

    @Test
    void whatIsAroundTheCameraIsOnTheMap() {
        for (int degrees = 0; degrees <= 180; degrees += 10) {
            Matrix4f light = lightFrom(degrees);
            assertTrue(hasRegion(light, -64, -32, -64), degrees + " degrees");
            assertTrue(hasRegion(light, -300, -32, 100), degrees + " degrees");
        }
    }

    @Test
    void whatIsFartherToTheSideIsNot() {
        Matrix4f noon = lightFrom(90);
        assertTrue(hasRegion(noon, 250, 0, 0));
        assertFalse(hasRegion(noon, 260, 0, 0));
        assertFalse(hasRegion(noon, 0, 0, -400));
        assertTrue(hasRegion(noon, 0, 0, -370));
    }

    @Test
    void howFarALowSunReachesGoesByItsDirection() {
        // the light comes from the east or west, so it can come over land that far away, but not from the north
        Matrix4f low = lightFrom(10);
        assertTrue(hasRegion(low, 240, -32, 0));
        assertFalse(hasRegion(low, 0, -32, 260));
    }

    @Test
    void modelsThatStickOutCount() {
        assertTrue(hasRegion(lightFrom(90), 257, 0, 0));
    }
}
