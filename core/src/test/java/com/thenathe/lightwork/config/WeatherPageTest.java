package com.thenathe.lightwork.config;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thenathe.lightwork.config.LightworkOptions.StormClouds;
import com.thenathe.lightwork.config.LightworkOptions.StormFog;
import com.thenathe.lightwork.config.LightworkOptions.StormType;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Weather page as regrouped in 0.1.7 (storms17): its sections and rows in order, each storm
 * type's two rows, and a 0.1.6 file that loads into the new layout without losing anything.
 */
class WeatherPageTest {
    @TempDir
    static Path configFolder;

    @TempDir
    Path folder;

    @BeforeAll
    static void loadOptions() {
        if (!LightworkConfig.loaded()) {
            LightworkConfig.useFile(configFolder.resolve(LightworkConfig.FILE_NAME));
        }
        LightworkConfig.init();
    }

    @Test
    void theSectionsComeInTheApprovedOrder() {
        Map<String, List<String>> sections = rowsBySection(Pages.WEATHER, true);
        assertEquals(List.of("rain_snow", "storms", "storm_fog", "details", "events"), List.copyOf(sections.keySet()));
        assertEquals(List.of("storm_fog"), SettingsLayout.sections(Pages.WEATHER, LightworkConfig.registry()).stream()
            .filter(SettingsLayout.Section::startsFolded).map(section -> Pages.parentSection(section.id())).distinct().toList());
        // Mist distance and Mist layers went to the Fog page's Mist section in 1.3.7 (see below).
        assertEquals(List.of("weather.precipitation", "weather.density", "weather.distance", "weather.distance_fill",
            "weather.rain_mist"),
            sections.get("rain_snow"));
        assertEquals(List.of("weather.storm_atmosphere", "weather.cloud_lightning", "weather.branching_lightning", "weather.sandstorms"),
            sections.get("storms"));
        List<String> storms = new ArrayList<>();
        for (String type : new String[] {"rain", "thunderstorm", "snow", "blizzard", "sandstorm", "haboob"}) {
            storms.add("weather.storms." + type + ".fog");
            storms.add("weather.storms." + type + ".clouds");
        }
        assertEquals(storms, sections.get("storm_fog"));
        // Snowy leaves and ground became the Visual Snow page's Snowy leaves choice in visual-snow-120.
        assertEquals(List.of("weather.rain_drips", "weather.wall_streaks", "weather.glass", "weather.puddles",
            "weather.drifting_sand", "weather.sand_drifts"),
            sections.get("details"));
        Map<String, List<String>> visualSnow = rowsBySection(Pages.VISUAL_SNOW, false);
        assertEquals(Map.of("visual_snow", List.of("weather.visual_snow", "weather.visual_snow.more_flakes"),
            "visual_snow/on_blocks", List.of("weather.visual_snow.blocks", "weather.visual_snow.drips"),
            "visual_snow/sheltered", List.of("weather.visual_snow.under_trees", "weather.visual_snow.under_overhangs"),
            "visual_snow/plants", List.of("weather.visual_snow.grass"),
            "snowy_leaves", List.of("weather.snowy_leaves")), visualSnow,
            "the Visual Snow page, under the same saved names");
        // Snowy leaves doesn't need the Visual snow switch, so it has its own section after the switch's (1.3.7).
        assertEquals(List.of("visual_snow", "visual_snow/on_blocks", "visual_snow/sheltered", "visual_snow/plants", "snowy_leaves"),
            List.copyOf(visualSnow.keySet()));
        assertEquals(List.of("weather.polar_lights", "weather.meteor_nights", "weather.rainbows", "weather.far_fireworks"), sections.get("events"));
    }

    /** The ids of the page's own rows, those of sub-sections either under their section or by themselves. */
    private static Map<String, List<String>> rowsBySection(String page, boolean subsectionsTogether) {
        Map<String, List<String>> rows = new LinkedHashMap<>();
        for (SettingsLayout.Section section : SettingsLayout.sections(page, LightworkConfig.registry())) {
            for (SettingsLayout.Row row : section.rows()) {
                if (!row.mirror()) {
                    rows.computeIfAbsent(subsectionsTogether ? Pages.parentSection(section.id()) : section.id(), key -> new ArrayList<>())
                        .add(row.option().id());
                }
            }
        }
        return rows;
    }

    /**
     * Mist distance and Mist layers serve every rolling mist, so since 1.3.7 they follow the Mist
     * banks on the Fog page, under their old saved names.
     */
    @Test
    void theMistFieldsRowsSitWithTheMistBanks() {
        List<String> mist = rowsBySection(Pages.FOG, false).get("mist");
        assertEquals(List.of("fog.mist_banks", "weather.mist_distance", "weather.mist_layers", "fog.mist_wisps", "fog.mist_resolution"), mist);
    }

    @Test
    void eachStormTypeHasItsOwnSubsectionAndDefaults() {
        for (StormType type : StormType.values()) {
            LightworkOptions.StormRows rows = LightworkOptions.storm(type);
            String name = EnumOption.storedName(type);
            assertEquals("storm_fog/" + name, rows.fog().section());
            assertEquals("storm_fog/" + name, rows.clouds().section());
            assertEquals(stormFogDefault(type), rows.fog().defaultValue());
            assertEquals(StormClouds.FOLLOW_DENSITY, rows.clouds().defaultValue());
            assertEquals(List.of(StormFog.LIGHT, StormFog.NORMAL, StormFog.DENSE, StormFog.VERY_DENSE), rows.fog().choices());
        }
        assertEquals(LightworkOptions.RAIN_MIST, LightworkOptions.storm(StormType.BLIZZARD).clouds().needs(),
            "rain and snow mist rows need Mist in rain and snow");
        assertEquals(null, LightworkOptions.storm(StormType.HABOOB).clouds().needs(), "dust clouds need Sandstorms instead");
    }

    @Test
    void theStormRowsAreNamedForWhatTheyDraw() throws IOException {
        JsonObject english;
        try (var stream = getClass().getResourceAsStream("/assets/lightwork/lang/en_us.json")) {
            english = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        for (StormType type : StormType.values()) {
            LightworkOptions.StormRows rows = LightworkOptions.storm(type);
            boolean sandy = type == StormType.SANDSTORM || type == StormType.HABOOB;
            String label = english.get(rows.clouds().labelKey()).getAsString();
            assertEquals(sandy ? "Sandstorm dust" : "Mist", label, type + "'s row");
            assertEquals("weather.storms." + EnumOption.storedName(type) + ".clouds", rows.clouds().id(), "the saved name stays");
            String description = english.get(rows.clouds().descriptionKey()).getAsString();
            assertFalse(description.contains("puff"), type + "'s description still speaks of puffs");
            for (StormClouds choice : StormClouds.values()) {
                assertTrue(english.has(rows.clouds().labelKey() + "." + EnumOption.storedName(choice)), choice + " has a name");
            }
        }
        assertFalse(english.has("lightwork.option.weather.storm_clouds"), "the old Cloud particles name is gone");
        assertFalse(english.has("lightwork.option.weather.mist_style"), "Mist style is gone");
    }

    @Test
    void theNewNamesShowWhileTheKeysStay() throws IOException {
        JsonObject english;
        try (var stream = getClass().getResourceAsStream("/assets/lightwork/lang/en_us.json")) {
            english = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        assertEquals("weather.polar_lights", LightworkOptions.POLAR_LIGHTS.id());
        assertEquals("Aurora borealis", english.get("lightwork.option.weather.polar_lights").getAsString());
        assertEquals("Aurora borealis", english.get("lightwork.preview.event.aurora").getAsString());
        assertEquals(PreviewWeather.Weather.THUNDER_SANDSTORM, PreviewWeather.Weather.valueOf("THUNDER_SANDSTORM"));
        assertEquals("Haboob", english.get("lightwork.preview.weather.thunder_sandstorm").getAsString());
        assertEquals("Haboob", english.get("lightwork.section.storm_fog.haboob").getAsString());
        String aside = "Arizona's word for a towering dust storm.";
        assertEquals(aside, english.get("lightwork.section.storm_fog.haboob.tooltip").getAsString());
        assertEquals(aside, english.get("lightwork.preview.weather.thunder_sandstorm.tooltip").getAsString());
        for (Map.Entry<String, com.google.gson.JsonElement> entry : english.entrySet()) {
            String text = entry.getValue().getAsString();
            assertFalse(text.contains("Polar lights") || text.contains("Thunder sandstorm"), entry.getKey() + " still has the old name");
        }
    }

    @Test
    void aFileFrom016KeepsEveryWeatherValue() throws IOException {
        Path path = folder.resolve("lightwork.json");
        // 0.1.6+26.3 as a player who changed every Weather row left it.
        Files.writeString(path, """
                {
                  "schema": 2,
                  "options": {
                    "weather.precipitation": "vanilla_plus",
                    "weather.density": "dense",
                    "weather.rain_mist": false,
                    "weather.storm_atmosphere": false,
                    "weather.rain_drips": false,
                    "weather.wall_streaks": false,
                    "weather.drifting_sand": false,
                    "weather.sandstorms": false,
                    "weather.glass": false,
                    "weather.glass_detail": "texels_32",
                    "weather.glass_frost": false,
                    "weather.glass_dust": false,
                    "weather.polar_lights": false,
                    "weather.meteor_nights": false,
                    "weather.far_fireworks": false,
                    "weather.distance": "very_far",
                    "weather.distance_fill": "fill"
                  }
                }""");
        OptionRegistry registry = LightworkConfig.registry();
        try {
            ConfigFile file = new ConfigFile(path, registry, ConfigMigrations.standard());
            file.load();
            assertEquals(LightworkOptions.PrecipitationLook.VANILLA_PLUS, LightworkOptions.PRECIPITATION.get());
            assertEquals(LightworkOptions.WeatherDensity.DENSE, LightworkOptions.WEATHER_DENSITY.get());
            assertFalse(LightworkOptions.RAIN_MIST.on());
            assertFalse(LightworkOptions.STORM_ATMOSPHERE.on());
            assertFalse(LightworkOptions.RAIN_DRIPS.on());
            assertFalse(LightworkOptions.WALL_STREAKS.on());
            assertFalse(LightworkOptions.DRIFTING_SAND.on());
            assertFalse(LightworkOptions.SANDSTORMS.on());
            assertFalse(LightworkOptions.GLASS_WEATHER.on());
            assertFalse(LightworkOptions.POLAR_LIGHTS.on());
            assertFalse(LightworkOptions.METEOR_NIGHTS.on());
            assertFalse(LightworkOptions.FAR_FIREWORKS.on());
            assertEquals(LightworkOptions.SpawnDistance.VERY_FAR, LightworkOptions.WEATHER_DISTANCE.get());
            assertEquals(LightworkOptions.DistanceFill.FILL, LightworkOptions.WEATHER_DISTANCE_FILL.get());
            assertTrue(LightworkOptions.CLOUD_LIGHTNING.on() && LightworkOptions.BRANCHING_LIGHTNING.on(), "the lightning rows (0.9.9) start on");
            for (StormType type : StormType.values()) {
                assertEquals(stormFogDefault(type), LightworkOptions.storm(type).fog().get(), "new rows start at their defaults");
                assertEquals(StormClouds.FOLLOW_DENSITY, LightworkOptions.storm(type).clouds().get());
            }

            file.save();
            JsonObject saved = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            JsonObject options = saved.getAsJsonObject("options");
            assertFalse(options.get("weather.rain_mist").getAsBoolean(), "Mist in rain and snow is kept as it was");
            assertEquals("dense", options.get("weather.density").getAsString());
            assertEquals("very_far", options.get("weather.distance").getAsString());
            assertFalse(options.get("weather.polar_lights").getAsBoolean());
            assertEquals("normal", options.get("weather.storms.haboob.fog").getAsString());
            assertEquals("light", options.get("weather.storms.rain.fog").getAsString());
            assertEquals("follow_density", options.get("weather.storms.rain.clouds").getAsString());
            assertFalse(options.has("weather.mist_style"), "Mist style went with the 3D puffs in 1.3.7");
            assertFalse(options.get("weather.sand_drifts").getAsBoolean(), "Sand drifts start from Drifting sand");
            assertFalse(saved.has("unreadable") && saved.getAsJsonObject("unreadable").size() > 0, "nothing was unreadable");
            // Schema 2 files go through 0.9.7's glint step, which has nothing to move in this one.
            assertTrue(Files.exists(folder.resolve("lightwork.json.schema2.bak")), "the file was backed up before the glint step");
        } finally {
            registry.resetAll();
        }
    }

    /** Light fog for rain, snow and sandstorms; Normal for their thunder variants (defaults098). */
    private static StormFog stormFogDefault(StormType type) {
        return switch (type) {
            case RAIN, SNOW, SANDSTORM -> StormFog.LIGHT;
            case THUNDERSTORM, BLIZZARD, HABOOB -> StormFog.NORMAL;
        };
    }
}
