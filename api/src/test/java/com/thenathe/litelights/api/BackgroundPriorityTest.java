package com.thenathe.litelights.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

class BackgroundPriorityTest {
    @Test
    @EnabledOnOs(OS.LINUX)
    void onlyTheThreadThatAsksStepsBack() throws Exception {
        int here = niceness("thread-self");
        CompletableFuture<Integer> there = new CompletableFuture<>();
        new Thread(BackgroundPriority.behindTheGame(() -> there.complete(niceness("thread-self")))).start();
        assertEquals(Math.min(19, here + 10), there.get(10, TimeUnit.SECONDS));
        assertEquals(here, niceness("thread-self"));
    }

    @Test
    @EnabledOnOs(OS.LINUX)
    @DisplayName("another thread can be put back while it runs, and not further the second time")
    void anotherThreadStepsBack() throws Exception {
        int here = niceness("thread-self");
        CompletableFuture<Integer> id = new CompletableFuture<>();
        CountDownLatch done = new CountDownLatch(1);
        Thread worker = new Thread(() -> {
            id.complete(BackgroundPriority.ownThread());
            try {
                done.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException ended) {
                Thread.currentThread().interrupt();
            }
        });
        worker.start();
        int thread = id.get(10, TimeUnit.SECONDS);
        assertNotEquals(0, thread);
        for (int time = 0; time < 2; time++) {
            assertTrue(BackgroundPriority.set(thread, BackgroundPriority.BEHIND_THE_FRAME));
            assertEquals(Math.min(19, here + 5), niceness("self/task/" + thread));
        }
        done.countDown();
        worker.join();
    }

    @Test
    @EnabledOnOs(OS.LINUX)
    @DisplayName("a thread made by one that stepped back is counted from the game, not from its maker")
    void threadsOfThreadsDontAddUp() throws Exception {
        int here = niceness("thread-self");
        CompletableFuture<Integer> there = new CompletableFuture<>();
        Runnable inner = BackgroundPriority.behindTheGame(() -> there.complete(niceness("thread-self")));
        new Thread(BackgroundPriority.behindTheGame(() -> new Thread(inner).start())).start();
        assertEquals(Math.min(19, here + 10), there.get(10, TimeUnit.SECONDS));
    }

    @Test
    void nothingHappensWithoutAThread() {
        assertFalse(BackgroundPriority.set(0, BackgroundPriority.LAST));
    }

    /** A thread's nice value, the 19th field of its stat line, counted after its name, which may hold spaces. */
    private static int niceness(String thread) {
        try {
            String stat = Files.readString(Path.of("/proc", thread, "stat"));
            return Integer.parseInt(stat.substring(stat.lastIndexOf(')') + 2).split(" ")[16]);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}
