package com.thenathe.lightwork.engine.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.lightwork.engine.world.WorldRows;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WorldRowsTest {
    @TempDir
    static Path folder;

    private static void start(FakeMods mods) {
        WorldRows.register(new EngineCore(mods, true, Set.of()));
    }

    @AfterAll
    static void startWithoutMods() {
        start(new FakeMods(folder));
    }

    @Test
    @DisplayName("on by default are only those that leave the world and what is saved exactly as they are")
    void defaults() {
        start(new FakeMods(folder));
        List.of(WorldRows.STRUCTURES, WorldRows.LOOKUPS, WorldRows.QUIET_TICKETS, WorldRows.REGION_DEFLATE, WorldRows.PLAIN_RANDOM, WorldRows.FAST_TRACKING,
                WorldRows.BLOCK_SETUP, WorldRows.RESTING_TNT, WorldRows.BLAST_BLOCKS).forEach(row -> assertTrue(row.isActive(), row.id()));
        List.of(WorldRows.EAGER_SAVE_CAP, WorldRows.INVENTORY_TRIGGER, WorldRows.NEAREST_SORT).forEach(row -> {
            assertFalse(row.isActive(), row.id());
            assertTrue(row.isAwaitingNumber(), row.id());
        });
        assertFalse(WorldRows.REGION_REPAIR.isActive());
        List.of(WorldRows.FAR_MOB_AI, WorldRows.DIMENSION_ITEMS).forEach(row -> {
            assertFalse(row.isActive(), row.id());
            assertEquals(Optimization.Kind.BEHAVIOUR, row.kind(), row.id());
        });
    }

    @Test
    @DisplayName("C2ME, Moonrise and Structure Layout Optimizer keep what they do")
    void givesWay() {
        start(new FakeMods(folder).with("c2me", 1).with("moonrise", 1).with("structure_layout_optimizer", 1));
        List.of(WorldRows.QUIET_TICKETS, WorldRows.REGION_DEFLATE).forEach(row -> assertEquals(new RowStatus.HandledBy("C2ME"), row.status(), row.id()));
        List.of(WorldRows.PLAIN_RANDOM, WorldRows.FAST_TRACKING).forEach(row -> assertEquals(new RowStatus.HandledBy("Moonrise"), row.status(), row.id()));
        assertEquals(new RowStatus.HandledBy("Structure Layout Optimizer"), WorldRows.STRUCTURES.status());
        assertTrue(WorldRows.LOOKUPS.isActive());
    }
}
