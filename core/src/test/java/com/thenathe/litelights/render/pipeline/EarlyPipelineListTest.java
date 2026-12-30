package com.thenathe.litelights.render.pipeline;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EarlyPipelineListTest {
    private static final String MODS = "lightwork 1, sodium 2";
    private static final String UPDATED = "lightwork 2, sodium 2";

    @TempDir
    Path folder;
    private Path file;

    @BeforeEach
    void name() {
        file = folder.resolve("deeper").resolve("pipelines.txt");
    }

    private List<String> lines(String mods) {
        return List.copyOf(new EarlyPipelineList(file, mods).entries().keySet());
    }

    private EarlyPipelineList session(String... needed) {
        EarlyPipelineList list = new EarlyPipelineList(file, MODS);
        List.of(needed).forEach(line -> list.needed(line, "0a"));
        list.save();
        return list;
    }

    @Test
    void theNextSessionGetsWhatThisOneNeeded() {
        session("{sky}", "{terrain}");
        assertEquals(List.of("{sky}", "{terrain}"), lines(MODS));
    }

    @Test
    void anOlderListIsAddedTo() {
        session("{sky}");
        session("{sky}", "{nether}");
        assertEquals(List.of("{sky}", "{nether}"), lines(MODS));
    }

    @Test
    void whatHasNotBeenNeededForLongIsForgotten() {
        session("{sky}", "{old}");
        for (int i = 0; i < EarlyPipelineList.FORGET_AFTER; i++) {
            session("{sky}");
        }
        assertEquals(List.of("{sky}"), lines(MODS));
    }

    @Test
    void anUpdateLeavesTheListWithWhatTheShadersSaid() {
        session("{sky}");
        EarlyPipelineList updated = new EarlyPipelineList(file, UPDATED);
        assertEquals("0a", updated.entries().get("{sky}").shaders());
        updated.needed("{sky}", "0b");
        updated.save();
        assertEquals(new EarlyPipelineList.Entry(1, "0b"), new EarlyPipelineList(file, UPDATED).entries().get("{sky}"));
    }

    @Test
    void whatOnlyOtherModsNeededIsSoonForgotten() {
        session("{sky}", "{gone}");
        for (int i = 0; i < EarlyPipelineList.SESSIONS_WITH_OTHERS; i++) {
            assertEquals(List.of("{sky}", "{gone}"), lines(UPDATED));
            EarlyPipelineList updated = new EarlyPipelineList(file, UPDATED);
            updated.needed("{sky}", "0a");
            updated.save();
        }
        assertEquals(List.of("{sky}"), lines(UPDATED));
    }

    @Test
    void theListOfAnOlderVersionStartsEmpty() throws IOException {
        Files.createDirectories(file.getParent());
        Files.write(file, List.of(MODS, "0 {\"location\": \"minecraft:sky\"}"));
        assertEquals(List.of(), lines(MODS));
    }

    @Test
    void aDamagedFileLosesOnlyItsDamagedLines() throws IOException {
        session("{sky}", "{terrain}");
        List<String> lines = Files.readAllLines(file);
        Files.write(file, List.of(lines.get(0), "nonsense", "", lines.get(2)));
        assertEquals(List.of("{terrain}"), lines(MODS));
        Files.write(file, new byte[] {(byte) 0xC3, 0x28, 0x00});
        assertEquals(List.of(), lines(MODS));
    }
}
