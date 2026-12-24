package com.thenathe.vibrancyvulkanized;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.thenathe.vibrancyvulkanized.render.EntityShadowMaps;
import com.thenathe.vibrancyvulkanized.render.RecentPeak;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RecentPeakTest {
    private static final long SECOND = 1_000_000_000L;

    @Test
    @DisplayName("a crowd is remembered for a while and then forgotten")
    void forgetsSlowly() {
        RecentPeak peak = new RecentPeak();
        assertEquals(40, peak.step(40, 0));
        assertEquals(40, peak.step(2, 9 * SECOND));
        assertEquals(40, peak.step(2, 11 * SECOND));
        assertEquals(2, peak.step(2, 22 * SECOND));
        assertEquals(2, peak.step(0, 31 * SECOND));
        assertEquals(2, peak.step(0, 33 * SECOND));
        assertEquals(0, peak.step(0, 44 * SECOND));
    }

    @Test
    @DisplayName("the texture only shrinks when most of it is unused")
    void shrinks() {
        assertEquals(0, EntityShadowMaps.shrunkRows(64, 0));
        assertEquals(8, EntityShadowMaps.shrunkRows(64, 5));
        assertEquals(64, EntityShadowMaps.shrunkRows(64, 30));
        assertEquals(4, EntityShadowMaps.shrunkRows(4, 1));
    }
}
