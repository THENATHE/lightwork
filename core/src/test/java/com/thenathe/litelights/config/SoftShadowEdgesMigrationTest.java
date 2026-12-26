package com.thenathe.litelights.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thenathe.litelights.config.LiteLightsOptions.BlurOrder;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Smooth ray traced edges, which softened the shadows of lamps with rays, became Soften shadow edges for every shadow. */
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
        assertFalse(off.get("shadows.smooth_rays").getAsBoolean(), "the old value stays in the file");
        assertEquals(1.5F, off.get("fog.density").getAsFloat(), "everything else is left as it was");
        assertFalse(off.has("shadows.softer_with_distance"));
        assertFalse(off.has("shadows.blur_order"));

        assertTrue(migrated("\"shadows.smooth_rays\": true").get("shadows.soften_edges").getAsBoolean());
    }

    @Test
    void whatWasNeverChosenOrIsAlreadyThereIsLeftAlone() {
        assertFalse(migrated("\"fog.density\": 1.5").has("shadows.soften_edges"));
        assertFalse(migrated("\"shadows.smooth_rays\": \"follow\"").has("shadows.soften_edges"), "following the default, as the new one does");
        assertTrue(migrated("\"shadows.smooth_rays\": false, \"shadows.soften_edges\": true").get("shadows.soften_edges").getAsBoolean());
    }

    @Test
    void aNewPlayerHasTheDefaults() {
        game.start();
        assertTrue(LiteLightsOptions.SOFTEN_SHADOW_EDGES.get());
        assertFalse(LiteLightsOptions.SOFTER_WITH_DISTANCE.get());
        assertEquals(BlurOrder.BLUR_THEN_TEXELS, LiteLightsOptions.BLUR_ORDER.get());
    }

    @Test
    void aFileWithSmoothEdgesOffLoadsWithHardEdgesAndKeepsTheRest() {
        game.write(LiteLightsConfig.FILE_NAME,
                "{\"schema\": 12, \"options\": {\"shadows.smooth_rays\": false, \"fog.density\": 1.5, \"general.pixel_lock.shadows\": false}}")
                .start();
        assertFalse(LiteLightsOptions.SOFTEN_SHADOW_EDGES.get());
        assertFalse(LiteLightsOptions.PIXEL_LOCK_SHADOWS.get());
        assertEquals(1.5F, LiteLightsOptions.FOG_DENSITY.value());
    }

    @Test
    void theOrderNeedsALockAndABlur() {
        RequiredMod.pretend(id -> true);
        try {
            game.start();
            assertTrue(LiteLightsOptions.BLUR_ORDER.conditionHolds());
            LiteLightsOptions.SOFTEN_SHADOW_EDGES.set(false);
            assertFalse(LiteLightsOptions.BLUR_ORDER.conditionHolds());
            assertEquals("litelights.tag.needs_soft_edges", LiteLightsOptions.BLUR_ORDER.lockedTagKey());
            LiteLightsOptions.SOFTER_WITH_DISTANCE.set(true);
            assertTrue(LiteLightsOptions.BLUR_ORDER.conditionHolds());
            LiteLightsOptions.PIXEL_LOCK_SHADOWS.set(false);
            assertFalse(LiteLightsOptions.BLUR_ORDER.conditionHolds());
            assertEquals("litelights.tag.needs_pixel_lock", LiteLightsOptions.BLUR_ORDER.lockedTagKey());
        } finally {
            RequiredMod.pretend(null);
        }
    }
}
