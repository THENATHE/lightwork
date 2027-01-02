package com.thenathe.lightwork.engine.client;

import com.thenathe.lightwork.api.BackgroundPriority;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The priority of the threads that load things and build land. They come after the frame you see, but not while the game loads its
 * resources: there is only the loading screen to see then, and everybody waits for them.
 *
 * <p>Linux keeps a thread that stepped back where it is, unless the player has the right to raise priorities. So resources that are
 * loaded again later, as with F3 + T, are loaded at the lower one there. That only takes longer while something else wants all processors.
 */
public final class WorkerThreads {
    private static final int BEHIND_THE_FRAME = Thread.NORM_PRIORITY - 2;

    /** Every worker with what {@link BackgroundPriority} knows it by. */
    private static final Map<Thread, Integer> THREADS = new ConcurrentHashMap<>();
    /** The first is the start of the game, which is over once the first loading screen's resources are there. */
    private static int loads = 1;
    private static boolean hasStarted;
    private static boolean isOn;

    private WorkerThreads() {
    }

    /** Counts for the threads there are as well. */
    public static synchronized void setOn(boolean on) {
        isOn = on;
        setPriorities();
    }

    /** Each worker calls this as it begins. */
    public static synchronized void begins() {
        THREADS.keySet().removeIf(thread -> !thread.isAlive());
        Thread worker = Thread.currentThread();
        THREADS.put(worker, BackgroundPriority.ownThread());
        setPriority(worker);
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
        // Linux may give the number of a thread that ended to another one
        THREADS.keySet().stream().filter(Thread::isAlive).forEach(WorkerThreads::setPriority);
    }

    private static void setPriority(Thread worker) {
        boolean stepsBack = isOn && loads == 0;
        worker.setPriority(stepsBack ? BEHIND_THE_FRAME : Thread.NORM_PRIORITY);
        BackgroundPriority.set(THREADS.get(worker), stepsBack ? BackgroundPriority.BEHIND_THE_FRAME : BackgroundPriority.NONE);
    }
}
