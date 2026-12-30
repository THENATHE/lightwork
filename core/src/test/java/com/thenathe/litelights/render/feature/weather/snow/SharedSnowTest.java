package com.thenathe.litelights.render.feature.weather.snow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Arrays;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Which snow lies on the pieces of a space that several blocks share (SharedSnow). */
class SharedSnowTest {
    @BeforeAll
    static void boot() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static SharedSnow.Piece piece(BlockState state, int x, int y, int z) {
        return new SharedSnow.Piece(state, x / 16.0f, y / 16.0f, z / 16.0f);
    }

    private static SnowSurfaces wholeTop(int height) {
        int[] heights = new int[SnowSurfaces.GRID * SnowSurfaces.GRID];
        Arrays.fill(heights, height);
        return SnowSurfaces.ofHeights(heights);
    }

    private static int cells(SnowSurfaces surfaces) {
        return surfaces.tops().stream().mapToInt(top -> (top.maxX() - top.minX()) * (top.maxZ() - top.minZ())).sum();
    }

    @Test
    void aSlabUnderAnotherHasNoSnowAndTheUpperOneHasAll() {
        SharedSnow.Piece lower = piece(Blocks.STONE_SLAB.defaultBlockState(), 0, 0, 0);
        SharedSnow.Piece upper = piece(Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP), 0, 0, 0);
        SharedSnow space = new SharedSnow(List.of(lower, upper));
        assertNull(space.reached(wholeTop(8), lower));
        assertEquals(256, cells(space.reached(wholeTop(16), upper)));
    }

    @Test
    void aPostOnASlabTakesOnlyItsOwnPlace() {
        SharedSnow.Piece slab = piece(Blocks.STONE_SLAB.defaultBlockState(), 0, 0, 0);
        SharedSnow.Piece post = piece(Blocks.OAK_FENCE.defaultBlockState(), 6, 8, -6);
        SnowSurfaces left = new SharedSnow(List.of(slab, post)).reached(wholeTop(8), slab);
        assertEquals(256 - 16, cells(left));
    }

    @Test
    void postsBesideEachOtherKeepTheirs() {
        SharedSnow.Piece first = piece(Blocks.OAK_FENCE.defaultBlockState(), -6, 0, -6);
        SharedSnow.Piece second = piece(Blocks.OAK_FENCE.defaultBlockState(), 6, 0, 6);
        SnowSurfaces top = wholeTop(16);
        assertSame(top, new SharedSnow(List.of(first, second)).reached(top, first));
    }
}
