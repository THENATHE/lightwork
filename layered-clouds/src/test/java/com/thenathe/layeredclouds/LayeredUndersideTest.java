package com.thenathe.layeredclouds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ForkJoinPool;
import org.junit.jupiter.api.Test;

/** What the inside of a cloud takes from its underside: all of it at the base, none further up, and never a jump. */
class LayeredUndersideTest {
    private static final ChunkKey LOW = new ChunkKey(0, 0, 0, 0);
    private static final double MIDDLE = 128.0;

    @Test
    void itGoesFromTheBaseUp() {
        // Steps 2 to 14: 8 to 56 blocks over the floor.
        LayeredBuild build = build(2, 14, 31);
        LayeredUnderside under = LayeredUnderside.around(build, MIDDLE, 5.0, MIDDLE);
        assertEquals(1.0f, under.near(), 1.0e-6f, "under the base");
        assertEquals(11.0f, under.stepsOver(), 1.0e-5f, "as the faces of the underside have it");
        assertEquals(1.0f, under.storm(), 1.0e-6f);
        assertEquals(1.0f, LayeredUnderside.around(build, MIDDLE, 8.0, MIDDLE).near(), 1.0e-6f, "at the base");
        assertEquals(0.0f, LayeredUnderside.around(build, MIDDLE, 8.0 + LayeredUnderside.RISE, MIDDLE).near(), 1.0e-6f, "further up");
        assertEquals(0.0f, LayeredUnderside.around(build, MIDDLE, 56.0, MIDDLE).near(), 1.0e-6f, "at the top");
        assertEquals(LayeredUnderside.NONE, LayeredUnderside.around(build, MIDDLE, 120.0, MIDDLE), "far over it");
    }

    @Test
    void aThinCloudIsItselfAtItsTop() {
        LayeredBuild build = build(3, 4, 0);
        assertEquals(1.0f, LayeredUnderside.around(build, MIDDLE, 12.0, MIDDLE).near(), 1.0e-6f);
        assertEquals(0.0f, LayeredUnderside.around(build, MIDDLE, 16.0, MIDDLE).near(), 1.0e-6f);
    }

    @Test
    void noJumpOnAnyWayThroughAPuffedSky() {
        LayeredBuild build = new LayeredBuilder(ForkJoinPool.commonPool()).build(new LayeredBuilder.Request(5L, 4,
            LayeredFieldTest.storm(200.0, 0.0, 400.0, true), 0.0, 0.0, 600.0, 1, true, false, FairClouds.ONE_NINE_DEFAULTS));
        double step = 0.25;
        int nearAnUnderside = 0;
        for (int way = 0; way < 24; way++) {
            double x = -300.0 + way * 25.0;
            double z = 40.0 * (way % 5) - 80.0;
            float before = Float.NaN;
            for (double along = 0.0; along < 160.0; along += step) {
                // Every other one straight up, the rest across at the height of the ragged bases.
                double px = way % 2 == 0 ? x : x + along;
                double y = way % 2 == 0 ? along - 20.0 : 6.0 + way % 7;
                // Where there is cloud that a camera could see from here.
                if (build.faceDistance(px, y, z, 6.0) <= -6.0) {
                    before = Float.NaN;
                    continue;
                }
                float near = LayeredUnderside.around(build, px, y, z).near();
                assertTrue(near >= 0.0f && near <= 1.0f, "near " + near);
                nearAnUnderside += near > 0.0f && near < 1.0f ? 1 : 0;
                if (!Float.isNaN(before)) {
                    assertEquals(before, near, 0.1f, "a jump at " + px + " " + y + " " + z);
                }
                before = near;
            }
        }
        assertTrue(nearAnUnderside > 500, "places by an underside: " + nearAnUnderside);
    }

    @Test
    void twoBuildsMixByWhatShows() {
        LayeredUnderside mine = new LayeredUnderside(1.0f, 10.0f, 1.0f);
        assertEquals(new LayeredUnderside(0.25f, 10.0f, 1.0f), mine.over(LayeredUnderside.NONE, 0.25f));
        assertEquals(new LayeredUnderside(1.0f, 6.0f, 0.5f), mine.over(new LayeredUnderside(1.0f, 2.0f, 0.0f), 0.5f));
        assertEquals(LayeredUnderside.NONE, LayeredUnderside.NONE.over(LayeredUnderside.NONE, 0.5f));
    }

    private static LayeredBuild build(int bottomStep, int topStep, int storm) {
        ChunkVoxels voxels = new ChunkVoxels();
        for (int z = 0; z < ChunkKey.CELLS; z++) {
            for (int x = 0; x < ChunkKey.CELLS; x++) {
                int index = ChunkVoxels.index(x, z);
                voxels.low[index] = StepBits.lowRange(bottomStep, topStep);
                voxels.storm[index] = (byte) storm;
            }
        }
        return new LayeredBuild(0, 0, new int[0], 0, List.of(), Map.of(LOW, voxels), false, 1, 0.0, 0.0, null, Map.of());
    }
}
