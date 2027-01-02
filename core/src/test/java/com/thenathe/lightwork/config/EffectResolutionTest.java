package com.thenathe.lightwork.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.lightwork.config.LightworkOptions.EffectResolution;
import com.thenathe.lightwork.config.LightworkOptions.LightingMode;
import com.thenathe.lightwork.config.LightworkOptions.ShadowEdges;
import com.thenathe.lightwork.config.LightworkOptions.Upscaling;
import com.thenathe.lightwork.render.gridrays.ShadowMaskPass;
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
        assertEquals(EffectResolution.FULL, LightworkOptions.SUN_SHADOW_RESOLUTION.get());
        assertEquals(EffectResolution.HALF, LightworkOptions.MIST_RESOLUTION.get());
        assertEquals(EffectResolution.HALF, LightworkOptions.TRACED_SUNBEAM_RESOLUTION.get());
    }

    @Test
    void aFileWithTheRowsIsRead() {
        game.write(LightworkConfig.FILE_NAME, """
            {"schema": %d, "options": {"shadows.sun_resolution": "quarter", "fog.mist_resolution": "full",
                "lighting.traced_sunbeam_resolution": "quarter"}}""".formatted(ConfigMigrations.CURRENT_SCHEMA)).start();
        assertEquals(EffectResolution.QUARTER, LightworkOptions.SUN_SHADOW_RESOLUTION.get());
        assertEquals(EffectResolution.FULL, LightworkOptions.MIST_RESOLUTION.get());
        assertEquals(EffectResolution.QUARTER, LightworkOptions.TRACED_SUNBEAM_RESOLUTION.get());
    }

    @Test
    void aPictureIsNeverWithoutPixels() {
        assertEquals(3441, EffectResolution.FULL.of(3441));
        assertEquals(1720, EffectResolution.HALF.of(3441));
        assertEquals(860, EffectResolution.QUARTER.of(3441));
        assertEquals(1, EffectResolution.QUARTER.of(2));
    }

    /** What the world is drawn in at 80, 67 and 50 % of a window 3440 pixels wide. */
    @Test
    void byTheWindowAPictureIsAShareOfItButNeverLargerThanWhatIsDrawn() {
        assertEquals(860, EffectResolution.QUARTER.of(2752, 3440));
        assertEquals(860, EffectResolution.QUARTER.of(2293, 3440));
        assertEquals(860, EffectResolution.QUARTER.of(1720, 3440));
        assertEquals(1720, EffectResolution.HALF.of(2752, 3440));
        assertEquals(1720, EffectResolution.HALF.of(1720, 3440));
        assertEquals(1721, EffectResolution.HALF.of(1721, 3441), "one short of it is only the rounding");
        for (int drawn : new int[] {3440, 2752, 2293, 1720}) {
            assertEquals(drawn, EffectResolution.FULL.of(drawn, 3440));
        }
    }

    @Test
    void byTheWindowNothingChangesWhereTheWorldIsDrawnAtItsSize() {
        for (EffectResolution resolution : EffectResolution.values()) {
            for (int size : new int[] {720, 1376, 1377, 3440, 3441}) {
                assertEquals(resolution.of(size), resolution.of(size, size));
            }
        }
    }

    @Test
    void anOlderFileHasTheSunsShadowsGoByWhatIsDrawn() {
        game.write(LightworkConfig.FILE_NAME, """
            {"schema": %d, "options": {"shadows.sun_resolution": "quarter", "general.upscaling": "fsr3", "general.render_scale": 80}}"""
            .formatted(ConfigMigrations.CURRENT_SCHEMA)).start();
        assertEquals(EffectResolution.QUARTER, LightworkOptions.SUN_SHADOW_RESOLUTION.get());
        assertFalse(LightworkOptions.SUN_RESOLUTION_BY_WINDOW.get());
        assertFalse(LightworkOptions.SUN_RESOLUTION_BY_WINDOW.on());
        LightworkOptions.SUN_RESOLUTION_BY_WINDOW.set(true);
        game.file.save();
        assertTrue(game.options().get("shadows.sun_resolution_by_window").getAsBoolean());
    }

    @Test
    void goingByTheWindowIsOnlyThereWhereItMakesADifference() {
        game.start();
        LightworkOptions.LIGHTING_MODE.set(LightingMode.GRID);
        LightworkOptions.UPSCALING.set(Upscaling.FSR3);
        LightworkOptions.SUN_SHADOW_RESOLUTION.set(EffectResolution.HALF);
        assertTrue(LightworkOptions.SUN_RESOLUTION_BY_WINDOW.active());
        LightworkOptions.SUN_SHADOW_RESOLUTION.set(EffectResolution.FULL);
        assertFalse(LightworkOptions.SUN_RESOLUTION_BY_WINDOW.active());
        LightworkOptions.SUN_SHADOW_RESOLUTION.set(EffectResolution.HALF);
        LightworkOptions.UPSCALING.set(Upscaling.OFF);
        assertFalse(LightworkOptions.SUN_RESOLUTION_BY_WINDOW.active());
    }

    /** Without the blur and Reuse last frame every surface sends its own ray, unless the picture is to be smaller. */
    @Test
    void aSmallerPictureOfTheSunsShadowsNeedsThePassThatDrawsIt() {
        game.start();
        LightworkOptions.SHADOW_EDGES.set(ShadowEdges.OFF);
        LightworkOptions.REUSE_LAST_FRAME.set(false);
        assertFalse(ShadowMaskPass.wanted());
        for (EffectResolution resolution : List.of(EffectResolution.HALF, EffectResolution.QUARTER)) {
            LightworkOptions.SUN_SHADOW_RESOLUTION.set(resolution);
            assertTrue(ShadowMaskPass.wanted());
        }
    }

    @Test
    void theSunsRowIsOnlyThereWhereGridRaysFindItsShadows() {
        game.start();
        LightworkOptions.LIGHTING_MODE.set(LightingMode.GRID);
        assertTrue(LightingPlan.gridSunShadows(OptionValues.LIVE));
        LightworkOptions.LIGHTING_MODE.set(LightingMode.VANILLA);
        assertFalse(LightingPlan.gridSunShadows(OptionValues.LIVE));
    }
}
