package com.thenathe.litelights.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thenathe.litelights.config.LiteLightsOptions.LightingMode;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Grid rays took the place of the shadow maps: what a file from before keeps, and that nothing in it is lost. */
class GridRaysMigrationTest {
    /** Every row about shadow maps and several-ray shadows that a file may still hold. */
    private static final String ROWS_OF_MAPS = """
            "shadows.detail": "custom", "shadows.custom_size": 8192, "shadows.offset": "far", "shadows.realtime_updates": "per_second_20",
            "shadows.glide": false, "shadows.redraw": "angle", "shadows.redraw_angle": 2.5, "shadows.redraw_seconds": 4,
            "general.pixel_lock.shadows": false, "shadows.chests": true, "shadows.rays": "rays_4", "shadows.smooth_rays": true,
            "shadows.light_size": 0.4, "shadows.mobs_traced": "ray_traced", "shadows.rays_at_edges": false,
            "shadows.sun_rays_at_edges": true, "lights.redraws": 6, "lights.moving_redraws": 3, "shadows.mob_torches": true,
            "shadows.mob_distance_torches": 24, "lighting.sunbeam_quick_shadows": true""";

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

    @ParameterizedTest
    @CsvSource({
        "'{\"shadows.sun_traced_everywhere\": true}', "
            + "'{\"shadows.sun_traced_everywhere\": true, \"shadows.grid_first\": false, \"shadows.grid_beyond_rays\": false}'",
        "'{\"shadows.sun_traced_everywhere\": false}', '{\"shadows.sun_traced_everywhere\": false}'",
        "'{\"shadows.sun_traced_everywhere\": \"broken\"}', '{\"shadows.sun_traced_everywhere\": \"broken\"}'",
        "'{\"shadows.reach\": 96}', '{\"shadows.reach\": 96, \"shadows.reach_render_distance\": false}'",
        "'{\"shadows.reach\": 96, \"shadows.reach_render_distance\": true}', '{\"shadows.reach\": 96, \"shadows.reach_render_distance\": true}'",
        // Lite and Realtime are the one mode Grid, and what Realtime had over Lite is a row of it
        "'{\"lighting.mode\": \"lite\", \"shadows.reach_render_distance\": true}', '{\"lighting.mode\": \"lite\", \"shadows.reach_render_distance\": true}'",
        "'{\"lighting.mode\": \"realtime\", \"lights.sunlight_brightness\": 1.5}', "
            + "'{\"lighting.mode\": \"lite\", \"lights.sunlight_brightness\": 1.5, \"lighting.grid_sunlight\": true}'",
        "'{\"lighting.mode\": \"realtime\", \"lighting.grid_sunlight\": false}', '{\"lighting.mode\": \"lite\", \"lighting.grid_sunlight\": false}'",
        "'{\"lighting.mode\": \"ray_traced\"}', '{\"lighting.mode\": \"ray_traced\"}'",
        "'{\"lighting.mode\": 3}', '{\"lighting.mode\": 3}'",
        "'{}', '{}'"})
    void theStep(String before, String after) {
        JsonObject root = new JsonObject();
        root.add("options", JsonParser.parseString(before));
        assertEquals(ConfigMigrations.CURRENT_SCHEMA, ConfigMigrations.standard().migrate(root, 12));
        assertEquals(JsonParser.parseString(after), root.getAsJsonObject("options"));
    }

    @Test
    void aFileWithoutOptionsIsLeftAlone() {
        JsonObject root = new JsonObject();
        ConfigMigrations.gridRays(root);
        assertEquals(new JsonObject(), root);
    }

    @Test
    void aNewPlayerHasShadowsToTheEdgeOfTheLand() {
        game.start();
        assertTrue(LiteLightsOptions.SHADOWS_TO_LAND_EDGE.get());
        assertTrue(LightOptions.GRID_FIRST.get());
        assertTrue(LightOptions.GRID_BEYOND_RAYS.get());
        assertFalse(LightOptions.GRID_ONLY.get());
    }

    @Test
    void fullyRayTracedStaysFullyRayTraced() {
        game.write(LiteLightsConfig.FILE_NAME, "{\"schema\": 12, \"options\": {\"lighting.mode\": \"ray_traced\", "
                + "\"lighting.traced_sun\": \"ray_traced\", \"shadows.sun_traced_everywhere\": true}}").start();
        assertEquals(LightingMode.RAY_TRACED, LiteLightsOptions.LIGHTING_MODE.get());
        assertTrue(LightingPlan.tracesEverything(OptionValues.LIVE));
    }

    @Test
    void aChosenShadowDistanceIsKept() {
        game.write(LiteLightsConfig.FILE_NAME, "{\"schema\": 12, \"options\": {\"shadows.reach\": 96}}").start();
        assertEquals(96, LiteLightsOptions.SHADOW_REACH.value());
        assertFalse(LiteLightsOptions.SHADOWS_TO_LAND_EDGE.get());
    }

    /** A build with shadow maps writes schema 13 as well, and the player goes back and forth between the two. */
    @Test
    void aFileFromABuildWithShadowMapsAtTheSameSchemaIsFilledInToo() {
        game.write(LiteLightsConfig.FILE_NAME, "{\"schema\": 13, \"options\": {\"lighting.mode\": \"ray_traced\", "
                + "\"lighting.traced_sun\": \"ray_traced\", \"shadows.sun_traced_everywhere\": true, \"shadows.reach\": 512, "
                + "\"shadows.smooth_rays\": true}}").start();
        assertTrue(LightingPlan.tracesEverything(OptionValues.LIVE));
        assertEquals(512, LiteLightsOptions.SHADOW_REACH.value());
        assertFalse(LiteLightsOptions.SHADOWS_TO_LAND_EDGE.get());
        assertEquals(LiteLightsOptions.ShadowEdges.BLUR, LiteLightsOptions.SHADOW_EDGES.get());
    }

    /** The rows of the tuned grid need nothing from an old file: it gets what new players get. */
    @Test
    void aFileFromBeforeTheTunedGridGetsItsRowsAsNewPlayersHaveThem() {
        game.write(LiteLightsConfig.FILE_NAME, "{\"schema\": 13, \"options\": {\"shadows.softer_with_distance\": true, "
                + "\"shadows.blur_order\": \"texels_then_blur\"}}").start();
        assertEquals(LiteLightsOptions.ShadowEdges.BLUR, LiteLightsOptions.SHADOW_EDGES.get());
        assertFalse(LiteLightsOptions.REUSE_LAST_FRAME.get());
        // the rows of the two blurs are gone, and what they said stays in the file
        game.file.save();
        assertTrue(game.options().get("shadows.softer_with_distance").getAsBoolean());
        assertEquals("texels_then_blur", game.options().get("shadows.blur_order").getAsString());
    }

    /** What was chosen here afterwards isn't taken back by a row of the other build that is still in the file. */
    @Test
    void rowsChosenHereAreNotFilledInAgain() {
        game.write(LiteLightsConfig.FILE_NAME, "{\"schema\": 13, \"options\": {\"lighting.mode\": \"ray_traced\", "
                + "\"shadows.sun_traced_everywhere\": true, \"shadows.grid_first\": true, \"shadows.grid_beyond_rays\": true, "
                + "\"shadows.reach\": 512, \"shadows.reach_render_distance\": true, "
                + "\"shadows.smooth_rays\": true, \"shadows.soften_edges\": false}}").start();
        assertTrue(LightOptions.GRID_FIRST.get());
        assertTrue(LiteLightsOptions.SHADOWS_TO_LAND_EDGE.get());
        assertEquals(LiteLightsOptions.ShadowEdges.OFF, LiteLightsOptions.SHADOW_EDGES.get());
    }

    /** Soften shadow edges was a switch in the trial builds before this one, and Reuse last frame sent a quarter of the rays. */
    @ParameterizedTest
    @CsvSource({
        "'\"shadows.soften_edges\": true', BLUR, false, EVERY_FRAME",
        "'\"shadows.soften_edges\": false', OFF, false, EVERY_FRAME",
        "'\"shadows.soften_edges\": true, \"shadows.reuse_last_frame\": true', BLUR, true, QUARTER",
        "'\"shadows.reuse_last_frame\": false', BLUR, false, EVERY_FRAME",
        // From the ray, which the build before this one had, is the blur now
        "'\"shadows.soften_edges\": true, \"shadows.edge_softening\": \"from_ray\"', BLUR, false, EVERY_FRAME",
        "'\"shadows.soften_edges\": false, \"shadows.edge_softening\": \"from_ray\"', BLUR, false, EVERY_FRAME",
        "'\"shadows.reuse_last_frame\": true, \"shadows.refresh\": \"half\"', BLUR, true, HALF"})
    void theSwitchesOfEarlierTrialBuilds(String rows, LiteLightsOptions.ShadowEdges edges, boolean reuses, LiteLightsOptions.ShadowRefresh refresh) {
        game.write(LiteLightsConfig.FILE_NAME, "{\"schema\": 13, \"options\": {" + rows + "}}").start();
        assertEquals(edges, LiteLightsOptions.SHADOW_EDGES.get());
        assertEquals(reuses, LiteLightsOptions.REUSE_LAST_FRAME.get());
        assertEquals(refresh, LiteLightsOptions.SHADOW_REFRESH.get());
    }

    /** Every frame is what new players get, and a file with Reuse last frame on still keeps it once it was chosen. */
    @Test
    void aRefreshChosenAfterwardsIsKept() {
        game.write(LiteLightsConfig.FILE_NAME, "{\"schema\": 13, \"options\": {\"shadows.reuse_last_frame\": true, "
                + "\"shadows.soften_edges\": true}}").start();
        LiteLightsOptions.SHADOW_REFRESH.set(LiteLightsOptions.ShadowRefresh.EVERY_FRAME);
        LiteLightsOptions.SHADOW_EDGES.set(LiteLightsOptions.ShadowEdges.OFF);
        game.file.save();
        assertTrue(game.options().get("shadows.soften_edges").getAsBoolean());
        game.start();
        assertEquals(LiteLightsOptions.ShadowRefresh.EVERY_FRAME, LiteLightsOptions.SHADOW_REFRESH.get());
        assertEquals(LiteLightsOptions.ShadowEdges.OFF, LiteLightsOptions.SHADOW_EDGES.get());
    }

    /** The rows that are gone load without a complaint, and their values are still in the file after it is saved again. */
    @Test
    void rowsOfShadowMapsStayInTheFileUnread() {
        game.write(LiteLightsConfig.FILE_NAME, "{\"schema\": 12, \"options\": {\"fog.density\": 1.5, " + ROWS_OF_MAPS + "}}").start();
        assertEquals(1.5F, LiteLightsOptions.FOG_DENSITY.value());
        game.file.save();
        JsonObject saved = game.options();
        JsonObject before = JsonParser.parseString("{" + ROWS_OF_MAPS + "}").getAsJsonObject();
        for (String id : before.keySet()) {
            assertEquals(before.get(id), saved.get(id), id);
        }
    }

    /** Skip shadow rays is no row any more: what it did on Subtle is always done. A file that has the row opens as before. */
    @Test
    void aFileWithSkipShadowRaysOpensAndKeepsEverythingElse() {
        for (String level : new String[] {"off", "subtle", "aggressive"}) {
            game.write(LiteLightsConfig.FILE_NAME, "{\"schema\": 13, \"options\": {\"shadows.ray_skipping\": \"" + level + "\", "
                    + "\"shadows.reuse_last_frame\": true, \"shadows.refresh\": \"half\", \"shadows.edge_softening\": \"off\"}}").start();
            assertTrue(LiteLightsOptions.REUSE_LAST_FRAME.get(), level);
            assertEquals(LiteLightsOptions.ShadowRefresh.HALF, LiteLightsOptions.SHADOW_REFRESH.get(), level);
            assertEquals(LiteLightsOptions.ShadowEdges.OFF, LiteLightsOptions.SHADOW_EDGES.get(), level);
            game.file.save();
            assertEquals(level, game.options().get("shadows.ray_skipping").getAsString());
        }
    }
}
