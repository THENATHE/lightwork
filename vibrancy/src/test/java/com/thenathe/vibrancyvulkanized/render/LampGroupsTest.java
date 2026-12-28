package com.thenathe.vibrancyvulkanized.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.world.phys.Vec3;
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
