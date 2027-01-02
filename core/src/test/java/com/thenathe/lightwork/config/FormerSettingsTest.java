package com.thenathe.lightwork.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.thenathe.lightwork.api.FormerSettings;
import com.thenathe.lightwork.api.SettingsFile;
import com.thenathe.lightwork.engine.core.Setting;
import com.thenathe.lightwork.engine.core.SettingsStore;
import com.thenathe.lightwork.engine.core.Switch;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** lightwork.json and headroom.json of 2.2.3 becoming one file without the names of the former mods. */
class FormerSettingsTest {
    @TempDir
    static Path shared;
    @TempDir
    Path folder;

    @BeforeAll
    static void loadOptions() {
        TestConfigFile.useFolder(shared);
        LightworkConfig.init();
    }

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static List<String[]> table() throws IOException {
        try (InputStream table = FormerSettings.class.getResourceAsStream("/former-settings.tsv")) {
            return new String(table.readAllBytes(), StandardCharsets.UTF_8).lines().filter(line -> !line.startsWith("#")).map(line -> line.split("\t")).toList();
        }
    }

    @Test
    void theTableLeadsToWhatThereIs() throws IOException {
        int settings = 0;
        for (String[] row : table()) {
            assertEquals(3, row.length, String.join(" ", row));
            assertFalse(row[2].matches(".*(litelights|vibrancy|headroom).*"), row[2]);
            if (row[0].equals("setting")) {
                settings++;
                assertEquals(row[2], FormerSettings.id(row[1]));
            } else if (row[0].startsWith("choice of ")) {
                Option<?> option = LightworkConfig.registry().get(row[0].substring("choice of ".length()));
                assertNotNull(option, row[0]);
                assertTrue(List.of(((EnumOption<?>) option).get().getDeclaringClass().getEnumConstants()).stream()
                    .anyMatch(choice -> EnumOption.storedName((Enum<?>) choice).equals(row[2])), row[0] + " has " + row[2]);
            }
        }
        assertTrue(settings > 60, settings + " settings");
        assertEquals("lighting", LightingSwitches.MODULE);
        assertEquals("former_lighting", FormerLighting.MODULE);
        assertEquals("weather.rain", FormerSettings.id("weather.rain"));
    }

    @Test
    void everyPartOfTheFileIsRenamed() {
        JsonObject file = json("""
            {"schema": 15,
             "options": {"weather.precipitation": "litelights", "headroom.client.kept_shaders": "off", "general.language": "litelights",
                         "lighting.mode": "lite", "lighting.traced_sun": "lite", "general.theme": "lite"},
             "unreadable": {"headroom.client.kept_shaders": "?"},
             "installed_mod_defaults": {"headroom.client.kept_shaders": "on", "lighting.mode": "lite"},
             "modules": {"vibrancy": {"a": "vibrancy"}, "former_vibrancy": {"b": 1}, "imported": {"litelights": {"options": {}}, "vibrancy": {}}},
             "other": "headroom"}""");
        assertEquals(SettingsFile.SCHEMA, ConfigMigrations.standard().migrate(file, 15));
        file.remove("schema");
        assertEquals(json("""
            {"options": {"weather.precipitation": "lightwork", "engine.client.kept_shaders": "off", "general.language": "litelights",
                         "lighting.mode": "grid", "lighting.traced_sun": "grid", "general.theme": "lite"},
             "unreadable": {"engine.client.kept_shaders": "?"},
             "installed_mod_defaults": {"engine.client.kept_shaders": "on", "lighting.mode": "grid"},
             "modules": {"lighting": {"a": "vibrancy"}, "former_lighting": {"b": 1}, "imported": {"litelights": {"options": {}}, "vibrancy": {}}},
             "other": "headroom"}"""), file);
    }

    @Test
    void whatHasThePresentNameAlreadyStays() {
        JsonObject file = json("{\"modules\": {\"vibrancy\": {\"a\": 1}, \"lighting\": {\"a\": 2}}}");
        JsonObject before = file.deepCopy();
        FormerSettings.rename(file);
        assertEquals(before, file);
    }

    /** As the game starts: the engine reads its part while mixins are prepared, and core the rest much later. */
    @Test
    void bothFilesOf223BecomeOne() throws IOException {
        Path file = folder.resolve("lightwork.json");
        String saved = "{\"schema\": 15, \"options\": {\"weather.precipitation\": \"litelights\", \"shadows.reach\": 320}, \"modules\": {\"vibrancy\": {\"x\": 1}}}";
        Files.writeString(file, saved);
        Files.writeString(folder.resolve("headroom.json"), "{\"schema\": 1, \"settings\": {\"client.kept_shaders\": \"off\", \"later.row\": 3}}");

        SettingsStore engine = new SettingsStore(file, true);
        Setting<Switch> kept = engine.register(Setting.choice("client.kept_shaders", Switch.AUTOMATIC));
        assertEquals(Switch.OFF, kept.get());

        ConfigMigrations migrations = ConfigMigrations.standard();
        ConfigFile core = new ConfigFile(file, new OptionRegistry(), migrations, new OldSettings(folder, migrations));
        core.load();
        assertFalse(core.startedWithoutFile());
        assertTrue(core.hasModule("lighting"));
        kept.set(Switch.ON);
        engine.saveIfChanged();
        core.save();
        assertEquals(json("""
            {"schema": 16, "options": {"weather.precipitation": "lightwork", "shadows.reach": 320, "shadows.reach_render_distance": false},
             "modules": {"lighting": {"x": 1}},
             "engine": {"settings": {"client.kept_shaders": "on", "later.row": 3}}}"""), json(Files.readString(file)));
        assertEquals(json(saved).get("options"), json(Files.readString(folder.resolve("lightwork.json.schema15.bak"))).get("options"));
        assertTrue(Files.exists(folder.resolve("headroom.json.old")));
        assertFalse(Files.exists(folder.resolve("headroom.json")));
    }

    @Test
    void aFileWithNothingButTheEnginesPartIsAFreshStart() throws IOException {
        Path file = folder.resolve("lightwork.json");
        new SettingsStore(file, true).importOnce("other.json", Map.of("a", new JsonPrimitive(1)));
        ConfigFile none = new ConfigFile(file, new OptionRegistry(), ConfigMigrations.standard());
        none.load();
        assertTrue(none.startedWithoutFile());

        SettingsStore engine = new SettingsStore(file, true);
        engine.register(Setting.toggle("b", false)).set(true);
        engine.saveIfChanged();
        ConfigFile core = new ConfigFile(file, new OptionRegistry(), ConfigMigrations.standard());
        core.load();
        assertTrue(core.startedWithoutFile());
        core.module("first_setup").addProperty("done", true);
        core.save();
        assertTrue(json(Files.readString(file)).getAsJsonObject("engine").getAsJsonObject("settings").get("b").getAsBoolean());
        core.load();
        assertFalse(core.startedWithoutFile());
    }

    /** The one file has both, so core moves it aside for the two of them. */
    @Test
    void aBrokenFileIsMovedAsideOnce() throws IOException {
        Path file = folder.resolve("lightwork.json");
        Files.writeString(file, "{\"options\": {");
        SettingsStore engine = new SettingsStore(file, true);
        ConfigFile core = new ConfigFile(file, new OptionRegistry(), ConfigMigrations.standard());
        core.load();
        assertFalse(core.startedWithoutFile(), "its player has been here before");
        engine.register(Setting.toggle("b", false)).set(true);
        engine.saveIfChanged();
        core.save();
        assertTrue(json(Files.readString(file)).getAsJsonObject("engine").getAsJsonObject("settings").get("b").getAsBoolean());
        try (var files = Files.list(folder)) {
            assertEquals(1, files.filter(path -> path.getFileName().toString().startsWith("lightwork.json.broken-")).count());
        }
    }
}
