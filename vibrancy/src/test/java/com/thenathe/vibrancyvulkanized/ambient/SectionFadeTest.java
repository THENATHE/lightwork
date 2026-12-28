package com.thenathe.vibrancyvulkanized.ambient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SectionFadeTest {
    private static final float FRAME = 1.0F / 60.0F;

    @Test
    void lightComesInWithoutAStep() {
        var fade = new SectionFade();
        float before = fade.strength();
        assertEquals(0.0F, before);

        while (fade.advance(FRAME)) {
            float strength = fade.strength();
            assertTrue(strength >= before && strength - before < 0.013F, before + " to " + strength);
            before = strength;
        }

        assertEquals(1.0F, before);
        assertTrue(fade.isDone());
    }

    @Test
    void itTakesAsLongAtAnyFrameRate() {
        for (int framesPerSecond : new int[] {20, 60, 240}) {
            var fade = new SectionFade();
            int frames = 0;

            while (fade.advance(1.0F / framesPerSecond)) {
                frames++;
            }

            assertEquals(SectionFade.SECONDS, frames / (float) framesPerSecond, 0.06F);
        }
    }

    @Test
    void aSectionThatLostItsPlaceStartsAgain() {
        var fade = new SectionFade();
        fade.advance(SectionFade.SECONDS);
        fade.restart();
        assertFalse(fade.isDone());
        assertEquals(0.0F, fade.strength());
    }
}
