package com.thenathe.layeredclouds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ForkJoinPool;
import org.junit.jupiter.api.Test;

/** The window of clouds round the camera ({@link LayeredBuild#markClouds}) says the same as asking for each place by itself. */
class MarkedCloudsTest {
    private static final int COLUMNS = 40;
    private static final int STEPS = 30;

    @Test
    void theWindowHasTheCloudsOfEveryLevel() {
        LayeredBuild build = new LayeredBuilder(ForkJoinPool.commonPool()).build(new LayeredBuilder.Request(LayeredField.skySeed(42L),
            LayeredLevels.MOST_LEVELS, LayeredWeather.CLEAR, 100.0, -300.0, 1_000.0, 0L, true, false, FairClouds.ONE_FOUR_DEFAULTS));
        byte[] window = new byte[COLUMNS * COLUMNS * STEPS];
        int marked = 0;
        for (LayeredLevels.Grid grid : LayeredLevels.GRIDS) {
            int firstStep = grid.bottom() / LayeredLevels.STEP - 5;
            for (int place = -8; place < 8; place++) {
                long firstX = place * 45L - 13L;
                long firstZ = place * -31L - 170L;
                build.markClouds(firstX, firstStep, firstZ, COLUMNS, STEPS, window);
                for (int index = 0; index < window.length; index++) {
                    double x = (firstX + index % COLUMNS + 0.5) * LayeredBuild.SHARED_COLUMN;
                    double z = (firstZ + index / COLUMNS % COLUMNS + 0.5) * LayeredBuild.SHARED_COLUMN;
                    double over = (firstStep + index / (COLUMNS * COLUMNS) + 0.5) * LayeredLevels.STEP;
                    assertEquals(build.faceDistance(x, over, z, 0.25) > 0.0, window[index] == 1, "at " + x + ", " + over + ", " + z);
                    marked += window[index];
                }
            }
        }
        assertTrue(marked > 1_000, "clouds in the windows: " + marked);
    }

    /** Open air between two parts of one column is open air: nothing takes a column for one run of cloud. */
    @Test
    void aGapInAColumnIsOpen() {
        ChunkVoxels voxels = new ChunkVoxels();
        for (int z = 0; z < ChunkKey.CELLS; z++) {
            for (int x = 0; x < ChunkKey.CELLS; x++) {
                voxels.low[ChunkVoxels.index(x, z)] = StepBits.lowRange(2, 4) | StepBits.lowRange(9, 12);
            }
        }
        LayeredBuild build = new LayeredBuild(0, 0, new int[0], 0, List.of(), Map.of(new ChunkKey(0, 0, 0, 0), voxels), true, 1, 0.0, 0.0,
            null, Map.of());
        byte[] window = new byte[16 * 16 * 16];
        build.markClouds(20, 0, 20, 16, 16, window);
        for (int index = 0; index < window.length; index++) {
            int step = index / (16 * 16);
            assertEquals(step >= 2 && step < 4 || step >= 9 && step < 12, window[index] == 1, "step " + step);
        }
        double middle = 60.0;
        assertEquals(4.0, build.faceDistance(middle, 12.0, middle, 16.0), "in the lower part, between its underside and its top");
        assertEquals(-10.0, build.faceDistance(middle, 26.0, middle, 16.0), "in the gap, from either part");
        assertEquals(6.0, build.faceDistance(middle, 42.0, middle, 16.0), "in the upper part");
    }
}
