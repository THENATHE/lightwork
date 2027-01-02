package com.thenathe.lightwork.render.gridrays;

/**
 * A small world of plain blocks as the grid keeps it, and a ray stepped through it the way {@code lightwork_grid_trace} in
 * grid_rays.glsl does it, line for line where blocks are solid or air. For the tests of what the shader relies on:
 * that a jump never passes a block.
 */
final class GridWalk {
    static final int SECTIONS = 3;
    static final int SIZE = SECTIONS * 16;

    private final boolean[] blocks = new boolean[SIZE * SIZE * SIZE];
    private final int[][] records = new int[SECTIONS * SECTIONS * SECTIONS][];
    private final int[] sides = new int[SECTIONS * SECTIONS * SECTIONS];
    private final int[] flags = new int[SECTIONS * SECTIONS * SECTIONS];
    /** How many steps the last walk took. */
    int steps;

    void set(int x, int y, int z) {
        blocks[x + z * SIZE + y * SIZE * SIZE] = true;
    }

    boolean isSolid(int x, int y, int z) {
        return x >= 0 && y >= 0 && z >= 0 && x < SIZE && y < SIZE && z < SIZE && blocks[x + z * SIZE + y * SIZE * SIZE];
    }

    private static int sectionIndex(int x, int y, int z) {
        return x + z * SECTIONS + y * SECTIONS * SECTIONS;
    }

    /** Encodes every section and works out the flags of the table as BlockGrid does. */
    void encode() {
        SectionEncoder encoder = new SectionEncoder();
        int[][] tops = new int[SECTIONS][SECTIONS];
        for (int y = 0; y < SECTIONS; y++) {
            for (int z = 0; z < SECTIONS; z++) {
                for (int x = 0; x < SECTIONS; x++) {
                    encoder.start();
                    for (int block = 0; block < GridFormat.BLOCKS; block++) {
                        if (isSolid(x * 16 + (block & 15), y * 16 + (block >> 8), z * 16 + (block >> 4 & 15))) {
                            encoder.putSolid(block & 15, block >> 8, block >> 4 & 15);
                        }
                    }
                    records[sectionIndex(x, y, z)] = encoder.finish();
                    sides[sectionIndex(x, y, z)] = encoder.sides();
                    if (records[sectionIndex(x, y, z)] != SectionEncoder.ALL_EMPTY) {
                        tops[x][z] = y + 1;
                    }
                }
            }
        }
        for (int y = 0; y < SECTIONS; y++) {
            for (int z = 0; z < SECTIONS; z++) {
                for (int x = 0; x < SECTIONS; x++) {
                    int open = Math.max(tops[x][z], Math.max(Math.max(topAt(tops, x - 1, z), topAt(tops, x + 1, z)), Math.max(topAt(tops, x, z - 1), topAt(tops, x, z + 1))));
                    int found = y >= open ? GridFormat.OPEN_ABOVE : 0;
                    for (int side = 0; side < GridFormat.SIDES; side++) {
                        int[] beside = {x, y, z};
                        beside[side >> 1] += (side & 1) * 2 - 1;
                        boolean isThere = beside[side >> 1] >= 0 && beside[side >> 1] < SECTIONS;
                        if (isThere && (sides[sectionIndex(beside[0], beside[1], beside[2])] >> (side ^ 1) & 1) != 0) {
                            found |= 1 << side;
                        }
                    }
                    flags[sectionIndex(x, y, z)] = found;
                }
            }
        }
    }

    private static int topAt(int[][] tops, int x, int z) {
        return x < 0 || z < 0 || x >= SECTIONS || z >= SECTIONS ? 0 : tops[x][z];
    }

    private int block(int[] record, int x, int y, int z) {
        int block = GridFormat.blockIndex(x & 15, y & 15, z & 15);
        return record[GridFormat.BLOCKS_AT + (block >> 3)] >>> (block & 7) * 4 & 15;
    }

    /** Whether a ray gets as far as its limit. */
    boolean reaches(float[] origin, float[] direction, float limit) {
        steps = 0;
        float[] ray = new float[3];
        float[] inverse = new float[3];
        int[] ahead = new int[3];
        int[] cell = new int[3];
        for (int i = 0; i < 3; i++) {
            ray[i] = Math.abs(direction[i]) < 1.0e-6f ? 1.0e-6f : direction[i];
            inverse[i] = 1.0f / ray[i];
            ahead[i] = ray[i] > 0.0f ? 1 : 0;
            cell[i] = (int) Math.floor(origin[i]);
        }
        for (int i = 0; i < 192; i++) {
            if (cell[0] < 0 || cell[1] < 0 || cell[2] < 0 || cell[0] >= SIZE || cell[1] >= SIZE || cell[2] >= SIZE) {
                break;
            }
            steps++;
            int section = sectionIndex(cell[0] >> 4, cell[1] >> 4, cell[2] >> 4);
            int[] record = records[section];
            int block = record == SectionEncoder.ALL_EMPTY ? GridFormat.FIRST_CLEAR + 15 : GridFormat.BLOCK_SOLID;
            if (record != SectionEncoder.ALL_EMPTY && record != SectionEncoder.ALL_SOLID) {
                block = block(record, cell[0], cell[1], cell[2]);
            }
            int[] lowest = cell.clone();
            int[] highest = cell.clone();
            if (block >= GridFormat.FIRST_CLEAR) {
                int clear = block - GridFormat.FIRST_CLEAR;
                for (int a = 0; a < 3; a++) {
                    int corner = cell[a] & ~15;
                    lowest[a] = Math.max(corner, cell[a] - clear);
                    highest[a] = Math.min(corner + 15, cell[a] + clear);
                }
                if (record == SectionEncoder.ALL_EMPTY && (flags[section] & GridFormat.OPEN_ABOVE) != 0 && ahead[1] == 1) {
                    highest[1] = SIZE - 1;
                }
            } else if (block == GridFormat.BLOCK_SOLID && i > 0) {
                return false;
            }
            float[] next = new float[3];
            for (int a = 0; a < 3; a++) {
                next[a] = (lowest[a] + ahead[a] * (highest[a] - lowest[a] + 1) - origin[a]) * inverse[a];
            }
            int axis = next[0] <= next[1] && next[0] <= next[2] ? 0 : (next[1] <= next[2] ? 1 : 2);
            float leaves = next[axis];

            if (leaves >= limit) {
                break;
            }
            boolean isOne = lowest[0] == highest[0] && lowest[1] == highest[1] && lowest[2] == highest[2];
            if (!isOne) {
                for (int a = 0; a < 3; a++) {
                    cell[a] = Math.clamp((int) Math.floor(origin[a] + ray[a] * leaves), lowest[a], highest[a]);
                }
            }
            cell[axis] = ahead[axis] == 1 ? highest[axis] + 1 : lowest[axis] - 1;
        }
        return true;
    }

    /** The same ray one block at a time, by nothing but the blocks themselves. */
    boolean isStopped(float[] origin, float[] direction, float limit) {
        float[] ray = new float[3];
        int[] cell = new int[3];
        int[] start = new int[3];
        for (int i = 0; i < 3; i++) {
            ray[i] = Math.abs(direction[i]) < 1.0e-6f ? 1.0e-6f : direction[i];
            cell[i] = (int) Math.floor(origin[i]);
            start[i] = cell[i];
        }
        for (int i = 0; i < 4000; i++) {
            if (cell[0] < 0 || cell[1] < 0 || cell[2] < 0 || cell[0] >= SIZE || cell[1] >= SIZE || cell[2] >= SIZE) {
                return false;
            }
            if (i > 0 && isSolid(cell[0], cell[1], cell[2])) {
                return true;
            }
            float least = Float.MAX_VALUE;
            int axis = 0;
            for (int a = 0; a < 3; a++) {
                float to = (cell[a] + (ray[a] > 0.0f ? 1 : 0) - origin[a]) / ray[a];
                if (to < least) {
                    least = to;
                    axis = a;
                }
            }
            if (least >= limit) {
                return false;
            }
            cell[axis] += ray[axis] > 0.0f ? 1 : -1;
        }
        return false;
    }
}
