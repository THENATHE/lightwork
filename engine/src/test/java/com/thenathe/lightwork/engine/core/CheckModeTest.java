package com.thenathe.lightwork.engine.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CheckModeTest {
    @TempDir
    Path folder;

    private Optimization start(String id) {
        Optimization row = Optimization.onOff(id, true).build();
        new EngineCore(new FakeMods(folder), true, Set.of()).register(row);
        return row;
    }

    @Test
    @DisplayName("the same answer is counted and used")
    void same() {
        Optimization row = start("check.same");
        String ours = new String("answer");
        assertEquals("answer", CheckMode.compare(row, "a test", ours, () -> "answer"));
        assertEquals(new CheckMode.Tally(1, 0), CheckMode.tallies().get("check.same"));
        assertTrue(row.isActive());
    }

    @Test
    @DisplayName("a different answer turns the row off, and vanilla's is used")
    void different() {
        Optimization row = start("check.different");
        assertEquals(2, CheckMode.compare(row, "a test", 1, () -> 2));
        assertEquals(2, CheckMode.compare(row, "a test", 1, () -> 2));
        assertEquals(new CheckMode.Tally(2, 2), CheckMode.tallies().get("check.different"));
        assertEquals(new RowStatus.Failed("check mode found a difference in a test"), row.status());
    }

    @Test
    @DisplayName("answers can be compared by a rule of their own")
    void ownRule() {
        Optimization row = start("check.rule");
        assertEquals(1.0, CheckMode.compare(row, "a test", 1.0, () -> 1.001, (a, b) -> Math.abs(a - b) < 0.01));
        assertTrue(row.isActive());
    }

    @Test
    @DisplayName("it follows its setting")
    void followsTheSetting() {
        Setting<Boolean> setting = Setting.toggle("check_mode", false);
        CheckMode.follow(setting);
        assertFalse(CheckMode.isOn());
        setting.set(true);
        assertTrue(CheckMode.isOn());
        setting.set(false);
        assertFalse(CheckMode.isOn());
    }
}
