package com.thenathe.litelights.config;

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
        "swinginglanterns", List.of(LiteLightsOptions.SWAY_LANTERNS),
        "snow", List.of(LiteLightsOptions.SNOWY_LEAVES),
        "snowrealmagic", List.of(LiteLightsOptions.SNOW_ON_BLOCKS, LiteLightsOptions.SNOW_DRIPS),
        "squall", List.of(LiteLightsOptions.CLOUD_LIGHTNING),
        "tempestra", List.of(LiteLightsOptions.BRANCHING_LIGHTNING));

    @TempDir
    static Path configFolder;

    @BeforeAll
    static void loadOptions() {
        if (!LiteLightsConfig.loaded()) {
            LiteLightsConfig.useFile(configFolder.resolve(LiteLightsConfig.FILE_NAME));
        }
        LiteLightsConfig.init();
    }

    @AfterEach
    void removeEveryMod() {
        MatchingMods.leaveRowsTo(mod -> false);
        LiteLightsConfig.registry().resetAll();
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
        LiteLightsOptions.SWAY_LANTERNS.set(true);
        assertTrue(MatchingMods.isOurs(LiteLightsOptions.SWAY_LANTERNS));
        MatchingMods.leaveRowsTo("swinginglanterns"::equals);
        assertFalse(MatchingMods.isOurs(LiteLightsOptions.SWAY_LANTERNS));
        assertTrue(LiteLightsOptions.SWAY_LANTERNS.on());
        assertFalse(LiteLightsOptions.SWAY_LANTERNS.editable());
        MatchingMods.leaveRowsTo("snow"::equals);
        assertEquals(LiteLightsOptions.SnowyLeavesLook.OFF, MatchingMods.snowyLeaves());
        MatchingMods.leaveRowsTo(mod -> false);
        assertEquals(LiteLightsOptions.SNOWY_LEAVES.get(), MatchingMods.snowyLeaves());
        assertTrue(LiteLightsOptions.SWAY_LANTERNS.editable());
    }

    @Test
    void aSpeedUpNamesTheModThatHasIt() {
        assertEquals(new RowState.HandledBy("Lithium"), SpeedUpChoice.state(LiteLightsOptions.Automatic.AUTOMATIC, true, "Lithium"));
        assertEquals(RowState.READY, SpeedUpChoice.state(LiteLightsOptions.Automatic.ON, true, "Lithium"));
        assertEquals(RowState.READY, SpeedUpChoice.state(LiteLightsOptions.Automatic.OFF, true, "Lithium"));
        assertEquals(RowState.READY, SpeedUpChoice.state(LiteLightsOptions.Automatic.AUTOMATIC, false, "Lithium"));
    }
}
