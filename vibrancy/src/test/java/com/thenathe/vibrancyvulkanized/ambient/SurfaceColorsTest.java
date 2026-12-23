package com.thenathe.vibrancyvulkanized.ambient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SurfaceColorsTest {
    private static float red(int color) {
        return color >> 16 & 0xFF;
    }

    private static float blue(int color) {
        return color & 0xFF;
    }

    @Test
    @DisplayName("a texture's colour is kept while its brightness becomes that of the map")
    void keepsTheColour() {
        int redConcrete = 0x8E2121;
        int brighter = SurfaceColors.withBrightness(redConcrete, 70);

        assertEquals(70, SurfaceColors.brightness(brighter), 1);
        assertEquals(red(redConcrete) / blue(redConcrete), red(brighter) / blue(brighter), 0.15);
    }

    @Test
    @DisplayName("what would have to be brighter than its colour allows stays darker")
    void doesNotFade() {
        int pure = SurfaceColors.withBrightness(0x800000, 200);

        assertEquals(0xFF0000, pure);
        assertTrue(SurfaceColors.brightness(pure) < 200);
    }

    @Test
    @DisplayName("black reflects nothing")
    void blackStaysBlack() {
        assertEquals(0, SurfaceColors.withBrightness(0, 100));
    }
}
