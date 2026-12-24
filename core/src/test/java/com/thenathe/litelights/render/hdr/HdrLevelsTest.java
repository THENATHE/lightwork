package com.thenathe.litelights.render.hdr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The brightness arithmetic post/hdr_encode.fsh has too. */
class HdrLevelsTest {
    private static final DisplayLight SCREEN = new DisplayLight(true, 2.0f, 203.0f);

    @Test
    void theCurveHasItsPublishedValues() {
        assertEquals(0.0, HdrLevels.pq(0.0), 1.0e-6);
        assertEquals(0.5081, HdrLevels.pq(100.0), 1.0e-4);
        assertEquals(0.5807, HdrLevels.pq(203.0), 1.0e-4);
        assertEquals(0.7518, HdrLevels.pq(1000.0), 1.0e-4);
        assertEquals(1.0, HdrLevels.pq(10_000.0), 1.0e-9);
        for (double nits : new double[] {0.5, 80.0, 203.0, 1234.0}) {
            assertEquals(nits, HdrLevels.nitsOf(HdrLevels.pq(nits)), nits * 1.0e-6);
        }
    }

    @Test
    void automaticFollowsTheScreen() {
        assertEquals(new HdrLevels(203.0f, 406.0f), HdrLevels.of(0, 0, SCREEN));
        assertEquals(new HdrLevels(203.0f, HdrLevels.USUAL_PEAK), HdrLevels.of(0, 0, new DisplayLight(true, 1.0f, 203.0f)), "a screen that doesn't say");
        assertEquals(new HdrLevels(300.0f, 406.0f), HdrLevels.of(300, 0, SCREEN), "a brighter white leaves the peak");
        assertEquals(new HdrLevels(100.0f, 800.0f), HdrLevels.of(100, 800, SCREEN));
    }

    @Test
    void thePeakIsNeverUnderWhite() {
        HdrLevels levels = HdrLevels.of(500, 250, SCREEN);
        assertEquals(500.0f, levels.peak());
        assertEquals(1.0f, levels.glowScale(1.0f));
        assertEquals(500.0f, levels.rollOff(500.0f));
        assertTrue(levels.rollOff(5000.0f) <= 500.01f);
    }

    @Test
    void whiteAndBelowKeepTheirBrightness() {
        HdrLevels levels = new HdrLevels(203.0f, 1000.0f);
        for (float nits = 0.0f; nits <= 203.0f; nits += 7.0f) {
            assertEquals(nits, levels.rollOff(nits));
        }
    }

    @Test
    void highlightsRiseTowardsThePeakAndStayUnderIt() {
        HdrLevels levels = new HdrLevels(203.0f, 1000.0f);
        float last = 0.0f;
        for (float nits = 0.0f; nits < 100_000.0f; nits = nits * 1.1f + 1.0f) {
            float shown = levels.rollOff(nits);
            assertTrue(shown > last || nits == 0.0f, "rises at " + nits);
            assertTrue(shown <= 1000.0f && shown <= nits);
            last = shown;
        }
        assertTrue(last > 950.0f);
    }

    @Test
    void glowGoesFromWhiteToThePeak() {
        HdrLevels levels = new HdrLevels(200.0f, 800.0f);
        assertEquals(1.0f, levels.glowScale(0.0f));
        assertEquals(4.0, Math.pow(levels.glowScale(1.0f), 2.2), 1.0e-3);
        assertEquals(2.0, Math.pow(levels.glowScale(0.5f), 2.2), 1.0e-3);
    }
}
