package com.thenathe.lightwork.render.feature.water;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rain tops' packing, which include/glass/weather.glsl (lightwork_glass_rain_top) decodes. */
class RainTopGridTest {
    @Test
    void packsHeightsAboveTheLevelFloorWithZeroForUnknown() {
        int packed = RainTopGrid.pack(65, -64);
        assertEquals(130, packed);
        assertTrue(RainTopGrid.known(packed));
        assertEquals(65, RainTopGrid.rainTopY(packed, -64));
        assertFalse(RainTopGrid.known(0));
        assertTrue(RainTopGrid.known(RainTopGrid.pack(-64, -64)), "rain all the way to the floor is still known");
    }

    @Test
    void texelsHoldTheValueInRedAndGreen() {
        RainTopGrid grid = new RainTopGrid();
        grid.set(3, 5, RainTopGrid.pack(400, -64));
        int texel = grid.texel(3, 5);
        int red = texel & 0xFF;
        int green = (texel >> 8) & 0xFF;
        assertEquals(465, red + green * 256);
        assertEquals(0, texel >>> 16, "blue and alpha are left at 0");
    }

    @Test
    void aVeryHighTopStaysInTwelveBits() {
        assertEquals(0xFFF, RainTopGrid.pack(100000, -64), "the shaders read the height from 12 bits");
        assertEquals(2031, RainTopGrid.rainTopY(RainTopGrid.pack(2031, -2032), -2032), "the highest a level can be");
    }

    @Test
    void theGroundUnderAFenceIsKeptBesideTheRainsTop() {
        RainTopGrid grid = new RainTopGrid();
        grid.set(3, 5, RainTopGrid.pack(66, -64, 2));
        grid.setRains(3, 5, true);
        assertEquals(66, RainTopGrid.rainTopY(grid.get(3, 5), -64), "glass still asks where rain stops first");
        assertEquals(2, RainTopGrid.thin(grid.get(3, 5)));
        grid.set(3, 5, RainTopGrid.pack(66, -64));
        assertEquals(0, RainTopGrid.thin(grid.get(3, 5)), "the fence was taken away");
        assertEquals(1, grid.texel(3, 5) >> 15);
    }

    @Test
    void wrapsLikeTheColumnMapAndClearsChunks() {
        RainTopGrid grid = new RainTopGrid();
        grid.set(-1, 0, 7);
        assertEquals(7, grid.get(255, 0));
        grid.clearChunk(-1, 0);
        assertEquals(0, grid.get(-1, 0));
    }

    @Test
    void whetherItRainsOnAColumnIsKeptBesideItsHeight() {
        RainTopGrid grid = new RainTopGrid();
        grid.set(3, 5, RainTopGrid.pack(65, -64));
        assertEquals(0, grid.texel(3, 5) >> 15, "dry until the game has said it rains there");
        grid.setRains(3, 5, true);
        assertEquals(1, grid.texel(3, 5) >> 15);
        assertEquals(65, RainTopGrid.rainTopY(grid.get(3, 5), -64));
        grid.set(3, 5, RainTopGrid.pack(70, -64));
        assertEquals(1, grid.texel(3, 5) >> 15, "a block placed there doesn't change the biome");
        assertEquals(70, RainTopGrid.rainTopY(grid.get(3, 5), -64));
        grid.setRains(3, 5, false);
        assertEquals(70, RainTopGrid.rainTopY(grid.texel(3, 5), -64));
        grid.setRains(3, 5, true);
        grid.clearChunk(0, 0);
        assertEquals(0, grid.texel(3, 5));
    }

    @Test
    void onlyNewsAboutTheRainCounts() {
        RainTopGrid grid = new RainTopGrid();
        grid.set(3, 5, RainTopGrid.pack(65, -64));
        assertFalse(grid.setRains(3, 5, false));
        assertTrue(grid.setRains(3, 5, true));
        assertFalse(grid.setRains(3, 5, true));
        assertTrue(grid.setRains(3, 5, false));
    }
}
