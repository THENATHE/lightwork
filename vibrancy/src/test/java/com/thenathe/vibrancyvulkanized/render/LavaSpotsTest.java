package com.thenathe.vibrancyvulkanized.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.vibrancyvulkanized.render.ShadowSpots.Glowing;
import com.thenathe.vibrancyvulkanized.render.ShadowSpots.Spot;
import com.thenathe.vibrancyvulkanized.resources.ShadowCasters.Caster;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LavaSpotsTest {
    private final List<Glowing> surface = new ArrayList<>();

    @BeforeAll
    static void loadRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private void pool(int fromX, int fromZ, int toX, int toZ, int y) {
        BlockPos.betweenClosed(fromX, y, fromZ, toX, y, toZ)
                .forEach(pos -> surface.add(new Glowing(pos.immutable(), Blocks.LAVA.defaultBlockState(), new Caster(15, false, true))));
    }

    @Test
    @DisplayName("a lake of 32 by 32 blocks has 16 points, a block above it")
    void lake() {
        for (int x = 0; x < 32; x += 16) {
            for (int z = 0; z < 32; z += 16) {
                surface.clear();
                pool(x, z, x + 15, z + 15, 62);
                List<Spot> spots = LavaSpots.find(surface);
                assertEquals(4, spots.size());
                spots.forEach(spot -> assertEquals(63.9, spot.y(), 1e-9));
                assertEquals(x + 4.0, spots.getFirst().x(), 1e-9);
                assertEquals(z + 4.0, spots.getFirst().z(), 1e-9);
            }
        }
    }

    @Test
    @DisplayName("beside the corner of a tile it explains nearly all of the light that the game has there")
    void levelAtTheEdge() {
        pool(0, 0, 7, 7, 0);
        Spot spot = LavaSpots.find(surface).getFirst();
        // the block of air above the lava at the corner
        double atCorner = spot.level() - Math.abs(0.5 - spot.x()) - Math.abs(0.5 - spot.z());
        assertEquals(14.0, atCorner, 1.5 + 1e-6);
        assertTrue(atCorner < 14.0, "no more than there is");
    }

    @Test
    @DisplayName("a single block is as bright as the game has it")
    void single() {
        pool(3, 3, 3, 3, 0);
        Spot spot = LavaSpots.find(surface).getFirst();
        assertEquals(3.5, spot.x(), 1e-9);
        assertEquals(3.5, spot.z(), 1e-9);
        assertEquals(14.0F, spot.level());
    }

    @Test
    @DisplayName("pools that don't touch and steps of a lake have points of their own")
    void apart() {
        pool(0, 0, 2, 2, 0);
        pool(5, 5, 7, 7, 0);
        assertEquals(2, LavaSpots.find(surface).size());
        surface.clear();
        pool(0, 0, 3, 7, 1);
        pool(4, 0, 7, 7, 0);
        List<Spot> steps = LavaSpots.find(surface);
        assertTrue(steps.stream().anyMatch(spot -> spot.y() > 2.0), "the upper one is not under the surface of the other");
    }

    @Test
    @DisplayName("around an island the point is over lava and not in the island")
    void island() {
        pool(0, 0, 7, 7, 0);
        surface.removeIf(lava -> lava.pos().getX() >= 2 && lava.pos().getX() <= 5 && lava.pos().getZ() >= 2 && lava.pos().getZ() <= 5);
        Spot spot = LavaSpots.find(surface).getFirst();
        assertTrue(surface.stream().anyMatch(lava -> lava.pos().getX() == Math.floor(spot.x()) && lava.pos().getZ() == Math.floor(spot.z())), spot.toString());
    }
}
