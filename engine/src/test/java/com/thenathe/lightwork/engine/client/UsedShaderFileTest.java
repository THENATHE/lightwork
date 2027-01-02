package com.thenathe.lightwork.engine.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UsedShaderFileTest {
    @Test
    @DisplayName("the list is read back, but not by another version of the game")
    void readBack(@TempDir Path folder) throws IOException {
        Path file = folder.resolve("lightwork").resolve("used-shaders.txt");
        assertNull(UsedShaderFile.read(file, "26.4"));
        Set<String> used = Set.of("minecraft:pipeline/sky", "minecraft:pipeline/gui");
        UsedShaderFile.write(file, "26.4", used);
        assertEquals(used, UsedShaderFile.read(file, "26.4"));
        assertNull(UsedShaderFile.read(file, "26.5"));
        Files.writeString(file, "");
        assertNull(UsedShaderFile.read(file, "26.4"));
    }
}
