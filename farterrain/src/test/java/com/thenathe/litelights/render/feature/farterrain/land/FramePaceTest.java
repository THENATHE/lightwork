package com.thenathe.litelights.render.feature.farterrain.land;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FramePaceTest {
    private final FramePace pace = new FramePace();
    private long now = -5_000_000_000L;

    private long budgetAfter(int frames, long nanosEach) {
        for (int i = 0; i < frames; i++) {
            now += nanosEach;
            pace.frame(now);
        }
        return pace.budgetNanos();
    }

    @Test
    @DisplayName("the budget is a share of the usual frame, between its bounds")
    void followsFrames() {
        assertEquals(1_000_000, budgetAfter(400, 20_000_000), 20_000);
        assertEquals(FramePace.LEAST_NANOS, budgetAfter(400, 1_000_000));
        assertEquals(FramePace.MOST_NANOS, budgetAfter(400, 100_000_000));
    }

    @Test
    @DisplayName("a pause doesn't count as a slow frame")
    void leavesOutPauses() {
        long before = budgetAfter(400, 10_000_000);
        assertEquals(before, budgetAfter(1, 60_000_000_000L));
    }

    @Test
    @DisplayName("nobody waits for frames that don't come")
    void noticesWhenNothingIsDrawn() {
        assertFalse(pace.running(now));
        pace.frame(now);
        assertTrue(pace.running(now + FramePace.GAP_NANOS - 1));
        assertFalse(pace.running(now + FramePace.GAP_NANOS));
    }
}
