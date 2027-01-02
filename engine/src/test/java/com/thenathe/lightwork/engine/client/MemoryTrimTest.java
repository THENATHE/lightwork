package com.thenathe.lightwork.engine.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MemoryTrimTest {
    private final MemoryTrim trim = new MemoryTrim();

    private int trimsIn(int ticks, boolean leavesWaste, boolean isInMenus) {
        int trims = 0;
        for (int i = 0; i < ticks; i++) {
            trims += trim.isTime(leavesWaste, isInMenus) ? 1 : 0;
        }
        return trims;
    }

    @Test
    @DisplayName("memory is cleaned up once after a world, and never in one")
    void once() {
        assertEquals(0, trimsIn(500, false, true), "nothing was loaded yet");
        assertEquals(0, trimsIn(500, true, false));
        assertEquals(0, trimsIn(MemoryTrim.WAIT - 1, false, true));
        assertEquals(1, trimsIn(500, false, true));
        assertEquals(0, trimsIn(500, false, true));
    }

    @Test
    @DisplayName("going straight into another world puts it off")
    void anotherWorld() {
        trimsIn(1, true, false);
        assertEquals(0, trimsIn(MemoryTrim.WAIT - 1, false, true));
        assertEquals(0, trimsIn(100, false, false), "a world is starting");
        assertEquals(0, trimsIn(100, true, false));
        assertEquals(1, trimsIn(MemoryTrim.WAIT, false, true));
    }
}
