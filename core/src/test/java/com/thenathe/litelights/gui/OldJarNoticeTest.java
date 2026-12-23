package com.thenathe.litelights.gui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.assertEquals;

class OldJarNoticeTest {
    private static final List<String> REPLACED = List.of("litelights", "vibrancy_vulkanized", "vibrancy");

    @TempDir
    Path mods;

    @Test
    void oldJarsAreFoundByTheModInThem() throws IOException {
        jar("litelights-1.3.8+26.4.jar", "{\"id\": \"litelights\"}");
        jar("renamed.jar", "{\"id\": \"vibrancy_vulkanized\"}");
        jar("lightwork-2.0.0+26.4.jar", "{\"id\": \"lightwork\", \"provides\": [\"litelights\"]}");
        jar("litelights-clientqa-1.jar", "{\"id\": \"litelights_clientqa\"}");
        assertEquals(List.of("litelights-1.3.8+26.4.jar", "renamed.jar"), OldJarNotice.find(mods, REPLACED));
    }

    @Test
    void whatLoaderSkipsOrCannotReadIsLeftAlone() throws IOException {
        jar("litelights-1.3.8+26.4.jar.disabled", "{\"id\": \"litelights\"}");
        jar(".litelights.jar", "{\"id\": \"litelights\"}");
        jar("odd.jar", "{\"id\": [}");
        jar("list.jar", "[\"litelights\"]");
        jar("object.jar", "{\"id\": {}}");
        Files.writeString(mods.resolve("broken.jar"), "not a jar");
        assertEquals(List.of(), OldJarNotice.find(mods, REPLACED));
        assertEquals(List.of(), OldJarNotice.find(mods.resolve("missing"), REPLACED));
    }

    private void jar(String name, String metadata) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(mods.resolve(name)))) {
            zip.putNextEntry(new ZipEntry("fabric.mod.json"));
            zip.write(metadata.getBytes(StandardCharsets.UTF_8));
        }
    }
}
