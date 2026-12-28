package com.thenathe.litelights.render.feature.lightpost;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class OutlineScaleTest {
    /** The level's projection scale at vanilla's default 70 degree field of view, the hand's own. */
    private static final float DEFAULT_FOV_SCALE = (float) (1.0 / Math.tan(Math.toRadians(70.0) / 2.0));

    @Test
    void atTheDefaultFieldOfViewTheReferenceIsTheHandItemDistance() {
        assertEquals(OutlineScale.HAND_ITEM_DISTANCE, OutlineScale.referenceDistance(DEFAULT_FOV_SCALE), 1.0e-5f);
    }

    @Test
    void aNarrowerFieldOfViewMakesThingsShowBiggerSoTheReferenceMovesOut() {
        float zoomed = (float) (1.0 / Math.tan(Math.toRadians(30.0) / 2.0));
        float wide = (float) (1.0 / Math.tan(Math.toRadians(110.0) / 2.0));
        assertTrue(OutlineScale.referenceDistance(zoomed) > OutlineScale.HAND_ITEM_DISTANCE);
        assertTrue(OutlineScale.referenceDistance(wide) < OutlineScale.HAND_ITEM_DISTANCE);
    }

    @Test
    void theOutlineThinsByTheSquareRootOfTheDistance() {
        float reference = OutlineScale.HAND_ITEM_DISTANCE;
        float sigma = 8.0f;
        assertEquals(sigma * (float) Math.sqrt(reference / 3.0f), OutlineScale.sigma(sigma, 3.0f, reference), 1.0e-5f);
        // Four times as far, half as wide.
        assertEquals(OutlineScale.sigma(sigma, 3.0f, reference) / 2.0f, OutlineScale.sigma(sigma, 12.0f, reference), 1.0e-5f);
    }

    @Test
    void scalingIsTheSameWhateverTheConfiguredSize() {
        float reference = OutlineScale.HAND_ITEM_DISTANCE;
        for (float sigma : new float[] {4.0f, 8.0f, 15.0f, 40.0f}) {
            assertEquals(Math.sqrt(reference / 3.0f), OutlineScale.sigma(sigma, 3.0f, reference) / sigma, 1.0e-5f);
        }
    }

    /** The owner's picture of 2026-12-27: worn armour four blocks from a third-person camera, Size 10 on a 1080-line screen. */
    @Test
    void wornArmourInThirdPersonGlowsWiderThanTheThinnestLine() {
        float firstPerson = 3.75f;
        float sigma = OutlineScale.sigma(firstPerson, 4.0f, OutlineScale.HAND_ITEM_DISTANCE);
        assertTrue(sigma >= 2.0f * OutlineScale.MIN_SIGMA, "a spread of " + sigma + " mask pixels is a line, not a glow");
    }

    @Test
    void nothingCloserThanTheHandItemGetsAWiderOutlineThanFirstPerson() {
        float reference = OutlineScale.HAND_ITEM_DISTANCE;
        assertEquals(8.0f, OutlineScale.sigma(8.0f, 0.3f, reference), 1.0e-6f);
        assertEquals(8.0f, OutlineScale.sigma(8.0f, reference, reference), 1.0e-6f);
    }

    @Test
    void farAwayTheOutlineStopsAtTheThinnestThatStillShows() {
        float reference = OutlineScale.HAND_ITEM_DISTANCE;
        assertEquals(OutlineScale.MIN_SIGMA, OutlineScale.sigma(4.0f, 64.0f, reference), 1.0e-6f);
        // A first-person outline set thinner than that floor is never made wider.
        assertEquals(0.5f, OutlineScale.sigma(0.5f, 64.0f, reference), 1.0e-6f);
    }

    @Test
    void theOutlineNeverGrowsWithDistance() {
        float reference = OutlineScale.HAND_ITEM_DISTANCE;
        float previous = Float.MAX_VALUE;
        for (float distance = 0.1f; distance < 80.0f; distance += 0.25f) {
            float sigma = OutlineScale.sigma(10.0f, distance, reference);
            assertTrue(sigma <= previous, "wider at " + distance);
            previous = sigma;
        }
    }
}
