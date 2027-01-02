package com.thenathe.lightwork.engine.vulkan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StartWatchTest {
    private static final String CARD = "Some card (driver 1)";
    private static final String VERSION = "2.2.0";

    @TempDir
    private Path folder;

    private Path file() {
        return folder.resolve("config/lightwork-start.json");
    }

    private StartWatch start() {
        return new StartWatch(file(), VERSION);
    }

    private StartWatch startDevice(boolean withRayTracing) {
        StartWatch watch = start();
        watch.deviceStarting(CARD, withRayTracing ? List.of("ray tracing", "grid rays") : List.of("grid rays"), withRayTracing);
        return watch;
    }

    private void dieWhileLoading() {
        startDevice(true).firstFramesShown();
    }

    private static void finish(StartWatch watch) {
        watch.deviceStarting(CARD, List.of(), false);
        watch.firstFramesShown();
        watch.loaded();
    }

    @Test
    @DisplayName("a start that gets to the title screen leaves nothing behind")
    void goodStart() throws IOException {
        StartWatch watch = startDevice(true);
        assertTrue(Files.readString(file()).contains("ray tracing"), "says what it asks for before the device is made");
        assertTrue(Files.readString(file()).contains(CARD));
        watch.firstFramesShown();
        assertTrue(Files.readString(file()).contains("LOADING"));
        watch.loaded();
        assertFalse(Files.exists(file()));

        StartWatch next = start();
        assertFalse(next.isSafe());
        assertFalse(next.hasJustFailed());
        assertNull(next.failedStage());
    }

    @Test
    @DisplayName("a start that dies while loading is followed by safe ones until the player asks for a normal one")
    void diedWhileLoading() {
        dieWhileLoading();
        StartWatch safe = start();
        assertTrue(safe.isSafe());
        assertTrue(safe.isUndecided());
        assertTrue(safe.hasJustFailed());
        assertEquals(StartWatch.Stage.LOADING, safe.failedStage());
        assertEquals(CARD, safe.failedDevice());
        finish(safe);

        StartWatch askedAgain = start();
        assertTrue(askedAgain.isSafe());
        assertTrue(askedAgain.isUndecided(), "nothing was chosen");
        assertFalse(askedAgain.hasJustFailed());
        assertEquals(StartWatch.Stage.LOADING, askedAgain.failedStage(), "still known for the message");
        finish(askedAgain);
        askedAgain.startNormallyNext();
        assertTrue(askedAgain.isSafe(), "this one is what it is");
        assertTrue(askedAgain.startsNormallyNext());

        StartWatch normal = start();
        assertFalse(normal.isSafe());
        assertEquals(1, normal.failedStarts(), "so that the log can say more this time");
        finish(normal);
        assertFalse(Files.exists(file()));
    }

    @Test
    @DisplayName("a normal start that dies again is followed by a safe one again")
    void diesAgain() {
        dieWhileLoading();
        StartWatch safe = start();
        finish(safe);
        safe.startNormallyNext();
        dieWhileLoading();
        StartWatch again = start();
        assertTrue(again.isSafe());
        assertTrue(again.isUndecided());
        assertEquals(2, again.failedStarts());
    }

    @Test
    @DisplayName("staying safe is not asked about again, and can be ended later")
    void staySafe() {
        dieWhileLoading();
        StartWatch safe = start();
        finish(safe);
        safe.staySafe();
        for (int later = 0; later < 3; later++) {
            StartWatch watch = start();
            assertTrue(watch.isSafe());
            assertFalse(watch.isUndecided());
            finish(watch);
        }
        StartWatch last = start();
        finish(last);
        last.startNormallyNext();
        assertFalse(start().isSafe());
    }

    @Test
    @DisplayName("a safe start that dies too is followed by another one")
    void safeStartDies() {
        dieWhileLoading();
        start().deviceStarting(CARD, List.of(), false);
        StartWatch watch = start();
        assertTrue(watch.isSafe());
        assertTrue(watch.hasJustFailed());
        assertEquals(2, watch.failedStarts());
        assertEquals(StartWatch.Stage.DEVICE, watch.failedStage());
    }

    @Test
    @DisplayName("before the first frames, ray tracing's own guard goes first")
    void leftToTheGuard() {
        startDevice(true);
        StartWatch withoutRayTracing = start();
        assertFalse(withoutRayTracing.isSafe(), "the guard leaves out ray tracing, which may be enough");
        assertTrue(withoutRayTracing.hasJustFailed());
        withoutRayTracing.deviceStarting(CARD, List.of("grid rays"), false);
        assertTrue(start().isSafe(), "it wasn't");
    }

    @Test
    @DisplayName("a device that dies without ray tracing makes the next start a safe one")
    void diedWithoutGuard() {
        startDevice(false);
        StartWatch watch = start();
        assertTrue(watch.isSafe());
        assertEquals(StartWatch.Stage.DEVICE, watch.failedStage());
    }

    @Test
    @DisplayName("closing the game while it loads is no failure")
    void closedWhileLoading() {
        StartWatch watch = startDevice(true);
        watch.firstFramesShown();
        watch.gaveUp();
        assertFalse(Files.exists(file()));
        assertFalse(start().isSafe());

        dieWhileLoading();
        StartWatch safe = startSafely();
        safe.gaveUp();
        StartWatch next = start();
        assertTrue(next.isSafe(), "nothing was chosen yet");
        assertFalse(next.hasJustFailed());
    }

    private StartWatch startSafely() {
        StartWatch watch = start();
        assertTrue(watch.isSafe());
        watch.deviceStarting(CARD, List.of(), false);
        return watch;
    }

    @Test
    @DisplayName("closing the game later changes nothing")
    void closedLater() {
        StartWatch watch = startDevice(true);
        watch.firstFramesShown();
        watch.loaded();
        watch.gaveUp();
        assertFalse(Files.exists(file()));
    }

    @Test
    @DisplayName("an update of Lightwork gets a normal start")
    void updated() {
        dieWhileLoading();
        StartWatch safe = start();
        finish(safe);
        safe.staySafe();
        assertFalse(new StartWatch(file(), "2.2.1").isSafe());
        assertTrue(start().isSafe());
    }

    @Test
    @DisplayName("a file that can't be read or is of another kind is like none")
    void brokenFile() throws IOException {
        Files.createDirectories(file().getParent());
        for (String content : List.of("{", "", "[]", "{}", "{\"version\":\"" + VERSION + "\",\"plan\":\"LATER\",\"isStarting\":true}")) {
            Files.writeString(file(), content);
            assertFalse(start().isSafe(), content);
        }
    }

    @Test
    @DisplayName("without a file nothing is asked of a folder that can't be written to")
    void unwritableFolder() throws IOException {
        Files.writeString(folder.resolve("config"), "a file where the folder should be");
        StartWatch watch = startDevice(true);
        watch.firstFramesShown();
        watch.loaded();
        assertFalse(start().isSafe());
    }
}
