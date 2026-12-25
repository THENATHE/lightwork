package com.thenathe.litelights.render.material;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SpecularMapTest {
    private static final int IRON = 0xFF00E6C0;
    private static final int STONE = 0xFF000A40;

    @Test
    void aTextureIsMetalWhenMostOfItIs() {
        assertTrue(SpecularMap.isMetal(new int[] {IRON, IRON, IRON, STONE}));
        assertFalse(SpecularMap.isMetal(new int[] {IRON, IRON, STONE, STONE}));
        assertFalse(SpecularMap.isMetal(new int[] {STONE, STONE, STONE, STONE}));
    }

    @Test
    void justBelowTheFirstMetalIsNone() {
        assertFalse(SpecularMap.isMetal(new int[] {0xFF00E5FF}));
    }

    @Test
    void aTextureIsPolishedWhenMostOfItIsSmooth() {
        int marble = 0xFF000AD0;
        assertTrue(SpecularMap.isPolished(new int[] {marble, marble, marble, STONE}));
        assertFalse(SpecularMap.isPolished(new int[] {marble, marble, STONE, STONE}));
    }

    @Test
    void anEmptyImageIsNothing() {
        assertFalse(SpecularMap.isMetal(new int[0]));
        assertFalse(SpecularMap.isPolished(new int[0]));
    }
}
