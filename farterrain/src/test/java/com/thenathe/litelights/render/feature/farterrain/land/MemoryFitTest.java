package com.thenathe.litelights.render.feature.farterrain.land;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MemoryFitTest {
    private static final long MESH = 100_000L;

    private static MemoryFit measured() {
        MemoryFit fit = new MemoryFit();
        for (int i = 0; i < 100; i++) {
            fit.mesh(i % 3, MESH);
        }
        return fit;
    }

    /** As the selection would count them: tiles by level for this level distance out to a far distance. */
    private static int[] tiles(double levelDistance, double farDistance) {
        int[] tiles = new int[TileKey.MAX_LEVEL + 1];
        double inner = 0.0;
        for (int level = 0; level < tiles.length && inner < farDistance; level++) {
            double outer = level == TileKey.MAX_LEVEL ? farDistance : Math.min(farDistance, levelDistance * (1 << level));
            double span = TileKey.span(level);
            tiles[level] = (int) Math.ceil(Math.PI * (outer * outer - inner * inner) / (span * span));
            inner = outer;
        }
        return tiles;
    }

    @Test
    void landThatFitsKeepsItsDetail() {
        MemoryFit fit = measured();
        assertFalse(fit.fit(tiles(256, 4096), 256L << 20));
        assertEquals(1.0f, fit.share());
    }

    @Test
    void landThatDoesntFitGivesWayAndSettles() {
        for (double farDistance : new double[] {1024, 4096, 16384}) {
            MemoryFit fit = measured();
            long budget = 128L << 20;
            int changes = 0;
            for (int walk = 0; walk < 40; walk++) {
                if (fit.fit(tiles(1024 * fit.share(), farDistance), budget)) {
                    changes++;
                    assertTrue(walk < 20, "still changing after 20 walks");
                }
            }
            assertTrue(changes > 0);
            assertTrue(fit.needed(tiles(1024 * fit.share(), farDistance)) <= budget * MemoryFit.TOO_MUCH, "fits at " + farDistance);
        }
    }

    @Test
    void detailComesBackWithRoom() {
        MemoryFit fit = measured();
        fit.fit(tiles(1024, 4096), 128L << 20);
        assertTrue(fit.share() < 1.0f);
        for (int walk = 0; walk < 20; walk++) {
            fit.fit(tiles(1024 * fit.share(), 4096), 2048L << 20);
        }
        assertEquals(1.0f, fit.share());
    }

    @Test
    void aFewMeshesSayNothing() {
        MemoryFit fit = new MemoryFit();
        fit.mesh(0, 50L << 20);
        assertFalse(fit.fit(tiles(1024, 4096), 64L << 20));
    }

    @Test
    void autoHoldsTheLandAtItsDetail() {
        long today = 256L << 20;
        assertEquals(today, FarLandSettings.automaticMemory(4096, 256), "the default is as it was");
        assertEquals(512L << 20, FarLandSettings.automaticMemory(8192, 256));
        assertTrue(FarLandSettings.automaticMemory(1024, 1024) >= 384L << 20, "1 km refined twice took up to 371 MB");
        assertTrue(FarLandSettings.automaticMemory(16384, 4096) <= 1024L << 20);
        for (int detail = 128; detail <= 4096; detail *= 2) {
            for (int distance = 1024; distance <= 16384; distance *= 2) {
                assertTrue(FarLandSettings.automaticMemory(distance, detail) >= Math.max(today, (long) distance / 1024 * 64 << 20));
            }
        }
    }
}
