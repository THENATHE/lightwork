package com.thenathe.litelights.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.litelights.config.LiteLightsOptions.EffectResolution;
import com.thenathe.litelights.config.LiteLightsOptions.LightingMode;
import com.thenathe.litelights.config.LiteLightsOptions.ShadowEdges;
import com.thenathe.litelights.render.gridrays.ShadowMaskPass;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The rows that make an effect's own picture smaller than the screen: what they start as, and what they ask for. */
class EffectResolutionTest {
    @TempDir
    static Path configFolder;

    @TempDir
    Path folder;

    private UnifiedConfig game;

    @BeforeEach
    void loadOptions() {
        UnifiedConfig.loadOptions(configFolder);
        game = new UnifiedConfig(folder);
    }

    @AfterEach
    void putBack() {
        UnifiedConfig.putBack();
    }

    @Test
    void everyEffectStartsAtTheResolutionItAlwaysHad() {
        game.start();
        assertEquals(EffectResolution.FULL, LiteLightsOptions.SUN_SHADOW_RESOLUTION.get());
        assertEquals(EffectResolution.HALF, LiteLightsOptions.MIST_RESOLUTION.get());
        assertEquals(EffectResolution.HALF, LiteLightsOptions.TRACED_SUNBEAM_RESOLUTION.get());
    }

    @Test
    void aFileWithTheRowsIsRead() {
        game.write(LiteLightsConfig.FILE_NAME, """
            {"schema": %d, "options": {"shadows.sun_resolution": "quarter", "fog.mist_resolution": "full",
                "lighting.traced_sunbeam_resolution": "quarter"}}""".formatted(ConfigMigrations.CURRENT_SCHEMA)).start();
        assertEquals(EffectResolution.QUARTER, LiteLightsOptions.SUN_SHADOW_RESOLUTION.get());
        assertEquals(EffectResolution.FULL, LiteLightsOptions.MIST_RESOLUTION.get());
        assertEquals(EffectResolution.QUARTER, LiteLightsOptions.TRACED_SUNBEAM_RESOLUTION.get());
    }

    @Test
    void aPictureIsNeverWithoutPixels() {
        assertEquals(3441, EffectResolution.FULL.of(3441));
        assertEquals(1720, EffectResolution.HALF.of(3441));
        assertEquals(860, EffectResolution.QUARTER.of(3441));
        assertEquals(1, EffectResolution.QUARTER.of(2));
    }

    /** Without the blur and Reuse last frame every surface sends its own ray, unless the picture is to be smaller. */
    @Test
    void aSmallerPictureOfTheSunsShadowsNeedsThePassThatDrawsIt() {
        game.start();
        LiteLightsOptions.SHADOW_EDGES.set(ShadowEdges.OFF);
        LiteLightsOptions.REUSE_LAST_FRAME.set(false);
        assertFalse(ShadowMaskPass.wanted());
        for (EffectResolution resolution : List.of(EffectResolution.HALF, EffectResolution.QUARTER)) {
            LiteLightsOptions.SUN_SHADOW_RESOLUTION.set(resolution);
            assertTrue(ShadowMaskPass.wanted());
        }
    }

    @Test
    void theSunsRowIsOnlyThereWhereGridRaysFindItsShadows() {
        game.start();
        LiteLightsOptions.LIGHTING_MODE.set(LightingMode.LITE);
        assertTrue(LightingPlan.gridSunShadows(OptionValues.LIVE));
        LiteLightsOptions.LIGHTING_MODE.set(LightingMode.VANILLA);
        assertFalse(LightingPlan.gridSunShadows(OptionValues.LIVE));
    }
}
