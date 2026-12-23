package com.thenathe.vibrancyvulkanized.ambient;

import static com.thenathe.vibrancyvulkanized.ambient.TestWorld.MAX;
import static com.thenathe.vibrancyvulkanized.ambient.TestWorld.MIN;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class BounceLightTest {
    private static final float SLOPE = (float) Math.sqrt(0.5F);

    private final VoxelSun noon = new VoxelSun(0.0F, 1.0F, 0.0F, 1.0F, 1.0F, 1.0F);
    /** Shines through openings on the low x side. */
    private final VoxelSun morning = new VoxelSun(-SLOPE, SLOPE, 0.0F, 1.0F, 1.0F, 1.0F);

    private static TestWorld room() {
        return room(12);
    }

    /** Solid stone with a room cut into it, floor at 0. It starts at 2 along both axes and ends at {@code toX} and 12. */
    private static TestWorld room(int toX) {
        var world = new TestWorld();
        world.fillLayers(MIN, MAX, TestWorld.STONE);
        world.fill(2, toX, 0, 3, 2, 12, VoxelKind.AIR);
        return world;
    }

    @Test
    @DisplayName("a lamp around the corner lights the wall that can see its light")
    void lampLightsAroundTheCorner() {
        TestWorld world = room();
        // a corridor that leaves the room and turns
        world.fill(13, 20, 0, 2, 5, 6, VoxelKind.AIR);
        world.fill(19, 20, 0, 2, 7, 16, VoxelKind.AIR);
        world.set(15, 0, 5, TestWorld.LAMP);
        world.putAll();
        world.solve(false, true);

        float near = world.bounce(20, 0, 8);
        float far = world.bounce(20, 0, 14);
        assertTrue(near > 0.01F, "" + near);
        assertTrue(far < near, far + " " + near);
    }

    @Test
    @DisplayName("nothing gets into a sealed room")
    void nothingGetsIntoSealedRoom() {
        TestWorld world = room();
        world.fill(14, 24, 0, 3, 2, 12, VoxelKind.AIR); // behind a wall of one block
        world.set(11, 1, 7, TestWorld.LAMP);
        world.putAll();
        world.solve(true, true);

        assertTrue(world.bounce(8, 0, 7) > 0.02F);

        for (int x = 14; x <= 24; x++) {
            for (int y = 0; y <= 3; y++) {
                for (int z = 2; z <= 12; z++) {
                    String place = x + " " + y + " " + z;
                    assertEquals(0.0F, world.bounce(x, y, z), place);
                    assertEquals(0.0F, world.blockLight(x, y, z), place);
                }
            }
        }
    }

    @Test
    @DisplayName("light takes the colour of the surface")
    void lightTakesTheColourOfTheSurface() {
        TestWorld world = room();
        world.fill(1, 1, 0, 3, 2, 12, TestWorld.RED);
        world.set(4, 1, 7, TestWorld.LAMP);
        world.putAll();
        world.solve(false, true);

        float near = rednessAt(world, 2);
        assertTrue(near > 1.2F, "" + near);
        assertTrue(near > rednessAt(world, 11));
    }

    private static float rednessAt(TestWorld world, int x) {
        return world.bounce(x, 0, 11, 0) / world.bounce(x, 0, 11, 1);
    }

    @Test
    @DisplayName("the sun bounces into a dark room")
    void sunBouncesIntoDarkRoom() {
        TestWorld world = room();
        world.fill(MIN, 1, 0, MAX, MIN, MAX, VoxelKind.AIR);
        world.fill(1, 1, 0, 3, MIN, MAX, TestWorld.STONE);
        world.fill(1, 1, 0, 2, 6, 8, VoxelKind.AIR);
        world.setSky((x, y, z) -> {
            if (y < 0) {
                return 0;
            }

            if (x < 1) {
                return 15;
            }

            if (x == 1 && z >= 6 && z <= 8 && y < 3) {
                return 14;
            }

            return x >= 2 && x <= 12 && y < 4 && z >= 2 && z <= 12 ? 10 : 0;
        });
        world.putAll();
        world.solve(false, true, morning);

        // the ceiling sees the sunlit floor, which can't see itself
        float inside = world.bounce(5, 3, 7);
        assertTrue(inside > 0.01F, "" + inside);
        // and passes some of it back to the rest of the floor
        float floor = world.bounce(5, 0, 7);
        assertTrue(floor > 0.0F && floor < inside, "" + floor);

        // and stops when the doorway is closed
        world.fill(1, 1, 0, 2, 6, 8, TestWorld.STONE);
        world.putAll();
        world.settle();
        assertEquals(0.0F, world.bounce(5, 3, 7));
    }

    @Test
    @DisplayName("open ground gets nothing from itself")
    void openGroundGetsNothingFromItself() {
        var world = new TestWorld();
        world.fillLayers(MIN, -1, TestWorld.STONE);
        world.setSky((x, y, z) -> y < 0 ? 0 : 15);
        world.putAll();
        world.solve(false, true, noon);
        assertEquals(0.0F, world.bounce(8, 0, 8));

        // but a wall gets some from the ground
        world.fill(8, 8, 0, 4, 0, 15, TestWorld.STONE);
        world.putAll();
        world.settle();
        assertTrue(world.bounce(7, 1, 8) > 0.05F, () -> "" + world.bounce(7, 1, 8));
    }

    @Test
    @DisplayName("corners get less than the middle of a floor")
    void cornersGetLessThanTheMiddle() {
        TestWorld world = room();
        world.set(7, 3, 7, TestWorld.LAMP);
        world.putAll();
        world.solve(false, true);
        assertTrue(world.bounce(2, 3, 2) < world.bounce(6, 3, 6));
    }

    @Test
    @DisplayName("a removed lamp takes its light with it")
    void removedLampTakesItsLightWithIt() {
        TestWorld world = room();
        world.putAll();
        world.solve(true, true);
        assertEquals(0.0F, world.bounce(8, 0, 7));

        world.set(4, 1, 7, TestWorld.LAMP);
        world.put(0, 0, 0);
        world.settle();
        assertTrue(world.bounce(8, 0, 7) > 0.01F);

        world.set(4, 1, 7, VoxelKind.AIR);
        world.put(0, 0, 0);
        world.settle();
        assertEquals(0.0F, world.bounce(8, 0, 7));
        assertEquals(0.0F, world.blockLight(8, 0, 7));
    }

    @Test
    @DisplayName("sections agree where they meet")
    void sectionsAgreeWhereTheyMeet() {
        TestWorld world = room(24);
        world.set(13, 1, 7, TestWorld.LAMP);
        world.putAll();
        world.solve(false, true);

        for (int z = 2; z <= 12; z++) {
            assertEquals(world.bounce(15, 0, z), world.bounceFrom(1, 0, 0, 15, 0, z), "" + z);
            assertEquals(world.bounce(16, 0, z), world.bounceFrom(0, 0, 0, 16, 0, z), "" + z);
        }
    }

    /** A room with a red wall and a lamp, whose window lets the morning sun in. */
    private static TestWorld litRoom() {
        TestWorld world = room();
        world.fill(MIN, 0, 0, MAX, MIN, MAX, VoxelKind.AIR);
        world.fill(1, 1, 0, 2, 6, 8, VoxelKind.AIR);
        world.fill(13, 13, 0, 3, 2, 12, TestWorld.RED);
        world.set(10, 1, 4, TestWorld.LAMP);
        world.setSky((x, y, z) -> y < 0 ? 0 : x < 1 ? 15 : x < 13 && y < 4 ? 10 : 0);
        world.putAll();
        return world;
    }

    @Test
    @DisplayName("what the default gives stays the same byte for byte")
    void theDefaultStaysTheSame() {
        TestWorld world = litRoom();
        world.solve(false, true, morning);
        assertEquals(1_407_043_082L, world.bounceFingerprint());
    }

    @Test
    @DisplayName("numbers out of range are brought back into it")
    void numbersOutOfRangeAreLimited() {
        assertEquals(new BounceQuality(96, 2), BounceQuality.fromSettings());
        assertEquals(new BounceQuality(24, 1), new BounceQuality(-5, 0));
        assertEquals(new BounceQuality(384, 4), new BounceQuality(100_000, 100));
        assertEquals(96, new BounceQuality(100, 2).rays());

        for (int rays = 0; rays <= 500; rays++) {
            assertEquals(0, new BounceQuality(rays, 2).rays() % (BounceLight.COARSE_STEP * 8));
        }
    }

    @Test
    @DisplayName("the least and the most rays and bounces keep to the same rules")
    void extremesKeepToTheSameRules() {
        for (int rays : new int[] {BounceQuality.MIN_RAYS, 96, BounceQuality.MAX_RAYS}) {
            for (int bounces = 1; bounces <= BounceQuality.MAX_BOUNCES; bounces++) {
                TestWorld world = room();
                world.fill(14, 24, 0, 3, 2, 12, VoxelKind.AIR); // behind a wall of one block
                world.set(11, 1, 7, TestWorld.LAMP);
                world.quality = new BounceQuality(rays, bounces);
                world.putAll();
                world.solve(false, true);
                String name = world.quality.toString();
                assertTrue(world.bounce(5, 0, 7) > 0.0F, name);
                assertEquals(0.0F, world.bounce(14, 0, 7), name);
                assertEquals(0.0F, world.bounce(20, 1, 7), name);

                world.putAll();
                world.settle();
                assertEquals(List.of(), world.results, name);
            }
        }
    }

    @Test
    @DisplayName("light gets further with every bounce")
    void lightGetsFurtherWithEveryBounce() {
        float last = 0.0F;

        for (int bounces = 1; bounces <= BounceQuality.MAX_BOUNCES; bounces++) {
            TestWorld world = litRoom();
            world.quality = new BounceQuality(96, bounces);
            world.solve(false, true, morning);
            float now = world.bounce(3, 0, 11);
            assertTrue(now > last, bounces + ": " + now + " after " + last);
            last = now;
        }
    }

    @Test
    @DisplayName("changing rays and bounces ends where it would have started")
    void changingTheQualityEndsWhereItWouldHaveStarted() {
        TestWorld world = litRoom();
        world.solve(false, true, morning);

        for (BounceQuality quality : List.of(new BounceQuality(96, 4), new BounceQuality(96, 1), new BounceQuality(384, 3),
                new BounceQuality(24, 3), new BounceQuality(96, 2))) {
            world.quality = quality;
            // interrupted by another change before it is done
            world.solver.setOptions(new AmbientOptions(false, true, 1.0F, 1.0F, morning, new BounceQuality(48, 4)));
            world.solver.step();
            world.solve(false, true, morning);

            TestWorld fresh = litRoom();
            fresh.quality = quality;
            fresh.solve(false, true, morning);
            assertEquals(fresh.bounceFingerprint(), world.bounceFingerprint(), quality.toString());
        }
    }

    @Test
    @DisplayName("the most bounces don't cut off the light in a white room")
    void theMostBouncesDoNotCutOffAWhiteRoom() {
        var world = new TestWorld();
        world.fillLayers(MIN, MAX, TestWorld.solid(0xE8E8E8));
        world.fill(2, 24, 0, 3, 2, 24, VoxelKind.AIR);
        world.set(13, 1, 13, TestWorld.LAMP);
        world.putAll();
        world.quality = new BounceQuality(96, BounceQuality.MAX_BOUNCES);
        world.solve(false, true);
        float middle = world.bounce(12, 0, 12);
        assertTrue(middle > 0.35F, "too dark to tell: " + middle);
        assertTrue(middle < world.quality.brightest() * 0.99F, "" + middle);
    }

    @Test
    @DisplayName("each further bounce needs 8 KB for a section and 72 bytes for a lit block")
    void memoryGrowsWithTheBounces() {
        var values = new float[5 * Face.COUNT * 3];
        assertEquals(8192 + 5 * 72, new LitSurfaces(new short[VoxelSection.CELLS], values).bytes());
        assertEquals(0, LitSurfaces.DARK.bytes());

        long last = 0;

        for (int bounces = 1; bounces <= BounceQuality.MAX_BOUNCES; bounces++) {
            TestWorld world = litRoom();
            world.quality = new BounceQuality(24, bounces);
            world.solve(false, true, morning);
            long bytes = world.solver.surfaceBytes();
            // every block next to a surface at most, in each of the sections
            long most = 125L * (8192 + VoxelSection.CELLS * 72);
            assertTrue(bytes > last && bytes - last <= most, bounces + ": " + bytes);
            last = bytes;

            // and all of it is given back
            world.quality = new BounceQuality(24, 1);
            world.solve(false, true, morning);
            assertTrue(world.solver.surfaceBytes() <= most);
        }
    }

    @Test
    @DisplayName("light looks the same when the brightest one changes")
    void rescaledLightLooksTheSame() {
        byte[] scaled = AmbientTile.rescale(new byte[] {60, (byte) 200, (byte) 255, -1, 0, 1, 2, 0}, 0.3F, 0.4F);
        assertArrayEquals(new byte[] {45, (byte) 150, (byte) 191, -1, 0, 1, 2, 0}, scaled);
        assertArrayEquals(new byte[] {60, (byte) 200, (byte) 240, -1}, AmbientTile.rescale(new byte[] {45, (byte) 150, (byte) 180, -1}, 0.4F, 0.3F));
    }

    @Test
    @DisplayName("light that is too bright to be stored keeps its colour")
    void tooBrightLightKeepsItsColour() {
        var tile = new byte[8];
        AmbientTile.putBounce(tile, 4, 0.12F, 0.36F, 0.6F, 0.3F);
        assertArrayEquals(new byte[] {0, 0, 0, 0, 51, (byte) 153, (byte) 255, 0}, tile);
        AmbientTile.putBounce(tile, 4, 0.0F, 0.18F, 0.3F, 0.3F);
        assertArrayEquals(new byte[] {0, 0, 0, 0, 0, (byte) 153, (byte) 255, 0}, tile);
        assertArrayEquals(new byte[] {45, (byte) 150, (byte) 255, -1}, AmbientTile.rescale(new byte[] {45, (byte) 150, (byte) 255, -1}, 0.4F, 0.3F));
    }

    @Test
    @DisplayName("a wall in front of a coloured floor in bright sun keeps the floor's colour")
    void brightSunKeepsTheColourOfTheFloor() {
        TestWorld world = new TestWorld();
        world.fillLayers(MIN, -1, TestWorld.solid(0xC04020));
        world.fill(8, 9, 0, 8, MIN, MAX, TestWorld.STONE);
        world.setSky((x, y, z) -> y < 0 || x == 8 && y <= 8 || x == 9 && y <= 8 ? 0 : 15);
        world.putAll();
        world.solve(false, true, noon);
        float redness = world.bounce(7, 2, 7, 0) / world.bounce(7, 2, 7, 1);

        world.solve(false, true, new VoxelSun(0.0F, 1.0F, 0.0F, 40.0F, 40.0F, 40.0F));
        assertEquals(world.quality.brightest(), world.bounce(7, 2, 7), "not as bright as can be stored");
        assertEquals(redness, world.bounce(7, 2, 7, 0) / world.bounce(7, 2, 7, 1), redness * 0.05F);
    }

    @Test
    @DisplayName("nothing is worked out again unless it has to be")
    void nothingIsWorkedOutAgainWithoutNeed() {
        TestWorld world = room();
        world.set(4, 1, 7, TestWorld.LAMP);
        world.putAll();
        world.solve(true, true);

        world.putAll();
        world.settle();
        assertEquals(List.of(), world.results);
    }
}
