package com.thenathe.lightwork.engine.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TinyLayersTest {
    private static final byte NOTHING = 0;
    private static final byte BOTH = TinyLayers.SHIMMER | TinyLayers.DETAILS;

    @Test
    @DisplayName("parts go one after the other as an entity gets smaller")
    void byHeight() {
        // 1000 pixels for a block at one block away, so a 2 block entity is 2000 / distance pixels tall
        assertEquals(NOTHING, TinyLayers.decide(NOTHING, 2, 80, 1000));
        assertEquals(TinyLayers.SHIMMER, TinyLayers.decide(NOTHING, 2, 90, 1000));
        assertEquals(BOTH, TinyLayers.decide(NOTHING, 2, 170, 1000));
    }

    @Test
    @DisplayName("a part comes back a little closer than it goes, so it doesn't flicker")
    void hysteresis() {
        assertEquals(TinyLayers.SHIMMER, TinyLayers.decide(TinyLayers.SHIMMER, 2, 80, 1000));
        assertEquals(NOTHING, TinyLayers.decide(TinyLayers.SHIMMER, 2, 70, 1000));
        assertEquals(BOTH, TinyLayers.decide(BOTH, 2, 150, 1000));
        assertEquals(TinyLayers.SHIMMER, TinyLayers.decide(BOTH, 2, 140, 1000));
    }

    @Test
    @DisplayName("nothing is left out nearby, however small, or before the first frame")
    void near() {
        assertEquals(NOTHING, TinyLayers.decide(BOTH, 0.1f, 20, 100));
        assertEquals(NOTHING, TinyLayers.decide(NOTHING, 2, 500, 0));
    }
}
