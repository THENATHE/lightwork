package com.thenathe.lightwork.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thenathe.lightwork.render.modules.ModuleRows;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The defaults the owner changed in 1.3.1 (defaults131): visual snow on, Shore run-up 2 blocks,
 * Shore water Foam in, water out, far terrain on, Grass on all sides beside LambdaBetterGrass
 * (GrassSidesDefaultTest, InstalledModDefaultsTest), clouds Layered. They reach fresh installs and
 * keys a file doesn't hold. A file 1.3.0 wrote holds every key, so it loads and saves as it was;
 * the creator's recommended gives such a player the new switches and clouds.
 */
class Defaults131Test {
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
        ModuleRows.declareFarTerrain();
    }

    private static Option<?> option(String id) {
        return LightworkConfig.registry().get(id);
    }

    @Test
    void theNewDefaults() {
        assertEquals(true, LightworkOptions.VISUAL_SNOW.defaultValue());
        assertEquals(2.0F, LightworkOptions.SHORE_RUN_UP.defaultValue());
        assertEquals(LightworkOptions.ShoreFilm.FOAM_IN_WATER_OUT, LightworkOptions.SHORE_FILM.defaultValue());
        assertEquals(true, option("far_terrain.enabled").defaultValue());
        assertEquals(false, option("far_terrain.grass_sides").defaultValue(), "no LambdaBetterGrass in the tests");
        assertEquals(LightworkOptions.Clouds.LAYERED, LightworkOptions.CLOUDS.defaultValue());
    }

    @Test
    void aFreshInstallGetsThemAndSavesThem() throws IOException {
        Path path = folder.resolve("lightwork.json");
        OptionRegistry registry = LightworkConfig.registry();
        try {
            ConfigFile file = new ConfigFile(path, registry, ConfigMigrations.standard());
            file.load();
            assertTrue(file.startedWithoutFile());
            file.save();
            JsonObject options = JsonParser.parseString(Files.readString(path)).getAsJsonObject().getAsJsonObject("options");
            assertTrue(options.get("weather.visual_snow").getAsBoolean());
            assertEquals(2.0F, options.get("water.shore_run_up").getAsFloat());
            assertEquals("foam_in_water_out", options.get("water.shore_film").getAsString());
            assertTrue(options.get("far_terrain.enabled").getAsBoolean());
            assertFalse(options.get("far_terrain.grass_sides").getAsBoolean());
            assertEquals("layered", options.get("sky.clouds").getAsString());
        } finally {
            registry.resetAll();
        }
    }

    @Test
    void aFileFrom130KeepsEveryValue() throws IOException {
        Path path = folder.resolve("lightwork.json");
        String written;
        try (InputStream stream = Defaults131Test.class.getResourceAsStream("/config/litelights-1.3.0.json")) {
            written = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
        Files.writeString(path, written);
        JsonObject before = JsonParser.parseString(written).getAsJsonObject().getAsJsonObject("options");
        OptionRegistry registry = LightworkConfig.registry();
        try {
            ConfigFile file = new ConfigFile(path, registry, ConfigMigrations.standard());
            file.load();
            assertFalse(LightworkOptions.VISUAL_SNOW.on());
            assertEquals(1.0F, LightworkOptions.SHORE_RUN_UP.value());
            assertEquals(LightworkOptions.ShoreFilm.WATER, LightworkOptions.SHORE_FILM.get());
            assertEquals(false, option("far_terrain.enabled").get());
            assertEquals(false, option("far_terrain.grass_sides").get());
            assertEquals(LightworkOptions.Clouds.FANCY, LightworkOptions.CLOUDS.get());
            assertFalse(FirstSetup.due(file), "not asked again: it finished setup in 1.3.0");
            assertTrue(Files.exists(folder.resolve("lightwork.json.schema6.bak")), "backed up before 1.3.7's mist step");

            file.save();
            JsonObject after = JsonParser.parseString(Files.readString(path)).getAsJsonObject().getAsJsonObject("options");
            TestConfigFile.assertKept(before, after, "1.3.0");
            JsonObject noted = JsonParser.parseString(Files.readString(path)).getAsJsonObject().getAsJsonObject("installed_mod_defaults");
            assertTrue(noted.keySet().stream().noneMatch(before::has), "a value 1.3.0 saved counts as the player's, so it isn't noted");
        } finally {
            registry.resetAll();
        }
    }

    @Test
    void theCreatorsRecommendedBringsTheNewSwitchesAndCloudsButNotLooks() throws IOException {
        Path path = folder.resolve("lightwork.json");
        try (InputStream stream = Defaults131Test.class.getResourceAsStream("/config/litelights-1.3.0.json")) {
            Files.write(path, stream.readAllBytes());
        }
        OptionRegistry registry = LightworkConfig.registry();
        try {
            new ConfigFile(path, registry, ConfigMigrations.standard()).load();
            FirstSetup.useRecommended();
            assertTrue(LightworkOptions.VISUAL_SNOW.on());
            assertEquals(true, option("far_terrain.enabled").get());
            assertEquals(LightworkOptions.Clouds.LAYERED, LightworkOptions.CLOUDS.get());
            // Looks stay as the player set them (FirstSetup's rule): the shore rows and Grass on all sides.
            assertEquals(1.0F, LightworkOptions.SHORE_RUN_UP.value());
            assertEquals(LightworkOptions.ShoreFilm.WATER, LightworkOptions.SHORE_FILM.get());
            assertEquals(false, option("far_terrain.grass_sides").get());
        } finally {
            registry.resetAll();
        }
    }
}
