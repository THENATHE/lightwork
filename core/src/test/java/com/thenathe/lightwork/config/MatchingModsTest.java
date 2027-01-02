package com.thenathe.lightwork.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The rows that are left to a mod with the same effect, and the two speed-ups that Lithium and BadOptimizations have too. */
class MatchingModsTest {
    private static final Map<String, List<Option<?>>> LEFT_TO = Map.of(
        "skinlayers3d", List.of(LightworkOptions.SHAPED_PLAYER_SKINS),
        "swinginglanterns", List.of(LightworkOptions.SWAY_LANTERNS),
        "snow", List.of(LightworkOptions.SNOWY_LEAVES),
        "snowrealmagic", List.of(LightworkOptions.SNOW_ON_BLOCKS, LightworkOptions.SNOW_DRIPS),
        "squall", List.of(LightworkOptions.CLOUD_LIGHTNING),
        "tempestra", List.of(LightworkOptions.BRANCHING_LIGHTNING));

    @TempDir
    static Path configFolder;

    @BeforeAll
    static void loadOptions() {
        if (!LightworkConfig.loaded()) {
            LightworkConfig.useFile(configFolder.resolve(LightworkConfig.FILE_NAME));
        }
        LightworkConfig.init();
    }

    @AfterEach
    void removeEveryMod() {
        MatchingMods.leaveRowsTo(mod -> false);
        LightworkConfig.registry().resetAll();
    }

    @Test
    void eachModGetsItsRowsAndNoOthers() {
        LEFT_TO.forEach((installed, rows) -> {
            MatchingMods.leaveRowsTo(installed::equals);
            LEFT_TO.values().stream().flatMap(List::stream).forEach(row -> {
                assertEquals(rows.contains(row), row.isLeftToAnotherMod(), row.id() + " beside " + installed);
                assertEquals(rows.contains(row), row.state() instanceof RowState.HandledBy, row.id() + " beside " + installed);
            });
        });
    }

    @Test
    void theEffectStopsAndTheChoiceIsKept() {
        LightworkOptions.SWAY_LANTERNS.set(true);
        assertTrue(MatchingMods.isOurs(LightworkOptions.SWAY_LANTERNS));
        MatchingMods.leaveRowsTo("swinginglanterns"::equals);
        assertFalse(MatchingMods.isOurs(LightworkOptions.SWAY_LANTERNS));
        assertTrue(LightworkOptions.SWAY_LANTERNS.on());
        assertFalse(LightworkOptions.SWAY_LANTERNS.editable());
        MatchingMods.leaveRowsTo("snow"::equals);
        assertEquals(LightworkOptions.SnowyLeavesLook.OFF, MatchingMods.snowyLeaves());
        MatchingMods.leaveRowsTo(mod -> false);
        assertEquals(LightworkOptions.SNOWY_LEAVES.get(), MatchingMods.snowyLeaves());
        assertTrue(LightworkOptions.SWAY_LANTERNS.editable());
    }
}
