package com.thenathe.lightwork.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DataFolderTest {
    @TempDir
    private Path parent;

    private void write(String path, String text) throws IOException {
        Path file = parent.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    private String read(String path) throws IOException {
        return Files.readString(parent.resolve(path));
    }

    @Test
    void nothingIsMadeWhereNothingWas() {
        assertEquals(parent.resolve("lightwork"), DataFolder.in(parent));
        assertFalse(Files.exists(parent.resolve("lightwork")));
    }

    @Test
    void theFarLandOfAWorldMovesOver() throws IOException {
        write("litelights/far/minecraft_overworld/L0/r.0.0.bin", "land");
        write("litelights/far-predicted/minecraft_overworld/12ab/L3/r.0.0.bin", "predicted");
        assertEquals(parent.resolve("lightwork"), DataFolder.in(parent));
        assertEquals("land", read("lightwork/far/minecraft_overworld/L0/r.0.0.bin"));
        assertEquals("predicted", read("lightwork/far-predicted/minecraft_overworld/12ab/L3/r.0.0.bin"));
        assertFalse(Files.exists(parent.resolve("litelights")));
    }

    @Test
    void bothFoldersOfTheGameBecomeOne() throws IOException {
        write("litelights/server-seeds.json", "seeds");
        write("litelights/servers/example.org/far/L0/r.0.0.bin", "land");
        write("headroom/used-shaders.txt", "shaders");
        write("headroom/shaders/one.bin", "translated");
        DataFolder.in(parent);
        assertEquals("seeds", read("lightwork/server-seeds.json"));
        assertEquals("land", read("lightwork/servers/example.org/far/L0/r.0.0.bin"));
        assertEquals("shaders", read("lightwork/used-shaders.txt"));
        assertEquals("translated", read("lightwork/shaders/one.bin"));
        assertFalse(Files.exists(parent.resolve("litelights")));
        assertFalse(Files.exists(parent.resolve("headroom")));
    }

    @Test
    void whatIsInBothStaysInBoth() throws IOException {
        write("lightwork/far/L0/r.0.0.bin", "new");
        write("litelights/far/L0/r.0.0.bin", "old");
        write("litelights/far/L0/r.1.0.bin", "only there");
        DataFolder.in(parent);
        assertEquals("new", read("lightwork/far/L0/r.0.0.bin"));
        assertEquals("old", read("litelights/far/L0/r.0.0.bin"));
        assertEquals("only there", read("lightwork/far/L0/r.1.0.bin"));
        assertFalse(Files.exists(parent.resolve("litelights/far/L0/r.1.0.bin")));
    }

    @Test
    void aFolderThatCannotBeMovedIsUsedWhereItIs() throws IOException {
        write("litelights/server-seeds.json", "seeds");
        assumeTrue(parent.toFile().setWritable(false) && !Files.isWritable(parent), "this user may write everywhere");
        try {
            assertEquals(parent.resolve("litelights"), DataFolder.in(parent));
            assertEquals("seeds", read("litelights/server-seeds.json"));
        } finally {
            assertTrue(parent.toFile().setWritable(true));
        }
        assertEquals(parent.resolve("lightwork"), DataFolder.in(parent));
    }
}
