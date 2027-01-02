package com.thenathe.lightwork.engine.client;

import com.thenathe.lightwork.engine.core.Counter;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

/**
 * Lets go of the shader compilers when none has been needed for a while. The game keeps one for each thread that ever built a
 * shader, with all the memory it used, and makes new ones as they are needed.
 */
public final class IdleCompilers {
    /** The game's pool of them. */
    public interface Pool {
        /** Frees those nobody has at the moment, if the last one was taken before {@code time}. Returns how many. */
        int lightwork$freeIdleSince(long time);
    }

    private static final Counter FREED = Counter.of("client.idle_shader_compiler.freed");
    private static final long IDLE_NANOS = TimeUnit.SECONDS.toNanos(30);
    private static final List<Pool> POOLS = new CopyOnWriteArrayList<>();

    private IdleCompilers() {
    }

    public static void opened(Pool pool) {
        POOLS.add(pool);
    }

    public static void closed(Pool pool) {
        POOLS.remove(pool);
    }

    /** Called now and then. */
    public static void freeIdle(long now) {
        if (StartupRows.IDLE_SHADER_COMPILER.isActive()) {
            POOLS.forEach(pool -> FREED.add(pool.lightwork$freeIdleSince(now - IDLE_NANOS)));
        }
    }
}
