package com.thenathe.lightwork.lighting.render;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.lightwork.api.SharedBlocks;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Where the rays to a lamp end that shares its block with others, as {@code lightwork_grid_lamp} in grid_rays.glsl reads it. */
class LampBoxTest {
    @BeforeAll
    static void boot() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** From the light towards less and more x, then y, then z, in sixteenths. */
    private static int[] read(int box) {
        int[] sides = new int[6];

        for (int side = 0; side < 6; side++) {
            sides[side] = box >> side * 5 & 31;
        }

        return sides;
    }

    @Test
    void aLanternWithItsRing() {
        int box = LampBox.of(new SharedBlocks.Piece(Blocks.LANTERN.defaultBlockState(), 0f, 0.5f, 0f), 0.5, 0.1875, 0.5);
        assertTrue(box < 0, "the shader tells it from the room around a lamp by its sign");
        assertArrayEquals(new int[] {3, 3, 3, 13, 3, 3}, read(box));
    }

    @Test
    void aTorchWhereverItStands() {
        var torch = Blocks.TORCH.defaultBlockState();
        int box = LampBox.of(new SharedBlocks.Piece(torch, 0f, 0f, 0f), 0.5, 0.5625, 0.5);
        assertArrayEquals(new int[] {2, 2, 9, 1, 2, 2}, read(box));
        assertTrue(box == LampBox.of(new SharedBlocks.Piece(torch, -0.25f, 0f, 0.25f), 0.5, 0.5625, 0.5));
    }

    @Test
    void aLightBesideItsBlockIsStillInTheBox() {
        int box = LampBox.of(new SharedBlocks.Piece(Blocks.OAK_SLAB.defaultBlockState(), 0f, 0f, 0f), 0.5, 0.75, 0.5);
        assertArrayEquals(new int[] {8, 8, 12, 0, 8, 8}, read(box));
    }
}
