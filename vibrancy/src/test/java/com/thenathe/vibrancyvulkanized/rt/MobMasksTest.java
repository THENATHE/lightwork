package com.thenathe.vibrancyvulkanized.rt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.unimi.dsi.fastutil.ints.IntSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MobMasksTest {
    private static final int SUN = AccelerationStructures.MASK_SUN_ENTITIES;
    private static final int BOTH = MobMasks.EVERYONE | SUN;

    private static boolean meets(MobMasks masks, int hiddenByLight, int mob) {
        return (masks.ofLight(IntSet.of(hiddenByLight)) & masks.ofMob(mob, BOTH)) != 0;
    }

    @Test
    @DisplayName("a light meets everyone but whoever carries it")
    void aLightMeetsEveryoneButWhoeverCarriesIt() {
        var masks = new MobMasks();

        for (int entity = 1; entity <= 6; entity++) {
            masks.hide(IntSet.of(entity));
        }

        for (int light = 1; light <= 6; light++) {
            assertTrue(masks.canHide(IntSet.of(light)));

            for (int mob = 1; mob <= 9; mob++) {
                assertEquals(light != mob, meets(masks, light, mob), light + " and " + mob);
            }

            assertTrue((masks.ofLight(IntSet.of()) & masks.ofMob(light, BOTH)) != 0, "a lamp meets all");
        }
    }

    @Test
    @DisplayName("a heap is hidden from its light as a whole")
    void aHeapIsHiddenAsAWhole() {
        var masks = new MobMasks();
        IntSet heap = IntSet.of(3, 4);
        masks.hide(heap);
        masks.hide(IntSet.of(4));

        assertEquals(0, masks.ofLight(heap) & masks.ofMob(3, BOTH));
        assertEquals(0, masks.ofLight(heap) & masks.ofMob(4, BOTH));
        assertTrue(meets(masks, 4, 3));
        assertFalse(meets(masks, 4, 4));
    }

    @Test
    @DisplayName("there are only so many")
    void thereAreOnlySoMany() {
        var masks = new MobMasks();

        for (int entity = 1; entity <= 7; entity++) {
            masks.hide(IntSet.of(entity));
        }

        assertTrue(masks.canHide(IntSet.of(6)));
        assertFalse(masks.canHide(IntSet.of(7)));
        assertTrue(masks.canHide(IntSet.of()));
        assertNotEquals(0, masks.ofMob(1, BOTH) & MobMasks.EVERYONE);
        masks.clear();
        assertFalse(masks.canHide(IntSet.of(1)));
        assertEquals(0xFF, masks.ofMob(1, BOTH));
    }

    @Test
    @DisplayName("the sun hides nobody, and no lamp has its bit")
    void theSunHidesNobody() {
        var masks = new MobMasks();

        for (int entity = 1; entity <= 7; entity++) {
            masks.hide(IntSet.of(entity));
            assertEquals(0, masks.ofLight(IntSet.of(entity)) & SUN);
            assertEquals(SUN, masks.ofMob(entity, BOTH) & SUN);
        }

        assertEquals(SUN, masks.ofMob(1, SUN), "only the sun gets to it");
        assertEquals(0, masks.ofMob(1, MobMasks.EVERYONE) & SUN, "not in the sun");
        assertEquals(0, masks.ofMob(1, 0));
    }
}
