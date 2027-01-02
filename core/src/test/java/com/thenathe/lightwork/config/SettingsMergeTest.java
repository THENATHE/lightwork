package com.thenathe.lightwork.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The rules by which the values of both old files become the values of one list. */
class SettingsMergeTest {
    private static JsonObject both(String lightwork, String lighting) {
        return SettingsMerge.merge(UnifiedConfig.json("{\"schema\": 7, \"options\": {" + lightwork + "}}"), UnifiedConfig.json(lighting), false).options();
    }

    private static JsonObject lighting(String options) {
        return SettingsMerge.merge(null, UnifiedConfig.json("{" + options + "}"), false).options();
    }

    private static String text(JsonElement value) {
        return value == null ? "default" : value.getAsString();
    }

    @Test
    void nothingGivesNothing() {
        assertEquals(new JsonObject(), SettingsMerge.merge(null, null, false).options());
    }

    /** All sixteen combinations of the four old switches draw the same as before, but for both suns at once, which is Realtime alone. */
    @Test
    void everyCombinationOfTheOldLightSwitchesIsKept() {
        for (int bits = 0; bits < 16; bits++) {
            boolean gridSun = (bits & 1) != 0;
            boolean realtimeSun = (bits & 2) != 0;
            boolean torches = (bits & 4) != 0;
            boolean rays = (bits & 8) != 0;
            JsonObject merged = both("\"shadows.world_shadows\": " + gridSun, "{\"skyLights.enabled\": " + realtimeSun
                    + ", \"blockLights.raytraced.enabled\": " + torches + ", \"rayTracing.enabled\": " + rays + "}");
            String name = "Grid " + gridSun + ", Realtime " + realtimeSun + ", torches " + torches + ", rays " + rays;
            String mode = rays && torches ? "ray_traced" : realtimeSun || gridSun ? "grid" : "vanilla";
            assertEquals(mode, text(merged.get("lighting.mode")), name);
            assertEquals(realtimeSun && !(rays && torches), merged.get("lighting.grid_sunlight").getAsBoolean(), name);
            assertEquals(rays && torches ? realtimeSun ? "realtime" : gridSun ? "grid" : "off" : "default", text(merged.get("lighting.traced_sun")), name);
            assertFalse(merged.has("lighting.lite_shade"), name);
            assertEquals(torches, merged.get("lights.torch_shadows").getAsBoolean(), name);
        }
    }

    @Test
    void mobShadowsInTheSunComeFromThePartThatDrewIt() {
        String off = "\"shadows.world_shadows\": false, \"shadows.entities\": ";
        String on = "\"shadows.world_shadows\": true, \"shadows.entities\": ";
        String noSky = "{\"skyLights.enabled\": false, \"entityShadows.enabled\": ";
        String sky = "{\"skyLights.enabled\": true, \"entityShadows.enabled\": ";
        assertEquals("sun_and_moon", text(both(on + "true", noSky + "false}").get("shadows.mobs")));
        assertEquals("torches", text(both(on + "false", noSky + "true}").get("shadows.mobs")));
        assertEquals("off", text(both(off + "true", sky + "false}").get("shadows.mobs")));
        assertEquals("all", text(both(off + "false", sky + "true}").get("shadows.mobs")));
        assertEquals("sun_and_moon", text(both(on + "true", sky + "false}").get("shadows.mobs")), "on wins with both");
        assertEquals("all", text(both(on + "false", sky + "true}").get("shadows.mobs")));
        assertEquals("torches", text(both(off + "false", noSky + "true}").get("shadows.mobs")), "LiteLights' with neither");
        assertEquals("off", text(lighting("\"entityShadows.enabled\": false").get("shadows.mobs")));
    }

    @Test
    void roundShadows() {
        assertEquals("always_hide", text(both("\"shadows.entities\": true", "{\"entityShadows.hideVanillaShadows\": false}").get("shadows.round")));
        assertEquals("keep", text(both("\"shadows.entities\": false", "{\"entityShadows.hideVanillaShadows\": false}").get("shadows.round")));
        assertEquals("keep", text(lighting("\"entityShadows.hideVanillaShadows\": false").get("shadows.round")));
        assertEquals("hide_where_real", text(lighting("\"entityShadows.hideVanillaShadows\": true").get("shadows.round")));
    }

    @Test
    void shineKeepsBothSwitchesAndBothStrengths() {
        assertEquals("off", text(lighting("\"specularReflections.enabled\": false").get("surfaces.shine")));
        JsonObject onlyFaux = lighting("\"specularReflections.enabled\": false, \"fauxPbr.enabled\": true, \"fauxPbr.strength\": 1.5");
        assertEquals(List.of("full", "1.5", "0.0"), shine(onlyFaux));
        JsonObject different = lighting("\"specularReflections.strength\": 0.5, \"fauxPbr.enabled\": true, \"fauxPbr.strength\": 1.5");
        assertEquals(List.of("full", "1.5", "0.5"), shine(different));
        JsonObject same = lighting("\"specularReflections.strength\": 1.5, \"fauxPbr.enabled\": true, \"fauxPbr.strength\": 1.5");
        assertEquals(List.of("full", "1.5", "follow"), shine(same));
        assertEquals(List.of("default", "0.5", "default"), shine(lighting("\"specularReflections.strength\": 0.5")));
    }

    private static List<String> shine(JsonObject options) {
        return List.of(text(options.get("surfaces.shine")), text(options.get("surfaces.shine_strength")), text(options.get("surfaces.metal_strength")));
    }

    @Test
    void rowsThatFollowKeepAValueOfTheirOwn() {
        assertEquals("follow", text(lighting("\"skyLights.entityShadowDistance\": 96, \"entityShadows.distance\": 48").get("shadows.mob_distance_torches")));
        assertEquals("32", text(lighting("\"skyLights.entityShadowDistance\": 96").get("shadows.mob_distance_torches")));
        assertEquals("default", text(lighting("").get("shadows.mob_distance_torches")));
        assertEquals("follow", text(lighting("\"blockLights.subtle.brightness\": 0.7, \"blockLights.raytraced.brightness\": 0.7").get("lights.small_brightness")));
        assertEquals("0.7", text(lighting("\"blockLights.subtle.brightness\": 0.7").get("lights.small_brightness")));
    }

    @Test
    void raysAndBouncesKeepTheirValues() {
        assertEquals(2.0F, lighting("\"lighting.bounce_rays\": 2.0").get("lighting.bounce_rays").getAsFloat());
        assertEquals(5, lighting("\"lighting.bounces\": 5").get("lighting.bounces").getAsInt());
        assertFalse(lighting("\"lighting.bounces\": 0").has("lighting.bounces"), "automatic is the default");
    }

    @Test
    void theLogNamesWhatTheTwoDisagreeAbout() {
        JsonObject grid = UnifiedConfig.json("{\"schema\": 7, \"options\": {\"shadows.reach\": 128, \"shadows.entities\": false, \"shadows.detail\": \"ultra\"}}");
        List<String> lines = SettingsMerge.merge(grid, UnifiedConfig.json("{}"), false).disagreements();
        assertEquals(2, lines.size(), lines.toString());
        assertTrue(lines.getFirst().contains("128") && lines.getFirst().contains("256"));
        assertFalse(SettingsMerge.merge(grid, null, false).disagreements().stream().findAny().isPresent());
    }
}
