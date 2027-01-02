package com.thenathe.litelights.render.feature.farterrain.land;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** Far terrain's threads while it is switched off (WorkPause). */
class WorkPauseTest {
    private final WorkPause pause = new WorkPause();
    private final ThreadPoolExecutor pool = pause.pool(2, Thread::new);

    private FarTask task(Runnable work) {
        return new FarTask(0.0) {
            @Override
            public void run() {
                work.run();
            }
        };
    }

    @Test
    void nothingStartsWhilePausedAndNothingIsLost() throws InterruptedException {
        AtomicInteger ran = new AtomicInteger();
        CountDownLatch done = new CountDownLatch(10);
        pause.pause();
        for (int i = 0; i < 10; i++) {
            pool.execute(task(() -> {
                ran.incrementAndGet();
                done.countDown();
            }));
        }
        Thread.sleep(100L);
        assertEquals(0, ran.get());
        pause.resume();
        assertTrue(done.await(10, TimeUnit.SECONDS));
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
    }

    /** As a session closes that was paused: what waits in the queue is dropped, and the threads end. */
    @Test
    void aPausedPoolCanBeClosed() throws InterruptedException {
        AtomicInteger ran = new AtomicInteger();
        pause.pause();
        for (int i = 0; i < 10; i++) {
            pool.execute(task(ran::incrementAndGet));
        }
        pool.getQueue().clear();
        pause.resume();
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        assertTrue(ran.get() <= 2, "at most one for each thread");
    }

    @Test
    void aSmallerPoolStillDoesAllOfTheWorkAndGrowsAgain() throws InterruptedException {
        AtomicInteger running = new AtomicInteger();
        AtomicInteger mostAtOnce = new AtomicInteger();
        CountDownLatch done = new CountDownLatch(20);
        WorkPause.resize(pool, 1);
        for (int i = 0; i < 20; i++) {
            pool.execute(task(() -> {
                mostAtOnce.accumulateAndGet(running.incrementAndGet(), Math::max);
                Thread.yield();
                running.decrementAndGet();
                done.countDown();
            }));
        }
        assertTrue(done.await(10, TimeUnit.SECONDS));
        assertEquals(1, mostAtOnce.get());
        CountDownLatch together = new CountDownLatch(2);
        WorkPause.resize(pool, 2);
        for (int i = 0; i < 2; i++) {
            pool.execute(task(() -> {
                together.countDown();
                try {
                    together.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }));
        }
        assertTrue(together.await(10, TimeUnit.SECONDS));
        pool.shutdown();
    }
}
