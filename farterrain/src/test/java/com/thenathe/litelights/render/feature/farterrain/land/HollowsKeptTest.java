package com.thenathe.litelights.render.feature.farterrain.land;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HollowsKeptTest {
    private final TestLooks looks = new TestLooks();

    @Test
    void onlyForTheRevisionTheyAreOf() {
        HollowsKept kept = new HollowsKept();
        EdgeHollows hollows = new FarMesher().edgeHollows(withHollow(TestLooks.flatLand(128, 70)), looks, true);
        kept.keep(5L, 7L, hollows);
        assertSame(hollows, kept.get(5L, 7L));
        assertNull(kept.get(5L, 8L), "its tile was written again, or some of it was seen");
        assertNull(kept.get(6L, 7L));
        kept.keep(5L, 8L, EdgeHollows.NONE);
        assertSame(EdgeHollows.NONE, kept.get(5L, 8L));
        assertNull(kept.get(5L, 7L));
    }

    @Test
    void theOldestHalfGivesWay() {
        HollowsKept kept = new HollowsKept();
        for (long key = 0; key < 3L * HollowsKept.HALF; key++) {
            kept.keep(key, 1L, EdgeHollows.NONE);
        }
        assertNull(kept.get(0L, 1L));
        for (long key = HollowsKept.HALF; key < 3L * HollowsKept.HALF; key++) {
            assertSame(EdgeHollows.NONE, kept.get(key, 1L));
        }
    }

    /** A predicted tile's voxels go to the next tile, which the same worker then looks at. */
    @Test
    void aTileInTheVoxelsOfTheLastIsLookedAtAfresh() {
        TilePool.clear();
        FarMesher mesher = new FarMesher();
        TileVoxels first = withHollow(pooledLand());
        assertTrue(mesher.edgeHollows(first, looks, true).any());
        TilePool.giveBack(first);
        TileVoxels second = pooledLand();
        assertSame(first.states, second.states, "the same memory");
        EdgeHollows found = mesher.edgeHollows(second, looks, true);
        assertFalse(found.any());
        assertEquals(new FarMesher().edgeHollows(second, looks, true), found);
        TilePool.clear();
    }

    private static TileVoxels pooledLand() {
        TileVoxels land = TestLooks.flatLand(128, 70);
        TileVoxels tile = TilePool.blank(0, land.minY, land.height);
        System.arraycopy(land.states, 0, tile.states, 0, land.states.length);
        System.arraycopy(land.light, 0, tile.light, 0, land.light.length);
        System.arraycopy(land.known, 0, tile.known, 0, land.known.length);
        return tile;
    }

    private static TileVoxels withHollow(TileVoxels tile) {
        int index = TileVoxels.index(0, 65, 10);
        tile.states[index] = TestLooks.AIR;
        tile.light[index] = (byte) (9 << 4);
        return tile;
    }
}
