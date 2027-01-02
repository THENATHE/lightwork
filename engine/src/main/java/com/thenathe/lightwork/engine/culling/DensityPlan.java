/*
 * Adapted from Sodium Density Culling 1.0.1 by ol1v3, https://github.com/txnimc/SodiumDensityCulling:
 * the steps by which it picks who is left out are his, written anew here.
 * Its notice:
 *
 * Copyright (c) 2026 ol1v3
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package com.thenathe.lightwork.engine.culling;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Picks who is left out where many stand close together. Everyone in the same 16 block cube, and of the same kind if
 * those are counted apart, is one group, and the farther the cube the fewer of the group are drawn.
 *
 * <p>Two things keep mobs from blinking. Who is drawn goes by a fixed order, so those left far away are also there close by,
 * whatever comes and goes around them. And whoever has a cube, the camera included, keeps it until it is
 * {@code margin} blocks outside.
 */
final class DensityPlan {
    /** {@code kind} is compared with equals. */
    record Mob(int id, UUID uuid, Object kind, double x, double y, double z) {
    }

    record Cube(int x, int y, int z) {
        static final int SIZE = 16;

        static Cube at(double x, double y, double z) {
            return new Cube((int) Math.floor(x / SIZE), (int) Math.floor(y / SIZE), (int) Math.floor(z / SIZE));
        }

        boolean isWithin(double margin, double px, double py, double pz) {
            return isWithin(margin, x, px) && isWithin(margin, y, py) && isWithin(margin, z, pz);
        }

        private static boolean isWithin(double margin, int cube, double position) {
            return position >= cube * SIZE - margin && position < (cube + 1) * SIZE + margin;
        }

        /** The room between the two cubes, 0 for neighbours. */
        double distanceTo(Cube other) {
            int dx = Math.max(Math.abs(x - other.x) - 1, 0);
            int dy = Math.max(Math.abs(y - other.y) - 1, 0);
            int dz = Math.max(Math.abs(z - other.z) - 1, 0);
            return SIZE * Math.sqrt((double) dx * dx + dy * dy + dz * dz);
        }
    }

    private record Group(Cube cube, @Nullable Object kind) {
    }

    private record Ranked(long rank, int id) {
        private static final Comparator<Ranked> ORDER = Comparator.comparingLong(Ranked::rank).thenComparingInt(Ranked::id);
    }

    private Int2ObjectMap<Cube> cubes = new Int2ObjectOpenHashMap<>();
    private @Nullable Cube cameraCube;

    /** Everyone who may be left out has to be in {@code mobs}. Those who are not don't count for the limits either. */
    IntSet findHidden(DensityTiers tiers, boolean countsKindsApart, double margin, double cameraX, double cameraY, double cameraZ, List<Mob> mobs) {
        cameraCube = keepOrMove(cameraCube, margin, cameraX, cameraY, cameraZ);

        Int2ObjectMap<Cube> nextCubes = new Int2ObjectOpenHashMap<>(mobs.size());
        Map<Group, List<Ranked>> groups = new HashMap<>();
        for (Mob mob : mobs) {
            Cube cube = keepOrMove(cubes.get(mob.id), margin, mob.x, mob.y, mob.z);
            nextCubes.put(mob.id, cube);
            groups.computeIfAbsent(new Group(cube, countsKindsApart ? mob.kind : null), group -> new ArrayList<>())
                    .add(new Ranked(rank(mob.uuid), mob.id));
        }
        cubes = nextCubes;

        IntSet hidden = new IntOpenHashSet();
        groups.forEach((group, members) -> {
            int limit = tiers.limitAt(group.cube.distanceTo(cameraCube));
            if (members.size() > limit) {
                members.sort(Ranked.ORDER);
                members.subList(limit, members.size()).forEach(member -> hidden.add(member.id));
            }
        });
        return hidden;
    }

    private static Cube keepOrMove(@Nullable Cube cube, double margin, double x, double y, double z) {
        return cube != null && cube.isWithin(margin, x, y, z) ? cube : Cube.at(x, y, z);
    }

    /** Mixed well, as the ids of mobs that spawned together don't have to be random. */
    private static long rank(UUID uuid) {
        long bits = uuid.getMostSignificantBits() * 31 + uuid.getLeastSignificantBits();
        bits = (bits ^ bits >>> 33) * 0xff51afd7ed558ccdL;
        return bits ^ bits >>> 33;
    }
}
