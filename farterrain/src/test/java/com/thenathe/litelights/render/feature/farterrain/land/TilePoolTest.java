package com.thenathe.litelights.render.feature.farterrain.land;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Arrays;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TilePoolTest {
    private static final int BLOCK_ROWS = 384;

    @BeforeEach
    void startEmpty() {
        TilePool.clear();
    }

    private static TileVoxels written(int state) {
        TileVoxels tile = TilePool.blank(0, -64, BLOCK_ROWS);
        Arrays.fill(tile.states, state);
        Arrays.fill(tile.light, (byte) 7);
        tile.setKnown(3, 4);
        return tile;
    }

    @Test
    void aBlankTileHasNothingOfTheOneBefore() {
        TileVoxels before = written(5);
        TilePool.giveBack(before);
        TileVoxels after = TilePool.blank(0, -64, BLOCK_ROWS);
        assertSame(before.states, after.states);
        assertTrue(after.sameAs(new TileVoxels(0, -64, BLOCK_ROWS)));
        assertFalse(after.anyKnown());
    }

    @Test
    void aTileReadIntoAnotherOnesVoxelsIsAsItWasStored() throws IOException {
        TileVoxels stored = new TileVoxels(0, -64, BLOCK_ROWS);
        for (int i = 0; i < stored.states.length; i += 97) {
            stored.states[i] = i % 11;
            stored.light[i] = (byte) (i % 240);
        }
        stored.setKnown(1, 1);
        stored.biomes[9] = 4;
        byte[] data = TileCodec.encode(stored);
        TilePool.giveBack(written(5));
        assertTrue(TileCodec.decode(data).sameAs(stored));
    }

    @Test
    void onlyATileOfTheSameHeightIsUsedAgain() {
        TileVoxels before = written(5);
        TilePool.giveBack(before);
        assertNotSame(before.states, TilePool.unfilled(0, -64, BLOCK_ROWS + 16).states);
        assertSame(before.states, TilePool.unfilled(0, 0, BLOCK_ROWS).states);
        assertNotSame(before.states, TilePool.unfilled(0, 0, BLOCK_ROWS).states);
    }

    @Test
    void smallTilesAndThoseOverTheMostAreLeftToJava() {
        TileVoxels small = new TileVoxels(4, -64, BLOCK_ROWS >> 4);
        TilePool.giveBack(small);
        assertNotSame(small.states, TilePool.unfilled(4, -64, BLOCK_ROWS >> 4).states);
        TilePool.giveBack(null);

        for (int i = 0; i < TilePool.MOST_KEPT + 3; i++) {
            TilePool.giveBack(new TileVoxels(1, -64, BLOCK_ROWS / 2));
        }
        assertEquals(TilePool.MOST_KEPT, TilePool.kept());
    }

    @Test
    void oneSizeLeavesRoomForTheOther() {
        for (int i = 0; i < TilePool.MOST_KEPT; i++) {
            TilePool.giveBack(new TileVoxels(1, -64, BLOCK_ROWS / 2));
        }
        TileVoxels before = written(5);
        TilePool.giveBack(before);
        assertSame(before.states, TilePool.unfilled(0, -64, BLOCK_ROWS).states);
    }
}
