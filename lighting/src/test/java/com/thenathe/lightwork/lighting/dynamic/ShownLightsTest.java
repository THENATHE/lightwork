package com.thenathe.lightwork.lighting.dynamic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import com.thenathe.lightwork.lighting.BlockLightType;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class ShownLightsTest {
    private static final BlockLightType.Raytraced.Info FIRE = new BlockLightType.Raytraced.Info(new Vector3f(1.0F), 10.0F, new Vector3f(), 0.0F);

    private static Shiner at(double x, double y, double z) {
        Shiner shiner = new Shiner(FIRE, 0);
        shiner.place(x, y, z, 15);
        return shiner;
    }

    @Test
    void everyOneOfThousandsShines() {
        Random random = new Random(3);
        List<Shiner> shiners = new ArrayList<>();

        for (int i = 0; i < 3000; i++) {
            shiners.add(at(random.nextDouble() * 200 - 100, random.nextDouble() * 20 - 60, random.nextDouble() * 200 - 100));
        }

        ShownLights shown = ShownLights.NONE.with(shiners);

        for (Shiner shiner : shiners) {
            assertEquals(15.0F, shown.levelAt(shiner.x(), shiner.y(), shiner.z()));
        }

        for (int i = 0; i < 1000; i++) {
            double x = random.nextDouble() * 220 - 110;
            double z = random.nextDouble() * 220 - 110;
            float brightest = 0.0F;

            for (Shiner shiner : shiners) {
                float distance = (float) Math.sqrt((x - shiner.x()) * (x - shiner.x()) + (-50 - shiner.y()) * (-50 - shiner.y()) + (z - shiner.z()) * (z - shiner.z()));
                brightest = Math.max(brightest, 15.0F - distance * Glow.FALLOFF);
            }

            assertEquals(brightest, shown.levelAt(x, -50, z), 1.0E-3F);
        }
    }

    @Test
    void aMobIsFoundByTheLightThatReachesIt() {
        ShownLights shown = ShownLights.NONE.with(List.of(at(0.5, 0.5, 0.5), at(60.5, 0.5, 0.5)));
        AABB mob = new AABB(-0.3, 0.0, -0.3, 0.3, 1.8, 0.3);
        assertTrue(shown.reachesUnshadowed(mob.move(9.0, 0.0, 0.0)));
        assertTrue(shown.reachesUnshadowed(mob.move(55.0, 0.0, 6.0)));
        assertFalse(shown.reachesUnshadowed(mob.move(12.0, 0.0, 0.0)));
        assertFalse(shown.reachesUnshadowed(mob.move(30.0, 0.0, 0.0)));
        assertFalse(ShownLights.NONE.reachesUnshadowed(mob));
    }

    @Test
    void nothingShinesWithoutAnyLight() {
        for (int x = -200; x < 200; x += 8) {
            assertEquals(0.0F, ShownLights.NONE.levelAt(x, 64.0, -x));
        }
    }

    @Test
    void theNextGridAfterNoLightIsNotTakenForTheOldOne() {
        ShownLights before = ShownLights.NONE.with(List.of(at(0.5, 0.5, 0.5)));
        ShownLights after = ShownLights.NONE.with(List.of(at(0.5, 0.5, 0.5)));
        assertNotEquals(before.version(), after.version());
        assertNotEquals(ShownLights.NONE.version(), after.version());
    }

    @Test
    void theGridStaysUntilOneHasMovedFar() {
        Shiner first = at(0.5, 0.5, 0.5);
        Shiner second = at(30.5, 0.5, 0.5);
        ShownLights shown = ShownLights.NONE.with(List.of(first, second));
        first.place(1.2, 0.5, 0.5, 15);
        ShownLights nearby = shown.with(List.of(first, second));
        assertEquals(shown.version(), nearby.version());
        assertEquals(15.0F, nearby.levelAt(1.2, 0.5, 0.5));

        first.place(9.5, 0.5, 0.5, 15);
        ShownLights further = nearby.with(List.of(first, second));
        assertNotEquals(nearby.version(), further.version());
        assertEquals(15.0F, further.levelAt(9.5, 0.5, 0.5));
        assertNotEquals(further.version(), further.with(List.of(second)).version());
    }
}
