package com.thenathe.litelights.render.feature.farterrain.land;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BuildCentreTest {
    private static final double SLACK = 128.0;

    private final BuildCentre centre = new BuildCentre();
    private double x;
    private long now = 10_000;

    BuildCentreTest() {
        centre.step(0.0, 0.0, SLACK, true, now);
    }

    /** Moves along x, a frame every 50 ms. */
    private void go(double blocksPerSecond, long millis) {
        for (long at = 0; at < millis; at += 50) {
            now += 50;
            centre.step(x += blocksPerSecond * 0.05, 0.0, SLACK, true, now);
        }
    }

    @Test
    void walkingAboutInOnePlaceMovesNothing() {
        for (int there = 0; there < 5; there++) {
            go(5.6, 20_000);
            go(-5.6, 20_000);
        }
        assertEquals(0.0, centre.x());
        assertEquals(0.0, centre.z());
    }

    @Test
    void aJourneyPullsItAlong() {
        go(5.6, 60_000);
        assertEquals(x - SLACK, centre.x(), 1.0e-6);
        double stayed = centre.x();
        go(-5.6, 30_000);
        assertEquals(stayed, centre.x(), "turning back has the whole circle to go");
    }

    @Test
    void withNoSlackItIsTheCamera() {
        for (int step = 0; step < 100; step++) {
            now += 50;
            centre.step(x += 0.3, 0.0, 0.0, true, now);
            assertEquals(x, centre.x(), 1.0e-9);
        }
    }

    @Test
    void onlyFastFlightIsFast() {
        go(5.6, 3_000);
        assertFalse(centre.movingFast(), "sprinting");
        go(11.0, 3_000);
        assertFalse(centre.movingFast(), "flying in creative");
        go(33.0, 3_000);
        assertTrue(centre.movingFast(), "gliding");
        go(15.0, 5_000);
        assertTrue(centre.movingFast(), "a little slower in between");
        go(0.0, 1_000);
        assertTrue(centre.movingFast(), "a moment after");
        go(0.0, 3_000);
        assertFalse(centre.movingFast());
    }

    @Test
    void whileFastItIsAheadAndLandingPutsItWhereThePlayerIs() {
        go(33.0, 5_000);
        assertEquals(x + 33.0 * 3.0, centre.x(), 1.0e-3);
        go(100.0, 2_000);
        assertEquals(x + BuildCentre.MOST_LEAD, centre.x(), 1.0e-3);
        go(0.0, 10_000);
        assertFalse(centre.movingFast());
        double landed = x;
        assertEquals(landed, centre.x(), 1.0e-6);
        go(-2.0, 10_000);
        assertEquals(landed, centre.x(), 1.0e-6, "the whole slack is round it, behind as well");
    }

    @Test
    void itOnlyGoesAheadWhereItMay() {
        for (int step = 0; step < 100; step++) {
            now += 50;
            centre.step(x += 1.65, 0.0, SLACK, false, now);
        }
        assertTrue(centre.movingFast());
        assertEquals(x - SLACK, centre.x(), 1.0e-6);
    }

    @Test
    void aTeleportIsNoFlight() {
        now += 600;
        centre.step(5_000.0, 0.0, SLACK, true, now);
        assertFalse(centre.movingFast());
        assertEquals(5_000.0, centre.x());
    }
}
