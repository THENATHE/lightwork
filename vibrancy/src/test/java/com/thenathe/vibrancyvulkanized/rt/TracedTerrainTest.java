package com.thenathe.vibrancyvulkanized.rt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TracedTerrainTest {
    @Test
    void newLandIsBuiltAFewSectionsAtATime() {
        assertEquals(4, TracedTerrain.buildsPerFrame(1));
        assertEquals(4, TracedTerrain.buildsPerFrame(60));
        assertEquals(10, TracedTerrain.buildsPerFrame(160));
        // a world that is just being entered doesn't take forever
        assertEquals(32, TracedTerrain.buildsPerFrame(5000));
    }

    @Test
    void whatIsMissingIsNeverMoreThanSoManyFramesAway() {
        int missing = 2000;
        int frames = 0;

        while (missing > 0) {
            missing -= TracedTerrain.buildsPerFrame(missing);
            frames++;
        }

        assertTrue(frames < 120, frames + " frames");
    }
}
