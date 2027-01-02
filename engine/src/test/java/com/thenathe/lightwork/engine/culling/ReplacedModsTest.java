package com.thenathe.lightwork.engine.culling;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.thenathe.lightwork.engine.core.Setting;
import com.thenathe.lightwork.engine.core.SettingsStore;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Properties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ReplacedModsTest {
    @TempDir
    Path folder;

    private Setting<LeafMode> startWithLeaves(SettingsStore store) {
        ReplacedMods.importSettings(store, folder);
        return store.register(Setting.choice("culling.leaves.mode", LeafMode.SOLID));
    }

    @Test
    @DisplayName("the leaf mode is taken over once, and never over a choice made here")
    void leavesOnce() throws IOException {
        Files.writeString(folder.resolve("sodium_leaf_culling.json"), "{\"_comment\": \"\", \"quality\": \"SOLID_AGGRESSIVE\"}");
        Path file = folder.resolve("lightwork.json");
        SettingsStore store = new SettingsStore(file);
        Setting<LeafMode> mode = startWithLeaves(store);
        assertEquals(LeafMode.SOLID_AGGRESSIVE, mode.get());
        mode.reset();
        store.saveIfChanged();
        assertEquals(LeafMode.SOLID, startWithLeaves(new SettingsStore(file)).get());

        Files.writeString(file, "{\"engine\": {\"settings\": {\"culling.leaves.mode\": \"hollow\"}}}");
        assertEquals(LeafMode.HOLLOW, startWithLeaves(new SettingsStore(file)).get());
    }

    @Test
    @DisplayName("a broken file of the other mod changes nothing")
    void brokenLeaves() throws IOException {
        for (String text : new String[] {"", "{", "[]", "{}", "{\"quality\": \"dense\"}"}) {
            Files.writeString(folder.resolve("sodium_leaf_culling.json"), text);
            assertEquals(LeafMode.SOLID, startWithLeaves(new SettingsStore(folder.resolve("lightwork.json"))).get(), text);
        }
    }

    private static Map<String, JsonElement> density(String... entries) {
        Properties properties = new Properties();
        for (String entry : entries) {
            properties.setProperty(entry.substring(0, entry.indexOf('=')), entry.substring(entry.indexOf('=') + 1));
        }
        return ReplacedMods.readDensity(properties);
    }

    private static String modeOf(Map<String, JsonElement> values) {
        return values.get("culling.density.mode").getAsString();
    }

    @Test
    @DisplayName("the density settings land on ours")
    void densitySettings() {
        assertEquals("high", modeOf(density()));
        assertEquals("low", modeOf(density("tiers=16:6,32:2,64:1")));
        assertEquals("off", modeOf(density("enabled=false")));

        Map<String, JsonElement> custom = density("tiers=10:3", "enabled=FALSE", "per_type=false", "boundary_margin=3.4",
                "update_ticks=5", "excluded_entities=cow, minecraft:pig", "debug=maybe");
        assertEquals("off", modeOf(custom));
        assertEquals(new JsonPrimitive("10:3"), custom.get("culling.density.tiers"));
        assertEquals(new JsonPrimitive(false), custom.get("culling.density.per_type"));
        assertEquals(new JsonPrimitive(3), custom.get("culling.density.margin"));
        assertEquals(new JsonPrimitive(5), custom.get("culling.density.update_ticks"));
        assertEquals(new JsonPrimitive("cow, minecraft:pig"), custom.get("culling.density.excluded"));
        assertFalse(custom.containsKey("culling.density.debug"));
    }
}
