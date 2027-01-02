package com.thenathe.lightwork.engine.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class FilledPartsTest {
    private static final int LARGE = FilledParts.SMALLEST_GAP * 2;

    private static List<List<Integer>> partsOf(FilledParts parts) {
        List<List<Integer>> found = new ArrayList<>();
        parts.forEach((start, length) -> found.add(List.of(start, length)));
        return found;
    }

    @Test
    void withoutRoomItIsOnePiece() {
        FilledParts parts = new FilledParts(1000);
        assertTrue(parts.isWhole());
        assertEquals(List.of(List.of(0, 1000)), partsOf(parts));
    }

    @Test
    void roomIsLeftOutWhereverItIs() {
        FilledParts parts = new FilledParts(5 * LARGE);
        parts.leaveOut(0, LARGE);
        parts.leaveOut(2 * LARGE, LARGE);
        // right after the last one
        parts.leaveOut(3 * LARGE, LARGE);
        assertFalse(parts.isWhole());
        assertEquals(List.of(List.of(LARGE, LARGE), List.of(4 * LARGE, LARGE)), partsOf(parts));
    }

    @Test
    void nothingIsCopiedIfAllOfItIsRoom() {
        FilledParts parts = new FilledParts(LARGE);
        parts.leaveOut(0, LARGE);
        assertEquals(List.of(), partsOf(parts));
    }

    @Test
    void aSmallGapIsNotWorthACopyMore() {
        FilledParts parts = new FilledParts(3 * LARGE);
        parts.leaveOut(100, 36);
        parts.leaveOut(LARGE, LARGE);
        parts.leaveOut(3 * LARGE - 72, 72);
        assertEquals(List.of(List.of(0, LARGE), List.of(2 * LARGE, LARGE)), partsOf(parts));
        FilledParts whole = new FilledParts(LARGE);
        whole.leaveOut(100, 36);
        assertTrue(whole.isWhole());
    }

    @Test
    void anyNumberOfThemFits() {
        FilledParts parts = new FilledParts(100 * LARGE);
        for (int at = 0; at < 100; at += 2) {
            parts.leaveOut(at * LARGE, LARGE);
        }
        assertEquals(50, partsOf(parts).size());
    }
}
