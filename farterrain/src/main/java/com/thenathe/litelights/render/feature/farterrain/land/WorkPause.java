package com.thenathe.litelights.render.feature.farterrain.land;

import java.util.concurrent.PriorityBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Holds far terrain's background threads while it is switched off and its session is kept in case
 * it comes back on (SessionRule). They stop between two pieces of work and go on where they were.
 */
final class WorkPause {
    private volatile boolean paused;

    boolean paused() {
        return paused;
    }

    void pause() {
        paused = true;
    }

    synchronized void resume() {
        paused = false;
        notifyAll();
    }

    /** Returns at once unless work is paused, and otherwise as it goes on. */
    void await() throws InterruptedException {
        if (!paused) {
            return;
        }
        synchronized (this) {
            while (paused) {
                wait();
            }
        }
    }

    /** A pool for {@link FarTask}s that starts none while paused. */
    ThreadPoolExecutor pool(int threads, ThreadFactory factory) {
        return new ThreadPoolExecutor(threads, threads, 30, TimeUnit.SECONDS, new PriorityBlockingQueue<>(), factory) {
            @Override
            protected void beforeExecute(Thread thread, Runnable task) {
                try {
                    WorkPause.this.await();
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
        };
    }

    /** Lets {@code pool} have so many threads. One too many finishes what it does first, and nothing in the queue is lost. */
    static void resize(ThreadPoolExecutor pool, int threads) {
        int now = pool.getMaximumPoolSize();
        if (threads > now) {
            pool.setMaximumPoolSize(threads);
            pool.setCorePoolSize(threads);
        } else if (threads < now) {
            pool.setCorePoolSize(threads);
            pool.setMaximumPoolSize(threads);
        }
    }
}
