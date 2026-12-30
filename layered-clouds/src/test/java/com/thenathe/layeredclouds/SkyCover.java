package com.thenathe.layeredclouds;

import java.util.stream.IntStream;

/**
 * How much of the sky clouds cover, as shares: each level's, and the sky with cloud on any level. Read on squares spread
 * over 90 km of sixteen skies, a point every four blocks.
 */
final class SkyCover {
    /** A square's side: a whole number of every level's chunks. */
    private static final int SQUARE = 768;
    private static final int APART = 4;
    private static final int POINTS = SQUARE / APART;
    private static final int SKIES = 16;
    private static final int SPREAD = 60;

    private final long[] clouded = new long[LayeredLevels.MOST_LEVELS + 1];
    private final int squares;

    private SkyCover(int squares) {
        this.squares = squares;
    }

    static SkyCover of(FairClouds fair, int levels, LayeredWeather weather, int squares) {
        SkyCover cover = new SkyCover(squares);
        IntStream.range(0, squares).parallel().forEach(square -> cover.add(square, fair, levels, weather));
        return cover;
    }

    double level(int grid) {
        return clouded[grid] / ((double) squares * POINTS * POINTS);
    }

    double anyLevel() {
        return level(LayeredLevels.MOST_LEVELS);
    }

    private void add(int square, FairClouds fair, int levels, LayeredWeather weather) {
        LayeredField field = new LayeredField(LayeredField.skySeed(500L + square % SKIES), levels, weather, new LayeredBodies(), 1, fair);
        long hash = LayeredNoise.hash(77L, square);
        int squareX = (int) ((LayeredNoise.unit(hash) - 0.5) * SPREAD);
        int squareZ = (int) ((LayeredNoise.unit(LayeredNoise.hash(hash, 1)) - 0.5) * SPREAD);
        boolean[] any = new boolean[POINTS * POINTS];
        for (int grid = 0; grid < levels; grid++) {
            int cell = LayeredLevels.grid(grid).cell();
            int chunks = SQUARE / (cell * ChunkKey.CELLS);
            ChunkVoxels[] voxels = new ChunkVoxels[chunks * chunks];
            for (int chunk = 0; chunk < voxels.length; chunk++) {
                voxels[chunk] = new ChunkVoxels();
                field.sample(new ChunkKey(grid, 0, squareX * chunks + chunk % chunks, squareZ * chunks + chunk / chunks), voxels[chunk]);
            }
            int count = 0;
            for (int point = 0; point < any.length; point++) {
                int cellX = (point % POINTS * APART + APART / 2) / cell;
                int cellZ = (point / POINTS * APART + APART / 2) / cell;
                if (voxels[cellX / ChunkKey.CELLS + cellZ / ChunkKey.CELLS * chunks].anyIn(cellX % ChunkKey.CELLS, cellZ % ChunkKey.CELLS)) {
                    any[point] = true;
                    count++;
                }
            }
            addTo(grid, count);
        }
        addTo(LayeredLevels.MOST_LEVELS, (int) IntStream.range(0, any.length).filter(point -> any[point]).count());
    }

    private synchronized void addTo(int index, int count) {
        clouded[index] += count;
    }
}
