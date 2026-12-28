package com.thenathe.litelights.render.gridrays;

import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** That the jumps of a grid ray never pass a block, whatever the land looks like. */
class GridWalkTest {
    private static GridWalk land(long seed, int ground, int scattered) {
        Random random = new Random(seed);
        GridWalk world = new GridWalk();
        // hills, with a hole here and there
        for (int x = 0; x < GridWalk.SIZE; x++) {
            for (int z = 0; z < GridWalk.SIZE; z++) {
                int height = ground + (int) (4.0 * Math.sin(x * 0.3 + seed) + 3.0 * Math.cos(z * 0.23));
                for (int y = 0; y < height; y++) {
                    if (random.nextInt(40) != 0) {
                        world.set(x, y, z);
                    }
                }
            }
        }
        for (int i = 0; i < scattered; i++) {
            world.set(random.nextInt(GridWalk.SIZE), random.nextInt(GridWalk.SIZE), random.nextInt(GridWalk.SIZE));
        }
        world.encode();
        return world;
    }

    private static float[] direction(Random random, boolean upwards) {
        float[] direction = {random.nextFloat() * 2.0f - 1.0f, random.nextFloat() * 2.0f - 1.0f, random.nextFloat() * 2.0f - 1.0f};
        if (upwards) {
            direction[1] = Math.abs(direction[1]) * 0.6f + 0.02f;
        }
        float length = (float) Math.sqrt(direction[0] * direction[0] + direction[1] * direction[1] + direction[2] * direction[2]);
        for (int i = 0; i < 3; i++) {
            direction[i] /= Math.max(length, 1.0e-3f);
        }
        return direction;
    }

    @Test
    void jumpsMeetTheSameBlocksAsGoingOneBlockAtATime() {
        long jumped = 0;
        long rays = 0;
        for (long seed = 1; seed <= 6; seed++) {
            GridWalk world = land(seed, seed % 2 == 0 ? 14 : 20, (int) (seed * 150));
            Random random = new Random(seed * 31);
            for (int i = 0; i < 4000; i++) {
                float[] origin = {random.nextFloat() * GridWalk.SIZE, random.nextFloat() * GridWalk.SIZE, random.nextFloat() * GridWalk.SIZE};
                float[] direction = direction(random, i % 2 == 0);
                float limit = i % 5 == 0 ? random.nextFloat() * 20.0f + 0.5f : 1.0e5f;
                boolean isStopped = world.isStopped(origin, direction, limit);
                String ray = "seed " + seed + " ray " + i;
                assertEquals(isStopped, !world.reaches(origin, direction, limit), ray);
                jumped += world.steps;
                rays++;
            }
        }
        assertTrue(jumped < rays * 12, "a ray takes few steps: " + (double) jumped / rays);
    }
}
