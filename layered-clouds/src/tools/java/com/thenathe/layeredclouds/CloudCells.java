package com.thenathe.layeredclouds;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;

/**
 * A rectangle of one level's boxes as the library answered them: which steps of each column hold cloud, and how stormy
 * the column is. It keeps its place in the level's grid, because the mesher joins faces within the grid's own chunks.
 *
 * @param minX  the rectangle's first cell in cloud space, x
 * @param low   each column's steps 0 to 63, x first
 * @param high  each column's steps 64 to 127
 * @param storm how stormy each column is, 0 to 31
 */
record CloudCells(int grid, int minX, int minZ, int width, int depth, long[] low, long[] high, byte[] storm) {
    CloudCells(int grid, int minX, int minZ, int width, int depth) {
        this(grid, minX, minZ, width, depth, new long[width * depth], new long[width * depth], new byte[width * depth]);
    }

    /** A body on its own, before the field joins it with the flat clouds, decks and bodies round it. */
    static CloudCells of(LayeredBodies.Body body) {
        CloudCells cells = new CloudCells(0, body.minX(), body.minZ(), body.width(), body.depth(), body.low().clone(), body.high().clone(),
            new byte[body.low().length]);
        for (int column = 0; column < cells.storm.length; column++) {
            cells.storm[column] = cells.empty(column) ? 0 : (byte) body.storm();
        }
        return cells;
    }

    int cell() {
        return LayeredLevels.grid(grid).cell();
    }

    boolean empty(int column) {
        return (low[column] | high[column]) == 0L;
    }

    /** The column of a cell of cloud space, or -1 outside the rectangle. */
    int columnAt(int cellX, int cellZ) {
        int x = cellX - minX;
        int z = cellZ - minZ;
        return x < 0 || z < 0 || x >= width || z >= depth ? -1 : x + z * width;
    }

    boolean solid(int cellX, int step, int cellZ) {
        int column = columnAt(cellX, cellZ);
        return column >= 0 && step >= 0 && step < StepBits.STEPS && StepBits.has(low[column], high[column], step);
    }

    int columns() {
        int count = 0;
        for (int column = 0; column < low.length; column++) {
            count += empty(column) ? 0 : 1;
        }
        return count;
    }

    long boxes() {
        long count = 0;
        for (int column = 0; column < low.length; column++) {
            count += Long.bitCount(low[column]) + Long.bitCount(high[column]);
        }
        return count;
    }

    double middleX() {
        return (minX + width * 0.5) * cell();
    }

    double middleZ() {
        return (minZ + depth * 0.5) * cell();
    }

    boolean sameAs(CloudCells other) {
        return grid == other.grid && minX == other.minX && minZ == other.minZ && width == other.width && depth == other.depth
            && Arrays.equals(low, other.low) && Arrays.equals(high, other.high) && Arrays.equals(storm, other.storm);
    }

    /**
     * Writes the columns as runs. Each column with cloud is its number of runs, then each run's lowest step and its height;
     * a stretch of up to 256 columns without is a 0 and its length less one. After the columns come the storm levels of
     * those with cloud, as a length less one and a level. {@code cells.js} reads it.
     */
    void write(ByteArrayOutputStream out) {
        int column = 0;
        while (column < low.length) {
            if (empty(column)) {
                int first = column;
                while (column < low.length && empty(column) && column - first < 256) {
                    column++;
                }
                out.write(0);
                out.write(column - first - 1);
                continue;
            }
            ByteArrayOutputStream runs = new ByteArrayOutputStream();
            int count = 0;
            for (int step = 0; step < StepBits.STEPS; step++) {
                if (!StepBits.has(low[column], high[column], step)) {
                    continue;
                }
                int bottom = step;
                while (step < StepBits.STEPS && StepBits.has(low[column], high[column], step)) {
                    step++;
                }
                runs.write(bottom);
                runs.write(step - bottom);
                count++;
            }
            out.write(count);
            out.writeBytes(runs.toByteArray());
            column++;
        }
        int length = 0;
        int level = -1;
        for (column = 0; column < low.length; column++) {
            if (empty(column)) {
                continue;
            }
            if (length > 0 && (storm[column] != level || length == 256)) {
                out.write(length - 1);
                out.write(level);
                length = 0;
            }
            level = storm[column];
            length++;
        }
        if (length > 0) {
            out.write(length - 1);
            out.write(level);
        }
    }

    /** Reads back what {@link #write} wrote, for the check. */
    static CloudCells read(byte[] data, int at, int grid, int minX, int minZ, int width, int depth) {
        CloudCells cells = new CloudCells(grid, minX, minZ, width, depth);
        int column = 0;
        while (column < width * depth) {
            int runs = data[at++] & 0xFF;
            if (runs == 0) {
                column += (data[at++] & 0xFF) + 1;
                continue;
            }
            for (int run = 0; run < runs; run++) {
                int bottom = data[at++] & 0xFF;
                int top = bottom + (data[at++] & 0xFF);
                cells.low[column] |= StepBits.lowRange(bottom, top);
                cells.high[column] |= StepBits.highRange(bottom, top);
            }
            column++;
        }
        int left = 0;
        byte level = 0;
        for (column = 0; column < width * depth; column++) {
            if (cells.empty(column)) {
                continue;
            }
            if (left == 0) {
                left = (data[at++] & 0xFF) + 1;
                level = data[at++];
            }
            cells.storm[column] = level;
            left--;
        }
        return cells;
    }

    /** What the library's own mesher makes of these boxes with open sky all round. */
    Faces faces() {
        LayeredMesher mesher = new LayeredMesher();
        boolean[] joined = new boolean[4];
        int count = 0;
        int sum = Faces.START;
        for (int chunkZ = Math.floorDiv(minZ, ChunkKey.CELLS); chunkZ <= Math.floorDiv(minZ + depth - 1, ChunkKey.CELLS); chunkZ++) {
            for (int chunkX = Math.floorDiv(minX, ChunkKey.CELLS); chunkX <= Math.floorDiv(minX + width - 1, ChunkKey.CELLS); chunkX++) {
                ChunkKey key = new ChunkKey(grid, 0, chunkX, chunkZ);
                int[] faces = mesher.mesh(key, chunk(key), null, joined);
                if (faces.length == 0) {
                    continue;
                }
                sum = Faces.add(Faces.add(sum, chunkX), chunkZ);
                for (int word : faces) {
                    sum = Faces.add(sum, word);
                }
                count += faces.length / LayeredFaces.WORDS;
            }
        }
        return new Faces(count, sum);
    }

    private ChunkVoxels chunk(ChunkKey key) {
        ChunkVoxels voxels = new ChunkVoxels();
        for (int z = -1; z <= ChunkKey.CELLS; z++) {
            for (int x = -1; x <= ChunkKey.CELLS; x++) {
                int column = columnAt(key.firstCellX() + x, key.firstCellZ() + z);
                if (column >= 0) {
                    int index = ChunkVoxels.index(x, z);
                    voxels.low[index] = low[column];
                    voxels.high[index] = high[column];
                    voxels.storm[index] = storm[column];
                }
            }
        }
        return voxels;
    }

    /**
     * How many faces the library's mesher made and a checksum over every word of them (FNV-1a, a word at a time), which
     * the viewer works out again from its own faces.
     */
    record Faces(int count, int sum) {
        private static final int START = 0x811C9DC5;

        private static int add(int sum, int word) {
            return (sum ^ word) * 0x01000193;
        }
    }
}
