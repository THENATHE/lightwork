package com.thenathe.vibrancyvulkanized.dynamic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LightFloorTest {
    /** Dark, with a lamp's light on one side and a wall at x = 3. */
    private static final LightFloor.Blocks ROOM = new LightFloor.Blocks() {
        @Override
        public int lightAt(int x, int y, int z) {
            return Math.max(0, 10 - Math.abs(x + 9));
        }

        @Override
        public boolean isSolid(int x, int y, int z) {
            return x == 3;
        }
    };

    private static Glow torch(double x) {
        return new Glow(x, 0.5, 0.5, x, 0.5, 0.5, 14);
    }

    private static LightFloor filled(Glow light, List<Glow> before, List<Glow> after) {
        var floor = new LightFloor();
        floor.fill(light, ROOM, before, after);
        return floor;
    }

    @Test
    @DisplayName("a light alone leaves what lamps give")
    void aLightAloneLeavesWhatLampsGive() {
        LightFloor floor = filled(torch(0.5), List.of(), List.of());
        assertEquals(10, floor.leftAt(-9, 0, 0));
        assertEquals(6, floor.leftAt(-5, 0, 0));
        assertEquals(0, floor.leftAt(1, 0, 0));
        assertEquals(6, floor.othersAt(-5, 0, 0));
    }

    @Test
    @DisplayName("solid blocks have the light next to them, which the filter reaches into")
    void solidBlocksHaveTheLightNextToThem() {
        LightFloor floor = filled(torch(0.5), List.of(), List.of(torch(4.5)));
        float beside = floor.leftAt(4, 0, 0);
        assertTrue(beside > 10);
        assertTrue(floor.leftAt(3, 0, 0) > 0);
    }

    @Test
    @DisplayName("lights still to come count in full, those before only where they got to")
    void lightsTakeTurns() {
        Glow behindTheWall = torch(5.5);
        // the wall is between this block and the other light
        LightFloor first = filled(torch(0.5), List.of(), List.of(behindTheWall));
        LightFloor second = filled(torch(0.5), List.of(behindTheWall), List.of());
        float level = behindTheWall.levelAt(2.5, 0.5, 0.5);
        assertEquals(level, first.leftAt(2, 0, 0), 1e-3F);
        assertEquals(0, second.leftAt(2, 0, 0));
        assertEquals(level, second.othersAt(2, 0, 0), 1e-3F);
        // and nothing is between it and this one
        assertEquals(behindTheWall.levelAt(4.5, 0.5, 0.5), second.leftAt(4, 0, 0), 1e-3F);
    }

    @Test
    @DisplayName("it has to be made again before the light reaches past its edge")
    void itHasToBeMadeAgainBeforeTheLightReachesPastIt() {
        LightFloor floor = filled(torch(0.5), List.of(), List.of());
        assertTrue(floor.isAround(0.5, 0.5, 0.5));
        assertTrue(floor.isAround(1.0, 0.5, 0.5));
        assertFalse(floor.isAround(2.6, 0.5, 0.5));
        assertFalse(floor.isAround(0.5, -1.6, 0.5));
    }

    @Test
    @DisplayName("only what changes in it makes it out of date")
    void onlyWhatChangesInItMakesItOutOfDate() {
        Glow far = torch(30.5);
        Glow near = torch(8.5);
        LightFloor floor = filled(torch(0.5), List.of(near), List.of(far));
        assertTrue(floor.isUpToDate(List.of(near), List.of(far)));
        assertTrue(floor.isUpToDate(List.of(near), List.of()));
        assertTrue(floor.isUpToDate(List.of(near, far), List.of(torch(-31.5))));
        assertFalse(floor.isUpToDate(List.of(), List.of(near, far)));
        assertFalse(floor.isUpToDate(List.of(torch(8.6)), List.of(far)));

        floor.onChanged(floor.cornerX + LightFloor.SIZE, 0, 0, 40, 0, 0);
        floor.onChanged(0, -40, 0, 0, floor.cornerY - 1, 0);
        assertTrue(floor.isUpToDate(List.of(near), List.of()));
        floor.onChanged(floor.cornerX + LightFloor.SIZE - 1, 0, 0, 40, 0, 0);
        assertFalse(floor.isUpToDate(List.of(near), List.of()));
        floor.fill(torch(0.5), ROOM, List.of(near), List.of());
        assertTrue(floor.isUpToDate(List.of(near), List.of()));
    }

    @Test
    @DisplayName("each light counts as far as it reaches and no further")
    void eachLightCountsAsFarAsItReaches() {
        Random random = new Random(4);

        for (int round = 0; round < 300; round++) {
            Glow own = torch(0.5);
            Glow other = new Glow(random.nextDouble(-20, 20), random.nextDouble(-20, 20), random.nextDouble(-20, 20), 0, 0, 0, random.nextInt(1, 16));
            LightFloor floor = filled(own, List.of(), List.of(other));

            for (int cell = 0; cell < 60; cell++) {
                int x = floor.cornerX + random.nextInt(LightFloor.SIZE);
                int y = floor.cornerY + random.nextInt(LightFloor.SIZE);
                int z = floor.cornerZ + random.nextInt(LightFloor.SIZE);

                if (!ROOM.isSolid(x, y, z)) {
                    assertEquals(Math.max(ROOM.lightAt(x, y, z), other.levelAt(x + 0.5, y + 0.5, z + 0.5)), floor.leftAt(x, y, z), 1e-4F);
                }
            }
        }
    }

    @Test
    @DisplayName("levels are written in sixteenths, layer beside layer")
    void levelsAreWrittenInSixteenths() {
        LightFloor floor = filled(torch(0.5), List.of(), List.of());
        byte[] bytes = floor.write(new byte[LightFloor.BYTES]);
        int index = LightFloor.index(-9 - floor.cornerX, -floor.cornerY, 2 - floor.cornerZ);
        assertEquals(160, bytes[index * 2] & 0xFF);
        assertEquals(160, bytes[index * 2 + 1] & 0xFF);
        assertEquals(LightFloor.SIZE, LightFloor.index(0, 0, 1));
        assertEquals(LightFloor.SIZE * LightFloor.SIZE, LightFloor.index(0, 1, 0));
    }
}
