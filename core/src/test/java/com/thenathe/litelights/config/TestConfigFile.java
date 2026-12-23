package com.thenathe.litelights.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.nio.file.Path;

/**
 * For tests outside this package that reach {@link LiteLightsOptions}: there is no game, so the
 * config needs a file of its own before the options load, whichever test class runs first.
 */
public final class TestConfigFile {
    private TestConfigFile() {
    }

    /** Points the config at a file in {@code folder}, unless an earlier test has loaded it already. */
    public static void useFolder(Path folder) {
        if (!LiteLightsConfig.loaded()) {
            LiteLightsConfig.useFile(folder.resolve(LiteLightsConfig.FILE_NAME));
        }
    }

    /**
     * Every option a LiteLights file had is saved with the value it had there. The four that are part of a
     * choice since the settings are one list with Vibrancy's are saved as that choice.
     */
    static void assertKept(JsonObject before, JsonObject after, String version) {
        for (String key : before.keySet()) {
            JsonElement old = before.get(key);
            switch (key) {
                case "shadows.world_shadows" ->
                    assertEquals(new JsonPrimitive(old.getAsBoolean() ? "lite" : "vanilla"), after.get("lighting.mode"));
                case "shadows.entities" -> assertEquals(new JsonPrimitive(old.getAsBoolean() ? "all" : "torches"), after.get("shadows.mobs"));
                case "general.speed_ups.ambient_particle_cache", "general.speed_ups.renderer_lookup" ->
                    assertEquals(new JsonPrimitive(old.getAsBoolean() ? "automatic" : "off"), after.get(key));
                default -> assertEquals(old, after.get(key), key + " is saved as " + version + " saved it");
            }
        }
    }
}
