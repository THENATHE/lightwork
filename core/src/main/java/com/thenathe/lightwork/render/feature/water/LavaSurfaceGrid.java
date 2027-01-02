package com.thenathe.lightwork.render.feature.water;

import java.nio.ByteBuffer;

/**
 * Every lava surface that may grow a crust, up to {@link #LAYERS} in each block column of the
 * {@link FluidColumnGrid}'s window, which itself knows only a column's topmost fluid: a cave's lake
 * has the whole hill above it. The square wraps around in the same way.
 *
 * <p>A surface is the texel the shaders read (shaders/include/water/common.glsl,
 * {@code lightwork_lava_surface}): its height in red and green, in the column map's steps, and in blue
 * which of its eight neighbours end the lava, in the bits of {@link FluidColumnGrid#WEST} and on.
 * A column's surfaces lie one under another in the texture, lowest first, and the first 0 ends them.
 *
 * <p>No Minecraft types here: blocks are read through {@link Shores}, so it is unit-tested.
 */
final class LavaSurfaceGrid {
    static final int SIZE = FluidColumnGrid.SIZE;
    /** The most surfaces a column keeps. LIGHTWORK_LAVA_LAYERS in common.glsl is the same number. */
    static final int LAYERS = 4;
    /** Rows of texels the grid takes in the texture. */
    static final int ROWS = SIZE * LAYERS;
    private static final int WRAP = SIZE - 1;
    private static final int SHORE_SHIFT = 16;
    // The three neighbours that make a square of four with a block, on each of its corners.
    private static final int NORTH_WEST_SQUARE = FluidColumnGrid.NORTH | FluidColumnGrid.WEST | FluidColumnGrid.NORTH_WEST;
    private static final int NORTH_EAST_SQUARE = FluidColumnGrid.NORTH | FluidColumnGrid.EAST | FluidColumnGrid.NORTH_EAST;
    private static final int SOUTH_WEST_SQUARE = FluidColumnGrid.SOUTH | FluidColumnGrid.WEST | FluidColumnGrid.SOUTH_WEST;
    private static final int SOUTH_EAST_SQUARE = FluidColumnGrid.SOUTH | FluidColumnGrid.EAST | FluidColumnGrid.SOUTH_EAST;

    interface Shores {
        /** Whether block (x, y, z) ends lava whose surface lies in the block beside it. */
        boolean endsLava(int x, int y, int z);
    }

    private final int[] texels = new int[SIZE * ROWS];

    /** Which of the eight blocks around (x, y, z) end the lava there. */
    static int shoreMask(int x, int y, int z, Shores shores) {
        int mask = 0;
        for (int[] neighbour : FluidColumnGrid.NEIGHBOURS) {
            if (shores.endsLava(x + neighbour[0], y, z + neighbour[1])) {
                mask |= neighbour[2];
            }
        }
        return mask;
    }

    /**
     * Whether lava with these shores is only a block wide: no two by two blocks of it are free of them.
     * Every point of such lava lies within half a block of an edge, so a crust would cover all of it.
     */
    static boolean isNarrow(int shoreMask) {
        return (shoreMask & NORTH_WEST_SQUARE) != 0 && (shoreMask & NORTH_EAST_SQUARE) != 0
            && (shoreMask & SOUTH_WEST_SQUARE) != 0 && (shoreMask & SOUTH_EAST_SQUARE) != 0;
    }

    /**
     * Adds a surface to a column, whose surfaces come from the lowest up. In a column with more than
     * it can keep the highest takes the last place: seas and lakes lie low, and the highest is the
     * one under the open sky, if any is.
     */
    void add(int x, int z, double surfaceY, int minY, int shoreMask) {
        int steps = (int) Math.round((surfaceY - minY) * FluidColumnGrid.HEIGHT_STEPS_PER_BLOCK);
        int height = Math.clamp(steps, 1, FluidColumnGrid.TEXEL_HEIGHT_BITS);
        int layer = 0;
        while (layer < LAYERS - 1 && texel(x, z, layer) != 0) {
            layer++;
        }
        texels[index(x, z, layer)] = height | shoreMask << SHORE_SHIFT;
    }

    int texel(int x, int z, int layer) {
        return texels[index(x, z, layer)];
    }

    void clearChunk(int chunkX, int chunkZ) {
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                for (int layer = 0; layer < LAYERS; layer++) {
                    texels[index(chunkX * 16 + x, chunkZ * 16 + z, layer)] = 0;
                }
            }
        }
    }

    /** Puts a chunk's texels, 16 wide and 16 times {@link #LAYERS} high, in the texture's order. */
    void putChunk(int chunkX, int chunkZ, ByteBuffer target) {
        for (int z = 0; z < 16; z++) {
            for (int layer = 0; layer < LAYERS; layer++) {
                for (int x = 0; x < 16; x++) {
                    target.putInt(texel(chunkX * 16 + x, chunkZ * 16 + z, layer));
                }
            }
        }
    }

    /** Puts every texel, {@link #SIZE} wide and {@link #ROWS} high, in the texture's order. */
    void putAll(ByteBuffer target) {
        target.asIntBuffer().put(texels);
    }

    private static int index(int x, int z, int layer) {
        return (x & WRAP) + ((z & WRAP) * LAYERS + layer) * SIZE;
    }
}
