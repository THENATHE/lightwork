package com.thenathe.litelights.render.feature.farterrain.land;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class SurfaceSectionsTest {
    private static long top(int x, int y, int z) {
        return BlockPos.asLong(x, y, z);
    }

    @Test
    void flatGroundLiesInTheSectionOfItsTopBlock() {
        assertArrayEquals(new long[] {top(-32, 64, 48)}, SurfaceSections.of(-64, -32, 48, (x, z) -> 64), "y 64 is the first block of the section over sea level's");
        assertArrayEquals(new long[] {top(-32, 63, 48)}, SurfaceSections.of(-64, -32, 48, (x, z) -> 63));
        assertArrayEquals(new long[] {top(0, -64, 0)}, SurfaceSections.of(-64, 0, 0, (x, z) -> -65), "an empty chunk");
    }

    @Test
    void aSlopeHasTheHighestTopOfEachSectionItCrosses() {
        long[] tops = SurfaceSections.of(-64, 0, 0, (x, z) -> 60 + x * 2);
        assertArrayEquals(new long[] {top(1, 62, 0), top(9, 78, 0), top(15, 90, 0)}, tops);
    }

    @Test
    void aHillHidesTheGroundBehindIt() {
        SurfaceSections.Heights hill = (x, z) -> x >= 40 && x < 60 ? 100 : 64;
        assertFalse(SurfaceSections.inSight(0, 70, 0, top(90, 64, 0), hill));
        assertTrue(SurfaceSections.inSight(0, 200, 0, top(90, 64, 0), hill), "seen over it from high up");
        assertTrue(SurfaceSections.inSight(0, 70, 0, top(30, 64, 0), hill), "in front of it");
    }
}
