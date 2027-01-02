package com.thenathe.panelwork;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.panelwork.layout.LabelSlots;
import com.thenathe.panelwork.layout.MapScreenLayout;
import org.junit.jupiter.api.Test;

class MapScreenTest {
    private static void assertFits(int windowW, int windowH, boolean hasSide) {
        MapScreenLayout layout = MapScreenLayout.of(windowW, windowH, hasSide);
        String size = windowW + "x" + windowH;
        assertTrue(layout.left() >= 0 && layout.right() <= windowW, size);
        assertTrue(layout.mapW() >= MapScreenLayout.MAP_MIN_W, size);
        assertTrue(layout.bodyY() >= layout.headingY() + 16, size);
        assertTrue(layout.bodyY() + layout.bodyH() <= layout.footerY(), size);
        assertTrue(layout.footerY() + MapScreenLayout.FOOTER_H <= windowH - MapScreenLayout.MARGIN, size);
        if (layout.hasSide()) {
            assertEquals(layout.right(), layout.sideX() + layout.sideW(), size);
            assertEquals(layout.sideX(), layout.left() + layout.mapW() + MapScreenLayout.GAP, size);
        } else {
            assertEquals(layout.right(), layout.left() + layout.mapW(), size);
        }
    }

    @Test
    void mapScreenFitsEveryWindow() {
        // 1280x720 at GUI scales 2 to 5, the 640x480 window at its scales, and the smallest GUI there is.
        int[][] windows = {{640, 360}, {427, 240}, {320, 240}, {640, 480}, {854, 480}, {1920, 1080}, {960, 540}};
        for (int[] window : windows) {
            assertFits(window[0], window[1], true);
            assertFits(window[0], window[1], false);
        }
    }

    @Test
    void sideColumnGrowsWithTheWindowAndGivesWayToTheMap() {
        assertEquals(MapScreenLayout.SIDE_MAX_W, MapScreenLayout.of(1920, 1080, true).sideW());
        assertEquals(MapScreenLayout.SIDE_MAX_W, MapScreenLayout.of(640, 360, true).sideW());
        assertEquals(142, MapScreenLayout.of(427, 240, true).sideW());
        assertEquals(MapScreenLayout.SIDE_MIN_W, MapScreenLayout.of(320, 240, true).sideW());
        assertEquals(300 - MapScreenLayout.GAP - MapScreenLayout.SIDE_MIN_W, MapScreenLayout.of(320, 240, true).mapW());
        // Narrower than any real GUI: the map keeps its least width and the column takes what is left, then goes.
        assertEquals(MapScreenLayout.MAP_MIN_W, MapScreenLayout.of(250, 240, true).mapW());
        assertFalse(MapScreenLayout.of(140, 240, true).hasSide());
        assertFalse(MapScreenLayout.of(640, 360, false).hasSide());
    }

    @Test
    void namesGoUnderTheirMarkerThenOverItThenNowhere() {
        LabelSlots slots = new LabelSlots(0, 200);
        slots.marker(100, 100, 16);
        LabelSlots.Slot first = slots.name(100, 100, 8, 40, false);
        assertEquals(new LabelSlots.Slot(80, 109, 40, LabelSlots.LABEL_H), first);

        // A second marker right under the first: its own name has room below, the next name there goes over it... which
        // is where the first name is, so it is left out.
        slots.marker(100, 124, 16);
        LabelSlots.Slot second = slots.name(100, 124, 8, 40, false);
        assertEquals(133, second.y());
        assertNull(slots.name(100, 124, 8, 40, false));
        assertNotNull(slots.name(100, 124, 8, 40, true));
    }

    @Test
    void namesMoveOverAMarkerWhenAnotherMarkerIsBelow() {
        LabelSlots slots = new LabelSlots(0, 200);
        slots.marker(100, 100, 16);
        slots.marker(100, 116, 16);
        assertEquals(100 - 8 - 1 - LabelSlots.LABEL_H, slots.name(100, 100, 8, 40, false).y());
    }

    @Test
    void namesStayInsideTheMap() {
        LabelSlots slots = new LabelSlots(0, 200);
        assertEquals(0, slots.name(5, 50, 8, 60, false).x());
        assertEquals(140, slots.name(198, 90, 8, 60, false).x());
    }
}
