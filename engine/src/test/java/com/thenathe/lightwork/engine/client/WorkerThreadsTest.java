package com.thenathe.lightwork.engine.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.OS;

class WorkerThreadsTest {
    private final CountDownLatch end = new CountDownLatch(1);
    private final List<Worker> workers = new ArrayList<>();

    /** A thread that notes itself as the game's workers do, and stays. */
    private record Worker(Thread thread, Path stat) {
        int nice() {
            try {
                String line = Files.readString(stat);
                return Integer.parseInt(line.substring(line.lastIndexOf(')') + 2).split(" ")[16]);
            } catch (IOException problem) {
                throw new UncheckedIOException(problem);
            }
        }
    }

    private Worker worker() throws Exception {
        CompletableFuture<Path> stat = new CompletableFuture<>();
        Thread thread = new Thread(() -> {
            try {
                WorkerThreads.begins();
                stat.complete(OS.LINUX.isCurrentOs() ? Path.of("/proc").resolve(Files.readSymbolicLink(Path.of("/proc/thread-self"))).resolve("stat") : Path.of(""));
                end.await(30, TimeUnit.SECONDS);
            } catch (IOException | InterruptedException problem) {
                stat.completeExceptionally(problem);
            }
        });
        thread.start();
        Worker worker = new Worker(thread, stat.get(10, TimeUnit.SECONDS));
        workers.add(worker);
        return worker;
    }

    @AfterEach
    void endWorkers() throws InterruptedException {
        end.countDown();
        for (Worker worker : workers) {
            worker.thread().join();
        }
    }

    @Test
    void workersOnlyStepBackWhenNothingIsLoading() throws Exception {
        WorkerThreads.setOn(true);
        Worker early = worker();
        int nice = OS.LINUX.isCurrentOs() ? early.nice() : 0;
        assertEquals(Thread.NORM_PRIORITY, early.thread().getPriority(), "the game is starting");
        CompletableFuture<Void> start = new CompletableFuture<>();
        WorkerThreads.loading(start);
        assertEquals(Thread.NORM_PRIORITY, early.thread().getPriority());
        if (OS.LINUX.isCurrentOs()) {
            assertEquals(nice, early.nice());
        }
        start.complete(null);
        assertEquals(Thread.NORM_PRIORITY - 2, early.thread().getPriority());
        Worker late = worker();
        assertEquals(Thread.NORM_PRIORITY - 2, late.thread().getPriority());
        if (OS.LINUX.isCurrentOs()) {
            assertEquals(Math.min(19, nice + 5), early.nice(), "one that was there already");
            assertEquals(Math.min(19, nice + 5), late.nice(), "one that came later");
        }

        CompletableFuture<Void> first = new CompletableFuture<>();
        CompletableFuture<Void> second = new CompletableFuture<>();
        WorkerThreads.loading(first);
        WorkerThreads.loading(second);
        first.completeExceptionally(new IllegalStateException("a broken pack"));
        assertEquals(Thread.NORM_PRIORITY, late.thread().getPriority(), "the second is still loading");
        second.complete(null);
        assertEquals(Thread.NORM_PRIORITY - 2, early.thread().getPriority());
        assertEquals(Thread.NORM_PRIORITY - 2, late.thread().getPriority());
        if (OS.LINUX.isCurrentOs()) {
            assertEquals(Math.min(19, nice + 5), late.nice(), "no further back after loading again");
        }

        WorkerThreads.setOn(false);
        assertEquals(Thread.NORM_PRIORITY, early.thread().getPriority(), "turned off while the game runs");
        WorkerThreads.loading(CompletableFuture.completedFuture(null));
        assertEquals(Thread.NORM_PRIORITY, late.thread().getPriority());
        WorkerThreads.setOn(true);
        assertEquals(Thread.NORM_PRIORITY - 2, early.thread().getPriority(), "turned on again");
        assertEquals(Thread.NORM_PRIORITY - 2, late.thread().getPriority());
    }
}
