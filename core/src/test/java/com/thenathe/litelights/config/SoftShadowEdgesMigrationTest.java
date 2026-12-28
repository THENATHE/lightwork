package com.thenathe.litelights.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thenathe.litelights.config.LiteLightsOptions.ShadowEdges;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Smooth ray traced edges, which softened the shadows of lamps with rays, became the switch Soften shadow edges for every
 * shadow in the builds with shadow maps. With grid rays that is a choice, which takes the switch's side.
 */
class SoftShadowEdgesMigrationTest {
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

    private static JsonObject migrated(String options) {
        JsonObject root = JsonParser.parseString("{\"schema\": 12, \"options\": {" + options + "}}").getAsJsonObject();
        assertEquals(ConfigMigrations.CURRENT_SCHEMA, ConfigMigrations.standard().migrate(root, 12));
        return root.getAsJsonObject("options");
    }

    @Test
    void theOldSwitchGivesTheNewOneItsSide() {
        JsonObject off = migrated("\"shadows.smooth_rays\": false, \"fog.density\": 1.5");
        assertFalse(off.get("shadows.soften_edges").getAsBoolean());
        assertEquals("off", off.get("shadows.edge_softening").getAsString());
        assertFalse(off.get("shadows.smooth_rays").getAsBoolean(), "the old value stays in the file");
        assertEquals(1.5F, off.get("fog.density").getAsFloat(), "everything else is left as it was");

        JsonObject on = migrated("\"shadows.smooth_rays\": true");
        assertTrue(on.get("shadows.soften_edges").getAsBoolean());
        assertEquals("blur", on.get("shadows.edge_softening").getAsString());
    }

    @Test
    void whatWasNeverChosenOrIsAlreadyThereIsLeftAlone() {
        JsonObject never = migrated("\"fog.density\": 1.5");
        assertFalse(never.has("shadows.soften_edges"));
        assertFalse(never.has("shadows.edge_softening"));
        assertFalse(migrated("\"shadows.smooth_rays\": \"follow\"").has("shadows.soften_edges"), "following the default, as the new one does");
        assertTrue(migrated("\"shadows.smooth_rays\": false, \"shadows.soften_edges\": true").get("shadows.soften_edges").getAsBoolean());
    }

    @Test
    void aNewPlayerHasTheBlur() {
        game.start();
        assertEquals(ShadowEdges.BLUR, LiteLightsOptions.SHADOW_EDGES.get());
    }

    @Test
    void aFileWithSmoothEdgesOffLoadsWithHardEdgesAndKeepsTheRest() {
        game.write(LiteLightsConfig.FILE_NAME,
                "{\"schema\": 12, \"options\": {\"shadows.smooth_rays\": false, \"fog.density\": 1.5}}")
                .start();
        assertEquals(ShadowEdges.OFF, LiteLightsOptions.SHADOW_EDGES.get());
        assertEquals(1.5F, LiteLightsOptions.FOG_DENSITY.value());
    }
}
