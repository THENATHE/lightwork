package com.thenathe.lightwork.lighting.dynamic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class LampWallsTest {
    private static final float REACH = 12.0F;

    private static float left(byte[] walls, double x, double y, double z) {
        float distance = (float) Math.sqrt(x * x + y * y + z * z);
        return LampWalls.passed(LampWalls.distanceTowards(walls, x, y, z), distance, 1.0F);
    }

    @Test
    void nothingIsInTheWayInTheOpen() {
        byte[] walls = LampWalls.measure(0.5, 0.5, 0.5, REACH, (x, y, z) -> false);
        Random random = new Random(1);

        for (int i = 0; i < 1000; i++) {
            assertEquals(1.0F, left(walls, random.nextDouble() * 18 - 9, random.nextDouble() * 18 - 9, random.nextDouble() * 18 - 9));
        }
    }

    @Test
    void aWallKeepsTheLightFromWhatIsBehindIt() {
        // a block thick and three blocks to the east
        byte[] walls = LampWalls.measure(0.5, 0.5, 0.5, REACH, (x, y, z) -> x == 3);

        assertEquals(0.0F, left(walls, 5.0, 0.0, 0.0));
        assertEquals(0.0F, left(walls, 5.0, 1.0, 2.0));
        assertEquals(1.0F, left(walls, -5.0, 1.0, 2.0));
        assertEquals(1.0F, left(walls, 0.0, 6.0, 0.0));
    }

    @Test
    void theWallAndTheFloorThemselvesAreLit() {
        // a floor half a block below, and the wall
        byte[] walls = LampWalls.measure(0.5, 0.5, 0.5, REACH, (x, y, z) -> y < 0 || x == 3);

        for (double z = -8.0; z <= 8.0; z += 0.25) {
            for (double y = -0.5; y <= 6.0; y += 0.25) {
                assertEquals(1.0F, left(walls, 2.5, y, z), 0.01F, "wall at " + y + ", " + z);
            }

            for (double x = -8.0; x <= 2.5; x += 0.25) {
                assertEquals(1.0F, left(walls, x, -0.5, z), 0.01F, "floor at " + x + ", " + z);
            }
        }
    }

    @Test
    void onlyAWallBetweenTwoPlacesKeepsThemApart() {
        LampWalls.Blocks wall = (x, y, z) -> x == 3 && y < 4;
        Vec3 light = new Vec3(0.5, 1.5, 0.5);
        assertTrue(LampWalls.isOpen(light, new Vec3(2.9, 1.5, 0.5), wall));
        assertFalse(LampWalls.isOpen(light, new Vec3(6.5, 1.5, 0.5), wall));
        assertTrue(LampWalls.isOpen(light, new Vec3(6.5, 9.5, 0.5), wall));
        assertTrue(LampWalls.isOpen(new Vec3(3.5, 1.5, 0.5), light, wall));
        assertTrue(LampWalls.isOpen(light, light, wall));
    }

    @Test
    void whatIsStuckInAWallShinesOnTheSideItCameFrom() {
        LampWalls.Blocks wall = (x, y, z) -> x == 0;
        byte[] walls = LampWalls.measure(0.05, 0.5, 0.5, REACH, wall);

        assertEquals(1.0F, left(walls, -4.0, 0.0, 0.0));
        assertEquals(0.0F, left(walls, 4.0, 0.0, 0.0));
    }

    @Test
    void everyDirectionHasItsPlace() {
        Random random = new Random(2);
        boolean[] seen = new boolean[LampWalls.DIRECTIONS];

        for (int i = 0; i < 20000; i++) {
            seen[LampWalls.placeOf(random.nextGaussian(), random.nextGaussian(), random.nextGaussian())] = true;
        }

        for (boolean isSeen : seen) {
            assertTrue(isSeen);
        }
    }
}
