package com.thenathe.vibrancyvulkanized;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.vibrancyvulkanized.config.IntSetting;
import com.thenathe.vibrancyvulkanized.config.VibrancyOptions;
import com.thenathe.vibrancyvulkanized.render.CubeShadowProjection;
import com.thenathe.vibrancyvulkanized.render.ShadowMapSlots;
import com.thenathe.vibrancyvulkanized.render.ShadowMapSlots.Slot;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ShadowMapSlotsTest {
    private static final int LARGE = 16384;

    private static int fill(ShadowMapSlots slots, int maxTextureSize) {
        int count = 0;

        while (slots.acquire(maxTextureSize) != null) {
            count++;
        }

        return count;
    }

    @Test
    @DisplayName("every light that can keep a map has room for it")
    void thereIsRoomForAll() {
        int most = VibrancyOptions.ALL.stream()
                .filter(setting -> setting.getId().equals("blockLights.raytraced.maxRendered"))
                .mapToInt(setting -> ((IntSetting) setting).atStep(((IntSetting) setting).getSteps()))
                .findFirst().orElseThrow();
        assertTrue(fill(new ShadowMapSlots(), LARGE) >= most * 2 + 100);
    }

    @Test
    @DisplayName("no two lights share a place, and the shader finds each of them")
    void placesAreApart() {
        ShadowMapSlots slots = new ShadowMapSlots();
        Set<Integer> places = new HashSet<>();

        for (Slot slot = slots.acquire(LARGE); slot != null; slot = slots.acquire(LARGE)) {
            int place = slot.packed();
            assertTrue(places.add(place));
            // as in shadow_map.glsl
            assertEquals(slot.page(), place & 7);
            assertEquals(slot.x(), (place >> 3 & 15) * CubeShadowProjection.MAP_WIDTH);
            assertEquals(slot.y(), (place >> 7) * CubeShadowProjection.FACE_SIZE);
            // together with the flags it has to get through a float in one piece
            assertEquals(place << 6 | 63, (int) (float) (place << 6 | 63));
            assertEquals(place << 8 | 255, (int) (float) (place << 8 | 255));
        }

        assertEquals(slots.getUsed(), places.size());
    }

    @Test
    @DisplayName("a place that was given back is the next one to be used")
    void placesAreUsedAgain() {
        ShadowMapSlots slots = new ShadowMapSlots();
        Slot first = slots.acquire(LARGE);
        Slot second = slots.acquire(LARGE);
        slots.release(first);
        assertEquals(first, slots.acquire(LARGE));
        assertEquals(1, second.column());
        assertEquals(2, slots.getUsed());
    }

    @Test
    @DisplayName("an empty page goes once there is enough room without it")
    void emptyPagesGo() {
        ShadowMapSlots slots = new ShadowMapSlots();
        int inFirst = ShadowMapSlots.columns(0) * ShadowMapSlots.rows(0);
        Slot[] taken = new Slot[inFirst + 1];

        for (int i = 0; i < taken.length; i++) {
            taken[i] = slots.acquire(LARGE);
        }

        Slot last = taken[inFirst];
        assertEquals(1, last.page());
        slots.release(last);
        assertFalse(slots.canClose(1), "the first is still full");

        for (int i = 0; i < 16; i++) {
            slots.release(taken[i]);
        }

        assertTrue(slots.canClose(1));
        assertFalse(slots.canClose(0));
        slots.close(1);
        assertEquals(0, slots.acquire(LARGE).page());
    }

    @Test
    @DisplayName("pages that the device can't hold are left out")
    void largePagesAreLeftOut() {
        ShadowMapSlots slots = new ShadowMapSlots();
        assertNotNull(slots.acquire(4096));
        assertTrue(fill(slots, 4096) < fill(new ShadowMapSlots(), LARGE));
        assertNull(new ShadowMapSlots().acquire(1024));
    }

    @Test
    @DisplayName("the last lights of a large page can move to the smaller ones")
    void nearlyEmptyPagesCanBeEmptied() {
        ShadowMapSlots slots = new ShadowMapSlots();
        java.util.List<Slot> large = new java.util.ArrayList<>();
        java.util.List<Slot> small = new java.util.ArrayList<>();

        for (int i = 0; i < 32 + 96 + 100; i++) {
            Slot slot = slots.acquire(LARGE);
            (slot.page() == 2 ? large : small).add(slot);
        }

        assertEquals(100, large.size());
        assertEquals(-1, slots.pageToEmpty());
        large.subList(5, 100).forEach(slots::release);
        assertEquals(-1, slots.pageToEmpty(), "the smaller ones are still full");
        small.subList(0, 40).forEach(slots::release);
        assertEquals(2, slots.pageToEmpty());

        for (Slot slot : large.subList(0, 5)) {
            Slot moved = slots.acquireBelow(2);
            assertTrue(moved.page() < 2);
            slots.release(slot);
        }

        assertTrue(slots.canClose(2));
    }
}
