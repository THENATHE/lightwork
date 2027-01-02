package com.thenathe.lightwork.engine.charts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import org.junit.jupiter.api.Test;

class ChartHighlightTest {
    private static final List<String> ENTRIES = List.of("level", "gui", "other");

    private final ChartHighlight highlight = new ChartHighlight();

    @Test
    void firstStepPicksTheNearerEnd() {
        highlight.step(ENTRIES, 1);
        assertEquals("level", highlight.name());
        highlight.pick(null);
        highlight.step(ENTRIES, -1);
        assertEquals("other", highlight.name());
    }

    @Test
    void goesRound() {
        highlight.pick("other");
        highlight.step(ENTRIES, 1);
        assertEquals("level", highlight.name());
        highlight.step(ENTRIES, -1);
        assertEquals("other", highlight.name());
    }

    @Test
    void staysOnItsEntryWhenTheyChangePlaces() {
        highlight.pick("gui");
        assertEquals(1, highlight.indexIn(ENTRIES));
        assertEquals(0, highlight.indexIn(List.of("gui", "level")));
        assertEquals(-1, highlight.indexIn(List.of("level")));
    }

    @Test
    void nothingToPickInAnEmptyChart() {
        highlight.step(List.of(), 1);
        assertNull(highlight.name());
    }
}
