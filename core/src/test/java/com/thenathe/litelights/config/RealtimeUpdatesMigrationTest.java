package com.thenathe.litelights.config;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Gliding shadows switched off had Realtime draw its map in every frame, and still does. */
class RealtimeUpdatesMigrationTest {
    @ParameterizedTest
    @CsvSource({
        "'{\"shadows.glide\": false}', '{\"shadows.glide\": false, \"shadows.realtime_updates\": \"every_frame\"}'",
        "'{\"shadows.glide\": true}', '{\"shadows.glide\": true}'",
        "'{\"shadows.glide\": false, \"shadows.realtime_updates\": \"per_second_20\"}', '{\"shadows.glide\": false, \"shadows.realtime_updates\": \"per_second_20\"}'",
        "'{\"shadows.glide\": \"broken\", \"lighting.mode\": \"realtime_plus\"}', '{\"shadows.glide\": \"broken\", \"lighting.mode\": \"lite\", \"lighting.grid_sunlight\": true}'",
        "'{}', '{}'"})
    void glideOffIsEveryFrame(String before, String after) {
        JsonObject root = new JsonObject();
        root.add("options", JsonParser.parseString(before));
        assertEquals(ConfigMigrations.CURRENT_SCHEMA, ConfigMigrations.standard().migrate(root, 9));
        JsonObject options = root.getAsJsonObject("options");
        options.remove("shadows.detail");
        assertEquals(JsonParser.parseString(after), options);
    }
}
