package com.thenathe.litelights.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

/** Relief strength became Side light intensity and Depth intensity. A saved one is the start of both. */
class ReliefIntensityUpgradeTest {
    private static JsonObject migrated(String options) {
        JsonObject root = JsonParser.parseString("{\"schema\": 8, \"options\": " + options + "}").getAsJsonObject();
        ConfigMigrations.standard().migrate(root, 8);
        return root.getAsJsonObject("options");
    }

    @Test
    void aSavedStrengthIsKeptForBoth() {
        JsonObject options = migrated("{\"surfaces.relief\": \"deep_side_light\", \"surfaces.relief_strength\": 1.5}");
        assertEquals(1.5F, options.get("surfaces.relief_strength").getAsFloat());
        assertEquals(1.5F, options.get("surfaces.depth_strength").getAsFloat());
        assertEquals("deep_side_light", options.get("surfaces.relief").getAsString());
    }

    @Test
    void aDepthThatIsThereStays() {
        JsonObject options = migrated("{\"surfaces.relief_strength\": 1.5, \"surfaces.depth_strength\": 0.4}");
        assertEquals(0.4F, options.get("surfaces.depth_strength").getAsFloat());
    }

    @Test
    void withoutASavedStrengthTheDefaultsAreTaken() {
        assertFalse(migrated("{}").has("surfaces.depth_strength"));
        assertFalse(migrated("{\"surfaces.relief_strength\": \"a lot\"}").has("surfaces.depth_strength"));
    }

    @Test
    void vibrancysOldRakingLightStrengthIsKeptForBoth() {
        JsonObject vibrancy = JsonParser.parseString("{\"rakingLight.enabled\": true, \"rakingLight.strength\": 0.75}").getAsJsonObject();
        JsonObject options = SettingsMerge.merge(null, vibrancy, false).options();
        assertEquals(0.75F, options.get("surfaces.relief_strength").getAsFloat());
        assertEquals(0.75F, options.get("surfaces.depth_strength").getAsFloat());
        assertEquals("side_light", options.get("surfaces.relief").getAsString());
    }
}
