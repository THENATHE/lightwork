package com.thenathe.litelights.render.feature.shapes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MacePartsTest {
    /** A block turned by 45 degrees on a stick, about as the game's mace. */
    private static final String[] MACE = {
        ".........##.....",
        "........####.##.",
        ".......########.",
        "......########..",
        ".....##########.",
        ".....###########",
        "......##########",
        ".......########.",
        "......########..",
        ".....###.####...",
        "....###...##....",
        "...###..........",
        "..###...........",
        "####............",
        "###.............",
        "###.............",
    };

    @Test
    void findsTheHeadOnItsHandle() {
        MaceParts parts = MaceParts.of(TexelMaskTest.of(MACE));
        assertNotNull(parts);
        assertEquals(10.5F / 16.0F, parts.across(), 0.04F);
        assertEquals(5.5F / 16.0F, parts.down(), 0.04F);
        assertEquals(8.5F / 16.0F, parts.size(), 0.06F);
        assertEquals(2.1F / 16.0F, parts.handleWidth(), 0.05F);
        assertTrue(parts.handle().isDrawn(0, 15));
        assertTrue(parts.handle().isDrawn(6, 9), "the handle goes on a little into the head");
        assertFalse(parts.handle().isDrawn(10, 5));
        assertFalse(parts.handle().isDrawn(6, 5));
    }

    @Test
    void aFinerPictureOfTheSameHasTheSameParts() {
        String[] finer = new String[MACE.length * 2];
        for (int row = 0; row < finer.length; row++) {
            finer[row] = MACE[row / 2].replace("#", "##").replace(".", "..");
        }
        MaceParts coarse = MaceParts.of(TexelMaskTest.of(MACE));
        MaceParts fine = MaceParts.of(TexelMaskTest.of(finer));
        assertNotNull(coarse);
        assertNotNull(fine);
        assertEquals(coarse.across(), fine.across(), 0.04F);
        assertEquals(coarse.size(), fine.size(), 0.06F);
        assertEquals(coarse.handleWidth(), fine.handleWidth(), 0.05F);
    }

    @Test
    void whatHasNoHeadStaysAPicture() {
        assertNull(MaceParts.of(TexelMaskTest.of("...#", "..#.", ".#..", "#...")), "a stick");
        assertNull(MaceParts.of(TexelMaskTest.of("####", "####", "####", "####")), "a block without a handle");
        assertNull(MaceParts.of(TexelMaskTest.of("....", "....", "....", "....")));
        assertNull(MaceParts.of(TexelMaskTest.of("##", "##", "##")), "an animation or a picture that isn't square");
    }
}
