package com.thenathe.layeredclouds;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

/** The questions asked of a column with several runs of cloud, against the same asked a step at a time. */
class StepBitsTest {
    private static final int COLUMNS = 20_000;

    @Test
    void runsAreFoundWhereverTheyLie() {
        SplittableRandom random = new SplittableRandom(9L);
        for (int column = 0; column < COLUMNS; column++) {
            boolean[] steps = steps(random);
            long[] bits = bits(steps);
            int lowest = -1;
            for (int step = StepBits.STEPS - 1; step >= 0; step--) {
                lowest = steps[step] ? step : lowest;
            }
            assertEquals(lowest, StepBits.lowest(bits[0], bits[1]));
            for (int step = 0; step < StepBits.STEPS; step++) {
                if (steps[step]) {
                    int bottom = step;
                    while (bottom > 0 && steps[bottom - 1]) {
                        bottom--;
                    }
                    int top = step;
                    while (top < StepBits.STEPS && steps[top]) {
                        top++;
                    }
                    assertEquals(bottom, StepBits.runBottom(bits[0], bits[1], step));
                    assertEquals(top, StepBits.runTop(bits[0], bits[1], step));
                }
            }
        }
    }

    @Test
    void onlyThinGapsAreFound() {
        SplittableRandom random = new SplittableRandom(10L);
        for (int column = 0; column < COLUMNS; column++) {
            boolean[] steps = steps(random);
            long[] bits = bits(steps);
            for (int most = 1; most <= 3; most++) {
                long expected = 0L;
                for (int step = 0; step < 64; step++) {
                    if (steps[step]) {
                        continue;
                    }
                    int bottom = step;
                    while (bottom >= 0 && !steps[bottom]) {
                        bottom--;
                    }
                    int top = step;
                    while (top < StepBits.STEPS && !steps[top]) {
                        top++;
                    }
                    if (bottom >= 0 && top < StepBits.STEPS && top - bottom - 1 <= most) {
                        expected |= 1L << step;
                    }
                }
                assertEquals(expected, StepBits.gapsUpTo(bits[0], bits[1], most));
            }
        }
    }

    /** A column of a few runs of any length, some of them across the seam of the two longs. */
    private static boolean[] steps(SplittableRandom random) {
        boolean[] steps = new boolean[StepBits.STEPS];
        boolean cloud = random.nextBoolean();
        int step = 0;
        while (step < steps.length) {
            int length = random.nextInt(4) == 0 ? random.nextInt(1, 80) : random.nextInt(1, 6);
            for (int end = Math.min(steps.length, step + length); step < end; step++) {
                steps[step] = cloud;
            }
            cloud = !cloud;
        }
        return steps;
    }

    private static long[] bits(boolean[] steps) {
        long[] bits = new long[2];
        for (int step = 0; step < steps.length; step++) {
            bits[step / 64] |= steps[step] ? 1L << step % 64 : 0L;
        }
        return bits;
    }
}
