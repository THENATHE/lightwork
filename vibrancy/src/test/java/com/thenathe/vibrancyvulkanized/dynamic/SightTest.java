package com.thenathe.vibrancyvulkanized.dynamic;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class SightTest {
    private static final Vec3 PLACE = new Vec3(1.0, 2.0, 3.0);

    private final Sight sight = new Sight();

    private float at(float partialTick, boolean isClear) {
        return sight.to(7, PLACE, partialTick, place -> isClear);
    }

    @Test
    void startsAsItIs() {
        assertEquals(1.0F, at(0.5F, true));
        assertEquals(0.0F, sight.to(8, PLACE, 0.5F, place -> false));
    }

    @Test
    void changesOverAFewTicksWithoutJumps() {
        at(0.0F, true);
        float last = 1.0F;

        for (int tick = 0; tick < 4; tick++) {
            sight.tick(place -> false);
            assertEquals(last, at(0.0F, false), 1.0E-6F);
            last = at(1.0F, false);
            assertEquals(0.75F - tick * 0.25F, last, 1.0E-6F);
        }

        sight.tick(place -> false);
        assertEquals(0.0F, at(1.0F, false));
    }

    @Test
    void looksFromWhereItWasAskedForLast() {
        at(0.0F, true);
        Vec3 moved = PLACE.add(5.0, 0.0, 0.0);
        sight.to(7, moved, 0.0F, place -> true);
        sight.tick(place -> !place.equals(moved));
        assertEquals(0.75F, at(1.0F, true), 1.0E-6F);
    }

    @Test
    void forgetsWhatNobodyAsksAbout() {
        at(0.0F, true);

        for (int tick = 0; tick < 10; tick++) {
            sight.tick(place -> true);
        }

        assertEquals(0.0F, at(0.0F, false), "looked at anew");
    }
}
