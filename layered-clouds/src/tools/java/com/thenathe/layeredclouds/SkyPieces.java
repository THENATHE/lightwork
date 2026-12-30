package com.thenathe.layeredclouds;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

/** A square of one level's sky, sampled from the field and cut into its separate clouds: the boxes joined through their faces. */
final class SkyPieces {
    /** One cloud of the square, and whether the square's border cuts it. */
    record Piece(CloudCells cells, boolean cut) {
    }

    private final CloudCells sky;
    /** Every column's runs of cloud, bottom up: where each column's begin, and each run's lowest step and the step over it. */
    private final int[] firstRun;
    private final int[] bottoms;
    private final int[] tops;
    /** Each run's cloud, first as a union-find's parents, then as an index into {@link #pieces}. */
    private final int[] cloud;
    private final List<Piece> pieces = new ArrayList<>();

    SkyPieces(CloudCells sky) {
        this.sky = sky;
        int columns = sky.low().length;
        firstRun = new int[columns + 1];
        for (int column = 0; column < columns; column++) {
            firstRun[column + 1] = firstRun[column] + runs(sky.low()[column], sky.high()[column]);
        }
        bottoms = new int[firstRun[columns]];
        tops = new int[firstRun[columns]];
        cloud = new int[firstRun[columns]];
        for (int column = 0; column < columns; column++) {
            int run = firstRun[column];
            for (int step = 0; step < StepBits.STEPS && run < firstRun[column + 1]; step++) {
                if (StepBits.has(sky.low()[column], sky.high()[column], step)) {
                    bottoms[run] = step;
                    while (step < StepBits.STEPS && StepBits.has(sky.low()[column], sky.high()[column], step)) {
                        step++;
                    }
                    tops[run++] = step;
                }
            }
        }
        join();
        cutOut();
    }

    /** The field's boxes over a square of a level's cells, asked for a chunk at a time as a build does. */
    static CloudCells sample(LayeredField field, int grid, int firstCell, int cells) {
        CloudCells sky = new CloudCells(grid, firstCell, firstCell, cells, cells);
        int firstChunk = Math.floorDiv(firstCell, ChunkKey.CELLS);
        int chunks = Math.floorDiv(firstCell + cells - 1, ChunkKey.CELLS) - firstChunk + 1;
        IntStream.range(0, chunks * chunks).parallel().forEach(chunk -> {
            ChunkKey key = new ChunkKey(grid, 0, firstChunk + chunk % chunks, firstChunk + chunk / chunks);
            ChunkVoxels voxels = new ChunkVoxels();
            field.sample(key, voxels);
            for (int z = 0; z < ChunkKey.CELLS; z++) {
                for (int x = 0; x < ChunkKey.CELLS; x++) {
                    int column = sky.columnAt(key.firstCellX() + x, key.firstCellZ() + z);
                    if (column >= 0) {
                        int index = ChunkVoxels.index(x, z);
                        sky.low()[column] = voxels.low[index];
                        sky.high()[column] = voxels.high[index];
                        sky.storm()[column] = voxels.storm[index];
                    }
                }
            }
        });
        return sky;
    }

    List<Piece> pieces() {
        return pieces;
    }

    /** Which piece holds all of a body's boxes, or -1 where the body reaches out of the square. */
    int pieceOf(LayeredBodies.Body body) {
        int found = -1;
        for (int z = 0; z < body.depth(); z++) {
            for (int x = 0; x < body.width(); x++) {
                long low = body.low()[x + z * body.width()];
                long high = body.high()[x + z * body.width()];
                if ((low | high) == 0L) {
                    continue;
                }
                int column = sky.columnAt(body.minX() + x, body.minZ() + z);
                if (column < 0) {
                    return -1;
                }
                if ((low & ~sky.low()[column] | high & ~sky.high()[column]) != 0L) {
                    throw new IllegalStateException("The field has no cloud where the library's body at cell " + body.minX() + ", "
                        + body.minZ() + " does: the exporter asks for bodies otherwise than LayeredField.collect");
                }
                int step = low != 0L ? Long.numberOfTrailingZeros(low) : 64 + Long.numberOfTrailingZeros(high);
                int run = firstRun[column];
                while (tops[run] <= step) {
                    run++;
                }
                found = cloud[run];
            }
        }
        return found;
    }

    private static int runs(long low, long high) {
        long lowStarts = low & ~(low << 1);
        long highStarts = high & ~(high << 1 | low >>> 63);
        return Long.bitCount(lowStarts) + Long.bitCount(highStarts);
    }

    private void join() {
        for (int run = 0; run < cloud.length; run++) {
            cloud[run] = run;
        }
        for (int column = 0; column < sky.low().length; column++) {
            if (column % sky.width() > 0) {
                joinColumns(column, column - 1);
            }
            if (column >= sky.width()) {
                joinColumns(column, column - sky.width());
            }
        }
    }

    private void joinColumns(int column, int beside) {
        for (int run = firstRun[column]; run < firstRun[column + 1]; run++) {
            for (int other = firstRun[beside]; other < firstRun[beside + 1]; other++) {
                if (bottoms[run] < tops[other] && bottoms[other] < tops[run]) {
                    cloud[root(run)] = root(other);
                }
            }
        }
    }

    private int root(int run) {
        while (cloud[run] != run) {
            cloud[run] = cloud[cloud[run]];
            run = cloud[run];
        }
        return run;
    }

    private void cutOut() {
        int runs = cloud.length;
        int[] roots = new int[runs];
        int[] fromX = new int[runs];
        int[] fromZ = new int[runs];
        int[] toX = new int[runs];
        int[] toZ = new int[runs];
        Arrays.fill(fromX, Integer.MAX_VALUE);
        Arrays.fill(fromZ, Integer.MAX_VALUE);
        Arrays.fill(toX, -1);
        Arrays.fill(toZ, -1);
        for (int column = 0; column < sky.low().length; column++) {
            int x = column % sky.width();
            int z = column / sky.width();
            for (int run = firstRun[column]; run < firstRun[column + 1]; run++) {
                int root = root(run);
                roots[run] = root;
                fromX[root] = Math.min(fromX[root], x);
                fromZ[root] = Math.min(fromZ[root], z);
                toX[root] = Math.max(toX[root], x);
                toZ[root] = Math.max(toZ[root], z);
            }
        }
        int[] numbers = new int[runs];
        for (int root = 0; root < runs; root++) {
            if (roots[root] != root) {
                continue;
            }
            numbers[root] = pieces.size();
            boolean cut = fromX[root] == 0 || fromZ[root] == 0 || toX[root] == sky.width() - 1 || toZ[root] == sky.depth() - 1;
            pieces.add(new Piece(new CloudCells(sky.grid(), sky.minX() + fromX[root], sky.minZ() + fromZ[root],
                toX[root] - fromX[root] + 1, toZ[root] - fromZ[root] + 1), cut));
        }
        for (int column = 0; column < sky.low().length; column++) {
            for (int run = firstRun[column]; run < firstRun[column + 1]; run++) {
                cloud[run] = numbers[roots[run]];
                CloudCells cells = pieces.get(cloud[run]).cells();
                int into = cells.columnAt(sky.minX() + column % sky.width(), sky.minZ() + column / sky.width());
                cells.low()[into] |= StepBits.lowRange(bottoms[run], tops[run]);
                cells.high()[into] |= StepBits.highRange(bottoms[run], tops[run]);
                cells.storm()[into] = sky.storm()[column];
            }
        }
    }
}
