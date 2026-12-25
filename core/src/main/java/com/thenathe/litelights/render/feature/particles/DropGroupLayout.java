package com.thenathe.litelights.render.feature.particles;

import java.util.Arrays;
import java.util.Random;

/**
 * Where the drops or flakes of one group lie on the quad they share, and which sprite each of them
 * shows. Laid out in cells, a snowflake's sprite 8 by 8 of them and a rain drop's 1 by 16, and then
 * {@linkplain #sized at each size} the members are drawn at, a cell to a pixel, so every member is
 * drawn pixel for pixel as it would be on a quad of its own. {@link SizedSprites} makes the pictures from this and {@link DropGroups} works out from it
 * where each member is in the world.
 *
 * <p>Each kind of group has {@link #VARIANTS} layouts, made from fixed seeds. The empty part of a
 * quad costs the graphics card a little, but drops closer together than this look like bundles.
 */
final class DropGroupLayout {
    /** Layouts per kind of group; a group's seed picks one. */
    static final int VARIANTS = 24;

    private static final int FLAKE_CELLS = 8;
    /** Flakes' middles keep this many cells apart, about the width of the largest flake. */
    private static final double FLAKE_SPACING = 5.5;
    private static final int DROP_CELLS = 16;

    /** One member's sprite, in cells. */
    final int spriteColumns;
    final int spriteRows;
    /** The whole quad, in cells. */
    final int columns;
    final int rows;
    /** The top left cell of each member's sprite, from the quad's top left. */
    final int[] column;
    final int[] row;
    /** Which of the kind's sprites each member shows. */
    final int[] frame;

    private DropGroupLayout(int spriteColumns, int spriteRows, int columns, int rows, int[] column, int[] row, int[] frame) {
        this.spriteColumns = spriteColumns;
        this.spriteRows = spriteRows;
        this.columns = columns;
        this.rows = rows;
        this.column = column;
        this.row = row;
        this.frame = frame;
    }

    /** The same layout with members this many pixels wide and high, each moved to the nearest whole pixel. */
    DropGroupLayout sized(int width, int height) {
        int[] left = new int[size()];
        int[] top = new int[size()];
        for (int member = 0; member < size(); member++) {
            left[member] = Math.round(column[member] * width / (float) spriteColumns);
            top[member] = Math.round(row[member] * height / (float) spriteRows);
        }
        return new DropGroupLayout(width, height, Arrays.stream(left).max().orElseThrow() + width, Arrays.stream(top).max().orElseThrow() + height,
            left, top, frame);
    }

    static DropGroupLayout[] flakes(int size, int frames) {
        DropGroupLayout[] layouts = new DropGroupLayout[VARIANTS];
        for (int variant = 0; variant < VARIANTS; variant++) {
            layouts[variant] = flakes(size, frames, new Random(size * 1000L + variant));
        }
        return layouts;
    }

    static DropGroupLayout[] drops(int size) {
        DropGroupLayout[] layouts = new DropGroupLayout[VARIANTS];
        for (int variant = 0; variant < VARIANTS; variant++) {
            layouts[variant] = drops(size, new Random(size * 1000L + variant));
        }
        return layouts;
    }

    /** Flakes scattered over a square, none on top of another. */
    private static DropGroupLayout flakes(int size, int frames, Random random) {
        int reach = size == 2 ? 10 : 13;
        int[] x = new int[size];
        int[] y = new int[size];
        int placed = 0;
        int tries = 0;
        while (placed < size) {
            x[placed] = random.nextInt(reach);
            y[placed] = random.nextInt(reach);
            if (apart(x, y, placed)) {
                placed++;
            } else if (++tries > 50) {
                // The first flakes left no room for the rest.
                placed = 0;
                tries = 0;
            }
        }
        int[] frame = new int[size];
        for (int i = 0; i < size; i++) {
            frame[i] = random.nextInt(frames);
        }
        return new DropGroupLayout(FLAKE_CELLS, FLAKE_CELLS, centred(x) + FLAKE_CELLS, centred(y) + FLAKE_CELLS, x, y, frame);
    }

    private static boolean apart(int[] x, int[] y, int last) {
        for (int i = 0; i < last; i++) {
            if (Math.hypot(x[i] - x[last], y[i] - y[last]) < FLAKE_SPACING) {
                return false;
            }
        }
        return true;
    }

    /** Moves the values to start at 0 and returns how far they reach, made even so the middle falls between two cells. */
    private static int centred(int[] values) {
        int lowest = Integer.MAX_VALUE;
        int highest = Integer.MIN_VALUE;
        for (int value : values) {
            lowest = Math.min(lowest, value);
            highest = Math.max(highest, value);
        }
        for (int i = 0; i < values.length; i++) {
            values[i] -= lowest;
        }
        int reach = highest - lowest;
        return reach + (reach & 1);
    }

    /** Drops in lanes of their own, never two side by side, each at another height, the outer lanes always used. */
    private static DropGroupLayout drops(int size, Random random) {
        int lanes = size == 2 ? 6 + random.nextInt(4) : 11 + random.nextInt(4);
        int slack = size == 2 ? 14 : 22;
        int[] lane = new int[size];
        do {
            for (int i = 0; i < size; i++) {
                lane[i] = i == 0 ? 0 : i == 1 ? lanes - 1 : 1 + random.nextInt(lanes - 2);
            }
        } while (!apart(lane));
        int[] height = new int[size];
        for (int i = 0; i < size; i++) {
            height[i] = random.nextInt(slack + 1);
        }
        int first = random.nextInt(size);
        height[first] = 0;
        height[(first + 1 + random.nextInt(size - 1)) % size] = slack;
        return new DropGroupLayout(1, DROP_CELLS, lanes, DROP_CELLS + slack, lane, height, new int[size]);
    }

    private static boolean apart(int[] lanes) {
        for (int i = 0; i < lanes.length; i++) {
            for (int j = 0; j < i; j++) {
                if (Math.abs(lanes[i] - lanes[j]) < 2) {
                    return false;
                }
            }
        }
        return true;
    }

    int size() {
        return column.length;
    }

    /** The quad's half width and half height, in half widths and half heights of a single member's quad. */
    float halfWidth() {
        return columns / (float) spriteColumns;
    }

    float halfHeight() {
        return rows / (float) spriteRows;
    }

    /** How far right of the quad's middle a member's middle lies, in half widths of a single quad. */
    float right(int member) {
        return (2 * column[member] + spriteColumns - columns) / (float) spriteColumns;
    }

    /** How far above the quad's middle a member's middle lies, in half heights of a single quad. */
    float up(int member) {
        return (rows - 2 * row[member] - spriteRows) / (float) spriteRows;
    }
}
