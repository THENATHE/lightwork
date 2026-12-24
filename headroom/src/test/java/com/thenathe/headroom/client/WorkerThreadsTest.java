package com.thenathe.headroom.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;

class WorkerThreadsTest {
    @Test
    void workersOnlyStepBackWhenNothingIsLoading() {
        Thread early = new Thread(() -> { });
        WorkerThreads.add(early);
        assertEquals(Thread.NORM_PRIORITY, early.getPriority(), "the game is starting");
        CompletableFuture<Void> start = new CompletableFuture<>();
        WorkerThreads.loading(start);
        assertEquals(Thread.NORM_PRIORITY, early.getPriority());
        start.complete(null);
        assertEquals(Thread.NORM_PRIORITY - 2, early.getPriority());
        Thread late = new Thread(() -> { });
        WorkerThreads.add(late);
        assertEquals(Thread.NORM_PRIORITY - 2, late.getPriority());

        CompletableFuture<Void> first = new CompletableFuture<>();
        CompletableFuture<Void> second = new CompletableFuture<>();
        WorkerThreads.loading(first);
        WorkerThreads.loading(second);
        first.completeExceptionally(new IllegalStateException("a broken pack"));
        assertEquals(Thread.NORM_PRIORITY, late.getPriority(), "the second is still loading");
        second.complete(null);
        assertEquals(Thread.NORM_PRIORITY - 2, early.getPriority());
        assertEquals(Thread.NORM_PRIORITY - 2, late.getPriority());
    }
}
