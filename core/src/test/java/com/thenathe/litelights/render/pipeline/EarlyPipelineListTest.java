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

    @TempDir
    Path folder;
    private Path file;

    @BeforeEach
    void name() {
        file = folder.resolve("deeper").resolve("pipelines.txt");
    }

    private EarlyPipelineList session(String... needed) {
        EarlyPipelineList list = new EarlyPipelineList(file, MODS);
        List.of(needed).forEach(list::needed);
        list.save();
        return list;
    }

    @Test
    void theNextSessionGetsWhatThisOneNeeded() {
        session("{sky}", "{terrain}");
        assertEquals(List.of("{sky}", "{terrain}"), new EarlyPipelineList(file, MODS).lines());
    }

    @Test
    void anOlderListIsAddedTo() {
        session("{sky}");
        session("{sky}", "{nether}");
        assertEquals(List.of("{sky}", "{nether}"), new EarlyPipelineList(file, MODS).lines());
    }

    @Test
    void whatHasNotBeenNeededForLongIsForgotten() {
        session("{sky}", "{old}");
        for (int i = 0; i < EarlyPipelineList.FORGET_AFTER; i++) {
            session("{sky}");
        }
        assertEquals(List.of("{sky}"), new EarlyPipelineList(file, MODS).lines());
    }

    @Test
    void otherModsStartANewList() {
        session("{sky}");
        assertEquals(List.of(), new EarlyPipelineList(file, "lightwork 2, sodium 2").lines());
    }

    @Test
    void aDamagedFileLosesOnlyItsDamagedLines() throws IOException {
        session("{sky}", "{terrain}");
        List<String> lines = Files.readAllLines(file);
        Files.write(file, List.of(lines.get(0), "nonsense", "", lines.get(2)));
        assertEquals(List.of("{terrain}"), new EarlyPipelineList(file, MODS).lines());
        Files.write(file, new byte[] {(byte) 0xC3, 0x28, 0x00});
        assertEquals(List.of(), new EarlyPipelineList(file, MODS).lines());
    }
}
