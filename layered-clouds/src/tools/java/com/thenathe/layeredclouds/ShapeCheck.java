package com.thenathe.layeredclouds;

import java.util.List;
import java.util.concurrent.ForkJoinPool;

/**
 * Compares exported cells with the ones the mod is given: {@link LayeredBuilder#build}, the one call it makes, with its
 * default settings and the camera at the cloud, read back through the build's public chunks.
 */
final class ShapeCheck {
    private static final double REACH = 2_048.0;
    private static final double ON_THE_GROUND = -ShapeSky.GROUND_BELOW;

    private final LayeredBuilder builder = new LayeredBuilder(ForkJoinPool.commonPool());
    private int clouds;
    private int skies;
    private long boxes;
    private long number;

    /** One cloud cut from the sky: every box of it in the build, and nothing of the build touching it that is not in it. */
    void cloud(FairClouds fair, ShapeSamples.Sample sample, CloudCells cells) {
        LayeredBuild build = build(fair, sample.skyNumber(), weatherOf(sample), cells.middleX(), cells.middleZ(), ON_THE_GROUND,
            LayeredChunks.DEFAULT_DETAIL);
        // A storm's body stands alone here and merged with the deck in the sky, so there only its own boxes can be compared.
        boolean whole = sample.body() == null || !sample.body().storm() && sample.weather() == ShapeWeather.CLEAR;
        boolean square = sample.kind() == ShapeKind.RAIN_DECK;
        for (int cellZ = cells.minZ(); cellZ < cells.minZ() + cells.depth(); cellZ++) {
            for (int cellX = cells.minX(); cellX < cells.minX() + cells.width(); cellX++) {
                for (int step = 0; step < StepBits.STEPS; step++) {
                    boolean built = solid(build, cells.grid(), cellX, step, cellZ);
                    if (square) {
                        require(built == cells.solid(cellX, step, cellZ), sample, cellX, step, cellZ);
                    }
                    if (!cells.solid(cellX, step, cellZ)) {
                        continue;
                    }
                    boxes++;
                    require(built, sample, cellX, step, cellZ);
                    if (whole && !square) {
                        requireEdge(build, sample, cells, cellX - 1, step, cellZ);
                        requireEdge(build, sample, cells, cellX + 1, step, cellZ);
                        requireEdge(build, sample, cells, cellX, step, cellZ - 1);
                        requireEdge(build, sample, cells, cellX, step, cellZ + 1);
                        requireEdge(build, sample, cells, cellX, step - 1, cellZ);
                        requireEdge(build, sample, cells, cellX, step + 1, cellZ);
                    }
                }
                int column = cells.columnAt(cellX, cellZ);
                if (whole && !cells.empty(column)) {
                    require(storm(build, cells.grid(), cellX, cellZ) == cells.storm()[column], sample, cellX, -1, cellZ);
                }
            }
        }
        clouds++;
    }

    /** A whole square of sky: the same boxes and storm levels in every column of every level. */
    void sky(FairClouds fair, ShapeSky sky, List<CloudCells> levels, boolean fromGround) {
        // Full detail out to the square's corners, so every column can be compared.
        LayeredBuild build = build(fair, sky.skyNumber(), sky.weather().over(sky.skyNumber()), 0.0, 0.0, fromGround ? ON_THE_GROUND : Double.NaN,
            LayeredChunks.MOST_DETAIL);
        for (CloudCells cells : levels) {
            for (int column = 0; column < cells.low().length; column++) {
                int cellX = cells.minX() + column % cells.width();
                int cellZ = cells.minZ() + column / cells.width();
                ChunkVoxels chunk = chunk(build, cells.grid(), cellX, cellZ);
                int x = Math.floorMod(cellX, ChunkKey.CELLS);
                int z = Math.floorMod(cellZ, ChunkKey.CELLS);
                for (int step = 0; step < StepBits.STEPS; step++) {
                    require(chunk.solid(x, step, z) == cells.solid(cellX, step, cellZ), sky.weather(), cellX, step, cellZ);
                }
                require(chunk.storm(x, z) == cells.storm()[column], sky.weather(), cellX, -1, cellZ);
            }
            boxes += cells.boxes();
        }
        skies++;
    }

    String result() {
        return String.format("%d clouds and %d whole skies compared with the build the mod is given, %,d boxes: identical.", clouds, skies, boxes);
    }

    private static LayeredWeather weatherOf(ShapeSamples.Sample sample) {
        LayeredWeather weather = sample.weather().over(sample.skyNumber());
        return sample.kind() == ShapeKind.RAIN_DECK ? LayeredWeather.of(weather.overcast(), 0.35f, List.of()) : weather;
    }

    private LayeredBuild build(FairClouds fair, int skyNumber, LayeredWeather weather, double cameraX, double cameraZ, double cameraHeight,
                               int detail) {
        return builder.build(new LayeredBuilder.Request(LayeredField.skySeed(skyNumber), LayeredLevels.MOST_LEVELS, weather, cameraX, cameraZ,
            REACH, number++, true, false, fair, detail, cameraHeight));
    }

    private static void requireEdge(LayeredBuild build, ShapeSamples.Sample sample, CloudCells cells, int cellX, int step, int cellZ) {
        if (step >= 0 && step < StepBits.STEPS && !cells.solid(cellX, step, cellZ)) {
            require(!solid(build, cells.grid(), cellX, step, cellZ), sample, cellX, step, cellZ);
        }
    }

    /** @param where the sample, or what names the sky */
    private static void require(boolean same, Object where, int cellX, int step, int cellZ) {
        if (!same) {
            throw new IllegalStateException("The export differs from the mod's build at cell " + cellX + ", " + cellZ + ", step " + step + " of "
                + (where instanceof ShapeSamples.Sample sample ? sample.kind() + " " + sample.place() + " in sky " + sample.skyNumber()
                    : "a whole sky (" + where + ")"));
        }
    }

    private static boolean solid(LayeredBuild build, int grid, int cellX, int step, int cellZ) {
        return chunk(build, grid, cellX, cellZ).solid(Math.floorMod(cellX, ChunkKey.CELLS), step, Math.floorMod(cellZ, ChunkKey.CELLS));
    }

    private static int storm(LayeredBuild build, int grid, int cellX, int cellZ) {
        return chunk(build, grid, cellX, cellZ).storm(Math.floorMod(cellX, ChunkKey.CELLS), Math.floorMod(cellZ, ChunkKey.CELLS));
    }

    private static ChunkVoxels chunk(LayeredBuild build, int grid, int cellX, int cellZ) {
        ChunkKey key = new ChunkKey(grid, 0, Math.floorDiv(cellX, ChunkKey.CELLS), Math.floorDiv(cellZ, ChunkKey.CELLS));
        ChunkVoxels voxels = (grid == 0 ? build.nearLow() : build.nearUpper()).get(key);
        if (voxels == null) {
            throw new IllegalStateException("The build has no full-size chunk at " + key);
        }
        return voxels;
    }
}
