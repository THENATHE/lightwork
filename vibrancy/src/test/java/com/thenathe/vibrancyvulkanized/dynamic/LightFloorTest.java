package com.thenathe.vibrancyvulkanized.dynamic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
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
