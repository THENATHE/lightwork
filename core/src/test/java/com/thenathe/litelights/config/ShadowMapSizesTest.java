package com.thenathe.litelights.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.litelights.render.shadow.ShadowRedrawRules;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ShadowMapSizesTest {
    private static final long MIB = 1024L * 1024L;

    @TempDir
    static Path configFolder;

    @BeforeAll
    static void loadOptions() {
        if (!LiteLightsConfig.loaded()) {
            LiteLightsConfig.useFile(configFolder.resolve(LiteLightsConfig.FILE_NAME));
        }
        LiteLightsConfig.init();
    }

    @Test
    void typedSizesRoundToTheNearestMultipleOf512() {
        assertEquals(5120, ShadowMapSizes.round(5000, 16384));
        assertEquals(6144, ShadowMapSizes.round(6000, 16384));
        assertEquals(10240, ShadowMapSizes.round(10000, 16384));
        assertEquals(4096, ShadowMapSizes.round(4096, 16384));
    }

    @Test
    void halvesRoundUp() {
        assertEquals(5632, ShadowMapSizes.round(5376, 16384));
        assertEquals(1024, ShadowMapSizes.round(768, 16384));
        assertEquals(1024, ShadowMapSizes.round(767 + 1, 16384));
        assertEquals(512, ShadowMapSizes.round(767, 16384));
    }

    @Test
    void sizesStayBetween512AndTheLargestAllowed() {
        assertEquals(512, ShadowMapSizes.round(0, 16384));
        assertEquals(512, ShadowMapSizes.round(-4000, 16384));
        assertEquals(512, ShadowMapSizes.round(100, 16384));
        assertEquals(16384, ShadowMapSizes.round(99999, 16384));
        assertEquals(8192, ShadowMapSizes.round(12000, 8192));
    }

    @Test
    void theLargestAllowedIsTheCapOrTheDevicesLimit() {
        try {
            ShadowMapSizes.setDeviceLimit(65536);
            assertEquals(ShadowMapSizes.LARGEST, ShadowMapSizes.largestAllowed());
            ShadowMapSizes.setDeviceLimit(8000);
            assertEquals(7680, ShadowMapSizes.largestAllowed());
            assertEquals(7680, ShadowMapSizes.round(9000));
        } finally {
            ShadowMapSizes.setDeviceLimit(ShadowMapSizes.LARGEST);
        }
    }

    @Test
    void memoryIsTwoFourByteDepthMaps() {
        assertEquals(512 * MIB, ShadowMapSizes.sunMapBytes(8192));
        assertEquals(1152 * MIB, ShadowMapSizes.sunMapBytes(12288));
        assertEquals(2048 * MIB, ShadowMapSizes.sunMapBytes(16384));
    }

    @Test
    void mobMapGrowsWithTheSunMapAndWithItsReach() {
        assertEquals(1024, ShadowMapSizes.mobMapSize(3584, 32));
        assertEquals(2048, ShadowMapSizes.mobMapSize(4096, 8));
        assertEquals(2048, ShadowMapSizes.mobMapSize(12288, 64));
        assertEquals(2048, ShadowMapSizes.mobMapSize(3072, 64));
        assertEquals(2048, ShadowMapSizes.mobMapSize(2048, 40));
        assertEquals(1024, ShadowMapSizes.mobMapSize(1024, 64), "never larger than the sun's");
    }

    /** 16, 32 and 64 texels to a block, with the quarter more that the map covers so that it needn't follow every step. */
    @ParameterizedTest
    @CsvSource({
        "32, 2048, 4096, 8192", "64, 3072, 6144, 12288", "96, 4096, 8192, 16384", "128, 5120, 10240, 20480",
        "160, 6656, 12800, 25600", "192, 7680, 15360, 30720", "224, 9216, 17920, 35840", "256, 10240, 20480, 40960"})
    void automaticHasATexelForEachPixelOfABlock(int reach, int usual, int twice, int fourTimes) {
        int[] sizes = {usual, twice, fourTimes};
        for (int i = 0; i < sizes.length; i++) {
            int texelsPerBlock = 16 << i;
            int size = ShadowMapSizes.pixelAccurate(reach, texelsPerBlock);
            double covered = 2.0 * ShadowRedrawRules.coverageRadius(reach);
            assertEquals(sizes[i], size);
            assertTrue(size / covered >= texelsPerBlock, "a texel of the map is no larger than one of the block");
            assertTrue((size - ShadowMapSizes.STEP) / covered < texelsPerBlock, "and the next smaller map has larger ones");
        }
    }

    @Test
    void automaticStopsAtAGigabyteAnEighthOfTheCardAndTheDevicesLimit() {
        try {
            assertEquals(7680, ShadowMapSizes.automatic(192, 2));
            ShadowMapSizes.setPackTexelsPerBlock(32);
            assertEquals(11264, ShadowMapSizes.automatic(192, 2), "968 MiB");
            assertEquals(15360, ShadowMapSizes.automatic(192, 1), "900 MiB with one texture");
            ShadowMapSizes.setPackTexelsPerBlock(8);
            assertEquals(7680, ShadowMapSizes.automatic(192, 2), "never coarser than the game's own textures");
            ShadowMapSizes.setCardMemory(2048 * MIB);
            assertEquals(5632, ShadowMapSizes.automatic(192, 2), "256 MiB at most");
            assertTrue(ShadowMapSizes.sunMapBytes(5632) <= 256 * MIB);
            ShadowMapSizes.setCardMemory(Long.MAX_VALUE);
            ShadowMapSizes.setDeviceLimit(4096);
            assertEquals(4096, ShadowMapSizes.automatic(192, 2));
        } finally {
            ShadowMapSizes.setDeviceLimit(ShadowMapSizes.LARGEST);
            ShadowMapSizes.setCardMemory(Long.MAX_VALUE);
            ShadowMapSizes.setPackTexelsPerBlock(16);
        }
    }

    @Test
    void automaticFollowsHowFarShadowsReach() {
        LiteLightsOptions.SHADOW_DETAIL.set(LiteLightsOptions.ShadowDetail.PIXEL_ACCURATE);
        try {
            assertEquals(7680, LightingPlan.sunMapSize(OptionValues.LIVE));
            LiteLightsOptions.SHADOW_REACH.set(96);
            assertEquals(4096, LightingPlan.sunMapSize(OptionValues.LIVE));
            LiteLightsOptions.SHADOWS_TO_LAND_EDGE.set(true);
            ShadowReach.setRenderDistance(12);
            assertEquals(8704, LightingPlan.sunMapSize(OptionValues.LIVE));
            ShadowReach.setRenderDistance(32);
            assertEquals(11264, LightingPlan.sunMapSize(OptionValues.LIVE), "21504 would be right");
        } finally {
            ShadowReach.setRenderDistance(12);
            LiteLightsOptions.SHADOWS_TO_LAND_EDGE.reset();
            LiteLightsOptions.SHADOW_REACH.reset();
            LiteLightsOptions.SHADOW_DETAIL.reset();
        }
    }

    @Test
    void theOptionKeepsWhatTheRoundingGives() {
        for (int typed = 0; typed < 20000; typed += 37) {
            int rounded = ShadowMapSizes.round(typed, ShadowMapSizes.LARGEST);
            LiteLightsOptions.SHADOW_CUSTOM_SIZE.set(rounded);
            assertEquals(rounded, LiteLightsOptions.SHADOW_CUSTOM_SIZE.value(), "typed " + typed);
            assertEquals(rounded, LiteLightsOptions.SHADOW_CUSTOM_SIZE.roundTyped(typed), "typed " + typed);
        }
        LiteLightsOptions.SHADOW_CUSTOM_SIZE.reset();
    }
}
