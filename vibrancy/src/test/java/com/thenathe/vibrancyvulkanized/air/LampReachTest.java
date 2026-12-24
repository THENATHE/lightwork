package com.thenathe.vibrancyvulkanized.air;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LampReachTest {
    private static LampReach follow(TestAir world, int x, int y, int z, double radius) {
        return TestAir.lamp(x, y, z).follow(world.map, radius);
    }

    @Test
    void staysInItsRoom() {
        TestAir world = new TestAir(3).dig(18, 18, 18, 22, 22, 22).dig(24, 18, 18, 28, 22, 22).load();
        LampReach reach = follow(world, 20, 20, 20, 16);

        assertTrue(reach.isReached(22, 22, 22));
        assertFalse(reach.isReached(26, 20, 20));
        assertTrue(reach.touches(1, 1, 1));
        assertFalse(reach.touches(0, 1, 1));
        assertFalse(reach.touches(2, 1, 1));
    }

    /** The air ends at the border, and the wall that is lit is all of the next section that light gets to. */
    @Test
    void countsTheSectionOfAWallBesideTheAir() {
        TestAir world = new TestAir(3).dig(18, 18, 18, 31, 22, 22).load();
        LampReach reach = follow(world, 29, 20, 20, 8);

        assertTrue(reach.touches(2, 1, 1));
        assertFalse(reach.touches(1, 0, 1), "a block of rock is between");
    }

    @Test
    void goesAroundCornersButNoFurtherThanItReaches() {
        TestAir world = new TestAir(3).dig(4, 20, 20, 40, 20, 20).dig(10, 20, 20, 10, 40, 20).load();
        LampReach reach = follow(world, 8, 20, 20, 10);

        assertTrue(reach.isReached(10, 26, 20));
        assertTrue(reach.isReached(18, 20, 20));
        assertFalse(reach.isReached(22, 20, 20));
        assertFalse(reach.touches(2, 1, 1));
    }

    @Test
    void leavesALampThatIsAFullBlockOnEverySide() {
        TestAir world = new TestAir(3).dig(18, 18, 18, 22, 22, 22).dig(24, 18, 18, 28, 22, 22).load();
        LampReach reach = follow(world, 23, 20, 20, 16);

        assertTrue(reach.isReached(20, 20, 20));
        assertTrue(reach.isReached(26, 20, 20));
        assertFalse(reach.isReached(23, 20, 20));
    }

    @Test
    void whatIsNotLoadedIsOpen() {
        TestAir world = new TestAir(1).dig(12, 4, 4, 15, 6, 6).load();
        LampReach reach = follow(world, 14, 5, 5, 16);

        assertTrue(reach.isReached(20, 10, 10));
        assertTrue(reach.touches(1, 0, 0));
        assertTrue(reach.touchesTint(1, 0, 0), "nobody knows what is in there");
    }

    @Test
    void tintCountsOnlyWhereLightGetsTo() {
        TestAir world = new TestAir(3).dig(18, 18, 18, 22, 22, 22).dig(24, 18, 18, 28, 22, 22).tint(26, 18, 20).load();
        assertFalse(follow(world, 20, 20, 20, 16).touchesTint(1, 1, 1), "water behind the wall");

        world.tint(18, 18, 18);
        world.build(1, 1, 1);
        assertTrue(follow(world, 20, 20, 20, 16).touchesTint(1, 1, 1), "water in the room");
    }

    /** A translucent layer on a full block is known by the block it is on, when that is at the border. */
    @Test
    void tintOnTheFaceOfASolidBlockCounts() {
        TestAir world = new TestAir(3).dig(18, 18, 18, 31, 22, 22).tint(32, 20, 20).tint(23, 17, 20).load();

        assertTrue(follow(world, 29, 20, 20, 8).touchesTint(2, 1, 1));
        assertTrue(follow(world, 23, 20, 20, 8).touchesTint(1, 1, 1));
    }

    @Test
    void worksOnBothSidesOfZero() {
        TestAir world = new TestAir(1);
        world.map.add(-1, -1, -1);
        world.map.set(-1, -1, -1, SectionAir.of((x, y, z) -> x < 8), new long[64]);
        LampReach reach = follow(world, -4, -4, -4, 16);

        assertTrue(reach.isReached(-8, -4, -4));
        assertFalse(reach.isReached(-9, -4, -4));
        assertTrue(reach.isReached(3, 3, 3));
    }
}
