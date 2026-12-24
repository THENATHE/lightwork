package com.thenathe.litelights.render.feature.particles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.litelights.render.RenderSettings.ParticleDensity;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/** Several drops or flakes on one quad: where each is, how a group comes apart, and that each lands by itself. */
class DropGroupsTest {
    private static final List<ParticleKind> GROUPS = List.of(ParticleKind.RAIN_PAIR, ParticleKind.RAIN_GROUP,
        ParticleKind.SNOW_PAIR, ParticleKind.SNOW_GROUP);

    /** A roof at 70 west of x = 20, land at 40 east of it. */
    private static final Simulation.Ground ROOF_EDGE = new Simulation.Ground() {
        @Override
        public double groundHeight(double x, double z) {
            return x < 20.0 ? 70.0 : 40.0;
        }

        @Override
        public boolean isWaterSurface(double x, double z) {
            return false;
        }
    };

    private static Simulation.Inputs inputs(int cap) {
        Simulation.Inputs inputs = new Simulation.Inputs();
        inputs.cameraY = 72.0;
        inputs.cap = cap;
        inputs.keepGroups = true;
        return inputs;
    }

    private static ParticleState step(ParticleState from, Simulation.Inputs inputs) {
        SpawnQueue nothingNew = new SpawnQueue();
        nothingNew.begin(ParticleDensity.FULL, new int[ParticleCategory.values().length], 0);
        ParticleState to = new ParticleState(from.capacity);
        Simulation.step(from, to, nothingNew, ROOF_EDGE, inputs);
        return to;
    }

    private static ParticleState one(ParticleKind kind, double x, double y, double z, float speedY, float size, int seed) {
        ParticleState state = new ParticleState(64);
        state.append(kind, x, y, z, 0.0f, speedY, 0.0f, size, 200, -1, 0, seed);
        return state;
    }

    @Test
    void everyLayoutKeepsItsMembersApartAndInsideTheQuad() {
        for (ParticleKind kind : GROUPS) {
            Set<String> seen = new HashSet<>();
            for (int variant = 0; variant < DropGroupLayout.VARIANTS; variant++) {
                DropGroupLayout layout = kind.layout(variant);
                assertEquals(kind.groupSize, layout.size());
                for (int i = 0; i < layout.size(); i++) {
                    assertTrue(layout.column[i] >= 0 && layout.column[i] + layout.spriteColumns <= layout.columns, kind.name);
                    assertTrue(layout.row[i] >= 0 && layout.row[i] + layout.spriteRows <= layout.rows, kind.name);
                    assertTrue(layout.frame[i] < kind.member.sprites.size(), kind.name);
                    for (int j = 0; j < i; j++) {
                        assertTrue(layout.column[i] != layout.column[j] || layout.row[i] != layout.row[j], kind.name);
                    }
                }
                seen.add(Arrays.toString(layout.column) + Arrays.toString(layout.row) + Arrays.toString(layout.frame));
            }
            // A pair of drops has only a few ways to lie.
            int fewest = kind == ParticleKind.RAIN_PAIR ? 2 : DropGroupLayout.VARIANTS * 3 / 4;
            assertTrue(seen.size() >= fewest, kind.name + " repeats: " + seen.size() + " different layouts");
        }
    }

    @Test
    void aGroupInTheOpenStaysOneParticle() {
        for (ParticleKind kind : GROUPS) {
            ParticleState after = step(one(kind, 12.0, 90.0, 0.0, -0.1f, 0.08f, 7), inputs(64));
            assertEquals(1, after.count, kind.name);
            assertEquals(kind.id, after.kind[0], kind.name);
        }
    }

    @Test
    void nearTheCameraEveryMemberGoesOnFromWhereItWasShown() {
        for (ParticleKind kind : GROUPS) {
            for (int seed = 1; seed < 40; seed++) {
                Simulation.Inputs inputs = inputs(64);
                ParticleState before = one(kind, 7.5, 90.0, 1.0, -0.1f, 0.08f, seed * 7919);
                ParticleState after = step(before, inputs);
                assertEquals(kind.groupSize, after.count, kind.name);
                // The same tick with no room to come apart, to see where the group would have shown them.
                inputs.cap = 1;
                ParticleState whole = step(before, inputs);
                assertEquals(1, whole.count);
                assertEquals(kind.id, whole.kind[0]);
                DropGroups.Spots spots = new DropGroups.Spots();
                spots.place(kind, whole.seed[0], whole.age[0], whole.size[0], whole.velocityX[0], whole.velocityY[0], whole.velocityZ[0],
                    (float) whole.x[0], (float) (whole.y[0] - inputs.cameraY), (float) whole.z[0]);
                for (int member = 0; member < kind.groupSize; member++) {
                    assertEquals(kind.member.id, after.kind[member]);
                    assertEquals(whole.x[0] + spots.x(member), after.x[member], 1.0e-4);
                    assertEquals(whole.y[0] + spots.y(member), after.y[member], 1.0e-4);
                    assertEquals(whole.z[0] + spots.z(member), after.z[member], 1.0e-4);
                    assertEquals(whole.size[0], after.size[member]);
                    assertEquals(whole.age[0], after.age[member]);
                    assertEquals(kind.layout(whole.seed[0]).frame[member],
                        Math.floorMod(after.seed[member], kind.member.sprites.size()), "keeps its sprite");
                }
            }
        }
    }

    @Test
    void dropsHitTheRoofOnlyWhereItIs() {
        int splashes = 0;
        int fallenPast = 0;
        for (int seed = 0; seed < 400; seed++) {
            ParticleState after = step(one(ParticleKind.RAIN_GROUP, 20.0, 70.6, 9.0, -1.0f, 0.026f, seed * 104729), inputs(64));
            int drops = 0;
            for (int i = 0; i < after.count; i++) {
                if (after.kind[i] == ParticleKind.RAIN_SPLASH.id) {
                    assertTrue(after.x[i] < 20.0, "a splash beside the roof at " + after.x[i]);
                    splashes++;
                } else if (after.kind[i] == ParticleKind.RAIN.id) {
                    assertTrue(after.x[i] >= 20.0 || after.y[i] >= 70.0, "a drop in the house");
                    drops++;
                    fallenPast += after.y[i] < 70.0 ? 1 : 0;
                } else {
                    assertEquals(ParticleKind.RAIN_GROUP.id, after.kind[i]);
                    assertEquals(1, after.count);
                }
            }
            assertTrue(drops <= 4);
        }
        assertTrue(splashes > 50, "drops over the roof splash on it: " + splashes);
        assertTrue(fallenPast > 50, "drops beside it fall on: " + fallenPast);
    }

    @Test
    void flakesSettleOneByOne() {
        int settled = 0;
        int falling = 0;
        for (int seed = 0; seed < 200; seed++) {
            ParticleState after = one(ParticleKind.SNOW_GROUP, 15.5, 70.8, 0.5, -0.1f, 0.1f, seed * 104729);
            for (int tick = 0; tick < 40 && after.count == 1; tick++) {
                after = step(after, inputs(64));
            }
            assertEquals(4, after.count);
            for (int i = 0; i < 4; i++) {
                assertTrue(after.y[i] >= 70.0, "none under the snow: " + after.y[i] + " from " + after.previousY[i] + ", falling " + after.velocityY[i]);
                if (after.velocityY[i] == 0.0f) {
                    settled++;
                } else {
                    falling++;
                }
            }
        }
        assertTrue(settled > 100 && falling > 100, settled + " settled, " + falling + " falling");
    }

    @Test
    void switchedOffEveryGroupComesApart() {
        Simulation.Inputs inputs = inputs(64);
        inputs.keepGroups = false;
        ParticleState after = step(one(ParticleKind.SNOW_GROUP, 30.0, 90.0, 0.0, -0.1f, 0.08f, 3), inputs);
        assertEquals(4, after.count);
        for (int i = 0; i < 4; i++) {
            assertEquals(ParticleKind.SNOW.id, after.kind[i]);
        }
    }

    @Test
    void theCapHoldsWhileGroupsComeApart() {
        ParticleState from = new ParticleState(64);
        for (int i = 0; i < 20; i++) {
            // Half of them near the camera, half about to touch the roof.
            from.append(ParticleKind.RAIN_GROUP, i % 2 == 0 ? 3.0 : 12.0, i % 2 == 0 ? 90.0 : 70.1, 0.0, 0.0f, -1.0f, 0.0f, 0.026f, 200, -1, 0, i);
        }
        ParticleState after = step(from, inputs(24));
        assertTrue(after.count <= 24);
        for (int i = 0; i < after.count; i++) {
            assertTrue(after.y[i] >= 70.0, "none in the roof");
        }
    }

    @Test
    void groupsStartOnlyWhereTheyDoNotComeApartAtOnce() {
        for (double across = 0.0; across < 40.0; across += 0.25) {
            assertFalse(DropGroups.farEnough(across, 0.0) && DropGroups.tooNear(across, 0.0));
        }
        assertFalse(DropGroups.farEnough(8.5, 0.0));
        assertTrue(DropGroups.farEnough(6.6, 6.6));
    }

    @Test
    void flakesOfAGroupMoveAgainstEachOther() {
        DropGroups.Spots spots = new DropGroups.Spots();
        int moved = 0;
        for (int seed = 0; seed < 100; seed++) {
            spots.place(ParticleKind.SNOW_GROUP, seed * 104729, 0.0f, 0.1f, 0.0f, -0.07f, 0.0f, 12.0f, 1.0f, 5.0f);
            Vector3f first = fromFirstToSecond(spots);
            float furthest = 0.0f;
            // Four seconds, about what a flake is in view for.
            for (float tick = 5.0f; tick < 80.0f; tick += 5.0f) {
                spots.place(ParticleKind.SNOW_GROUP, seed * 104729, tick, 0.1f, 0.0f, -0.07f, 0.0f, 12.0f, 1.0f, 5.0f);
                furthest = Math.max(furthest, fromFirstToSecond(spots).distance(first));
            }
            moved += furthest > 0.1f * first.length() ? 1 : 0;
        }
        assertTrue(moved > 80, "only " + moved + " of 100 groups moved within themselves");
    }

    private static Vector3f fromFirstToSecond(DropGroups.Spots spots) {
        return new Vector3f(spots.x(1) - spots.x(0), spots.y(1) - spots.y(0), spots.z(1) - spots.z(0));
    }
}
