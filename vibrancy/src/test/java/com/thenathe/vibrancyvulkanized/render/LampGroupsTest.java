package com.thenathe.vibrancyvulkanized.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LampGroupsTest {
    private static final LampGroups.Sight OPEN = (from, to) -> true;

    private static LampGroups.Lamp torch(double x, double y, double z) {
        return new LampGroups.Lamp(new Vec3(x + 0.5, y + 0.7, z + 0.5), 14.0F, LampGroups.Sharing.WITH_LAMPS);
    }

    @Test
    void everyLampIsAloneWithoutSharing() {
        List<LampGroups.Lamp> lamps = List.of(torch(0, 0, 0), torch(1, 0, 0));
        assertEquals(List.of(List.of(0), List.of(1)), LampGroups.of(lamps, 1, OPEN));
    }

    @Test
    void theOneNearestTheMiddleGoesFirst() {
        List<LampGroups.Lamp> lamps = List.of(torch(0, 0, 0), torch(3, 0, 3), torch(1, 0, 2));
        assertEquals(List.of(List.of(2, 0, 1)), LampGroups.of(lamps, 4, OPEN));
    }

    @Test
    void cubesAreThoseOfTheWorldAlsoBelowZero() {
        // 3 and 4 are neighbours in two cubes, and so are -1 and 0, while -4 and -1 are in one
        List<LampGroups.Lamp> lamps = List.of(torch(3, 0, 0), torch(4, 0, 0), torch(-1, 0, 0), torch(-4, 0, 0));
        assertEquals(List.of(List.of(0), List.of(1), List.of(2, 3)), sortedWithin(LampGroups.of(lamps, 4, OPEN)));
        // one above the other as well
        assertEquals(2, LampGroups.of(List.of(torch(0, 3, 0), torch(0, 4, 0)), 4, OPEN).size());
    }

    @Test
    void aWallBetweenThemKeepsLampsApart() {
        LampGroups.Sight wall = (from, to) -> from.x < 2.0 == to.x < 2.0;
        List<LampGroups.Lamp> lamps = List.of(torch(0, 0, 0), torch(1, 0, 1), torch(2, 0, 0), torch(3, 0, 1));
        assertEquals(Set.of(Set.of(0, 1), Set.of(2, 3)), asSets(LampGroups.of(lamps, 4, wall)));
    }

    @Test
    void lampsThatFillTheirBlockAreAloneAndTorchesDontShareWithGlowstone() {
        List<LampGroups.Lamp> lamps = List.of(
                torch(0, 0, 0),
                new LampGroups.Lamp(new Vec3(1.5, 0.5, 0.5), 15.0F, LampGroups.Sharing.WITH_NONE),
                torch(1, 0, 1),
                new LampGroups.Lamp(new Vec3(2.5, 0.5, 0.5), 15.0F, LampGroups.Sharing.WITH_NONE),
                new LampGroups.Lamp(new Vec3(0.5, 1.45, 2.5), 15.0F, LampGroups.Sharing.WITH_SHADOWS_ONLY),
                new LampGroups.Lamp(new Vec3(3.5, 1.45, 2.5), 15.0F, LampGroups.Sharing.WITH_SHADOWS_ONLY));
        // in the order of the first of each: lamps have to stay before what only casts shadows
        assertEquals(List.of(List.of(0, 2), List.of(1), List.of(3), List.of(4, 5)), sortedWithin(LampGroups.of(lamps, 4, OPEN)));
    }

    @Test
    void theGroupsDoNotDependOnTheOrderTheLampsComeIn() {
        Random random = new Random(7);
        List<LampGroups.Lamp> lamps = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            lamps.add(torch(random.nextInt(24) - 12, random.nextInt(8), random.nextInt(24) - 12));
        }
        Set<List<Vec3>> expected = firstAndRest(lamps);
        for (int i = 0; i < 5; i++) {
            Collections.shuffle(lamps, random);
            assertEquals(expected, firstAndRest(lamps));
        }
    }

    @Test
    void aBlockThatChangesGroupsIsNeverTooFarAwayForIt() {
        Random random = new Random(11);
        int split = 0;
        for (int trial = 0; trial < 4000; trial++) {
            List<LampGroups.Lamp> lamps = new ArrayList<>();
            for (int i = 0; i < 12; i++) {
                lamps.add(torch(random.nextInt(16) - 8, random.nextInt(4), random.nextInt(16) - 8));
            }
            int size = 2 + random.nextInt(7);
            Vec3 block = new Vec3(random.nextInt(30) - 15 + 0.5, random.nextInt(4) + 0.5, random.nextInt(30) - 15 + 0.5);
            AABB wall = AABB.ofSize(block, 1.0, 1.0, 1.0);
            boolean changes = !LampGroups.of(lamps, size, OPEN).equals(LampGroups.of(lamps, size, (from, to) -> wall.clip(from, to).isEmpty()));
            if (changes) {
                split++;
                assertTrue(lamps.stream().anyMatch(lamp -> LampGroups.canChange(lamp.place(), size, block, 0.0)));
            }
        }
        assertTrue(split > 10, "some blocks stand between lamps of a group");
        assertTrue(LampGroups.canChange(new Vec3(0.5, 64.0, 0.5), 4, new Vec3(-1.0, 64.0, 0.5), 0.0));
        assertFalse(LampGroups.canChange(new Vec3(0.0, 64.0, 0.0), 4, new Vec3(40.0, 64.0, 0.0), 2.0));
    }

    @Test
    @DisplayName("grouping only the lamps near a changed block finds the same changes as grouping all of them")
    void onlyNearTheChange() {
        Random random = new Random(11);
        int changed = 0;
        for (int trial = 0; trial < 3000; trial++) {
            List<LampGroups.Lamp> lamps = new ArrayList<>();
            for (int i = 0; i < 14; i++) {
                lamps.add(torch(random.nextInt(20) - 10, random.nextInt(4), random.nextInt(20) - 10));
            }
            int size = 2 + random.nextInt(7);
            Vec3 block = new Vec3(random.nextInt(20) - 9.5, random.nextInt(4) + 0.5, random.nextInt(20) - 9.5);
            AABB wall = AABB.ofSize(block, 1.0, 1.0, 1.0);
            LampGroups.Sight sight = (from, to) -> wall.clip(from, to).isEmpty();
            List<List<LampGroups.Lamp>> before = grouped(lamps, size, OPEN);
            if (!grouped(before.stream().flatMap(List::stream).toList(), size, OPEN).equals(before)) {
                // two lamps as near to the middle as each other, which comes out the other way round in another order
                continue;
            }
            List<List<LampGroups.Lamp>> near = before.stream()
                    .filter(group -> LampGroups.canChange(group.getFirst().place(), size, block, 0.0)).toList();
            boolean changes = !grouped(before.stream().flatMap(List::stream).toList(), size, sight).equals(before);
            changed += changes ? 1 : 0;
            assertEquals(changes, !grouped(near.stream().flatMap(List::stream).toList(), size, sight).equals(near));
        }
        assertTrue(changed > 10, "some blocks stand between lamps of a group");
    }

    private static List<List<LampGroups.Lamp>> grouped(List<LampGroups.Lamp> lamps, int size, LampGroups.Sight sight) {
        return LampGroups.of(lamps, size, sight).stream().map(group -> group.stream().map(lamps::get).toList()).toList();
    }

    /** The lamp of each group that goes first, and how many are in it. */
    private static Set<List<Vec3>> firstAndRest(List<LampGroups.Lamp> lamps) {
        return LampGroups.of(lamps, 5, OPEN).stream()
                .map(group -> List.of(lamps.get(group.getFirst()).place(), new Vec3(group.size(), 0.0, 0.0)))
                .collect(Collectors.toSet());
    }

    private static List<List<Integer>> sortedWithin(List<List<Integer>> groups) {
        return groups.stream().map(group -> group.stream().sorted().toList()).toList();
    }

    private static Set<Set<Integer>> asSets(List<List<Integer>> groups) {
        return groups.stream().map(HashSet::new).collect(Collectors.toSet());
    }
}
