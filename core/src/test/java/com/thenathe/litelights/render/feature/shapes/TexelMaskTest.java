package com.thenathe.litelights.render.feature.shapes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TexelMaskTest {
    static TexelMask of(String... rows) {
        int width = rows[0].length();
        int[] pixels = new int[width * rows.length];
        for (int y = 0; y < rows.length; y++) {
            for (int x = 0; x < width; x++) {
                pixels[x + y * width] = rows[y].charAt(x) == '#' ? 0xFF123456 : 0x00FFFFFF;
            }
        }
        return TexelMask.of(pixels, width, width, rows.length);
    }

    @Test
    void readsTheAlphaOfTheFirstFrameOnly() {
        TexelMask mask = TexelMask.of(new int[] {0xFF000000, 0x19FFFFFF, 0x1A000000, 0, 0xFF000000, 0xFF000000}, 2, 2, 2);
        assertEquals("#.\n#.\n", mask.toString());
        assertFalse(mask.isDrawn(0, 2));
        assertFalse(mask.isDrawn(-1, 0));
    }

    @Test
    void theFinerOfTwoTexturesDecides() {
        TexelMask both = of("#.", "..").with(of("....", "....", "....", "...#"));
        assertEquals("##..\n##..\n....\n...#\n", both.toString());
        TexelMask mask = of("#.");
        assertSame(mask, mask.with(of("#.")));
    }

    @Test
    void halvingKeepsWhatIsMostlyThere() {
        assertEquals("#.\n.#\n", of("##.#", "##..", "...#", "...#").halved().toString());
        TexelMask odd = of("###");
        assertSame(odd, odd.halved());
        assertTrue(of("..", "..").halved().isEmpty());
    }
}
