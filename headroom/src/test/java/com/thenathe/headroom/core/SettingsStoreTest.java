package com.thenathe.headroom.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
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
        file = folder.resolve("config/headroom.json");
    }

    private void write(String text) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    private JsonObject read() throws IOException {
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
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
        write("{\"schema\": 7, \"other\": [1], \"settings\": {\"later.row\": \"on\", \"known\": true}}");
        SettingsStore store = new SettingsStore(file);
        store.register(Setting.toggle("known", false)).set(false);
        store.saveIfChanged();
        assertEquals(JsonParser.parseString("{\"schema\": 7, \"other\": [1], \"settings\": {\"later.row\": \"on\", \"known\": false}}"), read());
    }

    @Test
    @DisplayName("what a file has of mesh terrain, which was removed, stays in it and loses nothing else")
    void keepsRemovedRows() throws IOException {
        String removed = "\"mesh_terrain.mode\": \"on\", \"mesh_terrain.occlusion\": \"on\"";
        write("{\"schema\": 1, \"settings\": {" + removed + ", \"client.half_outline\": \"on\", \"known\": true}}");
        SettingsStore store = new SettingsStore(file);
        assertEquals(Switch.ON, store.register(Setting.choice("client.half_outline", Switch.OFF)).get());
        store.register(Setting.toggle("known", false)).set(false);
        store.saveIfChanged();
        assertEquals(JsonParser.parseString("{\"schema\": 1, \"settings\": {" + removed + ", \"client.half_outline\": \"on\", \"known\": false}}"), read());
    }

    @Test
    @DisplayName("an unreadable value is kept until another one is picked")
    void keepsTheUnreadable() throws IOException {
        write("{\"schema\": 1, \"settings\": {\"row\": \"sideways\"}}");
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
}
