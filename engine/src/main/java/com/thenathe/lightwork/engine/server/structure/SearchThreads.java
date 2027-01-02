package com.thenathe.lightwork.engine.server.structure;

import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Threads for the searches alone. On the game's own ones, a chunk that the server is waiting for would have to wait for
 * everything a search has asked for before it. These also let all others go first, and end when there is nothing to do.
 */
public final class SearchThreads {
    private static final int MOST = 4;

    public static final Executor POOL = createPool();

    private SearchThreads() {
    }

    private static Executor createPool() {
        int threads = Math.clamp(Runtime.getRuntime().availableProcessors() / 2, 1, MOST);
        ThreadPoolExecutor pool = new ThreadPoolExecutor(threads, threads, 10, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), work -> {
            Thread thread = new Thread(work, "Structure search");
            thread.setDaemon(true);
            thread.setPriority(Thread.MIN_PRIORITY);
            return thread;
        });
        pool.allowCoreThreadTimeOut(true);
        return pool;
    }
}
