package com.thenathe.litelights.render.feature.farterrain.land;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.litelights.render.feature.farterrain.land.PredictedLand.Room;
import com.thenathe.litelights.render.feature.farterrain.land.PredictedLand.Wanted;
import it.unimi.dsi.fastutil.doubles.DoubleArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;

/** How much far terrain does at once, and what it does first while the player moves fast. */
class BuildBudgetTest {
    private static final int LOW = FarLandSettings.RefineImpact.LOW.workers(6);
    private static final int HIGH = FarLandSettings.RefineImpact.HIGH.workers(6);

    @Test
    void allWorkersOnlyWhileLandIsMissing() {
        assertEquals(new Room(6, 0, 1), Room.of(6, 6, true, false, LOW, false, false));
        assertEquals(new Room(3, 0, 1), Room.of(6, 6, false, false, LOW, false, false));
        assertEquals(new Room(2, 0, 1), Room.of(6, 2, true, false, LOW, false, false), "a busy server");
        assertEquals(new Room(1, 0, 1), Room.of(1, 1, false, false, 1, false, false), "one worker still builds");
    }

    @Test
    void refiningAndTheLandPastTheDistanceKeepToTheImpact() {
        assertEquals(new Room(3, 1, 1), Room.of(6, 6, false, false, LOW, true, false));
        assertEquals(new Room(6, 6, 6), Room.of(6, 6, false, false, HIGH, true, false));
        assertEquals(new Room(3, 0, 0), Room.of(6, 6, false, false, LOW, false, true), "paused, both wait");
    }

    @Test
    void chunksWaitingToBeStoredLeaveOne() {
        assertEquals(new Room(1, 1, 1), Room.of(6, 6, true, true, HIGH, true, false));
    }

    @Test
    void meshesTakeHalfTheWorkersOnceTheLandIsThere() {
        assertEquals(18, FarLandSession.meshesAtOnce(6, true));
        assertEquals(3, FarLandSession.meshesAtOnce(6, false));
        assertEquals(1, FarLandSession.meshesAtOnce(1, false));
    }

    @Test
    void tilesAreDrawnNearestFirstAndTiesAsTheyCame() {
        assertArrayEquals(new int[] {3, 1, 4, 0, 2}, FarLandSession.nearestFirst(DoubleArrayList.of(9.0, 2.0, 30.0, 0.5, 2.0)));
    }

    @Test
    void movingFastTheCoarsestComesFirstWithoutFullDetailOrTheLandPastTheDistance() {
        LongOpenHashSet done = new LongOpenHashSet();
        boolean anyFinerThanItsParent = false;
        int coarsestLeft = TileKey.MAX_LEVEL;
        for (int turn = 0; turn < 100_000; turn++) {
            List<Wanted> wanted = PredictedLand.planCoarse(done::contains, 0.0, 0.0, 4096.0F, PredictedLand.COARSE_LEVEL_DISTANCE, 256.0);
            if (wanted.isEmpty()) {
                assertTrue(anyFinerThanItsParent);
                return;
            }
            Wanted next = wanted.stream().min(Comparator.comparingDouble(Wanted::priority)).orElseThrow();
            boolean children = (next.key() & PredictedLand.CHILDREN) != 0;
            long key = next.key() & ~PredictedLand.CHILDREN;
            int level = TileKey.level(key) - (children ? 1 : 0);
            assertTrue(level >= 1, "no full detail");
            assertTrue(level <= coarsestLeft, "a level is done everywhere before the next is begun");
            assertFalse(next.refining());
            coarsestLeft = level;
            if (children) {
                anyFinerThanItsParent = true;
                for (int quadrant = 0; quadrant < 4; quadrant++) {
                    done.add(TileKey.child(key, quadrant));
                }
            } else {
                done.add(key);
            }
        }
        throw new AssertionError("the coarse land ends");
    }
}
