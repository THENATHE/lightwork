package com.thenathe.lightwork.lighting.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.lightwork.lighting.render.ShadowSpots.Glowing;
import com.thenathe.lightwork.lighting.render.ShadowSpots.Spot;
import com.thenathe.lightwork.lighting.resources.ShadowCasters.Caster;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ShadowSpotsTest {
    private final Set<BlockPos> closed = new HashSet<>();
    private final List<Glowing> lights = new ArrayList<>();

    @BeforeAll
    static void loadRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private void fill(int fromX, int fromY, int fromZ, int toX, int toY, int toZ) {
        BlockPos.betweenClosed(fromX, fromY, fromZ, toX, toY, toZ).forEach(pos -> closed.add(pos.immutable()));
    }

    private void light(Block block, int level, int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        closed.add(pos);
        lights.add(new Glowing(pos, block.defaultBlockState(), new Caster(level, true)));
    }

    private void glowstone(int x, int y, int z) {
        light(Blocks.GLOWSTONE, 15, x, y, z);
    }

    private List<Spot> find() {
        List<Spot> spots = ShadowSpots.find(lights, (x, y, z) -> closed.contains(new BlockPos(x, y, z)));
        spots.forEach(spot -> assertTrue(isInTheOpenOrItself(spot), spot.toString()));
        return spots;
    }

    /** A point inside of another block would be in the dark for everything. */
    private boolean isInTheOpenOrItself(Spot spot) {
        BlockPos at = BlockPos.containing(spot.x(), spot.y(), spot.z());
        return !closed.contains(at) || at.equals(spot.block());
    }

    private static void assertAt(double x, double y, double z, Spot spot) {
        assertEquals(x, spot.x(), 1e-9);
        assertEquals(y, spot.y(), 1e-9);
        assertEquals(z, spot.z(), 1e-9);
    }

    @Test
    @DisplayName("a block that stands on the ground shines from its middle")
    void onTheGround() {
        fill(-3, -1, -3, 3, -1, 3);
        glowstone(0, 0, 0);
        List<Spot> spots = find();
        assertEquals(1, spots.size());
        assertAt(0.5, 0.5, 0.5, spots.getFirst());
        assertEquals(15.0F, spots.getFirst().level());
    }

    @Test
    @DisplayName("so does one in a corner of a room, and one on a post")
    void inACornerAndOnAPost() {
        fill(-1, -1, -1, 3, -1, 3);
        fill(-1, 0, -1, -1, 3, 3);
        fill(-1, 0, -1, 3, 3, -1);
        glowstone(0, 0, 0);
        fill(50, -5, 50, 50, -1, 50);
        glowstone(50, 0, 50);
        List<Spot> spots = find();
        assertEquals(2, spots.size());
        assertAt(0.5, 0.5, 0.5, spots.get(0));
        assertAt(50.5, 0.5, 50.5, spots.get(1));
    }

    @Test
    @DisplayName("a block set into the floor shines from just above it")
    void inTheFloor() {
        fill(-3, 0, -3, 3, 0, 3);
        fill(-3, -1, -3, 3, -1, 3);
        glowstone(0, 0, 0);
        List<Spot> spots = find();
        assertEquals(1, spots.size());
        assertAt(0.5, 1.45, 0.5, spots.getFirst());
        assertEquals(14.0F, spots.getFirst().level(), "as the game has it in the block above");
    }

    @Test
    @DisplayName("one in a wall with both sides free shines from both")
    void inAThinWall() {
        fill(-3, -3, 0, 3, 3, 0);
        glowstone(0, 0, 0);
        List<Spot> spots = find();
        assertEquals(2, spots.size());
        assertAt(0.5, 0.5, -0.45, spots.get(0));
        assertAt(0.5, 0.5, 1.45, spots.get(1));
    }

    @Test
    @DisplayName("one with a block on every side casts nothing")
    void enclosed() {
        fill(-1, -1, -1, 1, 1, 1);
        glowstone(0, 0, 0);
        assertEquals(List.of(), find());
    }

    @Test
    @DisplayName("a ceiling of a hundred comes to a few lamps")
    void aCeiling() {
        fill(-2, 5, -2, 11, 6, 11);

        for (int x = 0; x < 10; x++) {
            for (int z = 0; z < 10; z++) {
                glowstone(x, 5, z);
            }
        }

        List<Spot> spots = find();
        assertEquals(9, spots.size());
        assertAt(2.0, 4.55, 2.0, spots.getFirst());
        spots.forEach(spot -> assertEquals(4.55, spot.y(), 1e-6));
        spots.forEach(spot -> assertTrue(spot.level() >= 14.0F && spot.level() <= 16.0F, spot.toString()));
    }

    @Test
    @DisplayName("lights that don't touch, or are of different kinds, keep to themselves")
    void apart() {
        fill(-2, 5, -2, 11, 6, 11);
        glowstone(0, 5, 0);
        glowstone(2, 5, 0);
        light(Blocks.SEA_LANTERN, 15, 0, 5, 1);
        assertEquals(3, find().size());
    }

    @Test
    @DisplayName("the corners and edges of a cube shine outwards")
    void aCube() {
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 3; y++) {
                for (int z = 0; z < 3; z++) {
                    glowstone(x, y, z);
                }
            }
        }

        List<Spot> spots = find();
        // eight corners, twelve edges and six sides, and nothing for the block inside
        assertEquals(26, spots.size());
        spots.forEach(spot -> assertTrue(spot.x() < 0 || spot.x() > 3 || spot.y() < 0 || spot.y() > 3 || spot.z() < 0 || spot.z() > 3, spot.toString()));
    }

    @Test
    @DisplayName("a light with a block where its corner points goes to one side")
    void aBlockAcrossTheCorner() {
        // the edge of a step, with something across from it
        fill(-3, -1, -3, 0, 0, 3);
        fill(-3, -1, -3, 3, -1, 3);
        glowstone(0, 0, 0);
        closed.add(new BlockPos(1, 1, 0));
        assertEquals(1, find().size());
    }

    @Test
    @DisplayName("around a hole the light is that of a block that is there")
    void aHole() {
        fill(-2, -1, -2, 5, -1, 5);

        for (int x = 0; x < 3; x++) {
            for (int z = 0; z < 3; z++) {
                if (x != 1 || z != 1) {
                    glowstone(x, 0, z);
                }
            }
        }

        fill(1, 0, 1, 1, 2, 1);
        find();
    }

    @Test
    @DisplayName("a light too dim to reach anything has no shadows")
    void tooDim() {
        lights.add(new Glowing(BlockPos.ZERO, Blocks.BREWING_STAND.defaultBlockState(), new Caster(1, false)));
        lights.add(new Glowing(new BlockPos(9, 0, 0), Blocks.ENDER_CHEST.defaultBlockState(), new Caster(7, false)));
        List<Spot> spots = find();
        assertEquals(1, spots.size());
        assertAt(9.5, 0.5, 0.5, spots.getFirst());
    }

    @Test
    @DisplayName("the parts of a portal that touch are one light, below zero as well")
    void aPortal() {
        for (int x = -4; x < 0; x++) {
            for (int y = -4; y < 0; y++) {
                lights.add(new Glowing(new BlockPos(x, y, 0), Blocks.NETHER_PORTAL.defaultBlockState(), new Caster(11, false)));
            }
        }

        List<Spot> spots = find();
        assertEquals(1, spots.size());
        assertAt(-2.0, -2.0, 0.5, spots.getFirst());
    }
}
