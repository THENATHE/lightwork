package com.thenathe.litelights.overlays.continuity;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class OverlayLiftTest {
    /** Four bands, four inner corners and four steps. */
    private static final int MOST_PIECES = 12;
    /** RAY_OFFSET in vibrancy:traced_terrain.glsl. */
    private static final float RAY_OFFSET = 0.003f;
    /** Sodium keeps positions in 20 bits over 32 blocks. */
    private static final float SODIUM_STEP = 32.0f / (1 << 20);

    @Test
    @DisplayName("pieces on a face lie apart in Sodium's vertices, and below where rays start")
    void liftFitsBetween() {
        assertTrue(VarietyProcessor.LIFT >= 4 * SODIUM_STEP);
        assertTrue(MOST_PIECES * VarietyProcessor.LIFT < RAY_OFFSET);
    }
}
