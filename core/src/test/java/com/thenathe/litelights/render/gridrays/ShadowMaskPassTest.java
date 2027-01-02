package com.thenathe.litelights.render.gridrays;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.litelights.render.frame.CelestialLight;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

class ShadowMaskPassTest {
    /** Where the sun is, by the game's clock in ticks. */
    private static Vector4f sunAt(long tick) {
        Vector3f direction = new Vector3f();
        CelestialLight.directionFromAngle(CelestialLight.sunAngleForDayTime(tick), direction);
        return new Vector4f(direction, 0.0f);
    }

    @Test
    void theSunGoingItsWayIsNoJump() {
        for (long tick = 0; tick < 12000; tick += 100) {
            // two ticks are a frame at ten frames a second
            assertFalse(ShadowMaskPass.hasJumped(sunAt(tick), sunAt(tick + 2)), "tick " + tick);
        }
    }

    @Test
    void setTimeIsAJump() {
        assertTrue(ShadowMaskPass.hasJumped(sunAt(2200), sunAt(2230)));
        assertTrue(ShadowMaskPass.hasJumped(sunAt(2200), sunAt(9000)));
    }
}
