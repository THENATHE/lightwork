package com.thenathe.litelights.render.feature.farterrain.land;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class TileMetaTest {
    private static TileMeta seen(boolean northWest, boolean northEast, boolean southWest, boolean southEast) {
        int[][] tops = new int[4][TileVoxels.SIZE];
        for (int[] edge : tops) {
            Arrays.fill(edge, TileVoxels.UNKNOWN_TOP);
        }
        Arrays.fill(tops[EdgeTops.NORTH], 0, 16, northWest ? 40 : TileVoxels.UNKNOWN_TOP);
        Arrays.fill(tops[EdgeTops.NORTH], 16, 32, northEast ? 40 : TileVoxels.UNKNOWN_TOP);
        Arrays.fill(tops[EdgeTops.SOUTH], 0, 16, southWest ? 40 : TileVoxels.UNKNOWN_TOP);
        Arrays.fill(tops[EdgeTops.SOUTH], 16, 32, southEast ? 40 : TileVoxels.UNKNOWN_TOP);
        return new TileMeta(0, 40, new EdgeTops(tops), 1);
    }

    private static MeshEntry meshed(int level, TileMeta meta) {
        return new MeshEntry(TileKey.of(level, 0, 0), 1, 0, 1, new int[FarMesh.BUCKETS], new int[FarMesh.BUCKETS], 0, 40, -64, meta.chunksKnown(), null, null);
    }

    @Test
    void knowsWhichOfItsChunksWereSeen() {
        assertEquals(0b0000, seen(false, false, false, false).chunksKnown());
        assertEquals(0b0001, seen(true, false, false, false).chunksKnown());
        assertEquals(0b0110, seen(false, true, true, false).chunksKnown());
        assertEquals(0b1111, seen(true, true, true, true).chunksKnown());
    }

    @Test
    void aMeshLacksOnlyChunksSeenSinceItWasMade() {
        MeshEntry half = meshed(0, seen(true, true, false, false));
        assertFalse(half.lacksChunks(seen(true, true, false, false)));
        assertTrue(half.lacksChunks(seen(true, true, true, false)));
        assertFalse(meshed(1, seen(true, false, false, false)).lacksChunks(seen(true, true, true, true)), "coarser tiles aren't made of four chunks");
    }
}
