package com.thenathe.litelights.render.feature.clouds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.layeredclouds.CloudCover;
import org.junit.jupiter.api.Test;

/** The clouds by climate: ordinary land keeps the sky exactly, dry land has fewer clouds and never none, and borders are slow. */
class ClimateCoverTest {
    private static final int SEEN = 4;

    @Test
    void ordinaryLandKeepsTheSkyExactly() {
        assertSame(CloudCover.ALL, land(0.0f, 0.0f).cover(1.0f, 1.0f, 0.0, 0.0));
        assertSame(CloudCover.ALL, land(-1.0f, -1.0f).cover(1.0f, 0.0f, 0.0, 0.0), "with the row at 0 %");
        assertSame(CloudCover.ALL, new ClimateCover().around(0.0, 0.0).cover(1.0f, 1.0f, 0.0, 0.0), "nothing seen yet");
    }

    @Test
    void dryLandHasFewerCloudsAndWetLandMore() {
        assertEquals(0.6, land(-1.0f, -1.0f).cover(1.0f, 0.5f, 0.0, 0.0).keep(0.0, 0.0), 0.02);
        assertEquals(0.2, land(-1.0f, -1.0f).cover(1.0f, 1.0f, 0.0, 0.0).keep(0.0, 0.0), 0.02);
        assertEquals(1.2, land(1.0f, 1.0f).cover(1.0f, 0.5f, 0.0, 0.0).keep(0.0, 0.0), 0.02);
        assertEquals(0.3, land(-1.0f, -1.0f).cover(0.5f, 0.5f, 0.0, 0.0).keep(0.0, 0.0), 0.02, "at night on top");
    }

    @Test
    void aBorderIsASlowChangeAndUnseenLandEasesToOrdinary() {
        CloudCover cover = land(-1.0f, 0.0f).cover(1.0f, 1.0f, 0.0, 0.0);
        double before = cover.keep(-900.0, 0.0);
        for (int x = -900; x <= 900; x += 4) {
            double keep = cover.keep(x, 0.0);
            assertTrue(Math.abs(keep - before) < 0.02, "jumps by " + (keep - before) + " at " + x);
            before = keep;
        }
        assertTrue(cover.keep(-900.0, 0.0) < 0.3);
        assertEquals(1.0, cover.keep(1_100.0, 0.0), 0.04);
        assertEquals(1.0, cover.keep(-5_000.0, 0.0), "far past the last chunk seen");
    }

    @Test
    void theMapStaysOverItsLandAsTheCloudsDrift() {
        ClimateCover.Land land = land(-1.0f, 0.0f);
        CloudCover still = land.cover(1.0f, 1.0f, 0.0, 0.0);
        CloudCover drifted = land.cover(1.0f, 1.0f, 640.0, -64.0);
        for (int x = -900; x <= 900; x += 60) {
            assertEquals(still.keep(x, 100.0), drifted.keep(x - 640.0, 164.0), 1e-9);
        }
    }

    /** Land seen a kilometre each way: one climate to the west of the origin, another to the east. */
    private static ClimateCover.Land land(float west, float east) {
        ClimateCover cover = new ClimateCover();
        for (int z = -SEEN; z <= SEEN; z++) {
            for (int x = -SEEN; x < SEEN; x++) {
                cover.see(x, z, x < 0 ? west : east);
            }
        }
        return cover.around(1.0, 1.0);
    }
}
