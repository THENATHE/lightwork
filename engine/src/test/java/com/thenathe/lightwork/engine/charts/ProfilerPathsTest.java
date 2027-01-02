package com.thenathe.lightwork.engine.charts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

class ProfilerPathsTest {
    private final ProfilerPaths paths = new ProfilerPaths();

    @Test
    void sameAsTheGames() {
        String root = paths.of("", "root");
        assertEquals("root", root);
        assertEquals("root\u001elevel", paths.of(root, "level"));
        assertEquals("root\u001elevel\u001eterrain", paths.of(paths.of(root, "level"), "terrain"));
    }

    @Test
    void putTogetherOnce() {
        assertSame(paths.of("root", "level"), paths.of("root", "level"));
    }

    @Test
    void namesThatNeverEndDontFillTheMemory() {
        for (int number = 0; number < 20_000; number++) {
            assertEquals("root\u001enumber " + number, paths.of("root", "number " + number));
        }
        assertEquals("root\u001elevel", paths.of("root", "level"));
    }
}
