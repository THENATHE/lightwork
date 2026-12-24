package com.thenathe.headroom.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.pipeline.ShaderSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.shaderc.ShadercIncludeResult;

class ShaderFilesTest {
    private static final Map<String, String> INCLUDES = Map.of("minecraft:fog.glsl", "1", "litelights:frame.glsl", "2");
    private static final byte[] TRANSLATED = new byte[40_000];

    static {
        new Random(7).nextBytes(TRANSLATED);
        Arrays.fill(TRANSLATED, 100, 30_000, (byte) 3);
    }

    @Test
    @DisplayName("a translation is read back as it was written")
    void readBack(@TempDir Path folder) {
        ShaderFiles files = ShaderFiles.open(folder, "a");
        assertNull(files.read("terrain", INCLUDES::get));
        files.write("terrain", INCLUDES, TRANSLATED);
        assertArrayEquals(TRANSLATED, files.read("terrain", INCLUDES::get));
        assertArrayEquals(TRANSLATED, ShaderFiles.open(folder, "a").read("terrain", INCLUDES::get));
        assertNull(files.read("sky", INCLUDES::get));
    }

    @Test
    @DisplayName("nothing is read once an included file has changed or gone")
    void changedInclude(@TempDir Path folder) {
        ShaderFiles files = ShaderFiles.open(folder, "a");
        files.write("terrain", INCLUDES, TRANSLATED);
        Map<String, String> changed = new HashMap<>(INCLUDES);
        changed.put("minecraft:fog.glsl", "3");
        assertNull(files.read("terrain", changed::get));
        changed.remove("minecraft:fog.glsl");
        assertNull(files.read("terrain", changed::get));
        files.write("terrain", changed, new byte[] {1, 2, 3, 4});
        assertArrayEquals(new byte[] {1, 2, 3, 4}, files.read("terrain", changed::get));
    }

    @Test
    @DisplayName("a file that is broken anywhere counts as none and is written anew")
    void broken(@TempDir Path folder) throws IOException {
        ShaderFiles files = ShaderFiles.open(folder, "a");
        files.write("terrain", INCLUDES, TRANSLATED);
        Path file = folder.resolve("a").resolve("terrain");
        byte[] whole = Files.readAllBytes(file);
        for (int at = 0; at < whole.length; at += 97) {
            byte[] flipped = whole.clone();
            flipped[at] ^= 16;
            Files.write(file, flipped);
            assertNull(files.read("terrain", INCLUDES::get), "byte " + at);
        }
        for (int length : new int[] {0, 3, 4, 5, whole.length / 2, whole.length - 1}) {
            Files.write(file, Arrays.copyOf(whole, length));
            assertNull(files.read("terrain", INCLUDES::get), length + " bytes");
        }
        files.write("terrain", INCLUDES, TRANSLATED);
        assertArrayEquals(TRANSLATED, files.read("terrain", INCLUDES::get));
    }

    @Test
    @DisplayName("what was made with another driver or other mods is deleted")
    void otherFolders(@TempDir Path folder) {
        ShaderFiles.open(folder, "a").write("terrain", INCLUDES, TRANSLATED);
        ShaderFiles other = ShaderFiles.open(folder, "b");
        assertNull(other.read("terrain", INCLUDES::get));
        assertFalse(Files.exists(folder.resolve("a")));
        assertTrue(Files.isDirectory(folder.resolve("b")));
    }

    @Test
    @DisplayName("keys tell apart what only reads the same when it is put together")
    void keys() {
        assertEquals(ShaderFiles.key("ab", "c"), ShaderFiles.key("ab", "c"));
        assertNotEquals(ShaderFiles.key("ab", "c"), ShaderFiles.key("a", "bc"));
        assertNotEquals(ShaderFiles.key("abc"), ShaderFiles.key("abc", ""));
    }

    /** The game's texts don't end with a zero, so what lies behind one in memory must not count. */
    @Test
    void anIncludeIsReadToItsEndAndNoFurther() {
        try (var include = ShaderSource.CachedIncludeSource.create(Identifier.withDefaultNamespace("fog.glsl"), "float fog; and more")) {
            MemoryUtil.memPutAddress(include.includeResultPtr() + ShadercIncludeResult.CONTENT_LENGTH, "float fog;".length());
            assertEquals(ShaderFiles.key("float fog;"), ShaderFiles.keyOfInclude(include.includeResultPtr()));
        }
    }
}
