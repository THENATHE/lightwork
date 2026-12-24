package com.thenathe.vibrancyvulkanized;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.vibrancyvulkanized.render.SubtleLightFalloff;
import com.thenathe.vibrancyvulkanized.render.SubtleLightGrid;
import net.typho.vibrancy.BlockLightType;
import net.typho.vibrancy.storage.SubtleLights;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SubtleLightGridTest {
    private static SubtleLights light(int x, int y, int z, int color) {
        var builder = new SubtleLights.Builder();
        builder.add(x, y, z, new BlockLightType.Subtle.Info(color, 1F, 0F, SubtleLightFalloff.CENTERED));
        return builder.build();
    }

    private static int red(SubtleLightGrid grid, int x, int y, int z) {
        return grid.get(x, y, z) & 0xFF;
    }

    @Test
    @DisplayName("lights brighten their block and those around it")
    void brightensAround() {
        SubtleLightGrid grid = SubtleLightGrid.acquire();
        grid.add(light(3, 15, 8, 0xFFFF0000), 0, 0, 0);
        assertEquals(255, red(grid, 3, 15, 8));
        assertEquals(128, red(grid, 4, 15, 8));
        assertEquals(128, red(grid, 3, 16, 8), "the block above belongs to the next section");
        assertEquals(0, red(grid, 5, 15, 8));
        grid.release();
    }

    @Test
    @DisplayName("lights of the sections around reach in")
    void neighborsReachIn() {
        SubtleLightGrid grid = SubtleLightGrid.acquire();
        grid.add(light(15, 4, 4, 0xFFFF0000), -1, 0, 0);
        assertEquals(255, red(grid, -1, 4, 4));
        assertEquals(128, red(grid, 0, 4, 4));
        grid.add(light(1, 4, 4, 0xFFFF0000), 1, 0, 0);
        assertEquals(128, red(grid, 16, 4, 4));
        assertEquals(0, red(grid, 15, 4, 4));
        grid.release();
    }

    @Test
    @DisplayName("lights out of reach leave it empty")
    void farLightsLeaveItEmpty() {
        SubtleLightGrid grid = SubtleLightGrid.acquire();
        grid.add(light(8, 8, 8, -1), 1, 0, 0);
        grid.add(SubtleLights.NONE, 0, 0, 0);
        assertTrue(grid.isEmpty());
        grid.release();
    }

    @Test
    @DisplayName("the brightest counts, and nothing of the last use is left")
    void brightestCounts() {
        SubtleLightGrid grid = SubtleLightGrid.acquire();
        grid.add(light(3, 3, 3, 0xFFFF0000), 0, 0, 0);
        grid.add(light(3, 3, 3, 0xFF400000), 0, 0, 0);
        assertEquals(255, red(grid, 3, 3, 3));
        grid.release();

        SubtleLightGrid next = SubtleLightGrid.acquire();
        assertTrue(next.isEmpty());
        assertEquals(0, red(next, 3, 3, 3));
        next.release();
    }
}
