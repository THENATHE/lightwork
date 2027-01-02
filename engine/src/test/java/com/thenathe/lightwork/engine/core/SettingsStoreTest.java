package com.thenathe.lightwork.engine.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thenathe.lightwork.api.SettingsFile;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SettingsStoreTest {
    @TempDir
    Path folder;
    private Path file;

    @BeforeEach
    void chooseFile() {
        file = folder.resolve("config/lightwork.json");
    }

    private void write(String text) throws IOException {
        write(file, text);
    }

    private static void write(Path file, String text) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    private JsonObject readWhole() throws IOException {
        return json(Files.readString(file));
    }

    /** The engine's part of the file. */
    private JsonObject read() throws IOException {
        return readWhole().getAsJsonObject("engine");
    }

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    @DisplayName("every type of value comes back")
    void roundTrip() {
        SettingsStore store = new SettingsStore(file);
        store.register(Setting.toggle("toggle", false)).set(true);
        store.register(Setting.choice("choice", Switch.AUTOMATIC)).set(Switch.OFF);
        store.register(Setting.whole("whole", 2, 0, 20, 2)).set(9);
        store.register(Setting.text("text", "")).set("16:8, 32:4");
        store.save();

        SettingsStore next = new SettingsStore(file);
        assertTrue(next.register(Setting.toggle("toggle", false)).get());
        assertEquals(Switch.OFF, next.register(Setting.choice("choice", Switch.AUTOMATIC)).get());
        assertEquals(10, next.register(Setting.whole("whole", 2, 0, 20, 2)).get());
        assertEquals("16:8, 32:4", next.register(Setting.text("text", "")).get());
    }

    @Test
    @DisplayName("a value nobody picked follows a new default, a picked one doesn't")
    void onlyPickedValuesAreSaved() throws IOException {
        SettingsStore store = new SettingsStore(file);
        store.register(Setting.choice("untouched", Switch.OFF));
        store.register(Setting.choice("picked", Switch.OFF)).set(Switch.OFF);
        Setting<Switch> reset = store.register(Setting.choice("reset", Switch.OFF));
        reset.set(Switch.ON);
        reset.reset();
        store.save();
        assertEquals(1, read().getAsJsonObject("settings").size());

        SettingsStore next = new SettingsStore(file);
        assertEquals(Switch.ON, next.register(Setting.choice("untouched", Switch.ON)).get());
        assertEquals(Switch.OFF, next.register(Setting.choice("picked", Switch.ON)).get());
    }

    @Test
    @DisplayName("values and keys it doesn't know stay in the file")
    void keepsTheUnknown() throws IOException {
        write("{\"schema\": 99, \"options\": {\"a\": 1}, \"later\": {}, \"engine\": {\"other\": [1], \"settings\": {\"later.row\": \"on\", \"known\": true}}}");
        SettingsStore store = new SettingsStore(file);
        store.register(Setting.toggle("known", false)).set(false);
        store.saveIfChanged();
        assertEquals(json("{\"schema\": 99, \"options\": {\"a\": 1}, \"later\": {}, \"engine\": {\"other\": [1], \"settings\": {\"later.row\": \"on\", \"known\": false}}}"),
                readWhole());
    }

    @Test
    @DisplayName("what a file has of mesh terrain, which was removed, stays in it and loses nothing else")
    void keepsRemovedRows() throws IOException {
        String removed = "\"mesh_terrain.mode\": \"on\", \"mesh_terrain.occlusion\": \"on\"";
        write("{\"schema\": 16, \"engine\": {\"settings\": {" + removed + ", \"client.half_outline\": \"on\", \"known\": true}}}");
        SettingsStore store = new SettingsStore(file);
        assertEquals(Switch.ON, store.register(Setting.choice("client.half_outline", Switch.OFF)).get());
        store.register(Setting.toggle("known", false)).set(false);
        store.saveIfChanged();
        assertEquals(json("{\"settings\": {" + removed + ", \"client.half_outline\": \"on\", \"known\": false}}"), read());
    }

    @Test
    @DisplayName("an unreadable value is kept until another one is picked")
    void keepsTheUnreadable() throws IOException {
        write("{\"schema\": 16, \"engine\": {\"settings\": {\"row\": \"sideways\"}}}");
        for (int start = 0; start < 2; start++) {
            SettingsStore store = new SettingsStore(file);
            assertEquals(Switch.AUTOMATIC, store.register(Setting.choice("row", Switch.AUTOMATIC)).get());
            store.save();
            assertEquals("sideways", read().getAsJsonObject("unreadable").get("row").getAsString());
        }
        SettingsStore store = new SettingsStore(file);
        store.register(Setting.choice("row", Switch.AUTOMATIC)).set(Switch.ON);
        store.save();
        assertFalse(read().has("unreadable"));
        assertEquals("on", read().getAsJsonObject("settings").get("row").getAsString());
    }

    @Test
    @DisplayName("a broken file is moved aside, not replaced")
    void movesABrokenFileAside() throws IOException {
        write("{\"settings\": {");
        SettingsStore store = new SettingsStore(file);
        assertTrue(store.register(Setting.toggle("toggle", true)).get());
        store.save();
        try (var files = Files.list(file.getParent())) {
            Path aside = files.filter(path -> path.getFileName().toString().contains(".broken-")).findFirst().orElseThrow();
            assertEquals("{\"settings\": {", Files.readString(aside));
        }
        assertTrue(Files.exists(file));
    }

    @Test
    @DisplayName("a file that can't be read is never written over")
    void leavesAnUnreadableFileAlone() throws IOException {
        // a folder in its place can't be read as a file, whoever runs the test
        Files.createDirectories(file);
        SettingsStore store = new SettingsStore(file);
        assertNotNull(store.whyNotSaving());
        store.register(Setting.toggle("toggle", false)).set(true);
        store.save();
        assertTrue(Files.isDirectory(file));
    }

    @Test
    @DisplayName("nothing is written while nothing changed")
    void writesOnlyChanges() {
        SettingsStore store = new SettingsStore(file);
        Setting<Boolean> setting = store.register(Setting.toggle("toggle", false));
        store.saveIfChanged();
        assertFalse(Files.exists(file));
        setting.set(true);
        store.saveIfChanged();
        assertTrue(Files.exists(file));
    }

    @Test
    @DisplayName("ids are unique and defaults have to be allowed")
    void refusesMistakes() {
        SettingsStore store = new SettingsStore(file);
        store.register(Setting.toggle("same", false));
        assertThrows(IllegalArgumentException.class, () -> store.register(Setting.toggle("same", true)));
        assertThrows(IllegalArgumentException.class, () -> Setting.whole("whole", 3, 0, 20, 2));
    }

    @Test
    @DisplayName("picking the default for a row that was never touched is saved too")
    void savesAPickedDefault() throws IOException {
        SettingsStore store = new SettingsStore(file);
        store.register(Setting.toggle("toggle", false)).set(false);
        store.saveIfChanged();
        assertTrue(Files.exists(file));
        assertFalse(read().getAsJsonObject("settings").get("toggle").getAsBoolean());
    }

    private static final String SAVED_BY_223 = "{\"schema\": 1, \"settings\": {\"client.row\": \"on\", \"both\": \"off\"}, \"unreadable\": {\"odd\": \"?\"}, "
            + "\"imported\": [\"sodium_leaf_culling.json\"], \"_rows for settings\": {\"client.row\": \"on, off\"}}";

    @Test
    @DisplayName("headroom.json of 2.2.3 becomes the engine's part of a file that has other settings already")
    void takesOverTheFormerFile() throws IOException {
        Path former = file.resolveSibling("headroom.json");
        write("{\"schema\": 15, \"options\": {\"weather.rain\": false}, \"modules\": {\"vibrancy\": {}}}");
        write(former, SAVED_BY_223);
        SettingsStore store = new SettingsStore(file, true);
        assertEquals(Switch.ON, store.register(Setting.choice("client.row", Switch.OFF)).get());
        assertEquals(json("{\"schema\": 15, \"options\": {\"weather.rain\": false}, \"modules\": {\"vibrancy\": {}}, \"engine\": {"
                + "\"settings\": {\"client.row\": \"on\", \"both\": \"off\"}, \"unreadable\": {\"odd\": \"?\"}, \"imported\": [\"sodium_leaf_culling.json\"]}}"), readWhole(),
                "the schema is left for the upgrade of the rest");
        assertFalse(Files.exists(former));
        assertEquals(SAVED_BY_223, Files.readString(file.resolveSibling("headroom.json.old")));
    }

    @Test
    @DisplayName("a server, which had only headroom.json, gets a file of today's layout")
    void takesOverTheFormerFileOfAServer() throws IOException {
        write(file.resolveSibling("headroom.json"), SAVED_BY_223);
        new SettingsStore(file);
        assertEquals(SettingsFile.SCHEMA, readWhole().get("schema").getAsInt());
        assertEquals("off", read().getAsJsonObject("settings").get("both").getAsString());
        assertFalse(read().has("_rows for settings"), "it is written anew");
    }

    @Test
    @DisplayName("a headroom.json that turns up again fills in what wasn't picked since, and no copy is lost")
    void takesOverAnotherFormerFile() throws IOException {
        Path former = file.resolveSibling("headroom.json");
        write("{\"schema\": 16, \"engine\": {\"settings\": {\"both\": \"on\"}}}");
        write(file.resolveSibling("headroom.json.old"), "first");
        write(former, SAVED_BY_223);
        new SettingsStore(file);
        assertEquals(json("{\"client.row\": \"on\", \"both\": \"on\"}"), read().getAsJsonObject("settings"));
        assertEquals("first", Files.readString(file.resolveSibling("headroom.json.old")));
        try (var files = Files.list(file.getParent())) {
            assertEquals(1, files.filter(path -> path.getFileName().toString().startsWith("headroom.json.old-")).count());
        }
    }

    @Test
    @DisplayName("a broken headroom.json is moved aside")
    void movesABrokenFormerFileAside() throws IOException {
        write(file.resolveSibling("headroom.json"), "{");
        new SettingsStore(file);
        assertFalse(Files.exists(file));
        try (var files = Files.list(file.getParent())) {
            assertTrue(files.allMatch(path -> path.getFileName().toString().startsWith("headroom.json.broken-")));
        }
    }

    @Test
    @DisplayName("headroom.json stays as long as its settings can't be saved")
    void keepsTheFormerFileUntilItIsSaved() throws IOException {
        Path former = file.resolveSibling("headroom.json");
        write("{ broken");
        write(former, SAVED_BY_223);
        SettingsStore store = new SettingsStore(file, true);
        assertEquals("{ broken", Files.readString(file), "core moves it aside");
        assertTrue(Files.exists(former));
        assertEquals(Switch.ON, store.register(Setting.choice("client.row", Switch.OFF)).get(), "they count all the same");
        Files.delete(file);
        store.saveIfChanged();
        assertEquals("on", read().getAsJsonObject("settings").get("client.row").getAsString());
    }

    @Test
    @DisplayName("what core has saved since isn't undone")
    void keepsTheOtherPartOfTheFile() throws IOException {
        write("{\"schema\": 16, \"options\": {\"a\": 1}}");
        SettingsStore store = new SettingsStore(file, true);
        Setting<Boolean> toggle = store.register(Setting.toggle("toggle", false));
        write("{\"schema\": 16, \"options\": {\"a\": 2}}");
        toggle.set(true);
        store.saveIfChanged();
        assertEquals(json("{\"schema\": 16, \"options\": {\"a\": 2}, \"engine\": {\"settings\": {\"toggle\": true}}}"), readWhole());
    }
}
