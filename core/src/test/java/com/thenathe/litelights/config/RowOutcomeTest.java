package com.thenathe.litelights.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.thenathe.litelights.config.LightOptions.TracedSun;
import com.thenathe.litelights.config.LiteLightsOptions.LightingMode;
import com.thenathe.litelights.config.RowOutcome.Wish;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RowOutcomeTest {
    private static final RowState LITHIUM = new RowState.HandledBy("Lithium");
    private static final RowState NO_CARD = new RowState.Unavailable("the graphics card can't");
    private static final RowState BROKEN = new RowState.Failed("it went wrong", null);

    @TempDir
    static Path configFolder;

    @BeforeEach
    void loadOptions() {
        UnifiedConfig.loadOptions(configFolder);
    }

    @AfterEach
    void putBack() {
        UnifiedConfig.putBack();
    }

    @Test
    void automaticIsOnOffOrStopped() {
        assertEquals(RowOutcome.RUNNING, RowOutcome.of(Wish.AUTOMATIC, true, RowState.READY));
        assertEquals(RowOutcome.LEFT_OFF, RowOutcome.of(Wish.AUTOMATIC, true, LITHIUM));
        assertEquals(RowOutcome.LEFT_OFF, RowOutcome.of(Wish.AUTOMATIC, true, new RowState.LeftOff("no gain")));
        assertEquals(RowOutcome.CANNOT_RUN, RowOutcome.of(Wish.AUTOMATIC, true, NO_CARD));
        assertEquals(RowOutcome.FAILED, RowOutcome.of(Wish.AUTOMATIC, true, BROKEN));
    }

    @Test
    void onByHandOnlySpeaksUpWhenItDoesNotWork() {
        assertEquals(RowOutcome.AS_SET, RowOutcome.of(Wish.ON, true, RowState.READY));
        assertEquals(RowOutcome.NOT_WORKING, RowOutcome.of(Wish.ON, true, NO_CARD));
        assertEquals(RowOutcome.FAILED, RowOutcome.of(Wish.ON, true, BROKEN));
        assertEquals(RowOutcome.PARTLY, RowOutcome.of(Wish.ON, true, new RowState.Partly("only some")));
        assertEquals(RowOutcome.AS_SET, RowOutcome.of(Wish.ON, false, NO_CARD), "nobody watches it, so its line has to do");
    }

    @Test
    void offByHandIsJustOffButForARestart() {
        for (RowState state : List.of(RowState.READY, LITHIUM, NO_CARD, BROKEN, new RowState.Partly("only some"))) {
            assertEquals(RowOutcome.AS_SET, RowOutcome.of(Wish.OFF, true, state), state.toString());
        }
        assertEquals(RowOutcome.OFF_AFTER_RESTART, RowOutcome.of(Wish.OFF, true, new RowState.RestartNeeded("off then", false)));
        assertEquals(RowOutcome.ON_AFTER_RESTART, RowOutcome.of(Wish.ON, true, new RowState.RestartNeeded("on then", true)));
        assertEquals(RowOutcome.AS_SET, RowOutcome.of(Wish.ON, true, new RowState.RestartNeeded("start the game again")));
    }

    @Test
    void waitingForSomethingKeepsTheRowUsable() {
        for (RowState state : List.of(new RowState.RestartNeeded("restart"), new RowState.RejoinNeeded(), new RowState.ReloadsOnClose(),
                new RowState.NotWorking("another setting"), new RowState.LeftOff("no gain"), new RowState.Partly("only some"), BROKEN)) {
            assertTrue(state.editable(), state.toString());
        }
        assertFalse(NO_CARD.editable());
        assertFalse(LITHIUM.editable());
    }

    @Test
    void everyTextIsThere() {
        JsonObject english = UnifiedConfig.english();
        for (String words : List.of("running", "left_off", "not_working", "partly", "on_after_restart", "off_after_restart")) {
            assertTrue(english.has("litelights.outcome." + words) && english.has("litelights.outcome." + words + ".brief"), words);
        }
        for (String key : List.of(new RowState.RejoinNeeded().text(), new RowState.ReloadsOnClose().text())) {
            assertTrue(english.has(key), key);
        }
    }
}
