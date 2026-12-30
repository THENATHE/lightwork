package com.thenathe.litelights.render.feature.clouds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Random;
import org.junit.jupiter.api.Test;

class CloudDepthsTest {
    private static final int COLUMNS = 24;
    private static final int STEPS = 12;
    private static final int COLUMNS_HIGH = 2;

    /** Boxes knocked out of a solid block at random: every depth is what looking at each neighbour finds. */
    @Test
    void aDepthIsHowFarThereIsNothingButCloud() {
        Random random = new Random(7L);
        for (int holes : new int[] {0, 1, 5, 40, 2_000}) {
            byte[] boxes = solid();
            for (int hole = 0; hole < holes; hole++) {
                boxes[random.nextInt(boxes.length)] = 0;
            }
            byte[] depths = new byte[boxes.length];
            CloudDepths.work(COLUMNS, STEPS, COLUMNS_HIGH, boxes, null, depths);
            int deepest = 0;
            for (int box = 0; box < boxes.length; box++) {
                assertEquals(looked(boxes, box), depths[box], "box " + box + " with " + holes + " holes");
                deepest = Math.max(deepest, depths[box]);
            }
            assertTrue(holes > 1 || deepest >= 5, "the block is " + deepest + " deep");
        }
    }

    @Test
    void whileABuildTakesOverBothMustHaveTheCloud() {
        byte[] boxes = solid();
        byte[] before = solid();
        before[COLUMNS / 2 + (COLUMNS / 2 + STEPS / 2 * COLUMNS) * COLUMNS] = 0;
        byte[] depths = new byte[boxes.length];
        byte[] swapped = new byte[boxes.length];
        CloudDepths.work(COLUMNS, STEPS, COLUMNS_HIGH, boxes, before, depths);
        CloudDepths.work(COLUMNS, STEPS, COLUMNS_HIGH, before, null, swapped);
        for (int box = 0; box < boxes.length; box++) {
            assertEquals(swapped[box], depths[box]);
        }
    }

    private static byte[] solid() {
        byte[] boxes = new byte[COLUMNS * COLUMNS * STEPS];
        Arrays.fill(boxes, (byte) 1);
        return boxes;
    }

    private static int looked(byte[] boxes, int box) {
        int x = box % COLUMNS;
        int z = box / COLUMNS % COLUMNS;
        int step = box / COLUMNS / COLUMNS;
        int depth = 0;
        while (depth < CloudDepths.MOST && isCloudWithin(boxes, x, z, step, depth + 1)) {
            depth++;
        }
        return boxes[box] == 0 ? 0 : depth;
    }

    private static boolean isCloudWithin(byte[] boxes, int x, int z, int step, int reach) {
        int high = Math.ceilDiv(reach, COLUMNS_HIGH);
        for (int y = step - high; y <= step + high; y++) {
            for (int row = z - reach; row <= z + reach; row++) {
                for (int column = x - reach; column <= x + reach; column++) {
                    boolean isOutside = y < 0 || y >= STEPS || row < 0 || row >= COLUMNS || column < 0 || column >= COLUMNS;
                    if (isOutside || boxes[column + (row + y * COLUMNS) * COLUMNS] == 0) {
                        return false;
                    }
                }
            }
        }
        return true;
    }
}
