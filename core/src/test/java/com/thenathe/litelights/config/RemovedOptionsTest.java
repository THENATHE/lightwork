package com.thenathe.litelights.config;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thenathe.litelights.api.ShadowMethod;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Settings saved before an option was removed still load into the built-in options: Breath on glass
 * (weather.glass_breath) went in 0.1.6 and Rain on glass (weather.glass_style) in 0.1.7, and a file
 * that has them must load without a fuss, keep every other value, and keep the removed ones in the
 * file rather than drop them. "Lite's shade underneath" (lighting.lite_shade) went after 2.0.0-alpha.3,
 * and so did every pixel lock row but the shadows' and the sunbeams', whose looks stay as they were.
 */
class RemovedOptionsTest {
    @TempDir
    static Path configFolder;

    @TempDir
    Path folder;

    @BeforeAll
    static void loadOptions() {
        if (!LiteLightsConfig.loaded()) {
            LiteLightsConfig.useFile(configFolder.resolve(LiteLightsConfig.FILE_NAME));
        }
        LiteLightsConfig.init();
    }

    @Test
    void aFileWithRemovedGlassOptionsLoadsAndKeepsTheirValues() throws IOException {
        Path path = folder.resolve("litelights.json");
        // As 0.1.6's pre-release builds wrote it, with the player's own glass settings: 0.1.6 itself
        // wrote the same without weather.glass_breath.
        Files.writeString(path, """
                {
                  "schema": 2,
                  "options": {
                    "weather.glass": true,
                    "weather.glass_style": "streaks",
                    "weather.glass_detail": "texels_32",
                    "weather.glass_frost": false,
                    "weather.glass_dust": true,
                    "weather.glass_breath": false,
                    "water.edge_foam": false
                  }
                }""");
        OptionRegistry registry = LiteLightsConfig.registry();
        try {
            ConfigFile file = new ConfigFile(path, registry, ConfigMigrations.standard());
            file.load();
            assertTrue(registry.all().stream().noneMatch(option -> option.id().equals("weather.glass_breath")),
                "Breath on glass is no longer an option");
            assertTrue(registry.all().stream().noneMatch(option -> option.id().equals("weather.glass_style")),
                "Rain on glass is no longer an option");
            assertFalse(LiteLightsOptions.GLASS_WEATHER.on(), "it was off for frost, which is part of it now");
            assertTrue(registry.all().stream().noneMatch(option -> option.id().equals("weather.glass_detail")),
                "Glass detail follows the resource pack");
            assertFalse(LiteLightsOptions.EDGE_FOAM.on());
            assertEquals(LiteLightsOptions.FoamMotion.DRIFTING, LiteLightsOptions.FOAM_MOTION.get(), "a new option starts at its default");

            file.save();
            JsonObject saved = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            JsonObject options = saved.getAsJsonObject("options");
            assertFalse(options.get("weather.glass_breath").getAsBoolean(), "the removed option's value stays in the file");
            assertEquals("streaks", options.get("weather.glass_style").getAsString(), "and so does this one's");
            assertEquals("texels_32", options.get("weather.glass_detail").getAsString());
            assertFalse(options.get("weather.glass_frost").getAsBoolean());
            assertEquals("drifting", options.get("water.foam_motion").getAsString());
            assertFalse(saved.has("unreadable") && saved.getAsJsonObject("unreadable").size() > 0, "nothing was unreadable");
            // Schema 2 files go through 0.9.7's glint step, which has nothing to move in this one.
            assertTrue(Files.exists(folder.resolve("litelights.json.schema2.bak")), "the file was backed up before the glint step");
        } finally {
            registry.resetAll();
        }
    }

    /** Where branches are, how many sticks are among leaves and how torches light blocks had rows in test builds of 2.2.0 only. */
    @Test
    void rowsThatNoReleaseHadAreTakenOutOfTheFile() throws IOException {
        Path path = folder.resolve("lightwork.json");
        Files.writeString(path, """
                {
                  "schema": %d,
                  "options": {
                    "shapes.branches": true,
                    "shapes.branch_place": "leaves",
                    "shapes.leaf_sticks_amount": 0.5,
                    "lights.torch_light": "full",
                    "shapes.branches_amount": 0.4,
                    "a.later.row": "kept"
                  },
                  "unreadable": {
                    "shapes.leaf_sticks_amount": "many"
                  }
                }""".formatted(ConfigMigrations.CURRENT_SCHEMA));
        OptionRegistry registry = LiteLightsConfig.registry();
        try {
            ConfigFile file = new ConfigFile(path, registry, ConfigMigrations.standard());
            file.load();
            assertTrue(LiteLightsOptions.TREE_BRANCHES.on());
            assertEquals(0.4f, LiteLightsOptions.TREE_BRANCHES_AMOUNT.value(), 1.0e-4f);

            file.save();
            JsonObject saved = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            JsonObject options = saved.getAsJsonObject("options");
            assertFalse(options.has("shapes.branch_place") || options.has("shapes.leaf_sticks_amount") || options.has("lights.torch_light"));
            assertFalse(saved.has("unreadable"));
            assertTrue(options.get("shapes.branches").getAsBoolean());
            assertEquals("kept", options.get("a.later.row").getAsString(), "a row this build doesn't know stays");
        } finally {
            registry.resetAll();
        }
    }

    /** Every way the six switches could stand: what matters is the one over them all and the two that are left. */
    @ParameterizedTest
    @CsvSource({
        "true,  true,  true,  true",
        "true,  true,  false, false",
        "true,  false, true,  true",
        "true,  false, false, false",
        "false, true,  true,  true",
        "false, true,  true,  false",
        "false, false, true,  false",
        "false, false, false, true",
    })
    void shadowsAndSunbeamsStayAsThePixelLockSwitchesShowedThem(boolean master, boolean shadows, boolean sunbeams, boolean others)
            throws IOException {
        for (int schema : new int[] {1, 4, ConfigMigrations.LAST_LITELIGHTS_SCHEMA, 8, 9, 10}) {
            Path path = folder.resolve("schema" + schema + ".json");
            Files.writeString(path, """
                    {
                      "schema": %d,
                      "options": {
                        "general.pixel_lock": %b,
                        "general.pixel_lock.shadows": %b,
                        "general.pixel_lock.sunbeams": %b,
                        "general.pixel_lock.caustics": %b,
                        "general.pixel_lock.water_surface": %b,
                        "general.pixel_lock.glint": %b,
                        "weather.glass_detail": "texels_32",
                        "particles.snow_sand_sprites": "detailed",
                        "water.edge_foam": false
                      }
                    }""".formatted(schema, master, shadows, sunbeams, others, others, others));
            OptionRegistry registry = LiteLightsConfig.registry();
            try {
                ConfigFile file = new ConfigFile(path, registry, ConfigMigrations.standard());
                file.load();
                String from = "from schema " + schema;
                assertNull(registry.get("general.pixel_lock.shadows"), "grid rays are always pixel locked");
                assertEquals(master && sunbeams, LiteLightsOptions.PIXEL_LOCK_SUNBEAMS.on(), from);
                assertFalse(LiteLightsOptions.EDGE_FOAM.on(), from);

                file.save();
                JsonObject saved = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
                JsonObject options = saved.getAsJsonObject("options");
                assertEquals(master, options.get("general.pixel_lock").getAsBoolean(), from);
                assertEquals(master && shadows, options.get("general.pixel_lock.shadows").getAsBoolean(), from);
                assertEquals(master && sunbeams, options.get("general.pixel_lock.sunbeams").getAsBoolean(), from);
                for (String retired : new String[] {"caustics", "water_surface", "glint"}) {
                    assertNull(registry.get("general.pixel_lock." + retired));
                    assertEquals(others, options.get("general.pixel_lock." + retired).getAsBoolean(), from);
                }
                assertEquals("texels_32", options.get("weather.glass_detail").getAsString(), from);
                assertEquals("detailed", options.get("particles.snow_sand_sprites").getAsString(), from);
                assertFalse(saved.has("unreadable") && saved.getAsJsonObject("unreadable").size() > 0, from);

                // The switch over them all is read once: turning a row on later is not undone.
                LiteLightsOptions.PIXEL_LOCK_SUNBEAMS.set(true);
                file.save();
                registry.resetAll();
                file.load();
                assertTrue(LiteLightsOptions.PIXEL_LOCK_SUNBEAMS.on(), from);
            } finally {
                registry.resetAll();
            }
        }
    }

    /** Realtime, and the name test builds had for what it became, are Grid with the sun's and the moon's own light. */
    @ParameterizedTest
    @ValueSource(strings = {"realtime", "realtime_plus"})
    void aFileWithEitherRealtimeKeepsItAndEverythingElse(String stored) throws IOException {
        Path path = folder.resolve("lightwork.json");
        Files.writeString(path, """
                {
                  "schema": %d,
                  "options": {
                    "lighting.mode": "%s",
                    "lighting.traced_sun": "ray_traced",
                    "shadows.glide": false,
                    "shadows.realtime_updates": "per_second_40",
                    "shadows.redraw": "timed",
                    "shadows.redraw_seconds": 5.0,
                    "shadows.mob_distance": 96,
                    "lights.sunlight_brightness": 1.5,
                    "someone.elses": "kept"
                  },
                  "modules": {"overlays": {"edgeReach": 5}}
                }""".formatted(ConfigMigrations.CURRENT_SCHEMA, stored));
        JsonObject before = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
        OptionRegistry registry = LiteLightsConfig.registry();
        RequiredMod.pretend(id -> true);
        try {
            ConfigFile file = new ConfigFile(path, registry, ConfigMigrations.standard());
            file.load();
            assertEquals(LiteLightsOptions.LightingMode.REALTIME, LightingPlan.chosenMode(OptionValues.LIVE));
            assertNull(registry.get("shadows.glide"), "grid rays have nothing to redraw");

            file.save();
            JsonObject saved = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            assertEquals("lite", saved.getAsJsonObject("options").get("lighting.mode").getAsString());
            assertTrue(saved.getAsJsonObject("options").get("lighting.grid_sunlight").getAsBoolean());
            assertEquals(before.get("modules"), saved.get("modules"));
            assertEquals(before.get("schema"), saved.get("schema"));
            before.getAsJsonObject("options").entrySet().stream().filter(option -> !option.getKey().equals("lighting.mode"))
                    .forEach(option -> assertEquals(option.getValue(), saved.getAsJsonObject("options").get(option.getKey()), option.getKey()));
            assertFalse(saved.has("unreadable") && saved.getAsJsonObject("unreadable").size() > 0, "nothing was unreadable");
        } finally {
            RequiredMod.pretend(null);
            registry.resetAll();
        }
    }

    /** A ray traced sun used no rays with it on, and now always does. */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aFileWithLitesShadeUnderneathKeepsEverythingElse(boolean hadLiteShade) throws IOException {
        Path path = folder.resolve("lightwork.json");
        Files.writeString(path, """
                {
                  "schema": %d,
                  "options": {
                    "lighting.mode": "ray_traced",
                    "lighting.traced_sun": "ray_traced",
                    "lighting.lite_shade": %b,
                    "lighting.bounce": "ray_traced",
                    "shadows.reach": 192,
                    "someone.elses": "kept"
                  },
                  "modules": {"overlays": {"edgeReach": 5}}
                }""".formatted(ConfigMigrations.CURRENT_SCHEMA, hadLiteShade));
        OptionRegistry registry = LiteLightsConfig.registry();
        RequiredMod.pretend(id -> true);
        try {
            ConfigFile file = new ConfigFile(path, registry, ConfigMigrations.standard());
            file.load();
            assertNull(registry.get("lighting.lite_shade"));
            assertEquals(LiteLightsOptions.LightingMode.RAY_TRACED, LiteLightsOptions.LIGHTING_MODE.get());
            assertEquals(LightOptions.TracedSun.RAY_TRACED, LightOptions.TRACED_SUN.get());
            assertEquals(LightOptions.BouncedLight.RAY_TRACED, LightOptions.BOUNCE.get());
            assertEquals(192, LiteLightsOptions.SHADOW_REACH.get());
            assertEquals(ShadowMethod.RAYS, LightingPlan.sunMethod(OptionValues.LIVE));
            assertFalse(LightingPlan.liteSun(OptionValues.LIVE));

            file.save();
            JsonObject saved = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            JsonObject options = saved.getAsJsonObject("options");
            assertEquals(hadLiteShade, options.get("lighting.lite_shade").getAsBoolean(), "it stays in the file, unread");
            assertEquals("ray_traced", options.get("lighting.mode").getAsString());
            assertEquals("ray_traced", options.get("lighting.traced_sun").getAsString());
            assertEquals("ray_traced", options.get("lighting.bounce").getAsString());
            assertEquals(192, options.get("shadows.reach").getAsInt());
            assertEquals("kept", options.get("someone.elses").getAsString());
            assertEquals(5, saved.getAsJsonObject("modules").getAsJsonObject("overlays").get("edgeReach").getAsInt());
            assertFalse(saved.has("unreadable") && saved.getAsJsonObject("unreadable").size() > 0, "nothing was unreadable");
        } finally {
            RequiredMod.pretend(null);
            registry.resetAll();
        }
    }
}
