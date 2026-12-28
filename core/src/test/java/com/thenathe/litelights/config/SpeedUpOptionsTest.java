package com.thenathe.litelights.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The game speed-ups that had rows until 2.2.0 and are always on since: what a file says about them stays in it. */
class SpeedUpOptionsTest {
    private static final List<String> WITHOUT_ROW = List.of("general.speed_ups.ambient_particle_cache", "general.speed_ups.still_sound_listener",
        "general.speed_ups.renderer_lookup", "general.speed_ups.clouds_in_view", "general.speed_ups.early_pipelines");

    @TempDir
    static Path configFolder;

    @TempDir
    Path folder;

    @BeforeAll
    static void loadOptions() {
        if (!LiteLightsConfig.loaded()) {
            LiteLightsConfig.useFile(configFolder.resolve(LiteLightsConfig.FILE_NAME));
        }
        LiteLightsConfig.init();
    }

    @AfterEach
    void putEverythingBack() {
        LiteLightsConfig.registry().resetAll();
    }

    @Test
    void noneHasARow() {
        WITHOUT_ROW.forEach(id -> assertNull(LiteLightsConfig.registry().get(id), id));
    }

    @Test
    void theirValuesStayInTheFile() throws IOException {
        Path path = folder.resolve("lightwork.json");
        Files.writeString(path, """
                {
                  "schema": 9,
                  "options": {
                    "fog.density": 1.25,
                    "general.speed_ups.ambient_particle_cache": "off",
                    "general.speed_ups.still_sound_listener": false,
                    "general.speed_ups.renderer_lookup": "on",
                    "general.speed_ups.clouds_in_view": false,
                    "general.speed_ups.early_pipelines": false
                  }
                }""");
        JsonObject before = JsonParser.parseString(Files.readString(path)).getAsJsonObject().getAsJsonObject("options");
        ConfigFile file = new ConfigFile(path, LiteLightsConfig.registry(), ConfigMigrations.standard());
        file.load();
        assertEquals(1.25f, LiteLightsOptions.FOG_DENSITY.value(), 1.0e-6f);
        LiteLightsOptions.LAVA_CRUST.set(false);
        file.save();
        JsonObject after = JsonParser.parseString(Files.readString(path)).getAsJsonObject().getAsJsonObject("options");
        WITHOUT_ROW.forEach(id -> assertEquals(before.get(id), after.get(id), id));
        assertFalse(after.get("water.lava_crust").getAsBoolean());
    }
}
