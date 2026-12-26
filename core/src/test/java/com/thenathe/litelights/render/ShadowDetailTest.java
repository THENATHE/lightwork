package com.thenathe.litelights.render;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.thenathe.litelights.config.LiteLightsOptions;
import com.thenathe.litelights.render.RenderSettings.ShadowDetail;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class ShadowDetailTest {
    private static final long MIB = 1024L * 1024L;

    @Test
    void mapSizesRunFromFastestToUltra() {
        assertEquals(1024, ShadowDetail.FASTEST.mapSize());
        assertEquals(2048, ShadowDetail.FAST.mapSize());
        assertEquals(3072, ShadowDetail.SHARP.mapSize());
        assertEquals(4096, ShadowDetail.SHARPEST.mapSize());
        assertEquals(8192, ShadowDetail.ULTRA.mapSize());
    }

    @Test
    void videoMemoryMatchesTheDescription() {
        // Two 4-byte depth textures for the sun map, one for the mob map.
        assertEquals(12 * MIB, ShadowDetail.FASTEST.videoMemoryBytes(64));
        assertEquals(144 * MIB, ShadowDetail.SHARPEST.videoMemoryBytes(64));
        assertEquals(528 * MIB, ShadowDetail.ULTRA.videoMemoryBytes(64));
        assertEquals(76 * MIB, ShadowDetail.SHARP.videoMemoryBytes(32));
        assertEquals(88 * MIB, ShadowDetail.SHARP.videoMemoryBytes(64), "a larger map for mobs that cast shadows further away");
        assertEquals(512 * MIB, ShadowDetail.ULTRA.videoMemoryBytes(64) - 16 * MIB);
    }

    @Test
    void fallbackDropsToTheLargestTierThatFits() {
        assertEquals(ShadowDetail.ULTRA, ShadowDetail.ULTRA.fitting(16384));
        assertEquals(ShadowDetail.SHARPEST, ShadowDetail.ULTRA.fitting(8191));
        assertEquals(ShadowDetail.SHARPEST, ShadowDetail.ULTRA.fitting(4096));
        assertEquals(ShadowDetail.FAST, ShadowDetail.SHARPEST.fitting(2048));
        assertEquals(ShadowDetail.FASTEST, ShadowDetail.SHARPEST.fitting(512));
        assertEquals(ShadowDetail.SHARP, ShadowDetail.ULTRA.lower().lower());
        assertNull(ShadowDetail.FASTEST.lower());
    }

    @Test
    void settingsChoicesMatchTheRendererTiers() {
        assertEquals(
            // the settings turn Automatic into a size
            Arrays.stream(LiteLightsOptions.ShadowDetail.values()).filter(detail -> detail != LiteLightsOptions.ShadowDetail.PIXEL_ACCURATE)
                .map(Enum::name).toList(),
            Arrays.stream(ShadowDetail.values()).map(Enum::name).toList());
        assertEquals(
            Arrays.stream(LiteLightsOptions.ShadowOffset.values()).map(Enum::name).toList(),
            Arrays.stream(RenderSettings.ShadowOffset.values()).map(Enum::name).toList());
        assertEquals(1.5f, RenderSettings.ShadowOffset.BALANCED.texels());
        assertEquals(ShadowDetail.SHARPEST, RenderSettings.Shadows.DEFAULTS.detail());
    }

    @Test
    void customSizeFallsBackThroughTheFixedTiers() {
        assertArrayEquals(new int[] {12288, 8192, 4096, 3072, 2048, 1024}, ShadowDetail.sizesToTry(12288, 16384));
        assertArrayEquals(new int[] {1536, 1024}, ShadowDetail.sizesToTry(1536, 16384));
        assertArrayEquals(new int[] {512}, ShadowDetail.sizesToTry(512, 16384));
        assertArrayEquals(new int[] {8192, 4096, 3072, 2048, 1024}, ShadowDetail.sizesToTry(8192, 8192));
        // Too large for the device: straight to the largest fixed tier it can make.
        assertArrayEquals(new int[] {4096, 3072, 2048, 1024}, ShadowDetail.sizesToTry(8192, 6000));
        assertArrayEquals(new int[] {}, ShadowDetail.sizesToTry(4096, 900));
        assertEquals(ShadowDetail.ULTRA, ShadowDetail.CUSTOM.lower());
    }

    @Test
    void customSizeAndMobMapFollowTheTypedSize() {
        RenderSettings.Shadows defaults = RenderSettings.Shadows.DEFAULTS;
        RenderSettings.Shadows custom = new RenderSettings.Shadows(true, defaults.lightModel(), 1, 0, 1, 192, 192, ShadowDetail.CUSTOM,
            true, 32, true, true, defaults.farShadows(), defaults.offset(), 3584, defaults.redraw(), 0.5f, 2.0f, 0, defaults.method());
        assertEquals(3584, custom.sunMapSize());
        assertEquals(1024, custom.mobMapSize());
        RenderSettings.Shadows large = new RenderSettings.Shadows(true, defaults.lightModel(), 1, 0, 1, 192, 192, ShadowDetail.CUSTOM,
            true, 32, true, true, defaults.farShadows(), defaults.offset(), 4096, defaults.redraw(), 0.5f, 2.0f, 0, defaults.method());
        assertEquals(2048, large.mobMapSize());
        assertEquals(4096, defaults.sunMapSize());
    }
}
