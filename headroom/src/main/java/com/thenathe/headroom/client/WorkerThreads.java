package com.thenathe.headroom.client;

import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The priority of the threads that load things and build land. They come after the frame you see, but not while the game loads its
 * resources: there is only the loading screen to see then, and everybody waits for them.
 */
public final class WorkerThreads {
    private static final int BEHIND_THE_FRAME = Thread.NORM_PRIORITY - 2;

    private static final Set<Thread> THREADS = ConcurrentHashMap.newKeySet();
    /** The first is the start of the game, which is over once the first loading screen's resources are there. */
    private static int loads = 1;
    private static boolean hasStarted;

    private WorkerThreads() {
    }

    public static synchronized void add(Thread worker) {
        THREADS.removeIf(thread -> thread.getState() == Thread.State.TERMINATED);
        THREADS.add(worker);
        worker.setPriority(priority());
    }

    public static synchronized void loading(CompletableFuture<?> untilDone) {
        if (hasStarted) {
            loads++;
        }
        hasStarted = true;
        setPriorities();
        untilDone.whenComplete((done, problem) -> loaded());
    }

    private static synchronized void loaded() {
        loads--;
        setPriorities();
    }

    private static void setPriorities() {
        THREADS.forEach(thread -> thread.setPriority(priority()));
    }

    private static int priority() {
        return loads > 0 ? Thread.NORM_PRIORITY : BEHIND_THE_FRAME;
    }
}
