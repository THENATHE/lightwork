package com.thenathe.lightwork.engine.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class WorldOpeningTest {
    private final AtomicBoolean shaders = new AtomicBoolean();
    private final AtomicBoolean surfaces = new AtomicBoolean();

    private WorldOpening.Hold hold() {
        return new WorldOpening.Hold(this, List.of(new WorldOpening.Part("shaders", shaders::get), new WorldOpening.Part("surfaces", surfaces::get)), 100);
    }

    @Test
    @DisplayName("a world opens at once if all is there")
    void nothingToWaitFor() {
        shaders.set(true);
        surfaces.set(true);
        WorldOpening.Hold hold = hold();
        assertTrue(hold.isOver(100));
        assertEquals("", hold.describe());
    }

    @Test
    @DisplayName("each part has to be ready once, and not all of them at the same time")
    void partsOneByOne() {
        WorldOpening.Hold hold = hold();
        assertFalse(hold.isOver(100));
        shaders.set(true);
        assertFalse(hold.isOver(200));
        shaders.set(false);
        surfaces.set(true);
        assertTrue(hold.isOver(300));
        assertEquals(", for shaders, surfaces", hold.describe());
    }

    @Test
    @DisplayName("a world opens after the longest wait there is, whatever is missing")
    void limit() {
        shaders.set(true);
        WorldOpening.Hold hold = hold();
        long frame = WorldOpening.MOST_NANOS / 100;
        for (int frames = 0; frames < 99; frames++) {
            assertFalse(hold.isOver(100 + frames * frame), "after " + frames + " frames");
        }
        assertTrue(hold.isOver(100 + 99 * frame));
        assertEquals(", for surfaces; not ready by then: surfaces", hold.describe());
    }

    @Test
    @DisplayName("a world with long frames opens before one more of them could go past the limit")
    void longFrames() {
        WorldOpening.Hold hold = hold();
        assertFalse(hold.isOver(100));
        assertFalse(hold.isOver(100 + WorldOpening.MOST_NANOS * 2 / 5));
        // that was one frame, and the short ones after it don't make another like it less likely
        assertFalse(hold.isOver(101 + WorldOpening.MOST_NANOS * 2 / 5));
        assertTrue(hold.isOver(100 + WorldOpening.MOST_NANOS * 3 / 5));
    }
}
