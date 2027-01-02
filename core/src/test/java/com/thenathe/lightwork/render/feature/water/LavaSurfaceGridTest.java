package com.thenathe.lightwork.render.feature.water;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The lava surfaces' packing, which include/water/common.glsl (lightwork_lava_surface) decodes. */
class LavaSurfaceGridTest {
    private static final int MIN_Y = -64;
    private static final double SOURCE = 8.0 / 9.0;

    private static double surfaceY(int texel) {
        return MIN_Y + (texel & 0xFFFF) / 64.0;
    }

    @Test
    void aSurfaceKeepsItsHeightAndShore() {
        LavaSurfaceGrid grid = new LavaSurfaceGrid();
        grid.add(3, 5, -55 + SOURCE, MIN_Y, FluidColumnGrid.WEST | FluidColumnGrid.SOUTH_EAST);
        int texel = grid.texel(3, 5, 0);
        assertEquals(-55 + SOURCE, surfaceY(texel), 1.0 / 64.0);
        assertEquals(FluidColumnGrid.WEST | FluidColumnGrid.SOUTH_EAST, texel >> 16);
        assertEquals(0, grid.texel(3, 5, 1), "a 0 ends the column");
    }

    @Test
    void lavaOnTheLevelsFloorIsStillASurface() {
        LavaSurfaceGrid grid = new LavaSurfaceGrid();
        grid.add(0, 0, MIN_Y, MIN_Y, 0);
        assertTrue(grid.texel(0, 0, 0) != 0);
    }

    @Test
    void aColumnHoldsACaveLakeUnderAPoolUnderAnOpenLake() {
        LavaSurfaceGrid grid = new LavaSurfaceGrid();
        grid.add(-1, -1, -55 + SOURCE, MIN_Y, 0);
        grid.add(-1, -1, 12 + SOURCE, MIN_Y, FluidColumnGrid.EAST);
        grid.add(-1, -1, 70 + SOURCE, MIN_Y, 0);
        assertEquals(-55 + SOURCE, surfaceY(grid.texel(-1, -1, 0)), 1.0 / 64.0);
        assertEquals(12 + SOURCE, surfaceY(grid.texel(255, 255, 1)), 1.0 / 64.0, "the square wraps");
        assertEquals(70 + SOURCE, surfaceY(grid.texel(-1, -1, 2)), 1.0 / 64.0);
    }

    @Test
    void aColumnWithTooManyKeepsTheLowestAndTheHighest() {
        LavaSurfaceGrid grid = new LavaSurfaceGrid();
        for (int y = 0; y < 7; y++) {
            grid.add(0, 0, y * 10, MIN_Y, 0);
        }
        assertEquals(0.0, surfaceY(grid.texel(0, 0, 0)));
        assertEquals(10.0, surfaceY(grid.texel(0, 0, 1)));
        assertEquals(20.0, surfaceY(grid.texel(0, 0, 2)));
        assertEquals(60.0, surfaceY(grid.texel(0, 0, 3)));
    }

    @Test
    void theShoreIsReadAtTheLavasOwnLevel() {
        // Rock to the west at the lava's level, and a roof to the east one block up, which is no shore.
        LavaSurfaceGrid.Shores shores = (x, y, z) -> x == -1 && y == 10 || x == 1 && y == 11;
        assertEquals(FluidColumnGrid.WEST | FluidColumnGrid.NORTH_WEST | FluidColumnGrid.SOUTH_WEST,
            LavaSurfaceGrid.shoreMask(0, 10, 0, shores));
    }

    @Test
    void lavaIsNarrowWithoutASquareOfFour() {
        int side = FluidColumnGrid.WEST | FluidColumnGrid.NORTH_WEST | FluidColumnGrid.SOUTH_WEST;
        int otherSide = FluidColumnGrid.EAST | FluidColumnGrid.NORTH_EAST | FluidColumnGrid.SOUTH_EAST;
        assertTrue(LavaSurfaceGrid.isNarrow(0xFF), "a single block");
        assertTrue(LavaSurfaceGrid.isNarrow(side | otherSide), "a channel");
        assertFalse(LavaSurfaceGrid.isNarrow(side), "a lake's edge");
        assertFalse(LavaSurfaceGrid.isNarrow(0xFF & ~(FluidColumnGrid.EAST | FluidColumnGrid.SOUTH | FluidColumnGrid.SOUTH_EAST)),
            "a pool of four, from its north west corner");
        assertFalse(LavaSurfaceGrid.isNarrow(0), "open lava");
    }

    @Test
    void clearingAChunkLeavesItsNeighbours() {
        LavaSurfaceGrid grid = new LavaSurfaceGrid();
        grid.add(15, 0, 10, MIN_Y, 0);
        grid.add(16, 0, 10, MIN_Y, 0);
        grid.clearChunk(0, 0);
        assertEquals(0, grid.texel(15, 0, 0));
        assertTrue(grid.texel(16, 0, 0) != 0);
    }

    @Test
    void aChunksTexelsLieWhereTheWholeGridHasThem() {
        LavaSurfaceGrid grid = new LavaSurfaceGrid();
        grid.add(18, 35, 10, MIN_Y, 0);
        grid.add(18, 35, 20, MIN_Y, FluidColumnGrid.NORTH);
        ByteBuffer all = ByteBuffer.allocate(LavaSurfaceGrid.SIZE * LavaSurfaceGrid.ROWS * 4).order(ByteOrder.LITTLE_ENDIAN);
        ByteBuffer chunk = ByteBuffer.allocate(16 * 16 * LavaSurfaceGrid.LAYERS * 4).order(ByteOrder.LITTLE_ENDIAN);
        grid.putAll(all);
        grid.putChunk(1, 2, chunk);
        assertEquals(0, chunk.remaining());
        for (int row = 0; row < 16 * LavaSurfaceGrid.LAYERS; row++) {
            for (int x = 0; x < 16; x++) {
                int inAll = 16 + x + (2 * 16 * LavaSurfaceGrid.LAYERS + row) * LavaSurfaceGrid.SIZE;
                assertEquals(all.getInt(inAll * 4), chunk.getInt((x + row * 16) * 4));
            }
        }
        assertEquals(grid.texel(18, 35, 1), chunk.getInt((2 + (3 * LavaSurfaceGrid.LAYERS + 1) * 16) * 4));
    }

    @Test
    void theShaderReadsTheSameRegion() throws IOException {
        String shader;
        try (InputStream source = getClass().getResourceAsStream("/assets/lightwork/shaders/include/water/common.glsl")) {
            shader = new String(source.readAllBytes(), StandardCharsets.UTF_8);
        }
        assertTrue(shader.contains("const int LIGHTWORK_LAVA_SURFACES_Y = " + FluidDataTexture.LAVA_SURFACES_Y + ";"));
        assertTrue(shader.contains("const int LIGHTWORK_LAVA_LAYERS = " + LavaSurfaceGrid.LAYERS + ";"));
    }
}
