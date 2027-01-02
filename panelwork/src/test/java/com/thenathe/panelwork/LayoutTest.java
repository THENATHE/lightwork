package com.thenathe.panelwork;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.panelwork.layout.DialogLayout;
import com.thenathe.panelwork.layout.PopupPlacement;
import com.thenathe.panelwork.layout.RowColumns;
import com.thenathe.panelwork.layout.ScaffoldLayout;
import com.thenathe.panelwork.layout.ScrollMaths;
import org.junit.jupiter.api.Test;

class LayoutTest {
    /** Lightwork's settings screen: 18 pages and a pinned one, search, a description box, dockable. */
    private static final ScaffoldLayout.Parts LIGHTWORK = new ScaffoldLayout.Parts(18, true, true, true, true);

    private static void assertScaffold(ScaffoldLayout layout, boolean docked, int panelX, int panelW, int panelH, int listX, int listW,
            int listY, int describeMaxH, int controlW) {
        assertEquals(docked, layout.docked());
        assertEquals(panelX, layout.panelX());
        assertEquals(panelW, layout.panelW());
        assertEquals(panelH, layout.panelH());
        assertEquals(listX, layout.listX());
        assertEquals(listW, layout.listW());
        assertEquals(listY, layout.listY());
        assertEquals(describeMaxH, layout.describeMaxH());
        assertEquals(controlW, new RowColumns(layout.listW()).controlW());
    }

    // The worked examples of the Lightwork design kit (COMPONENTS.md 1.7), which Lightwork's own screen matches.
    @Test
    void scaffoldMatchesTheWorkedExamples() {
        assertScaffold(ScaffoldLayout.of(1147, 459, false, LIGHTWORK), true, 4, 460, 451, 158, 295, 48, 151, 118);
        assertScaffold(ScaffoldLayout.of(1147, 459, true, LIGHTWORK), false, 193, 760, 451, 347, 595, 48, 151, 140);
        assertScaffold(ScaffoldLayout.of(1720, 688, false, LIGHTWORK), true, 4, 460, 680, 158, 295, 48, 242, 118);
        assertScaffold(ScaffoldLayout.of(688, 276, false, LIGHTWORK), true, 4, 316, 268, 12, 297, 68, 70, 119);
        assertScaffold(ScaffoldLayout.of(427, 240, false, LIGHTWORK), false, 4, 419, 232, 12, 400, 50, 62, 140);
        assertScaffold(ScaffoldLayout.of(320, 240, false, LIGHTWORK), false, 4, 312, 232, 12, 293, 50, 62, 117);
    }

    @Test
    void scaffoldPutsTabsAcrossWhenTheyDoNotFitDown() {
        assertFalse(ScaffoldLayout.of(1147, 459, false, LIGHTWORK).tabsAcross());
        assertTrue(ScaffoldLayout.of(1147, 459, false, LIGHTWORK).tabLabels());
        assertTrue(ScaffoldLayout.of(427, 240, false, LIGHTWORK).tabsAcross());
        ScaffoldLayout few = ScaffoldLayout.of(427, 240, false, new ScaffoldLayout.Parts(4, false, false, false, false));
        assertFalse(few.tabsAcross());
    }

    @Test
    void plainScaffoldIsCentredAndNeverDocks() {
        ScaffoldLayout layout = ScaffoldLayout.of(1147, 459, false, ScaffoldLayout.Parts.PLAIN);
        assertFalse(layout.docked());
        assertEquals((1147 - 760) / 2, layout.panelX());
        assertEquals(layout.panelX() + ScaffoldLayout.PAD + 5, layout.listX());
        assertEquals(760 - 2 * ScaffoldLayout.PAD - 10, layout.listW());
        assertEquals(0, layout.describeH());
    }

    @Test
    void descriptionBoxStaysBetweenItsLimits() {
        assertEquals(30, ScaffoldLayout.of(1147, 459, false, LIGHTWORK, 0).describeH());
        assertEquals(80, ScaffoldLayout.of(1147, 459, false, LIGHTWORK, 80).describeH());
        assertEquals(151, ScaffoldLayout.of(1147, 459, false, LIGHTWORK, 900).describeH());
    }

    @Test
    void rowColumnsRunFromTheRight() {
        RowColumns plain = new RowColumns(295);
        assertEquals(279, plain.resetDx());
        assertEquals(275, plain.controlEndDx());
        RowColumns withBadge = new RowColumns(295, 30);
        assertEquals(265, withBadge.trailingDx());
        assertEquals(245, withBadge.resetDx());
        assertEquals(70, new RowColumns(100).controlW());
        assertEquals(140, new RowColumns(900).controlW());
    }

    @Test
    void controlGivesWayToALongNameAndGrowsForLongWords() {
        RowColumns columns = new RowColumns(295);
        assertEquals(118, columns.controlWFor(60, 40));
        assertEquals(150, columns.controlWFor(60, 150));
        assertEquals(275 - 6 - 60, columns.controlWFor(60, 900));
        assertEquals(275 - 6 - 180, columns.controlWFor(180, 40));
        assertEquals(70, columns.controlWFor(260, 40));
    }

    @Test
    void segmentsShareTheWidthAndTheLastTakesTheRest() {
        assertArrayEquals(new int[] {38, 38, 40}, RowColumns.segmentWidths(120, 3));
        assertArrayEquals(new int[] {59, 59}, RowColumns.segmentWidths(120, 2));
    }

    @Test
    void popupOpensBelowOrAboveAndKeepsInsideTheWindow() {
        PopupPlacement below = PopupPlacement.of(300, 50, 100, 14, 480, 270, 4, 60);
        assertFalse(below.opensUp());
        assertEquals(64, below.y());
        assertEquals(4 * 14 + 6, below.h());
        assertEquals(300, below.x());

        PopupPlacement above = PopupPlacement.of(300, 240, 100, 14, 480, 270, 4, 60);
        assertTrue(above.opensUp());
        assertEquals(240 - above.h(), above.y());

        PopupPlacement wide = PopupPlacement.of(300, 50, 100, 14, 480, 270, 4, 900);
        assertEquals(320, wide.w());
        assertEquals(80, wide.x());
        PopupPlacement atEdge = PopupPlacement.of(0, 50, 40, 14, 200, 270, 4, 150);
        assertEquals(4, atEdge.x());
    }

    @Test
    void popupScrollsWhenTheRoomIsTooShort() {
        PopupPlacement popup = PopupPlacement.of(300, 100, 100, 14, 480, 200, 30, 60);
        // 82 below and 96 above: it takes the larger room, above.
        assertTrue(popup.opensUp());
        assertEquals(96, popup.h());
        assertEquals(4, popup.y());
        assertTrue(popup.maxScroll(30) > 0);
        assertEquals(0, popup.scrollCentredOn(0, 30));
        assertEquals(popup.maxScroll(30), popup.scrollCentredOn(29, 30));
        assertEquals(0, popup.scrollToShow(0, 50));
        assertEquals(50, popup.scrollToShow(4, 50));
        assertEquals(20 * 14 + 14 - popup.viewH(), popup.scrollToShow(20, 50));
    }

    @Test
    void scrollBar() {
        assertEquals(0, ScrollMaths.maxScroll(80, 100));
        assertEquals(100, ScrollMaths.maxScroll(200, 100));
        assertEquals(100, ScrollMaths.clamp(900, 200, 100));
        assertEquals(0, ScrollMaths.clamp(-5, 200, 100));
        assertEquals(50, ScrollMaths.thumbH(100, 100));
        assertEquals(ScrollMaths.MIN_THUMB, ScrollMaths.thumbH(100, 5000));
        assertEquals(0, ScrollMaths.thumbOffset(100, 0, 100));
        assertEquals(50, ScrollMaths.thumbOffset(100, 100, 100));
        assertEquals(50, ScrollMaths.scrollAt(50, 100, 100));
        assertEquals(100, ScrollMaths.scrollAt(400, 100, 100));
    }

    @Test
    void scrollToShowMovesOnlyAsFarAsNeeded() {
        assertEquals(20, ScrollMaths.scrollToShow(30, 50, 20, 400, 100, 4));
        assertEquals(6, ScrollMaths.scrollToShow(10, 30, 20, 400, 100, 4));
        assertEquals(154, ScrollMaths.scrollToShow(230, 250, 20, 400, 100, 4));
        assertEquals(300, ScrollMaths.scrollToShow(390, 400, 20, 400, 100, 4));
    }

    @Test
    void dialogIsCentredAndScrollsWhenTooTall() {
        DialogLayout small = DialogLayout.of(480, 270, 300, 3, true);
        assertEquals(300, small.w());
        assertEquals(90, small.x());
        assertEquals(10 + 16 + 30 + 30 + 10, small.h());
        assertEquals((270 - small.h()) / 2, small.y());
        assertFalse(small.scrolls());

        DialogLayout tall = DialogLayout.of(480, 270, 300, 60, true);
        assertEquals(262, tall.h());
        assertEquals(4, tall.y());
        assertTrue(tall.scrolls());
        assertTrue(tall.textY() + tall.textH() <= tall.buttonY());

        assertEquals(304, DialogLayout.width(320, 400));
    }

    @Test
    void dialogButtonsShareTheWidth() {
        DialogLayout layout = DialogLayout.of(480, 270, 300, 3, true);
        int[][] two = layout.buttons(2);
        assertEquals(layout.x() + 10, two[0][0]);
        assertEquals(138, two[0][1]);
        assertEquals(two[0][0] + 138 + 4, two[1][0]);
        assertEquals(layout.x() + layout.w() - 10, two[1][0] + two[1][1]);
    }
}
