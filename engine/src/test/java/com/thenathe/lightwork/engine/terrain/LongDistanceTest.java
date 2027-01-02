package com.thenathe.lightwork.engine.terrain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LongDistanceTest {
    private static final long GIGABYTE = 1L << 30;

    @Test
    @DisplayName("the slider goes as far as the memory allows, and never less far than the game's")
    void followsMemory() {
        assertEquals(16, LongDistance.largest(16, GIGABYTE / 2));
        assertEquals(32, LongDistance.largest(32, 2 * GIGABYTE));
        assertEquals(48, LongDistance.largest(32, 4 * GIGABYTE));
        assertEquals(64, LongDistance.largest(32, 6 * GIGABYTE));
        assertEquals(96, LongDistance.largest(96, 6 * GIGABYTE));
    }
}
