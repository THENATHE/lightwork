package com.thenathe.headroom.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;

class WorkerThreadsTest {
    @Test
    void workersOnlyStepBackWhenNothingIsLoading() {
        WorkerThreads.setOn(true);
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

        WorkerThreads.setOn(false);
        assertEquals(Thread.NORM_PRIORITY, early.getPriority(), "turned off while the game runs");
        WorkerThreads.loading(CompletableFuture.completedFuture(null));
        assertEquals(Thread.NORM_PRIORITY, late.getPriority());
        WorkerThreads.setOn(true);
        assertEquals(Thread.NORM_PRIORITY - 2, early.getPriority(), "turned on again");
        assertEquals(Thread.NORM_PRIORITY - 2, late.getPriority());
    }
}
