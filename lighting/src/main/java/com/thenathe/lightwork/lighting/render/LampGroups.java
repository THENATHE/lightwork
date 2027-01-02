package com.thenathe.lightwork.lighting.render;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * Lamps that stand close together, for "Share torch shadows": on ground that is a little away from them, one ray to one
 * of the group answers for all of its lamps ({@code lamp_rays/answers.fsh}). Every lamp still shines from where it is.
 *
 * <p>The groups are cubes of a fixed grid in the world, so that they stay the same wherever the camera is, and are only
 * made again when a lamp or a block changes. The ray goes to a real lamp, the one nearest to the middle: the middle
 * itself can lie in a block or behind a wall. Lamps that this one can't see are never in its group, as their light
 * would come through whatever is between them.
 *
 * <p>Lights that only cast shadows, such as glowstone, are in groups of their own. They come here as the points that
 * {@link ShadowSpots} has for whole patches of them, and patches that are near each other can share a ray as torches do.
 */
final class LampGroups {
    enum Sharing {
        WITH_LAMPS,
        WITH_SHADOWS_ONLY,
        /** For a lamp that fills its block, such as a redstone lamp: one beside it would be in the way of every ray to it. */
        WITH_NONE
    }

    /** A lamp by where it is and how bright. */
    record Lamp(Vec3 place, float brightness, Sharing sharing) {
    }

    /** Whether nothing that casts a shadow is on the straight way between two lamps. */
    @FunctionalInterface
    interface Sight {
        boolean isClear(Vec3 from, Vec3 to);
    }

    /** {@code alone} is the number of a lamp that shares with none, or -1. */
    private record Cube(int x, int y, int z, Sharing sharing, int alone) {
    }

    private LampGroups() {
    }

    /**
     * The numbers of all lamps, each in one group and the lamp that rays go to first in it. The groups come in the order
     * that the first of their lamps have here. {@code size} is how many
     * blocks a side a group's cube has, with 1 or less for every lamp by itself.
     */
    static List<List<Integer>> of(List<Lamp> lamps, int size, Sight sight) {
        List<List<Integer>> groups = new ArrayList<>();

        if (size <= 1) {
            for (int lamp = 0; lamp < lamps.size(); lamp++) {
                groups.add(List.of(lamp));
            }

            return groups;
        }

        Map<Cube, List<Integer>> cubes = new LinkedHashMap<>();

        for (int lamp = 0; lamp < lamps.size(); lamp++) {
            Vec3 place = lamps.get(lamp).place;
            Sharing sharing = lamps.get(lamp).sharing;
            Cube cube = new Cube(cubeAt(place.x, size), cubeAt(place.y, size), cubeAt(place.z, size), sharing, sharing == Sharing.WITH_NONE ? lamp : -1);
            cubes.computeIfAbsent(cube, unknown -> new ArrayList<>()).add(lamp);
        }

        for (List<Integer> together : cubes.values()) {
            while (!together.isEmpty()) {
                groups.add(takeGroup(together, lamps, sight));
            }
        }

        return groups;
    }

    /** Takes those out that the lamp nearest to the middle sees, itself first. */
    private static List<Integer> takeGroup(List<Integer> together, List<Lamp> lamps, Sight sight) {
        if (together.size() == 1) {
            return List.of(together.removeFirst());
        }

        Vec3 middle = middleOf(together, lamps);
        // of two that are as near the same one is taken in every order they come in
        Integer first = together.stream().min(Comparator.<Integer>comparingDouble(lamp -> lamps.get(lamp).place.distanceToSqr(middle))
                .thenComparingDouble(lamp -> lamps.get(lamp).place.x)
                .thenComparingDouble(lamp -> lamps.get(lamp).place.z)
                .thenComparingDouble(lamp -> lamps.get(lamp).place.y)).orElseThrow();
        List<Integer> group = new ArrayList<>();
        group.add(first);
        together.remove(first);
        together.removeIf(lamp -> sight.isClear(lamps.get(first).place, lamps.get(lamp).place) && group.add(lamp));
        return group;
    }

    private static Vec3 middleOf(List<Integer> together, List<Lamp> lamps) {
        Vec3 sum = Vec3.ZERO;
        double brightness = 0.0;

        for (int lamp : together) {
            sum = sum.add(lamps.get(lamp).place.scale(lamps.get(lamp).brightness));
            brightness += lamps.get(lamp).brightness;
        }

        return brightness > 0.0 ? sum.scale(1.0 / brightness) : lamps.get(together.getFirst()).place;
    }

    private static int cubeAt(double place, int size) {
        return Math.floorDiv(Mth.floor(place), size);
    }

    /**
     * Whether blocks that changed within {@code reach} of a place can change which group a lamp is in: those that are in
     * the lamp's cube, or the lamp itself. Says yes for some that can't, and the same for all lamps of a cube.
     */
    static boolean canChange(Vec3 lamp, int size, Vec3 changed, double reach) {
        double x = distanceToCube(lamp.x, size, changed.x);
        double y = distanceToCube(lamp.y, size, changed.y);
        double z = distanceToCube(lamp.z, size, changed.z);
        // two blocks more for how places are rounded
        double furthest = reach + 2.0;
        return x * x + y * y + z * z <= furthest * furthest;
    }

    /** Along one axis, from the cube that {@code lamp} is in. */
    private static double distanceToCube(double lamp, int size, double place) {
        double start = (double) cubeAt(lamp, size) * size;
        return Math.max(0.0, Math.max(start - place, place - start - size));
    }

    /** By the shapes of the blocks between the two lamps, without the blocks that the lamps are themselves. */
    static boolean isClear(BlockGetter level, Vec3 from, Vec3 to) {
        BlockPos first = BlockPos.containing(from);
        BlockPos last = BlockPos.containing(to);
        return BlockGetter.traverseBlocks(from, to, level, (blocks, place) -> {
            if (place.equals(first) || place.equals(last)) {
                return null;
            }

            boolean isInTheWay = blocks.getBlockState(place).getCollisionShape(blocks, place, CollisionContext.empty()).clip(from, to, place) != null;
            return isInTheWay ? Boolean.FALSE : null;
        }, blocks -> Boolean.TRUE);
    }
}
