package com.thenathe.vibrancyvulkanized.air;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

class AirMapTest {
    /** Two rooms in one section with a wall at x = 7. */
    private static TestAir twoRooms() {
        return new TestAir(1).dig(2, 2, 2, 6, 6, 6).dig(8, 2, 2, 12, 6, 6);
    }

    @Test
    void sealedRoomIsLeftOut() {
        TestAir world = twoRooms().load();
        world.settle(3, 3, 3);

        assertTrue(world.isLampSeen(5, 3, 3), "in the same room");
        assertFalse(world.isLampSeen(10, 3, 3), "behind the wall");
    }

    @Test
    void everythingIsSeenBeforeTheFirstAnswer() {
        TestAir world = twoRooms().load();

        assertTrue(world.isLampSeen(10, 3, 3));
    }

    /** A door is no full cube, open or closed, so its blocks are open here. */
    @Test
    void roomWithDoorIsSeen() {
        TestAir world = twoRooms().dig(7, 2, 4, 7, 3, 4).load();
        world.settle(3, 3, 3);

        assertTrue(world.isLampSeen(10, 3, 3));
    }

    @Test
    void oneBlockHoleIsEnough() {
        TestAir world = twoRooms().dig(7, 6, 6, 7, 6, 6).load();
        world.settle(3, 3, 3);

        assertTrue(world.isLampSeen(10, 3, 3));
    }

    /** Nothing gets through the edge that two solid blocks share. */
    @Test
    void roomsThatOnlyShareAnEdgeStayApart() {
        TestAir world = new TestAir(1).dig(2, 2, 2, 5, 5, 5).dig(6, 6, 2, 9, 9, 5).load();
        world.settle(3, 3, 3);

        assertFalse(world.isLampSeen(7, 7, 3));
    }

    @Test
    void lampThatIsAFullBlockCountsForEverySideOfIt() {
        TestAir world = twoRooms().load();
        world.settle(3, 3, 3);

        assertTrue(world.isLampSeen(7, 3, 3), "in the wall between both rooms");
        assertTrue(world.isLampSeen(1, 3, 3), "in the wall of the camera's room");
        assertFalse(world.isLampSeen(13, 3, 3), "in the far wall of the other one");
        assertFalse(world.isLampSeen(4, 12, 12), "all around in rock");
    }

    @Test
    void lightFromAnotherBlockThanTheLampCounts() {
        TestAir world = twoRooms().load();
        world.settle(3, 3, 3);

        assertTrue(new LampAir(8, 3, 3, 6.5, 3.5, 3.5).isConnected(world.map));
        assertFalse(new LampAir(8, 3, 3, 9.5, 3.5, 3.5).isConnected(world.map));
    }

    @Test
    void pocketsJoinAcrossTheBorderOfSections() {
        // the ways from one section to the next at every axis, each a single block
        TestAir world = new TestAir(2)
                .dig(2, 2, 2, 5, 5, 5)
                .dig(5, 3, 3, 26, 3, 3)
                .dig(26, 3, 3, 26, 26, 3)
                .dig(26, 26, 3, 26, 26, 26)
                .dig(2, 20, 2, 6, 24, 6)
                .load();
        world.settle(3, 3, 3);

        assertTrue(world.isLampSeen(26, 26, 26));
        assertFalse(world.isLampSeen(3, 21, 3));
    }

    @Test
    void openBlocksAtABorderThatDontMeetStayApart() {
        TestAir world = new TestAir(2).dig(2, 2, 2, 15, 4, 4).dig(16, 5, 2, 20, 8, 4).load();
        world.settle(3, 3, 3);

        assertFalse(world.isLampSeen(18, 6, 3));
    }

    @Test
    void aSectionNobodyBuiltYetIsOpen() {
        TestAir world = new TestAir(2).dig(2, 2, 2, 15, 4, 4).dig(18, 18, 18, 24, 24, 24).dig(20, 3, 3, 20, 20, 20).load();
        world.settle(3, 3, 3);
        assertFalse(world.isLampSeen(20, 20, 20));

        world.map.add(1, 0, 0);
        world.look(3, 3, 3);
        assertTrue(world.isLampSeen(20, 3, 3), "a lamp in it");
        assertTrue(world.isLampSeen(20, 20, 20), "one that is connected through it");
    }

    @Test
    void theMeshCountsMoreThanTheBlocks() {
        TestAir world = new TestAir(3).dig(18, 18, 18, 24, 24, 24).dig(2, 2, 2, 5, 5, 5).load();
        world.map.add(1, 0, 1);
        AirMap.Section between = world.map.find(1, 0, 1);
        SectionAir solid = SectionAir.of((x, y, z) -> true);

        world.map.setUnbuilt(between, solid);
        world.settle(3, 3, 3);
        assertFalse(world.isLampSeen(20, 20, 20), "rock without a mesh is rock");

        world.map.set(1, 0, 1, SectionAir.OPEN, null);
        world.map.setUnbuilt(between, solid);
        assertTrue(between.air == SectionAir.OPEN);
    }

    @Test
    void anUnloadedNeighbourIsOpenAndConnectsEverythingOutside() {
        // both rooms touch the border of what is loaded, on different sides of it
        TestAir world = new TestAir(3).dig(0, 20, 20, 5, 24, 24).dig(40, 20, 20, 47, 24, 24).dig(20, 20, 20, 24, 24, 24).load();
        world.settle(3, 21, 21);

        assertTrue(world.isLampSeen(42, 21, 21));
        assertFalse(world.isLampSeen(22, 21, 21), "sealed, and touches no border");

        world.map.remove(2, 1, 1);
        world.look(3, 21, 21);
        assertTrue(world.isLampSeen(42, 21, 21), "a lamp in what isn't loaded any more");
    }

    @Test
    void removingASectionOpensWhatIsBesideIt() {
        TestAir world = new TestAir(3).dig(20, 20, 20, 31, 24, 24).dig(34, 20, 20, 36, 24, 24).dig(0, 2, 2, 5, 5, 5).load();
        world.settle(3, 3, 3);
        assertFalse(world.isLampSeen(22, 21, 21));

        world.map.remove(2, 1, 1);
        world.look(3, 3, 3);
        assertTrue(world.isLampSeen(22, 21, 21), "in the next frame");
    }

    @Test
    void cameraInsideABlockSeesEverything() {
        TestAir world = twoRooms().load();
        world.settle(3, 3, 3);
        assertFalse(world.isLampSeen(10, 3, 3));

        world.look(7, 3, 3);
        assertTrue(world.isLampSeen(10, 3, 3));
        assertTrue(world.isLampSeen(4, 12, 12));

        world.look(3, 3, 3);
        assertFalse(world.isLampSeen(10, 3, 3));
    }

    @Test
    void cameraThatIsCloseToABlockCanLookIntoIt() {
        TestAir world = twoRooms().load();
        world.settle(3, 3, 3);

        world.map.update(6.75, 3.4, 3.4, 7.05, 3.6, 3.6, Long.MAX_VALUE / 4);
        assertTrue(world.isLampSeen(10, 3, 3));
    }

    @Test
    void cameraInTheOtherRoomSeesThatOneInTheSameFrame() {
        TestAir world = twoRooms().load();
        world.settle(3, 3, 3);

        world.look(10, 3, 3);
        assertTrue(world.isLampSeen(11, 3, 3));

        world.settle(10, 3, 3);
        assertFalse(world.isLampSeen(3, 3, 3));
    }

    @Test
    void cameraOutsideOfTheWorldSeesWhatIsOpenToTheOutside() {
        TestAir world = new TestAir(1).dig(0, 2, 2, 4, 4, 4).dig(8, 2, 2, 12, 4, 4).load();
        world.settle(3, 100, 3);

        assertTrue(world.isLampSeen(2, 3, 3));
        assertFalse(world.isLampSeen(10, 3, 3));
    }

    @Test
    void brokenWallCountsInTheSameFrame() {
        TestAir world = new TestAir(3).dig(2, 2, 2, 6, 6, 6).dig(8, 2, 2, 40, 6, 6).dig(40, 2, 2, 40, 40, 2).load();
        world.settle(3, 3, 3);
        assertFalse(world.isLampSeen(40, 40, 2));

        world.dig(7, 3, 3, 7, 3, 3);
        world.buildAt(7, 3, 3);
        world.look(3, 3, 3);
        assertTrue(world.isLampSeen(10, 3, 3));
        assertTrue(world.isLampSeen(40, 40, 2), "however far it goes on");
    }

    @Test
    void closedWallCountsAfterAWhile() {
        TestAir world = twoRooms().dig(7, 3, 3, 7, 3, 3).load();
        world.settle(3, 3, 3);
        assertTrue(world.isLampSeen(10, 3, 3));

        world.fill(7, 3, 3);
        world.buildAt(7, 3, 3);
        world.settle(3, 3, 3);
        assertFalse(world.isLampSeen(10, 3, 3));
    }

    /** Whatever changes, in whatever order and however little time there is, nothing that connects is ever left out. */
    @Test
    void neverLeavesOutWhatConnects() {
        Random random = new Random(5);

        for (int round = 0; round < 5; round++) {
            TestAir world = new TestAir(3);

            for (int i = 0; i < 48 * 48 * 48; i++) {
                // around where caves begin to connect through a whole world
                if (random.nextFloat() < 0.31F) {
                    world.dig(i % 48, i / 48 % 48, i / 2304, i % 48, i / 48 % 48, i / 2304);
                }
            }

            world.dig(20, 20, 20, 21, 21, 21).load();
            Set<BlockPos> connected = Set.of();

            for (int frame = 0; frame < 60; frame++) {
                for (int change = random.nextInt(3); change > 0; change--) {
                    int x = random.nextInt(48);
                    int y = random.nextInt(48);
                    int z = random.nextInt(48);

                    if (random.nextBoolean()) {
                        world.dig(x, y, z, x, y, z);
                    } else if (x < 20 || x > 21) {
                        world.fill(x, y, z);
                    }

                    world.buildAt(x, y, z);
                }

                // hardly any time, so that most frames end in the middle
                world.map.update(20.4, 20.4, 20.4, 20.6, 20.6, 20.6, 1L);
                connected = connectedTo(world, new BlockPos(20, 20, 20));

                for (BlockPos pos : connected) {
                    assertTrue(world.isLampSeen(pos.getX(), pos.getY(), pos.getZ()), () -> "left out " + pos);
                }
            }

            world.settle(20, 20, 20);
            int seen = 0;

            for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 47, 47, 47)) {
                if (world.isOpen(pos.getX(), pos.getY(), pos.getZ()) && world.isLampSeen(pos.getX(), pos.getY(), pos.getZ())) {
                    seen++;
                }
            }

            assertEquals(connected.size(), seen, "in the end it is exact");
        }
    }

    /** One block after another, with everything outside as one. */
    private static Set<BlockPos> connectedTo(TestAir world, BlockPos start) {
        Set<BlockPos> found = new HashSet<>(Set.of(start));
        ArrayDeque<BlockPos> waiting = new ArrayDeque<>(found);
        boolean isOutside = false;

        while (!waiting.isEmpty()) {
            BlockPos pos = waiting.pop();

            for (Direction side : Direction.values()) {
                BlockPos next = pos.relative(side);

                if (world.isInside(next.getX(), next.getY(), next.getZ())) {
                    if (world.isOpen(next.getX(), next.getY(), next.getZ()) && found.add(next)) {
                        waiting.add(next);
                    }
                } else if (!isOutside) {
                    isOutside = true;

                    for (BlockPos edge : BlockPos.betweenClosed(0, 0, 0, 47, 47, 47)) {
                        boolean isAtEdge = Math.min(edge.getX(), Math.min(edge.getY(), edge.getZ())) == 0
                                || Math.max(edge.getX(), Math.max(edge.getY(), edge.getZ())) == 47;

                        if (isAtEdge && world.isOpen(edge.getX(), edge.getY(), edge.getZ()) && found.add(edge.immutable())) {
                            waiting.add(edge.immutable());
                        }
                    }
                }
            }
        }

        return found;
    }
}
