package com.thenathe.lightwork.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thenathe.lightwork.config.LightworkOptions.LightingMode;
import com.thenathe.lightwork.config.LightworkOptions.ShadowEdges;
import com.thenathe.lightwork.config.LightworkOptions.ShadowRefresh;
import com.thenathe.lightwork.config.LightworkOptions.TorchShadowCulling;
import com.thenathe.lightwork.config.LightworkOptions.EffectResolution;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The three files a player can come to schema 14 with: that of 2.1.0-beta.1, the last build with shadow maps, that of
 * 2.0.0-alpha.4.1, which the trial jars of grid rays started from, and that of a trial jar. The first and the last both
 * say schema 13. Each keeps what its player chose and loses no row.
 */
class GridRaysUpgradeTest {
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

    @Test
    void aFileOfTheBetaWithShadowMaps() {
        String options = """
                "lighting.mode": "realtime", "shadows.soften_edges": false, "shadows.softer_with_distance": true,
                "shadows.blur_order": "texels_then_blur", "shadows.smooth_rays": true, "shadows.detail": "ultra",
                "shadows.realtime_updates": "per_second_20", "shadows.reach": 128, "shadows.darkness": 0.8, "fog.density": 1.5""";
        open(13, options);

        assertEquals(LightingMode.GRID, LightworkOptions.LIGHTING_MODE.get());
        assertTrue(LightworkOptions.GRID_SUNLIGHT.get(), "what Realtime had over Grid");
        assertEquals(ShadowEdges.OFF, LightworkOptions.SHADOW_EDGES.get(), "Soften shadow edges was switched off");
        assertEquals(128, LightworkOptions.SHADOW_REACH.value());
        assertFalse(LightworkOptions.SHADOWS_TO_LAND_EDGE.get(), "a chosen distance isn't replaced");
        assertEquals(0.8F, LightworkOptions.SHADOW_DARKNESS.value());
        assertEquals(1.5F, LightworkOptions.FOG_DENSITY.value());
        assertSavedAtThisSchemaWith(options, "lighting.mode");
        assertTrue(Files.exists(folder.resolve(LightworkConfig.FILE_NAME + ".schema13.bak")));
    }

    @Test
    void aFileOfTheBetaThatWasFullyRayTraced() {
        open(13, """
                "lighting.mode": "ray_traced", "lighting.traced_sun": "ray_traced", "shadows.sun_traced_everywhere": true,
                "shadows.soften_edges": true""");

        assertEquals(LightingMode.RAY_TRACED, LightworkOptions.LIGHTING_MODE.get());
        assertTrue(LightingPlan.tracesEverything(OptionValues.LIVE));
        assertEquals(ShadowEdges.BLUR, LightworkOptions.SHADOW_EDGES.get());
        assertTrue(LightworkOptions.SHADOWS_TO_LAND_EDGE.get(), "no distance was chosen");
    }

    @Test
    void aFileOfAlphaFourPointOne() {
        String options = """
                "lighting.mode": "ray_traced", "lighting.traced_sun": "ray_traced", "shadows.sun_traced_everywhere": true,
                "shadows.smooth_rays": false, "shadows.rays": "rays_4", "shadows.detail": "sharpest", "shadows.reach": 256,
                "fog.density": 0.5""";
        open(12, options);

        assertEquals(LightingMode.RAY_TRACED, LightworkOptions.LIGHTING_MODE.get());
        assertTrue(LightingPlan.tracesEverything(OptionValues.LIVE));
        assertFalse(LightOptions.GRID_FIRST.get());
        assertFalse(LightOptions.GRID_BEYOND_RAYS.get());
        assertEquals(ShadowEdges.OFF, LightworkOptions.SHADOW_EDGES.get(), "Smooth ray traced edges was switched off");
        assertEquals(256, LightworkOptions.SHADOW_REACH.value());
        assertFalse(LightworkOptions.SHADOWS_TO_LAND_EDGE.get());
        assertEquals(0.5F, LightworkOptions.FOG_DENSITY.value());
        assertSavedAtThisSchemaWith(options, "");
        assertFalse(game.options().get("shadows.soften_edges").getAsBoolean(), "the step of schema 13 ran as well");
        assertTrue(Files.exists(folder.resolve(LightworkConfig.FILE_NAME + ".schema12.bak")));
    }

    /** Combined trial 1 wrote schema 13 too, with the rows of grid rays and the five of "Torch shadow trials". */
    @Test
    void aFileOfTheCombinedTrialWithItsTrialRowsOn() {
        String options = """
                "lighting.mode": "lite", "lighting.grid_sunlight": true, "shadows.edge_softening": "off",
                "shadows.reuse_last_frame": true, "shadows.refresh": "half", "shadows.grid_first": false,
                "shadows.grid_beyond_rays": true, "shadows.reach": 320, "shadows.reach_render_distance": true,
                "trials.torch.skip_unread": true, "trials.torch.strongest": 6, "trials.torch.half_size": true,
                "trials.torch.plants_keep": true, "trials.torch.slower_turns": true, "fog.density": 2.0""";
        open(13, options);

        assertEquals(LightingMode.GRID, LightworkOptions.LIGHTING_MODE.get());
        assertTrue(LightworkOptions.GRID_SUNLIGHT.get());
        assertEquals(ShadowEdges.OFF, LightworkOptions.SHADOW_EDGES.get());
        assertTrue(LightworkOptions.REUSE_LAST_FRAME.get());
        assertEquals(ShadowRefresh.HALF, LightworkOptions.SHADOW_REFRESH.get());
        assertFalse(LightOptions.GRID_FIRST.get());
        assertTrue(LightOptions.GRID_BEYOND_RAYS.get());
        assertEquals(320, LightworkOptions.SHADOW_REACH.value());
        assertTrue(LightworkOptions.SHADOWS_TO_LAND_EDGE.get());
        assertEquals(EffectResolution.HALF, LightworkOptions.TORCH_SHADOW_RESOLUTION.get());
        assertTrue(LightworkOptions.TORCH_SLOWER_TURNS.get());
        assertTrue(LightworkOptions.TORCH_MISC_OPTIMIZATIONS.get());
        assertEquals(TorchShadowCulling.LAMPS_8, LightworkOptions.TORCH_SHADOW_CULLING.get());
        assertEquals(2.0F, LightworkOptions.FOG_DENSITY.value());
        assertSavedAtThisSchemaWith(options, "lighting.mode");
        assertEquals("grid", game.options().get("lighting.mode").getAsString());
        assertEquals("lamps_8", game.options().get("lights.torch_shadow_culling").getAsString());
    }

    /** A second start changes nothing: the file is at this schema, and what was chosen since is what it says. */
    @Test
    void whatIsChosenAfterTheUpgradeStays() {
        open(13, "\"lighting.mode\": \"realtime\", \"shadows.soften_edges\": false, \"shadows.reach\": 128");
        LightworkOptions.GRID_SUNLIGHT.set(false);
        LightworkOptions.SHADOW_EDGES.set(ShadowEdges.BLUR);
        LightworkOptions.SHADOWS_TO_LAND_EDGE.set(true);
        game.file.save();
        game.start();

        assertFalse(LightworkOptions.GRID_SUNLIGHT.get());
        assertEquals(ShadowEdges.BLUR, LightworkOptions.SHADOW_EDGES.get());
        assertTrue(LightworkOptions.SHADOWS_TO_LAND_EDGE.get());
    }

    private void open(int schema, String options) {
        game.write(LightworkConfig.FILE_NAME, "{\"schema\": " + schema + ", \"options\": {" + options + "}}").start();
    }

    /** Every row the file came with is still in it with its value, but the one that the upgrade rewrites. */
    private void assertSavedAtThisSchemaWith(String options, String rewritten) {
        game.file.save();
        assertEquals(ConfigMigrations.CURRENT_SCHEMA, game.root().get("schema").getAsInt());
        JsonObject saved = game.options();
        JsonObject before = JsonParser.parseString("{" + options + "}").getAsJsonObject();
        for (String id : before.keySet()) {
            if (!id.equals(rewritten)) {
                assertEquals(before.get(id), saved.get(id), id);
            }
        }
    }
}
