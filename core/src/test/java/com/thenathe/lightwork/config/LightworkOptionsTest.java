package com.thenathe.lightwork.config;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thenathe.lightwork.render.api.RenderFeature;
import com.thenathe.lightwork.render.modules.ModuleRows;
import java.io.IOException;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The built-in options: defaults from the plan, unique ids, and English text for every row. */
class LightworkOptionsTest {
    @TempDir
    static Path folder;

    @BeforeAll
    static void loadOptions() {
        if (!LightworkConfig.loaded()) {
            LightworkConfig.useFile(folder.resolve(LightworkConfig.FILE_NAME));
        }
        LightworkConfig.init();
    }

    @Test
    void defaultsMatchThePlan() {
        assertTrue(LightworkOptions.PIXEL_LOCK_SUNBEAMS.on());
        assertEquals(LightworkOptions.AntiAliasing.OFF, LightworkOptions.ANTI_ALIASING.get());
        assertEquals(LightworkOptions.Clouds.LAYERED, LightworkOptions.CLOUDS.get(), "Layered since 1.3.1 (defaults131)");
        assertEquals(2, LightworkOptions.CLOUD_LAYERS.value());
        assertEquals(LightworkOptions.SkyPalette.COMPUTED, LightworkOptions.SKY_PALETTE.get());
        assertEquals(LightworkOptions.FogLook.HAZE, LightworkOptions.FOG_LOOK.get());
        assertEquals(2.0F, LightworkOptions.SUNBEAM_STRENGTH.value());
        assertEquals(LightworkOptions.SunbeamQuality.LOW, LightworkOptions.SUNBEAM_QUALITY.get());
        assertTrue(LightworkOptions.GLINT_WATER.on());
        assertEquals(LightworkOptions.WaterSparkle.GENTLE, LightworkOptions.WATER_SPARKLE.get());
        assertTrue(LightworkOptions.GLINT_ICE_SNOW.on());
        assertTrue(LightworkOptions.GLINT_METAL_GLASS.on());
        assertFalse(LightworkOptions.GLINT_SAND_STONE.on());
        assertEquals(LightworkOptions.JumpSplash.ADVANCED, LightworkOptions.JUMP_SPLASH.get());
        assertEquals(LightworkOptions.WaterPalette.ENHANCED, LightworkOptions.WATER_PALETTE.get());
        assertEquals(0.5F, LightworkOptions.GLINT_WATER_SOFTNESS.value());
        assertEquals(0.5F, LightworkOptions.GLINT_WATER_INTENSITY.value());
        assertEquals(0.5F, LightworkOptions.GLINT_GROUND_SOFTNESS.value());
        assertEquals(0.5F, LightworkOptions.GLINT_GROUND_INTENSITY.value());
        assertEquals(LightworkOptions.GradeSchedule.BY_TIME_OF_DAY, LightworkOptions.GRADE_SCHEDULE.get());
        assertEquals(192, LightworkOptions.SHADOW_REACH.value());
        assertTrue(LightworkOptions.SHADOWS_TO_LAND_EDGE.on());
        assertFalse(LightworkOptions.UNDERWATER_BLUR.on());
        assertEquals(4, LightworkOptions.LARGE_TEXTURE_SCALE.value());
        assertTrue(LightworkOptions.SWAY_GRASS.on());
        assertTrue(LightworkOptions.SWAY_PLANTS.on());
        assertTrue(LightworkOptions.SWAY_LEAVES.on());
        assertTrue(LightworkOptions.SWAY_LANTERNS.on());
        assertEquals(LightworkOptions.PrecipitationLook.LIGHTWORK, LightworkOptions.PRECIPITATION.get());
        assertTrue(LightworkOptions.STORM_ATMOSPHERE.on());
        assertTrue(LightworkOptions.GLASS_WEATHER.on());
        assertEquals(LightworkOptions.FoamMotion.DRIFTING, LightworkOptions.FOAM_MOTION.get());
        assertTrue(LightworkOptions.OCEAN_WAVES.on());
        assertTrue(LightworkOptions.RAIN_DRIPS.on());
        assertTrue(LightworkOptions.WALL_STREAKS.on());
        assertEquals(10, LightworkOptions.OUTLINE_SIZE.value());
        assertEquals(0.8F, LightworkOptions.OUTLINE_SATURATION.value());
        assertEquals(0.5F, LightworkOptions.OUTLINE_DIFFUSION.value());
        assertTrue(LightworkOptions.OUTLINE_WORN_ARMOUR.on());
        assertTrue(LightworkOptions.OUTLINE_HIDE_SHIMMER.on());
        assertEquals(0, LightworkConfig.registry().changedCount());
    }

    @Test
    void foamMotionIsAChoiceOnTheWaterPage() {
        assertEquals("water.foam_motion", LightworkOptions.FOAM_MOTION.id());
        assertEquals(List.of(LightworkOptions.FoamMotion.STATIONARY, LightworkOptions.FoamMotion.DRIFTING),
            LightworkOptions.FOAM_MOTION.choices());
        // No longer Experimental since defaults098, like Ocean waves.
        assertNull(LightworkOptions.FOAM_MOTION.tagKey());
        assertNull(LightworkOptions.OCEAN_WAVES.tagKey());
        assertEquals(Pages.WATER, LightworkOptions.FOAM_MOTION.page());
        assertEquals(Cost.FREE, LightworkOptions.FOAM_MOTION.costOf(LightworkOptions.FoamMotion.STATIONARY));
        assertEquals(Cost.LOW, LightworkOptions.FOAM_MOTION.costOf(LightworkOptions.FoamMotion.DRIFTING));
        // It moves the edge foam and the waterfall landing foam, so it greys out only with both off.
        assertTrue(LightworkOptions.FOAM_MOTION.active());
        LightworkOptions.EDGE_FOAM.set(false);
        assertTrue(LightworkOptions.FOAM_MOTION.active());
        LightworkOptions.ENHANCED_WATER.set(false);
        assertFalse(LightworkOptions.FOAM_MOTION.active());
        LightworkOptions.EDGE_FOAM.reset();
        LightworkOptions.ENHANCED_WATER.reset();
    }

    @Test
    void shoreRunUpAndWaveFoamGoWithOceanWavesAndTheirDefaults() {
        assertEquals("water.shore_run_up", LightworkOptions.SHORE_RUN_UP.id());
        assertEquals("water.wave_foam", LightworkOptions.WAVE_FOAM.id());
        assertEquals(Pages.WATER, LightworkOptions.SHORE_RUN_UP.page());
        assertEquals(Pages.WATER, LightworkOptions.WAVE_FOAM.page());
        // 1 is the run-up and the foam as Ocean waves drew them before these rows; the shaders
        // treat 1 as no change.
        assertEquals(2.0F, LightworkOptions.SHORE_RUN_UP.defaultValue(), "2 blocks since 1.3.1 (defaults131)");
        assertEquals(1.0F, LightworkOptions.WAVE_FOAM.defaultValue());
        assertEquals(1.0F, LightworkOptions.SHORE_RUN_UP.min());
        assertEquals(2.0F, LightworkOptions.SHORE_RUN_UP.max());
        assertEquals(0.25F, LightworkOptions.WAVE_FOAM.min());
        assertEquals(2.0F, LightworkOptions.WAVE_FOAM.max());
        assertEquals(LightworkOptions.OCEAN_WAVES, LightworkOptions.SHORE_RUN_UP.needs());
        assertEquals(LightworkOptions.OCEAN_WAVES, LightworkOptions.WAVE_FOAM.needs());
        // Ocean waves is on by default, so both rows start usable, and grey out with it off.
        assertTrue(LightworkOptions.SHORE_RUN_UP.active());
        assertTrue(LightworkOptions.WAVE_FOAM.active());
        LightworkOptions.OCEAN_WAVES.set(false);
        assertFalse(LightworkOptions.SHORE_RUN_UP.active());
        assertFalse(LightworkOptions.WAVE_FOAM.active());
        LightworkOptions.OCEAN_WAVES.reset();
        // The run-up moves in quarter blocks.
        LightworkOptions.SHORE_RUN_UP.set(1.6F);
        assertEquals(1.5F, LightworkOptions.SHORE_RUN_UP.value(), 1.0E-6);
        LightworkOptions.SHORE_RUN_UP.reset();
        LightworkOptions.OCEAN_WAVES.reset();
    }

    @Test
    void shoreWaterIsAChoiceThatGoesWithOceanWavesAndStartsAsFoamInWaterOut() {
        assertEquals("water.shore_film", LightworkOptions.SHORE_FILM.id());
        assertEquals(List.of(LightworkOptions.ShoreFilm.WATER, LightworkOptions.ShoreFilm.FOAM,
            LightworkOptions.ShoreFilm.FOAM_IN_WATER_OUT), LightworkOptions.SHORE_FILM.choices());
        // Water is the clear sheet the swash always drew, so nobody's look changes.
        assertEquals(LightworkOptions.ShoreFilm.FOAM_IN_WATER_OUT, LightworkOptions.SHORE_FILM.defaultValue(), "since 1.3.1 (defaults131)");
        assertEquals(Pages.WATER, LightworkOptions.SHORE_FILM.page());
        assertEquals(LightworkOptions.OCEAN_WAVES, LightworkOptions.SHORE_FILM.needs());
        assertTrue(LightworkOptions.SHORE_FILM.active());
        LightworkOptions.OCEAN_WAVES.set(false);
        assertFalse(LightworkOptions.SHORE_FILM.active());
        LightworkOptions.OCEAN_WAVES.reset();
        // Its row sits with the other Ocean waves rows, right after Shore run-up.
        List<Option<?>> water = LightworkConfig.registry().all().stream().filter(option -> Pages.WATER.equals(option.page())).toList();
        assertEquals(water.indexOf(LightworkOptions.SHORE_RUN_UP) + 1, water.indexOf(LightworkOptions.SHORE_FILM));
    }

    @Test
    void oreSparkleMotionGoesWithTheOreGlintAndStartsGentle() {
        assertEquals("lighting.ore_sparkle", LightworkOptions.ORE_SPARKLE.id());
        assertEquals(List.of(LightworkOptions.OreSparkle.STILL, LightworkOptions.OreSparkle.GENTLE),
            LightworkOptions.ORE_SPARKLE.choices());
        assertEquals(LightworkOptions.OreSparkle.GENTLE, LightworkOptions.ORE_SPARKLE.defaultValue());
        assertEquals(Pages.LIGHTING, LightworkOptions.ORE_SPARKLE.page());
        assertEquals(LightworkOptions.GLINT_ORES, LightworkOptions.ORE_SPARKLE.needs());
        assertTrue(LightworkOptions.ORE_SPARKLE.active());
        LightworkOptions.GLINT_ORES.set(false);
        assertFalse(LightworkOptions.ORE_SPARKLE.active());
        LightworkOptions.GLINT_ORES.reset();
        // Its row sits right under Glint on ores and crystals.
        List<Option<?>> lighting = LightworkConfig.registry().all().stream().filter(option -> Pages.LIGHTING.equals(option.page())).toList();
        assertEquals(lighting.indexOf(LightworkOptions.GLINT_ORES) + 1, lighting.indexOf(LightworkOptions.ORE_SPARKLE));
    }

    @Test
    void glassWeatherAndRainDetailsDontDependOnTheRainMode() {
        LightworkOptions.PRECIPITATION.set(LightworkOptions.PrecipitationLook.VANILLA);
        assertTrue(LightworkOptions.GLASS_WEATHER.active());
        assertTrue(LightworkOptions.RAIN_DRIPS.active());
        assertTrue(LightworkOptions.WALL_STREAKS.active());
        LightworkOptions.PARTICLE_DENSITY.set(LightworkOptions.ParticleDensity.OFF);
        assertFalse(LightworkOptions.RAIN_DRIPS.active(), "drips are particles");
        assertTrue(LightworkOptions.GLASS_WEATHER.active(), "glass weather is drawn in the shader");
        LightworkOptions.PARTICLE_DENSITY.reset();
        LightworkOptions.PRECIPITATION.reset();
    }

    @Test
    void everyFeatureStartsReady() {
        for (Option<?> option : LightworkConfig.registry().all()) {
            assertTrue(option.feature().state() instanceof RowState.Ready, option.id());
        }
        assertTrue(LightworkOptions.ANTI_ALIASING.choiceState(LightworkOptions.AntiAliasing.TAA) instanceof RowState.Ready);
        assertTrue(LightworkOptions.ANTI_ALIASING.choiceState(LightworkOptions.AntiAliasing.FXAA) instanceof RowState.Ready);
    }

    @Test
    void choiceCostsFollowTheChoice() {
        assertEquals(Cost.FREE, LightworkOptions.ANTI_ALIASING.currentCost());
        assertEquals(Cost.LOW, LightworkOptions.ANTI_ALIASING.costOf(LightworkOptions.AntiAliasing.FXAA));
        assertEquals(Cost.MEDIUM, LightworkOptions.ANTI_ALIASING.costOf(LightworkOptions.AntiAliasing.TAA));
    }

    @Test
    void gradeSlidersShowOneTimeOfDayAtATime() {
        LightworkOptions.GRADE_SCHEDULE.set(LightworkOptions.GradeSchedule.ALL_DAY);
        assertTrue(LightworkOptions.grade(LightworkOptions.GradeTime.ALL_DAY).exposure().shown());
        assertFalse(LightworkOptions.grade(LightworkOptions.GradeTime.DUSK).exposure().shown());
        LightworkOptions.GRADE_SCHEDULE.set(LightworkOptions.GradeSchedule.BY_TIME_OF_DAY);
        LightworkOptions.editGradeTime(LightworkOptions.GradeTime.DUSK);
        assertTrue(LightworkOptions.grade(LightworkOptions.GradeTime.DUSK).exposure().shown());
        assertFalse(LightworkOptions.grade(LightworkOptions.GradeTime.ALL_DAY).exposure().shown());
        LightworkOptions.GRADE_SCHEDULE.reset();
        assertEquals(16, LightworkOptions.grade(LightworkOptions.GradeTime.NIGHT).sliders().size());
    }

    @Test
    void defaultGradeIsGentleAndNeutralStaysReachable() {
        LightworkOptions.ColourGrade dusk = LightworkOptions.grade(LightworkOptions.GradeTime.DUSK);
        assertTrue(dusk.temperature().defaultValue() > 0.0F, "dusk starts warm");
        assertTrue(dusk.vibrance().defaultValue() > 0.0F);
        assertTrue(LightworkOptions.grade(LightworkOptions.GradeTime.NIGHT).temperature().defaultValue() < 0.0F, "night starts cool");
        LightworkOptions.ColourGrade midday = LightworkOptions.grade(LightworkOptions.GradeTime.MIDDAY);
        assertEquals(0.0F, midday.exposure().defaultValue());
        assertEquals(0.0F, midday.contrast().defaultValue());
        assertEquals(0.0F, midday.temperature().defaultValue());
        for (FloatOption slider : LightworkOptions.grade(LightworkOptions.GradeTime.ALL_DAY).sliders()) {
            float neutral = slider.id().endsWith("_strength") ? 1.0F : 0.0F;
            assertEquals(neutral, slider.defaultValue(), slider.id() + " starts neutral in the all-day set");
        }
        // Neutral is still a position on every slider, and setting it counts as a change.
        dusk.temperature().set(0.0F);
        assertEquals(0.0F, dusk.temperature().value());
        assertTrue(dusk.temperature().isChanged());
        dusk.temperature().reset();
        dusk.blueStrength().set(1.0F);
        assertEquals(1.0F, dusk.blueStrength().value());
        dusk.blueStrength().reset();
        assertFalse(dusk.temperature().isChanged());
    }

    @Test
    void subSwitchesFollowTheirMasterSwitch() {
        assertTrue(LightworkOptions.LARGE_TEXTURE_SCALE.active());
        LightworkOptions.LARGE_WATER_TEXTURES.set(false);
        assertFalse(LightworkOptions.LARGE_TEXTURE_SCALE.active());
        assertEquals(4, LightworkOptions.LARGE_TEXTURE_SCALE.value(), "greying out never changes the value");
        LightworkOptions.LARGE_WATER_TEXTURES.reset();
    }

    @Test
    void everyRowHasEnglishText() {
        JsonObject english = UnifiedConfig.english();
        List<String> missing = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (Option<?> option : LightworkConfig.registry().all()) {
            assertTrue(ids.add(option.id()), "unique id " + option.id());
            String section = SettingsLayout.sectionOf(option, LightworkConfig.registry());
            List<String> keys = new ArrayList<>(List.of(option.labelKey(), option.descriptionKey(),
                    Pages.captionKey(section), Pages.captionKey(Pages.parentSection(section)),
                    "lightwork.page." + option.page()));
            if (option.creditKey() != null) {
                keys.add(option.creditKey());
            }
            if (option instanceof EnumOption<?> choice) {
                addChoiceKeys(choice, keys);
            }
            for (String key : keys) {
                if (!english.has(key) && !missing.contains(key)) {
                    missing.add(key);
                }
            }
        }
        assertEquals(List.of(), missing);
    }

    private static <E extends Enum<E>> void addChoiceKeys(EnumOption<E> option, List<String> keys) {
        for (E choice : option.choices()) {
            keys.add(option.choiceKey(choice));
            if (option.tagKey(choice) != null) {
                keys.add(option.tagKey(choice));
            }
        }
    }

    /**
     * Every render feature reports on a row some option really belongs to. Feature.of creates a
     * row for any id, so a mistyped id would otherwise report into a row nobody sees.
     */
    @Test
    void everyRenderFeatureNamesARealRow() {
        // The far terrain module declares its own rows through the internal API, as it does in game.
        ModuleRows.declareFarTerrain();
        Set<String> rows = new HashSet<>();
        for (Option<?> option : LightworkConfig.registry().all()) {
            rows.add(option.feature().id());
            if (option instanceof EnumOption<?> choice) {
                addChoiceRows(choice, rows);
            }
        }
        // LightOptions has the rows of these two say whether the card can send rays at all, and then what they report
        assertTrue(rows.containsAll(Set.of(LightOptions.TRACED_SUNBEAMS_FEATURE, LightOptions.TRACED_REFLECTIONS_FEATURE)));
        rows.addAll(Set.of(RenderFeature.LIGHT_SHAFTS.settingsFeature(), RenderFeature.TRACED_REFLECTIONS.settingsFeature()));
        for (RenderFeature feature : RenderFeature.values()) {
            String row = feature.settingsFeature();
            assertTrue(row == null || rows.contains(row), feature + " reports on " + row + ", which no option has");
        }
    }

    private static <E extends Enum<E>> void addChoiceRows(EnumOption<E> option, Set<String> rows) {
        for (E choice : option.choices()) {
            if (option.choiceFeature(choice) != null) {
                rows.add(option.choiceFeature(choice).id());
            }
        }
    }
}
