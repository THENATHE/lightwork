package com.thenathe.lightwork.engine.vulkan;

import com.thenathe.lightwork.api.LightworkMod;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;

/**
 * Names a shader or pipeline in the log that takes the graphics driver seconds to build, already while it is at it: a game that
 * is stuck in one never gets to say so afterwards.
 */
public final class SlowBuilds {
    private static final Logger LOG = LightworkMod.LOG;
    private static final long SLOW_SECONDS = 3;
    private static final ScheduledThreadPoolExecutor CLOCK = new ScheduledThreadPoolExecutor(1, task -> {
        Thread thread = new Thread(task, "Lightwork slow builds");
        thread.setDaemon(true);
        return thread;
    });

    private static volatile boolean namesEach;

    static {
        // no thread is left once nothing was built for a while
        CLOCK.setKeepAliveTime(10, TimeUnit.SECONDS);
        CLOCK.allowCoreThreadTimeOut(true);
        CLOCK.setRemoveOnCancelPolicy(true);
    }

    private SlowBuilds() {
    }

    /** One build, until {@link #close}. */
    public static final class Build implements AutoCloseable {
        private final String name;
        private final long started = System.nanoTime();
        private final Future<?> warning;

        private Build(String name) {
            this.name = name;
            this.warning = CLOCK.schedule(() -> LOG.warn("Lightwork: still building {} after {} s", name, SLOW_SECONDS), SLOW_SECONDS, TimeUnit.SECONDS);
        }

        @Override
        public void close() {
            warning.cancel(false);
            long millis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
            if (millis >= TimeUnit.SECONDS.toMillis(SLOW_SECONDS)) {
                LOG.warn("Lightwork: building {} took {} ms", name, millis);
            }
        }
    }

    /** Writes the name of each one before it is built. For a start after one that died, whose last line then names the one it died in. */
    static void nameEach(boolean isOn) {
        namesEach = isOn;
    }

    public static Build start(String name) {
        if (namesEach) {
            LOG.info("Lightwork: building {}", name);
        }
        return new Build(name);
    }
}
