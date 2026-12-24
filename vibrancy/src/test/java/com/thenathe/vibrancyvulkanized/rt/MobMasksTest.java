package com.thenathe.vibrancyvulkanized.rt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MobMasksTest {
    private static final int SUN = AccelerationStructures.MASK_SUN_ENTITIES;
    private static final int BOTH = MobMasks.EVERYONE | SUN;
    /** Mobs that all stand together. */
    private static final IntSet CROWD = IntSet.of(1, 2, 3, 4, 5, 6, 7, 8, 9);
    private static final Object LAMP = new Object();

    private static Object carry(MobMasks masks, IntSet carriers, IntSet reached) {
        Object light = new Object();
        masks.hide(light, carriers, reached);
        return light;
    }

    private static boolean meets(MobMasks masks, Object light, int mob) {
        return (masks.ofLight(light) & masks.ofMob(mob, BOTH)) != 0;
    }

    @Test
    @DisplayName("a light meets everyone but whoever carries it")
    void aLightMeetsEveryoneButWhoeverCarriesIt() {
        var masks = new MobMasks();
        List<Object> lights = new ArrayList<>();

        for (int entity = 1; entity <= 6; entity++) {
            lights.add(carry(masks, IntSet.of(entity), CROWD));
        }

        for (int carrier = 1; carrier <= 6; carrier++) {
            Object light = lights.get(carrier - 1);
            assertTrue(masks.canHide(light, IntSet.of(carrier)));

            for (int mob = 1; mob <= 9; mob++) {
                assertEquals(carrier != mob, meets(masks, light, mob), carrier + " and " + mob);
            }

            assertTrue(meets(masks, LAMP, carrier), "a lamp meets all");
        }
    }

    @Test
    @DisplayName("a heap is hidden from its light as a whole")
    void aHeapIsHiddenAsAWhole() {
        var masks = new MobMasks();
        Object heap = carry(masks, IntSet.of(3, 4), CROWD);
        Object one = carry(masks, IntSet.of(4), CROWD);

        assertFalse(meets(masks, heap, 3));
        assertFalse(meets(masks, heap, 4));
        assertTrue(meets(masks, one, 3));
        assertFalse(meets(masks, one, 4));
    }

    @Test
    @DisplayName("there are only so many for lights that get to each other")
    void thereAreOnlySoMany() {
        var masks = new MobMasks();
        List<Object> lights = new ArrayList<>();

        for (int entity = 1; entity <= 7; entity++) {
            lights.add(carry(masks, IntSet.of(entity), CROWD));
        }

        assertTrue(masks.canHide(lights.get(5), IntSet.of(6)));
        assertFalse(masks.canHide(lights.get(6), IntSet.of(7)));
        assertTrue(masks.canHide(LAMP, IntSet.of()));
        assertNotEquals(0, masks.ofMob(1, BOTH) & MobMasks.EVERYONE);
        masks.clear();
        assertFalse(masks.canHide(lights.getFirst(), IntSet.of(1)));
        assertEquals(0xFF, masks.ofMob(1, BOTH));
    }

    @Test
    @DisplayName("lights share one unless one of them gets to who carries the other")
    void lightsShareOne() {
        var masks = new MobMasks();
        Object here = carry(masks, IntSet.of(1), IntSet.of(1, 2));
        Object there = carry(masks, IntSet.of(5), IntSet.of(5, 6));
        Object between = carry(masks, IntSet.of(6), IntSet.of(6, 2, 1));

        assertEquals(masks.ofLight(here), masks.ofLight(there));
        assertNotEquals(masks.ofLight(here), masks.ofLight(between));
        assertTrue(meets(masks, between, 1));
        assertTrue(meets(masks, there, 6));
        assertFalse(meets(masks, there, 5));
    }

    @Test
    @DisplayName("however many there are, those with one meet all they get to but their own")
    void whoeverHasOneMeetsAllItGetsTo() {
        var random = new Random(40);
        int hiding = 0;

        for (int round = 0; round < 200; round++) {
            var masks = new MobMasks();
            double[] places = random.doubles(16, 0.0, 120.0).toArray();
            List<Object> lights = new ArrayList<>();
            List<IntSet> reached = new ArrayList<>();

            for (double place : places) {
                IntSet near = new IntOpenHashSet();

                for (int mob = 0; mob < places.length; mob++) {
                    if (Math.abs(places[mob] - place) < 9.0) {
                        near.add(mob);
                    }
                }

                reached.add(near);
                lights.add(carry(masks, IntSet.of(lights.size()), near));
            }

            for (int light = 0; light < places.length; light++) {
                if (!masks.canHide(lights.get(light), IntSet.of(light))) {
                    continue;
                }

                hiding++;

                for (int mob : reached.get(light)) {
                    assertEquals(mob != light, meets(masks, lights.get(light), mob));
                }
            }
        }

        assertTrue(hiding > 200 * 15, "nearly all of them have one: " + hiding);
    }

    @Test
    @DisplayName("the sun hides nobody, and no lamp has its bit")
    void theSunHidesNobody() {
        var masks = new MobMasks();

        for (int entity = 1; entity <= 7; entity++) {
            Object light = carry(masks, IntSet.of(entity), CROWD);
            assertEquals(0, masks.ofLight(light) & SUN);
            assertEquals(SUN, masks.ofMob(entity, BOTH) & SUN);
        }

        assertEquals(SUN, masks.ofMob(1, SUN), "only the sun gets to it");
        assertEquals(0, masks.ofMob(1, MobMasks.EVERYONE) & SUN, "not in the sun");
        assertEquals(0, masks.ofMob(1, 0));
    }
}
