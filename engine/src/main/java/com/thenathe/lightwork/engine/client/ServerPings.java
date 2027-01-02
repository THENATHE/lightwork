package com.thenathe.lightwork.engine.client;

import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.Nullable;

/** How many servers of the list are asked at a time. The game asks a few, so some that don't answer hold up all the others. */
public final class ServerPings {
    private static final int AT_ONCE = 24;
    private static final int IDLE_SECONDS = 30;

    /** The game's own, made when the list is first opened. */
    private static @Nullable ThreadPoolExecutor pool;
    private static int usualThreads;
    private static boolean isOn;

    private ServerPings() {
    }

    public static synchronized void made(ThreadPoolExecutor pinger) {
        pool = pinger;
        usualThreads = pinger.getCorePoolSize();
        resize();
    }

    /** Servers that are being asked right now still get their answer. */
    public static synchronized void setOn(boolean on) {
        isOn = on;
        resize();
    }

    private static void resize() {
        if (pool == null) {
            return;
        }
        if (isOn) {
            pool.setKeepAliveTime(IDLE_SECONDS, TimeUnit.SECONDS);
            pool.allowCoreThreadTimeOut(true);
            pool.setCorePoolSize(Math.max(usualThreads, AT_ONCE));
        } else {
            pool.allowCoreThreadTimeOut(false);
            pool.setCorePoolSize(usualThreads);
        }
    }
}
