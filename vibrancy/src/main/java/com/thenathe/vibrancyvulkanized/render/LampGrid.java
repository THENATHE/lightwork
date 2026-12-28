package com.thenathe.vibrancyvulkanized.render;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.List;
import net.minecraft.util.Mth;

/**
 * Which lamps reach every cell of the world, for {@code lamp_grid.glsl}. Only cells that a lamp reaches are in it, and a list
 * can be of any length.
 *
 * <p>The table holds a key and where the cell's list starts for each of them, at the hash of its key or in the next place
 * that was free. A list starts with its own length. Nothing starts at 0, which is what free places have there.
 */
public final class LampGrid {
    /** Same as in the shader. */
    static final int CELL_SHIFT = 3;
    private static final int CELL_SIZE = 1 << CELL_SHIFT;
    /** What the shader goes past a lamp's radius, in blocks, and some more for rounding. */
    private static final float SLACK = 0.2F;
    private static final int HASH_FACTOR = 0x9E3779B1;
    private static final int SMALLEST_TABLE_BITS = 6;

    private int[] table = new int[4];
    private int[] lists = new int[1];
    private int listsLength = 1;
    private int shift = Integer.SIZE - 1;

    /** Cells that are 16384 blocks apart have the same one, which is further than any two lamps are. */
    static int keyOf(int cellX, int cellY, int cellZ) {
        return cellX & 2047 | (cellZ & 2047) << 11 | (cellY & 1023) << 22;
    }

    /** The keys of all cells that a lamp reaches. */
    public static int[] cellsOf(double x, double y, double z, float radius) {
        double reach = radius + SLACK;
        IntArrayList cells = new IntArrayList();

        for (int cellX = cellAt(x - reach); cellX <= cellAt(x + reach); cellX++) {
            for (int cellY = cellAt(y - reach); cellY <= cellAt(y + reach); cellY++) {
                for (int cellZ = cellAt(z - reach); cellZ <= cellAt(z + reach); cellZ++) {
                    double minX = cellX * CELL_SIZE - x;
                    double minY = cellY * CELL_SIZE - y;
                    double minZ = cellZ * CELL_SIZE - z;

                    if (CubeShadowProjection.isInRadius(reach, minX, minY, minZ, minX + CELL_SIZE, minY + CELL_SIZE, minZ + CELL_SIZE)) {
                        cells.add(keyOf(cellX, cellY, cellZ));
                    }
                }
            }
        }

        return cells.toIntArray();
    }

    private static int cellAt(double position) {
        return Mth.floor(position) >> CELL_SHIFT;
    }

    /** Starts over with one entry of {@code lamps} for each lamp, made by {@link #cellsOf}. */
    public void build(List<int[]> lamps) {
        // the cells in the order they are found in, and how many lamps each has
        Int2IntOpenHashMap numbers = new Int2IntOpenHashMap();
        IntArrayList keys = new IntArrayList();
        IntArrayList counts = new IntArrayList();
        int entries = 0;

        for (int[] cells : lamps) {
            for (int key : cells) {
                int number = numbers.putIfAbsent(key, keys.size() + 1);

                if (number == 0) {
                    keys.add(key);
                    counts.add(1);
                } else {
                    counts.set(number - 1, counts.getInt(number - 1) + 1);
                }
            }

            entries += cells.length;
        }

        int cellCount = keys.size();
        listsLength = 1 + cellCount + entries;

        if (lists.length < listsLength) {
            lists = new int[listsLength + listsLength / 2];
        }

        int[] ends = new int[cellCount];
        int start = 1;
        clearTable(cellCount);

        for (int cell = 0; cell < cellCount; cell++) {
            insert(keys.getInt(cell), start);
            lists[start] = counts.getInt(cell);
            ends[cell] = start + 1;
            start += 1 + counts.getInt(cell);
        }

        for (int lamp = 0; lamp < lamps.size(); lamp++) {
            for (int key : lamps.get(lamp)) {
                lists[ends[numbers.get(key) - 1]++] = lamp;
            }
        }
    }

    /** At most half full, so that the way to a free place is short. */
    private void clearTable(int cellCount) {
        int bits = Math.max(Mth.ceillog2(cellCount * 2), SMALLEST_TABLE_BITS);
        shift = Integer.SIZE - bits;
        table = new int[2 << bits];
    }

    private void insert(int key, int start) {
        int place = placeOf(key);
        table[place * 2] = key;
        table[place * 2 + 1] = start;
    }

    /** Where a key is, or the free place it would go to. */
    private int placeOf(int key) {
        int last = table.length / 2 - 1;
        int place = key * HASH_FACTOR >>> shift;

        while (table[place * 2 + 1] != 0 && table[place * 2] != key) {
            place = place + 1 & last;
        }

        return place;
    }

    /** Where the list of a position is in {@link #getLists}, which starts with how many lamps are in it. 0 if none reaches it. */
    public int findList(double x, double y, double z) {
        return table[placeOf(keyOf(cellAt(x), cellAt(y), cellAt(z))) * 2 + 1];
    }

    /** The lamps whose list has a position, as the shader finds them. */
    int[] lampsAt(double x, double y, double z) {
        int start = findList(x, y, z);
        int[] found = new int[start == 0 ? 0 : lists[start]];
        System.arraycopy(lists, start + 1, found, 0, found.length);
        return found;
    }

    /** Pairs of a key and where its list starts. */
    public int[] getTable() {
        return table;
    }

    /** Only the first {@link #getListsLength} count. */
    public int[] getLists() {
        return lists;
    }

    public int getListsLength() {
        return listsLength;
    }

    /** How far to the right the shader moves a hash to get a place in the table. */
    public int getShift() {
        return shift;
    }
}
