package com.thenathe.litelights.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thenathe.litelights.config.SettingsLayout.Row;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Lava crust and its two switches of 2.2.0, Crust underground and Nether lava crust. */
class LavaCrustRowsTest {
    @TempDir
    Path folder;

    private final OptionRegistry registry = LiteLightsConfig.registry();

    @AfterEach
    void putBack() {
        registry.resetAll();
    }

    @Test
    void aCrustSwitchedOffStaysOffAndTheNewRowsStartOn() throws IOException {
        JsonObject root = UnifiedConfig.json(UnifiedConfig.resource("litelights-1.3.8.json"));
        JsonObject before = root.getAsJsonObject("options");
        assertFalse(before.has("water.lava_crust_underground") || before.has("dimensions.nether.lava_crust"), "1.3.8 had no such rows");
        before.addProperty("water.lava_crust", false);
        Path path = folder.resolve("litelights.json");
        Files.writeString(path, root.toString());

        ConfigFile file = new ConfigFile(path, registry, ConfigMigrations.standard());
        file.load();
        assertFalse(LiteLightsOptions.LAVA_CRUST.on());
        assertTrue(LiteLightsOptions.LAVA_CRUST_UNDERGROUND.on());
        assertTrue(LiteLightsOptions.NETHER_LAVA_CRUST.on());

        file.save();
        JsonObject after = JsonParser.parseString(Files.readString(path)).getAsJsonObject().getAsJsonObject("options");
        TestConfigFile.assertKept(before, after, "1.3.8");
    }

    @Test
    void theNetherRowIsAtHomeUnderDimensionsAndMirroredBesideLavaCrust() {
        assertEquals(List.of(Pages.DIMENSIONS, Pages.WATER), SettingsLayout.pagesOf(LiteLightsOptions.NETHER_LAVA_CRUST));
        List<Row> surface = SettingsLayout.sections(Pages.WATER, registry).stream()
                .filter(section -> section.id().equals("surface")).findFirst().orElseThrow().rows();
        int crust = surface.indexOf(new Row(LiteLightsOptions.LAVA_CRUST, false));
        assertEquals(List.of(new Row(LiteLightsOptions.LAVA_CRUST_UNDERGROUND, false), new Row(LiteLightsOptions.NETHER_LAVA_CRUST, true)),
                surface.subList(crust + 1, crust + 3));
    }

    @Test
    void bothRowsFollowLavaCrustAndNotEachOther() {
        LiteLightsOptions.LAVA_CRUST_UNDERGROUND.set(false);
        assertTrue(LiteLightsOptions.NETHER_LAVA_CRUST.active());
        LiteLightsOptions.LAVA_CRUST.set(false);
        assertFalse(LiteLightsOptions.NETHER_LAVA_CRUST.active());
        assertFalse(LiteLightsOptions.LAVA_CRUST_UNDERGROUND.active());
        assertTrue(LiteLightsOptions.NETHER_LAVA_CRUST.on(), "greyed out, its value is kept");
    }
}
