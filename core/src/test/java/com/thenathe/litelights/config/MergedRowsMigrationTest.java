package com.thenathe.litelights.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Schema 15: what the rows that went into another one said, and what the row that is left says for it. */
class MergedRowsMigrationTest {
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

    /** Starts with a file of the version before, and saves it. */
    private JsonObject upgraded(String options) {
        JsonObject before = UnifiedConfig.json("{" + options + "}");
        game.write(LiteLightsConfig.FILE_NAME, "{\"schema\": 14, \"options\": {" + options + "}}").start();
        game.file.save();
        JsonObject after = game.options();
        for (AlwaysOn part : AlwaysOn.values()) {
            if (before.has(part.id())) {
                assertEquals(before.get(part.id()), after.get(part.id()), part.id() + " stays in the file");
            }
        }
        return after;
    }

    @Test
    void theDefaultsStayTheDefaults() {
        upgraded("""
                "general.modded_biome_fog": true, "general.natural_foliage": true, "general.shader_loop_caps": true, "sky.cloud_density_shared": true,
                "sky.cloud_density": 1.0, "sky.cloud_levels": 4, "lighting.sunbeams": true, "lighting.sunbeam_strength": 2.0,
                "lighting.underwater_sunbeams": true, "lighting.underwater_sunbeam_strength": 1.5, "water.large_water_scale": 4, "water.large_lava_scale": 4,
                "weather.glass": true, "weather.glass_frost": true, "weather.glass_dust": true, "weather.grouped_drops": true,
                "far_terrain.seed_refine_impact": "low", "far_terrain.seed_refine_pause": "fps_30\"""");
        assertEquals(0, LiteLightsConfig.registry().changedCount());
    }

    @ParameterizedTest
    @CsvSource({"true, true, true", "true, false, false", "false, true, true", "false, false, false"})
    void worldColoursGoByTheGreens(boolean fog, boolean foliage, boolean both) {
        upgraded("\"general.modded_biome_fog\": %b, \"general.natural_foliage\": %b".formatted(fog, foliage));
        assertEquals(both, LiteLightsOptions.WORLD_COLOURS.on());
    }

    @ParameterizedTest
    @CsvSource({"true, true, true, true", "true, true, false, true", "true, false, true, false", "true, false, false, false", "false, true, true, false"})
    void weatherOnGlassGoesByFrostAndSnow(boolean glass, boolean frost, boolean dust, boolean all) {
        upgraded("\"weather.glass\": %b, \"weather.glass_frost\": %b, \"weather.glass_dust\": %b".formatted(glass, frost, dust));
        assertEquals(all, LiteLightsOptions.GLASS_WEATHER.on());
    }

    @Test
    void lavaTakesTheSizeOfWater() {
        JsonObject after = upgraded("\"water.large_water_scale\": 3, \"water.large_lava_scale\": 8");
        assertEquals(3, LiteLightsOptions.LARGE_TEXTURE_SCALE.value());
        assertEquals(8, after.get("water.large_lava_scale").getAsInt());
    }

    /** In the air, under water: whether each is on and how strong, before and after. */
    @ParameterizedTest
    @CsvSource({
        "true,  3.0, true,  1.5, true,  3.0, true",
        "true,  2.0, true,  3.0, true,  2.0, true",
        "false, 2.0, true,  3.0, false, 4.0, true",
        "false, 2.0, true,  0.6, false, 0.8, true",
        "false, 2.0, true,  4.0, false, 4.0, true",
        "false, 1.0, true,  3.0, false, 1.0, true",
        "false, 2.0, false, 3.0, false, 2.0, false",
        "true,  2.0, true,  0.0, true,  2.0, false",
        "true,  0.0, true,  1.5, false, 2.0, true",
        "true,  0.0, true,  0.0, false, 0.0, false",
    })
    void oneStrengthForAllSunbeams(boolean inAir, float strength, boolean underWater, float underWaterStrength,
                                   boolean inAirAfter, float strengthAfter, boolean underWaterAfter) {
        JsonObject after = upgraded("""
                "lighting.sunbeams": %b, "lighting.sunbeam_strength": %s, "lighting.underwater_sunbeams": %b, "lighting.underwater_sunbeam_strength": %s"""
                .formatted(inAir, strength, underWater, underWaterStrength));
        assertEquals(inAirAfter, LiteLightsOptions.SUNBEAMS.on());
        assertEquals(strengthAfter, LiteLightsOptions.SUNBEAM_STRENGTH.value(), 1.0e-6F);
        assertEquals(underWaterAfter, LiteLightsOptions.UNDERWATER_SUNBEAMS.on());
        assertEquals(underWaterStrength, after.get("lighting.underwater_sunbeam_strength").getAsFloat(), "stays in the file");
    }

    @Test
    void vanillaLightingOnlyShowsTheUnderwaterOnes() {
        upgraded("\"lighting.mode\": \"vanilla\", \"lighting.underwater_sunbeam_strength\": 0.9");
        assertEquals(1.2F, LiteLightsOptions.SUNBEAM_STRENGTH.value(), 1.0e-6F);
        assertTrue(LiteLightsOptions.SUNBEAMS.on());
    }

    @ParameterizedTest
    @CsvSource({"true, 0.8, 4, 0.8", "false, 0.35, 4, 1.4", "false, 0.5, 4, 2.0", "false, 1.0, 4, 2.0", "false, 0.7, 1, 0.7", "false, 0.4, 3, 1.2"})
    void aDensityOfEachLevelBecomesThatOfTheSky(boolean shared, float density, int levels, float after) {
        upgraded("\"sky.cloud_density_shared\": %b, \"sky.cloud_density\": %s, \"sky.cloud_levels\": %d".formatted(shared, density, levels));
        assertEquals(after, LiteLightsOptions.CLOUD_DENSITY.value(), 1.0e-6F);
        assertEquals(levels, LiteLightsOptions.CLOUD_LEVELS.value());
    }

    @Test
    void refiningKeepsItsImpact() {
        JsonObject after = upgraded("\"far_terrain.seed_refine_impact\": \"high\", \"far_terrain.seed_refine_pause\": \"fps_60\"");
        assertEquals("HIGH", LiteLightsConfig.registry().get("far_terrain.seed_refine_impact").get().toString());
        assertEquals("fps_60", after.get("far_terrain.seed_refine_pause").getAsString());
    }

    @Test
    void whatIsChosenSinceStays() {
        upgraded("\"weather.glass_frost\": false, \"sky.cloud_density_shared\": false, \"lighting.underwater_sunbeam_strength\": 0.0");
        LiteLightsOptions.GLASS_WEATHER.set(true);
        LiteLightsOptions.CLOUD_DENSITY.set(0.5F);
        LiteLightsOptions.UNDERWATER_SUNBEAMS.set(true);
        game.file.save();
        game.start();
        assertTrue(LiteLightsOptions.GLASS_WEATHER.on());
        assertEquals(0.5F, LiteLightsOptions.CLOUD_DENSITY.value());
        assertTrue(LiteLightsOptions.UNDERWATER_SUNBEAMS.on());
    }

    @Test
    void theOldFileOfLiteLightsIsReadTheSameWay() {
        game.liteLightsOptions("\"weather.glass_frost\": false, \"sky.cloud_density_shared\": false, \"sky.cloud_density\": 0.3").start();
        assertFalse(LiteLightsOptions.GLASS_WEATHER.on());
        assertEquals(1.2F, LiteLightsOptions.CLOUD_DENSITY.value(), 1.0e-6F);
        LiteLightsOptions.GLASS_WEATHER.set(true);
        game.file.save();
        game.start();
        assertTrue(LiteLightsOptions.GLASS_WEATHER.on(), "only the first time");
    }
}
