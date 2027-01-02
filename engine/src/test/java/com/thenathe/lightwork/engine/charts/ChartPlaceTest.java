package com.thenathe.lightwork.engine.charts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class ChartPlaceTest {
    private static final int LEFT = 400;
    private static final int TOP = 100;
    private static final int FIRST_LINE = 240;
    private static final int MIDDLE = 535;
    private static final int PIE_Y = 173;

    /** The third line has no slice, as the one about waiting for the monitor. */
    private static ChartPlace place(float scale) {
        return new ChartPlace("frame", scale, new ChartPlace.Panel(LEFT, TOP, 670, 272), FIRST_LINE, List.of("level", "gui", "waiting"), MIDDLE, PIE_Y,
                Pie.of(new double[] {3.0, 1.0}, 4.0));
    }

    private final ChartPlace place = place(1.0F);

    @Test
    void aLineIsItsEntryFromEndToEnd() {
        for (double x : new double[] {LEFT + 3, MIDDLE, 666.9}) {
            assertEquals("level", place.entryAt(x, FIRST_LINE + 4));
            assertEquals("gui", place.entryAt(x, FIRST_LINE + 13));
            assertEquals("waiting", place.entryAt(x, FIRST_LINE + 22));
        }
    }

    @Test
    void linesMeetWhereTheBarBehindThemEnds() {
        assertNull(place.entryAt(MIDDLE, FIRST_LINE - 1.5));
        assertEquals("level", place.entryAt(MIDDLE, FIRST_LINE - 1));
        assertEquals("level", place.entryAt(MIDDLE, FIRST_LINE + 7.9));
        assertEquals("gui", place.entryAt(MIDDLE, FIRST_LINE + 8));
        assertNull(place.entryAt(MIDDLE, FIRST_LINE + 26));
    }

    @Test
    void aSliceIsItsEntry() {
        assertEquals("level", place.entryAt(MIDDLE + 50, PIE_Y));
        assertEquals("gui", place.entryAt(MIDDLE - 20, PIE_Y + 20));
        assertEquals("gui", place.entryAt(MIDDLE - 5, PIE_Y + 58));
    }

    @Test
    void theRestOfThePanelIsNoEntry() {
        for (double[] at : new double[][] {{LEFT + 10, TOP + 8}, {LEFT + 1, FIRST_LINE + 4}, {LEFT + 10, PIE_Y + 50}, {MIDDLE, 238}, {MIDDLE, 270}}) {
            assertTrue(place.isOver(at[0], at[1]));
            assertNull(place.entryAt(at[0], at[1]), at[0] + ", " + at[1]);
        }
    }

    @Test
    void thePanelEndsAtItsEdges() {
        assertTrue(place.isOver(LEFT, TOP));
        assertFalse(place.isOver(LEFT - 0.1, TOP));
        assertFalse(place.isOver(670, TOP));
        assertFalse(place.isOver(LEFT, 272));
        assertFalse(ChartPlace.NOWHERE.isOver(0.0, 0.0));
    }

    @Test
    void followsTheScaleOfTheDebugScreen() {
        ChartPlace half = place(0.5F);
        assertTrue(half.isOver(LEFT * 0.5, TOP * 0.5));
        assertFalse(half.isOver(LEFT, 300));
        assertEquals("gui", half.entryAt(MIDDLE * 0.5, (FIRST_LINE + 13) * 0.5));
        assertEquals("level", half.entryAt((MIDDLE + 50) * 0.5, PIE_Y * 0.5));
    }
}
