package com.thenathe.vibrancyvulkanized.air;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

class SectionAirTest {
    @Test
    void emptySectionsAreAllTheSame() {
        assertSame(SectionAir.OPEN, SectionAir.of((x, y, z) -> false));
        assertEquals(1, SectionAir.OPEN.count());
        assertEquals(0, SectionAir.OPEN.pocketAt(4, 5, 6));
        assertSame(SectionAir.of((x, y, z) -> true), SectionAir.of((x, y, z) -> true));
        assertEquals(0, SectionAir.of((x, y, z) -> true).count());
    }

    @Test
    void wallMakesTwoPockets() {
        SectionAir air = SectionAir.of((x, y, z) -> x == 7);

        assertEquals(2, air.count());
        assertEquals(SectionAir.CLOSED, air.pocketAt(7, 1, 1));
        assertEquals(air.pocketAt(0, 0, 0), air.pocketAt(6, 15, 15));
        assertNotEquals(air.pocketAt(0, 0, 0), air.pocketAt(8, 0, 0));
    }

    @Test
    void roomsWithoutAWayOutHaveNumbersOfTheirOwn() {
        SectionAir air = SectionAir.of((x, y, z) -> !(y == 5 && z == 5 && (x == 3 || x == 4 || x == 9)));

        assertEquals(0, air.count());
        assertTrue(air.pocketAt(3, 5, 5) < SectionAir.CLOSED);
        assertEquals(air.pocketAt(3, 5, 5), air.pocketAt(4, 5, 5));
        assertNotEquals(air.pocketAt(3, 5, 5), air.pocketAt(9, 5, 5));
    }

    @Test
    void checkerboardKeepsEveryBlockApart() {
        SectionAir air = SectionAir.of((x, y, z) -> (x + y + z) % 2 == 0);
        int inside = 14 * 14 * 14 / 2;

        assertEquals(16 * 16 * 16 / 2 - inside, air.count());
    }

    @Test
    void rowsSpreadUpToTheNextGap() {
        Random random = new Random(3);

        for (int i = 0; i < 2000; i++) {
            long open = random.nextLong() | random.nextLong() | random.nextLong();
            long blocks = 1L << random.nextInt(64) | 1L << random.nextInt(64);
            long expected = blocks & open;

            for (long last = 0L; last != expected; ) {
                last = expected;
                expected |= (expected << 1 | expected >>> 1) & open;
            }

            assertEquals(expected, OpenRows.spread(blocks, open));
        }
    }
}
