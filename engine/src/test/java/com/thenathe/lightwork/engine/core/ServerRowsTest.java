package com.thenathe.lightwork.engine.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.lightwork.engine.server.ServerRows;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ServerRowsTest {
    @TempDir
    static Path folder;

    private static EngineCore start(FakeMods mods) {
        EngineCore core = new EngineCore(mods, true, Set.of());
        ServerRows.register(core);
        return core;
    }

    @AfterAll
    static void startWithoutMods() {
        start(new FakeMods(folder));
    }

    @Test
    @DisplayName("what is about saved data is off until somebody turns it on")
    void defaults() {
        start(new FakeMods(folder));
        assertTrue(ServerRows.STRUCTURE_SEARCH.isActive());
        assertTrue(ServerRows.LOCATOR_BAR.isActive());
        assertTrue(ServerRows.SELECTIVE_DATA.isActive());
        assertTrue(ServerRows.RESTING_ITEMS.isActive());
        assertFalse(ServerRows.PLAYER_SAVES.isActive());
    }

    @Test
    @DisplayName("Async Locator and Bellows keep their jobs, and nothing else changes")
    void givesWay() {
        start(new FakeMods(folder).with("asynclocator", 1).with("bellows", 1));
        assertEquals(new RowStatus.HandledBy("Async Locator"), ServerRows.STRUCTURE_SEARCH.status());
        assertEquals(new RowStatus.HandledBy("Bellows"), ServerRows.SELECTIVE_DATA.status());
        assertTrue(ServerRows.LOCATOR_BAR.isActive());
    }

    @Test
    @DisplayName("the usual server mods do none of these jobs")
    void worksBesideOthers() {
        FakeMods mods = new FakeMods(folder);
        List.of("lithium", "c2me", "ferritecore", "scalablelux", "krypton", "joinery").forEach(mod -> mods.with(mod, 99));
        start(mods);
        assertTrue(ServerRows.STRUCTURE_SEARCH.isActive());
        assertTrue(ServerRows.LOCATOR_BAR.isActive());
        assertTrue(ServerRows.SELECTIVE_DATA.isActive());
    }
}
