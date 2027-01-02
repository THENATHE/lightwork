package com.thenathe.lightwork.render;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** How many texels a block has: of a pack that mixes several, and as the shaders are handed the water's. */
class PackResolutionTest {
    @Test
    void aMixedPackCountsAsMostOfItsBlocks() {
        assertEquals(32, PackResolution.middle(new int[] {32, 32, 16, 32, 128, 32, 16}));
        assertEquals(16, PackResolution.middle(new int[] {16, 16, 16, 16, 512, 16, 16}));
        assertEquals(24, PackResolution.middle(new int[] {24}));
        assertEquals(PackResolution.VANILLA, PackResolution.middle(new int[0]), "nothing readable");
    }

    /** Unpacked as lightwork_water_grid in include/pixel_lock.glsl does; every size survives a float whole. */
    @ParameterizedTest
    @ValueSource(ints = {1, 8, 16, 24, 32, 48, 64, 100, 128, 256, 512, 1024, 2048, 4095})
    void theShadersReadBackBothWaterTextures(int still) {
        for (int flow : new int[] {still, 2 * still, 32}) {
            if (flow / 2 > 4095) {
                continue;
            }
            int packed = (int) PackResolution.packWaterGrid(still, flow);
            assertEquals(still, packed & 4095);
            assertEquals(Math.max(1, flow / 2), packed >> 12);
        }
    }
}
