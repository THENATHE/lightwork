package com.thenathe.litelights.render.feature.farterrain.seed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class VoxelQueueTest {
    @Test
    void givesBackWhatWentInInTurnHoweverFarItGrows() {
        VoxelQueue queue = new VoxelQueue();
        int in = 0;
        int out = 0;
        // Three in and two out, so it wraps round and grows with its start anywhere.
        while (in < 60_000) {
            queue.add(in++);
            queue.add(in++);
            queue.add(in++);
            assertEquals(out++, queue.take());
            assertEquals(out++, queue.take());
        }
        while (!queue.isEmpty()) {
            assertEquals(out++, queue.take());
        }
        assertEquals(in, out);
        queue.add(7);
        queue.clear();
        assertTrue(queue.isEmpty());
        queue.add(8);
        assertEquals(8, queue.take());
    }
}
