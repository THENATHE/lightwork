package com.thenathe.lightwork.engine.vulkan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StartGuardTest {
    private static final String CARD = "Some card, driver 1";

    @TempDir
    private Path folder;

    private Path file() {
        return folder.resolve("config/start.json");
    }

    private StartGuard start(String device) {
        StartGuard guard = new StartGuard("ray tracing", file());
        guard.mayStart(device);
        return guard;
    }

    private void assertState(StartGuard.State expected, StartGuard guard) {
        assertEquals(expected, guard.state());
        assertEquals(expected == StartGuard.State.TRIED, guard.mayStart(CARD));
    }

    @Test
    @DisplayName("a start that shows its first frames leaves nothing behind")
    void goodStart() {
        StartGuard guard = start(CARD);
        assertTrue(Files.exists(file()), "written before the device is made");
        assertState(StartGuard.State.TRIED, guard);
        guard.started();
        assertFalse(Files.exists(file()));
        assertState(StartGuard.State.TRIED, start(CARD));
    }

    @Test
    @DisplayName("a crash costs one start without the features, and a second one ends the tries")
    void crashes() {
        start(CARD);
        StartGuard second = start(CARD);
        assertState(StartGuard.State.LEFT_OUT_ONCE, second);
        second.started();
        assertState(StartGuard.State.TRIED, start(CARD));
        for (int later = 0; later < 5; later++) {
            StartGuard guard = start(CARD);
            assertState(StartGuard.State.GIVEN_UP, guard);
            guard.started();
        }
    }

    @Test
    @DisplayName("a good start after a crash clears the count")
    void recovers() {
        start(CARD);
        start(CARD).started();
        start(CARD).started();
        assertFalse(Files.exists(file()));
        start(CARD);
        assertState(StartGuard.State.LEFT_OUT_ONCE, start(CARD));
    }

    @Test
    @DisplayName("the player can have the next start try again")
    void asksAgain() {
        start(CARD);
        start(CARD);
        start(CARD);
        StartGuard guard = start(CARD);
        assertState(StartGuard.State.GIVEN_UP, guard);
        guard.tryAgain();
        assertState(StartGuard.State.ASKED_AGAIN, guard);
        guard.started();
        assertState(StartGuard.State.TRIED, start(CARD));
    }

    @Test
    @DisplayName("another card or driver is tried whatever the last one did")
    void newDriver() {
        start(CARD);
        start(CARD);
        start(CARD);
        StartGuard guard = start("Some card, driver 2");
        assertEquals(StartGuard.State.TRIED, guard.state());
    }

    @Test
    @DisplayName("a broken file and a folder that can't be written to don't keep anybody from the features")
    void unreadable() throws IOException {
        Files.createDirectories(file().getParent());
        Files.writeString(file(), "{\"device\":");
        assertState(StartGuard.State.TRIED, start(CARD));

        Path plainFile = Files.writeString(folder.resolve("plain"), "");
        StartGuard guard = new StartGuard("ray tracing", plainFile.resolve("start.json"));
        assertTrue(guard.mayStart(CARD));
        guard.started();
    }

    @Test
    @DisplayName("nothing is written where the device doesn't have the features")
    void neverAsked() {
        StartGuard guard = new StartGuard("ray tracing", file());
        guard.started();
        guard.tryAgain();
        assertNull(guard.state());
        assertFalse(Files.exists(file()));
    }
}
