package com.thenathe.litelights.render.feature.weather;

import com.thenathe.litelights.render.feature.particles.ParticleKind;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DripFallTest {
    @Test
    void aDripIsAtItsLandingWhenItsLifeEnds() {
        for (double height = 0.05; height < 32.0; height += 0.37) {
            DripFall fall = DripFall.over(height);
            double speed = fall.startSpeed();
            double y = 0.0;
            // The hanging ticks don't move it, and on the last tick of its life it is gone.
            for (int age = ParticleKind.RAIN_DRIP.hangTicks + 1; age < fall.lifetime(); age++) {
                speed = (speed - ParticleKind.RAIN_DRIP.gravity) * ParticleKind.RAIN_DRIP.drag;
                y += speed;
            }
            assertEquals(-height, y, 0.01);
            assertTrue(fall.startSpeed() <= 0.0f && fall.startSpeed() > -0.2f, "only a small push: " + fall.startSpeed());
        }
    }
}
