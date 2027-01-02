package com.thenathe.lightwork.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.nio.file.Path;

/**
 * For tests outside this package that reach {@link LightworkOptions}: there is no game, so the
 * config needs a file of its own before the options load, whichever test class runs first.
 */
public final class TestConfigFile {
    private TestConfigFile() {
    }

    /** Points the config at a file in {@code folder}, unless an earlier test has loaded it already. */
    public static void useFolder(Path folder) {
        if (!LightworkConfig.loaded()) {
            LightworkConfig.useFile(folder.resolve(LightworkConfig.FILE_NAME));
        }
    }

    /**
     * Every option a Lightwork file had is saved with the value it had there. The two that are part of a
     * choice since the settings are one list with the lighting module's are saved as that choice,
     * and a choice that had another name under the present one.
     */
    static void assertKept(JsonObject before, JsonObject after, String version) {
        for (String key : before.keySet()) {
            JsonElement old = before.get(key);
            switch (key) {
                case "shadows.world_shadows" ->
                    assertEquals(new JsonPrimitive(old.getAsBoolean() ? "grid" : "vanilla"), after.get("lighting.mode"));
                case "shadows.entities" -> assertEquals(new JsonPrimitive(old.getAsBoolean() ? "all" : "torches"), after.get("shadows.mobs"));
                case "lighting.mode", "lighting.traced_sun" ->
                    assertEquals(old.getAsString().equals("lite") ? new JsonPrimitive("grid") : old, after.get(key), key + " of " + version);
                case "weather.precipitation" -> assertEquals(new JsonPrimitive(old.getAsString().replace("litelights", "lightwork")), after.get(key));
                default -> assertEquals(old, after.get(key), key + " is saved as " + version + " saved it");
            }
        }
    }
}
