package com.thenathe.lightwork.config;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thenathe.lightwork.config.LightworkOptions.StormFog;
import com.thenathe.lightwork.config.LightworkOptions.StormType;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The defaults changed in defaults098 reach new installs only. A settings file from 0.9.7 holds
 * every option, the old defaults included, and must load and save exactly as it was; a file that
 * lacks a key gets the new default for it.
 */
class SavedDefaultsTest {
    @TempDir
    static Path configFolder;

    @TempDir
    Path folder;

    @BeforeAll
    static void loadOptions() {
        if (!LightworkConfig.loaded()) {
            LightworkConfig.useFile(configFolder.resolve(LightworkConfig.FILE_NAME));
        }
        LightworkConfig.init();
    }

    @Test
    void aFileFrom097KeepsTheOldDefaults() throws IOException {
        Path path = folder.resolve("lightwork.json");
        Files.writeString(path, """
                {
                  "schema": 3,
                  "options": {
                    "sky.palette": "vanilla_colours",
                    "sky.cloud_layers": 1,
                    "vegetation.sway_grass": false,
                    "vegetation.sway_plants": false,
                    "vegetation.sway_leaves": false,
                    "water.palette": "vanilla_colours",
                    "water.foam_motion": "stationary",
                    "water.ocean_waves": false,
                    "outlines.hide_shimmer": false,
                    "shadows.reach": 256,
                    "weather.storms.rain.fog": "normal",
                    "weather.storms.snow.fog": "normal",
                    "weather.storms.sandstorm.fog": "normal"
                  }
                }""");
        OptionRegistry registry = LightworkConfig.registry();
        try {
            ConfigFile file = new ConfigFile(path, registry, ConfigMigrations.standard());
            file.load();
            assertEquals(LightworkOptions.SkyPalette.VANILLA_COLOURS, LightworkOptions.SKY_PALETTE.get());
            assertEquals(1, LightworkOptions.CLOUD_LAYERS.value());
            assertFalse(LightworkOptions.SWAY_GRASS.on());
            assertFalse(LightworkOptions.SWAY_PLANTS.on());
            assertFalse(LightworkOptions.SWAY_LEAVES.on());
            // Not in a file from before 0.9.9: it takes its default.
            assertTrue(LightworkOptions.SWAY_LANTERNS.on());
            assertEquals(LightworkOptions.WaterPalette.VANILLA_COLOURS, LightworkOptions.WATER_PALETTE.get());
            assertEquals(LightworkOptions.FoamMotion.STATIONARY, LightworkOptions.FOAM_MOTION.get());
            assertFalse(LightworkOptions.OCEAN_WAVES.on());
            assertFalse(LightworkOptions.OUTLINE_HIDE_SHIMMER.on());
            assertEquals(256, LightworkOptions.SHADOW_REACH.value());
            assertEquals(StormFog.NORMAL, LightworkOptions.storm(StormType.RAIN).fog().get());
            assertEquals(StormFog.NORMAL, LightworkOptions.storm(StormType.SANDSTORM).fog().get());

            file.save();
            JsonObject options = JsonParser.parseString(Files.readString(path)).getAsJsonObject().getAsJsonObject("options");
            assertEquals("vanilla_colours", options.get("sky.palette").getAsString());
            assertEquals(256, options.get("shadows.reach").getAsInt());
            assertFalse(options.get("water.ocean_waves").getAsBoolean());
            assertEquals("normal", options.get("weather.storms.snow.fog").getAsString());
            assertTrue(Files.exists(folder.resolve("lightwork.json.schema3.bak")),
                "backed up for Snowy leaves' step (visual-snow-120), which leaves these values as they were");
        } finally {
            registry.resetAll();
        }
    }

    @Test
    void aFileFrom098KeepsItsWavesAndTakesTodaysShoreWater() throws IOException {
        Path path = folder.resolve("lightwork.json");
        Files.writeString(path, """
                {
                  "schema": 3,
                  "options": {
                    "water.ocean_waves": true,
                    "water.shore_run_up": 1.75,
                    "water.wave_foam": 1.5,
                    "water.edge_foam": false
                  }
                }""");
        OptionRegistry registry = LightworkConfig.registry();
        try {
            ConfigFile file = new ConfigFile(path, registry, ConfigMigrations.standard());
            file.load();
            // Not in a file from 0.9.8: today's default (Foam in, water out since 1.3.1).
            assertEquals(LightworkOptions.ShoreFilm.FOAM_IN_WATER_OUT, LightworkOptions.SHORE_FILM.get());
            assertEquals(1.75F, LightworkOptions.SHORE_RUN_UP.value(), 1.0E-6);
            assertEquals(1.5F, LightworkOptions.WAVE_FOAM.value(), 1.0E-6);
            assertFalse(LightworkOptions.EDGE_FOAM.on());

            LightworkOptions.SHORE_FILM.set(LightworkOptions.ShoreFilm.FOAM);
            file.save();
            JsonObject options = JsonParser.parseString(Files.readString(path)).getAsJsonObject().getAsJsonObject("options");
            assertEquals("foam", options.get("water.shore_film").getAsString());
            assertEquals(1.75F, options.get("water.shore_run_up").getAsFloat(), 1.0E-6);
            registry.resetAll();
            file.load();
            assertEquals(LightworkOptions.ShoreFilm.FOAM, LightworkOptions.SHORE_FILM.get());
        } finally {
            registry.resetAll();
        }
    }

    @Test
    void aMissingKeyGetsTheNewDefault() throws IOException {
        Path path = folder.resolve("lightwork.json");
        Files.writeString(path, """
                {
                  "schema": 3,
                  "options": { "shadows.reach": 320 }
                }""");
        OptionRegistry registry = LightworkConfig.registry();
        try {
            new ConfigFile(path, registry, ConfigMigrations.standard()).load();
            assertEquals(320, LightworkOptions.SHADOW_REACH.value());
            assertEquals(LightworkOptions.SkyPalette.COMPUTED, LightworkOptions.SKY_PALETTE.get());
            assertTrue(LightworkOptions.OCEAN_WAVES.on());
            assertEquals(StormFog.LIGHT, LightworkOptions.storm(StormType.SNOW).fog().get());
            assertEquals(StormFog.NORMAL, LightworkOptions.storm(StormType.BLIZZARD).fog().get());
        } finally {
            registry.resetAll();
        }
    }
}
