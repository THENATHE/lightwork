package com.thenathe.litelights.render.shadow;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RedrawPaceTest {
    private static final long SECOND = 1_000_000_000L;

    @ParameterizedTest
    @CsvSource({"60, 20, 20", "60, 40, 40", "60, 60, 60", "60, 100, 60", "144, 20, 20", "144, 60, 60", "144, 100, 100", "144, 0, 144", "30, 0, 30"})
    void drawsAsOftenAsChosenButNeverMoreThanOnceAFrame(int frames, int perSecond, int expected) {
        RedrawPace pace = new RedrawPace();
        int drawn = 0;
        int seconds = 10;
        for (int frame = 0; frame < frames * seconds; frame++) {
            long now = frame * SECOND / frames;
            pace.coversEveryFrame(perSecond, now);
            if (pace.isDue(now)) {
                pace.drawn(perSecond, now);
                drawn++;
            }
        }
        assertEquals(expected, drawn / (double) seconds, 0.2);
    }

    @Test
    void doesNotMakeUpForAPause() {
        RedrawPace pace = new RedrawPace();
        pace.drawn(20, 0);
        assertTrue(pace.isDue(10 * SECOND));
        pace.drawn(20, 10 * SECOND);
        assertFalse(pace.isDue(10 * SECOND + SECOND / 25));
        assertTrue(pace.isDue(10 * SECOND + SECOND / 20));
    }

    @Test
    void aRedrawThatCouldNotWaitPutsTheNextOneOff() {
        RedrawPace pace = new RedrawPace();
        pace.drawn(20, 0);
        pace.drawn(20, SECOND / 40);
        assertFalse(pace.isDue(SECOND / 20));
        assertTrue(pace.isDue(SECOND / 40 + SECOND / 20));
    }

    @Test
    void knowsWhenEveryFrameHasARedraw() {
        RedrawPace pace = new RedrawPace();
        assertTrue(pace.coversEveryFrame(0, 0));
        pace.drawn(100, 0);
        assertTrue(pace.coversEveryFrame(100, SECOND / 60));
        assertFalse(pace.coversEveryFrame(20, SECOND / 60 + SECOND / 60));
    }
}
