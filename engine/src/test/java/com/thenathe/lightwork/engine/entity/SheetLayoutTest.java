package com.thenathe.lightwork.engine.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SheetLayoutTest {
    @Test
    @DisplayName("no texture is on another or on its edge, and all are inside")
    void keepsApart() {
        SheetLayout layout = new SheetLayout(SheetLayout.SMALLEST);
        boolean[][] taken = new boolean[layout.size()][layout.size()];
        Random random = new Random(1);
        int fitted = 0;
        for (int i = 0; i < 300; i++) {
            SheetLayout.Place place = layout.add(16 << random.nextInt(4), 16 << random.nextInt(4));
            if (place == null) {
                continue;
            }
            fitted++;
            for (int y = place.y() - SheetLayout.EDGE; y < place.y() + place.height() + SheetLayout.EDGE; y++) {
                for (int x = place.x() - SheetLayout.EDGE; x < place.x() + place.width() + SheetLayout.EDGE; x++) {
                    assertFalse(taken[y][x], "taken twice: " + x + " " + y);
                    taken[y][x] = true;
                }
            }
        }
        assertTrue(fitted > 100, fitted + " textures");
    }

    @Test
    @DisplayName("a full sheet starts over at twice the size, up to the largest")
    void grows() {
        SheetLayout small = new SheetLayout(SheetLayout.SMALLEST);
        assertNotNull(small.add(64, 64));
        assertEquals(SheetLayout.SMALLEST, small.nextSize());
        assertNull(small.add(SheetLayout.LARGEST_TEXTURE, SheetLayout.LARGEST_TEXTURE));
        assertTrue(small.isFull());
        assertEquals(SheetLayout.SMALLEST * 2, small.nextSize());

        SheetLayout large = new SheetLayout(SheetLayout.LARGEST);
        while (large.add(SheetLayout.LARGEST_TEXTURE, SheetLayout.LARGEST_TEXTURE) != null) {
            assertFalse(large.isFull());
        }
        assertEquals(SheetLayout.LARGEST, large.nextSize());
        assertNotNull(large.add(16, 16), "what is small still fits between");
        assertFalse(SheetLayout.isSmallEnough(16, SheetLayout.LARGEST_TEXTURE + 1));
    }

    @Test
    @DisplayName("a corner of the texture is on the same pixel of the sheet")
    void findsPixels() {
        TextureArea area = new SheetLayout.Place(65, 129, 64, 32).areaOn(1024);
        assertEquals((65 + 16) / 1024f, area.u() + 16 / 64f * area.width());
        assertEquals((129 + 24) / 1024f, area.v() + 24 / 32f * area.height());
    }
}
