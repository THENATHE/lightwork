package com.thenathe.litelights.api;

import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.util.Util;
import org.lwjgl.system.APIUtil;
import org.lwjgl.system.JNI;
import org.lwjgl.system.SharedLibrary;

/**
 * Puts threads that work in the background behind the game's own on Linux. Java's thread priorities do nothing there: the JVM
 * takes them and leaves every thread at the same one, so with all processors busy a background thread holds up the frame and the
 * game's server as much as they hold up it. Linux keeps a nice value for each thread, which the game may raise for any thread of
 * its own but mostly not lower again. On other systems Java's priority counts, which the thread has to be given as well, and
 * this does nothing.
 */
public final class BackgroundPriority {
    /** As the game's own threads. */
    public static final int NONE = 0;
    /** For what the player waits for. With both wanting the same processor the game's thread gets about three quarters of it. */
    public static final int BEHIND_THE_FRAME = 5;
    /** For what nobody waits for. The game's thread gets about nine tenths, and threads {@link #BEHIND_THE_FRAME} three quarters. */
    public static final int LAST = 10;

    private static final int NICEST = 19;
    private static final int PRIO_PROCESS = 0;

    private static final AtomicBoolean SAID = new AtomicBoolean();

    private BackgroundPriority() {
    }

    /** The same work, on a thread that steps behind the game's before it begins. */
    public static Runnable behindTheGame(Runnable work) {
        return () -> {
            set(ownThread(), LAST);
            work.run();
        };
    }

    /** What Linux calls the calling thread, for {@link #set}, or 0 where there is nothing to set. */
    public static int ownThread() {
        if (Util.getPlatform() != Util.OS.LINUX) {
            return 0;
        }
        try {
            return Calls.ownThread();
        } catch (LinkageError | RuntimeException missing) {
            sayOnce(missing.toString());
            return 0;
        }
    }

    /**
     * Puts a thread that still runs this far behind the game's, counted from where the game itself was started, as a thread begins
     * at the nice value of the one that made it. Returns whether it is there now: most systems refuse to bring a thread closer.
     */
    public static boolean set(int thread, int behind) {
        if (thread == 0) {
            return false;
        }
        try {
            int wanted = Math.min(NICEST, Calls.niceOfGame() + behind);
            int now = Calls.nice(thread);
            if (now == wanted || Calls.setNice(thread, wanted)) {
                return true;
            }
            if (now < wanted) {
                sayOnce("the system refused");
            }
            return false;
        } catch (LinkageError | RuntimeException missing) {
            sayOnce(missing.toString());
            return false;
        }
    }

    private static void sayOnce(String why) {
        if (SAID.compareAndSet(false, true)) {
            LiteLightsMod.LOG.info("Lightwork: background threads stay at the game's own priority: {}", why);
        }
    }

    /** Loaded on Linux only. */
    private static final class Calls {
        private static final SharedLibrary LIBC = APIUtil.apiCreateLibrary("libc.so.6");
        private static final long GET = address("getpriority");
        private static final long SET = address("setpriority");
        private static final long OWN_THREAD = address("gettid");
        /** The first thread goes by the process's number. It only waits for the game to end, and nobody moves it. */
        private static final int GAME = (int) ProcessHandle.current().pid();

        private static long address(String function) {
            long address = LIBC.getFunctionAddress(function);
            if (address == 0L) {
                throw new UnsatisfiedLinkError("no " + function);
            }
            return address;
        }

        static int ownThread() {
            return JNI.invokeI(OWN_THREAD);
        }

        static int niceOfGame() {
            return nice(GAME);
        }

        static int nice(int thread) {
            return JNI.invokeI(PRIO_PROCESS, thread, GET);
        }

        static boolean setNice(int thread, int nice) {
            return JNI.invokeI(PRIO_PROCESS, thread, nice, SET) == 0;
        }
    }
}
