package com.thenathe.litelights.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SunGlideTest {
    private static final float STEP = (float) Math.toRadians(0.1);

    private final SunGlide glide = new SunGlide(0.1F);

    /** Where shadows are shown to be, by the two halves. */
    private float shown(float angle) {
        float share = glide.rightShare(angle);
        float left = share < 1 ? glide.angleOf(SunGlide.LEFT) * (1 - share) : 0;
        return share > 0 ? left + glide.angleOf(SunGlide.RIGHT) * share : left;
    }

    @Test
    void shadowsAreWhereTheLightIsInEveryFrame() {
        int draws = 0;
        // 60 frames a second at the usual length of a day
        float perFrame = (float) Math.toRadians(0.3 / 60);
        float start = 0.7F;

        for (int frame = 0; frame < 600; frame++) {
            float angle = start + frame * perFrame;
            draws += glide.follow(angle, true) == SunGlide.NONE ? 0 : 1;
            // the first frame only has one half
            assertEquals(angle, shown(angle), frame < 2 ? perFrame + 1e-6F : 1e-6F, "frame " + frame);
        }

        // three degrees in steps of a tenth, and the two halves to begin with
        assertTrue(draws >= 30 && draws <= 33, "drawn " + draws + " times");
    }

    @Test
    void followsALightThatRaces() {
        for (float angle = 0.1F; angle < 3; angle += STEP * 2.5F) {
            assertEquals(SunGlide.LEFT, glide.follow(angle, true));
            assertEquals(angle, shown(angle));
        }
    }

    @Test
    void startsOverAfterAJump() {
        glide.follow(1, true);
        glide.follow(1, true);
        assertTrue(glide.has(SunGlide.RIGHT));

        for (float angle : new float[] {2, 0.5F, 0.4999F}) {
            assertEquals(SunGlide.LEFT, glide.follow(angle, true));
            assertFalse(glide.has(SunGlide.RIGHT));
            assertEquals(angle, shown(angle));
        }
    }

    @Test
    void onlyDrawsAheadWhenItMay() {
        glide.follow(1, true);
        assertEquals(SunGlide.NONE, glide.follow(1 + STEP / 2, false));
        assertEquals(0, glide.rightShare(1 + STEP / 2));
        assertEquals(SunGlide.RIGHT, glide.follow(1 + STEP / 2, true));
        assertEquals(0.5F, glide.rightShare(1 + STEP / 2), 1e-3F);
    }

    @Test
    void aLightThatRestsIsDrawnOnce() {
        assertTrue(glide.rest(1));
        assertFalse(glide.rest(1));
        glide.follow(1, true);
        glide.follow(1.0001F, true);
        assertTrue(glide.has(SunGlide.RIGHT));
        assertFalse(glide.rest(1));
        assertEquals(0, glide.rightShare(1.0001F));
        assertTrue(glide.rest(2));
    }

    @Test
    void forgetsWhatIsOutdated() {
        glide.follow(1, true);
        glide.follow(1, true);
        glide.forget();
        assertEquals(SunGlide.LEFT, glide.follow(1, true));
        assertFalse(glide.has(SunGlide.RIGHT));
    }

    @Test
    void tellsMovementFromJumpsAndRest() {
        long frame = 16_000_000L;
        assertFalse(glide.isTurning(1, 0));
        assertTrue(glide.isTurning(1.0001F, frame));
        assertTrue(glide.isTurning(1.0001F, 2 * frame), "two frames in a tick");
        assertFalse(glide.isTurning(1.0001F, 600_000_000L));
        assertFalse(glide.isTurning(2, 700_000_000L), "the time was set");
        assertFalse(glide.isTurning(2, 700_000_000L + frame));
    }
}
