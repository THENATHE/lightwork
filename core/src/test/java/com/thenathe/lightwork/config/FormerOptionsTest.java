package com.thenathe.lightwork.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FormerOptionsTest {
    @Test
    void chosenKeysAndTheOverlaysKeepTheirPlace(@TempDir Path folder) throws IOException {
        Path options = folder.resolve("options.txt");
        Files.write(options, List.of("version:4700",
            "resourcePacks:[\"vanilla\",\"litelights/overlays\",\"file/Mine.zip\"]",
            "lang:en_us",
            "key_key.attack:key.mouse.left",
            "key_key.litelights.open_settings:key.keyboard.k",
            "key_key.vibrancy.config:key.keyboard.unknown",
            "key_key.headroom.gpu_chart:key.keyboard.f9"));
        FormerOptions.rename(folder);
        assertEquals(List.of("version:4700",
            "resourcePacks:[\"vanilla\",\"lightwork/overlays\",\"file/Mine.zip\"]",
            "lang:en_us",
            "key_key.attack:key.mouse.left",
            "key_key.lightwork.open_settings:key.keyboard.k",
            "key_key.lightwork.config:key.keyboard.unknown",
            "key_key.lightwork.gpu_chart:key.keyboard.f9"), Files.readAllLines(options));
        try (var files = Files.list(folder)) {
            assertEquals(List.of(options), files.toList());
        }
    }

    @Test
    void aKeyChosenSinceIsKept() {
        assertEquals(List.of("key_key.lightwork.config:key.keyboard.j"),
            FormerOptions.renamed(List.of("key_key.lightwork.config:key.keyboard.j", "key_key.vibrancy.config:key.keyboard.k")));
    }

    @Test
    void theLinesChosenForTheDebugScreenStay(@TempDir Path folder) throws IOException {
        Path profile = folder.resolve("debug-profile.json");
        Files.writeString(profile, """
            {"DataVersion": 4700, "custom": {"minecraft:fps": "alwaysOn", "vibrancy:info": "inOverlay", "lightwork:lightwork_effects": "never"}}""");
        FormerOptions.rename(folder);
        assertEquals(JsonParser.parseString("""
            {"DataVersion": 4700, "custom": {"minecraft:fps": "alwaysOn", "lightwork:info": "inOverlay", "lightwork:lightwork_effects": "never"}}"""),
            JsonParser.parseString(Files.readString(profile)));
        // a profile of the game's own, and a file the game will say is broken
        for (String other : List.of("{\"DataVersion\":4700,\"profile\":\"default\"}", "{broken")) {
            Files.writeString(profile, other);
            FormerOptions.rename(folder);
            assertEquals(other, Files.readString(profile));
        }
    }

    @Test
    void withoutAFileNothingIsWritten(@TempDir Path folder) throws IOException {
        FormerOptions.rename(folder);
        try (var files = Files.list(folder)) {
            assertEquals(0, files.count());
        }
    }
}
