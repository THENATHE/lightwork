package com.thenathe.litelights.render.startup;

import com.thenathe.litelights.LiteLightsClient;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.List;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jspecify.annotations.Nullable;

/**
 * What the slow frames on the way into a world spend their time on, step by step, in the log: each time a world or another
 * dimension is entered, for the first {@link #WATCHED_NANOS}. The first of those frames is the one the world arrives in,
 * which the game handles, ticks and draws all in one go.
 *
 * <p>A frame counts from one turn of the game's loop to the next, so with the server's messages and the client's ticks
 * before its picture. {@link StartupTrace} times the first picture alone.
 *
 * <p>Render thread only. Once the time is over a frame costs a few comparisons.
 */
public final class WorldEntryLog {
    private static final long WATCHED_NANOS = TimeUnit.SECONDS.toNanos(30);
    private static final long SLOW_NANOS = TimeUnit.MILLISECONDS.toNanos(100);
    private static final long SHOWN_STEP_NANOS = TimeUnit.MILLISECONDS.toNanos(5);
    private static final int MOST_STEPS = 14;
    private static final int MOST_FRAMES_SHOWN = 8;
    private static final int QUICK_FRAMES = 3;
    /** Collectors that work beside the game count the time of a whole cycle under this name, in which the game goes on. */
    private static final String CYCLES = "Cycles";
    private static final List<GarbageCollectorMXBean> COLLECTORS = ManagementFactory.getGarbageCollectorMXBeans().stream()
        .filter(collector -> !collector.getName().contains(CYCLES)).toList();

    private static final StepTimes STEPS = new StepTimes(System::nanoTime);

    private static @Nullable ClientLevel level;
    private static boolean isRecording;
    private static boolean isWatching;
    private static long enteredNanos;
    private static long screenGoneNanos;
    private static long collectedMillis;
    private static int frame;
    private static int slowFrames;
    private static long slowNanos;
    private static long longestNanos;
    /** The slow ones that no loading screen was in front of. */
    private static int seenSlowFrames;
    private static long seenSlowNanos;
    private static int quickInARow;

    private WorldEntryLog() {
    }

    /** At the start of every turn of the game's loop, with the profiler the game uses for it. */
    public static ProfilerFiller follow(Minecraft minecraft, ProfilerFiller games) {
        if (minecraft.level != level) {
            level = minecraft.level;
            isWatching = level != null;
            enter();
        }
        if (isRecording) {
            frameEnded(minecraft);
        }
        isRecording = isWatching || level == null && isJoining(minecraft.gui.screen());
        if (!isRecording) {
            return games;
        }
        collectedMillis = collectedMillis();
        return ProfilerFiller.combine(games, STEPS);
    }

    /** From here on the next turn can be the one that the world arrives in. */
    private static boolean isJoining(@Nullable Screen screen) {
        return screen instanceof LevelLoadingScreen || screen instanceof ConnectScreen;
    }

    private static void frameEnded(Minecraft minecraft) {
        if (!isWatching) {
            return;
        }
        frame++;
        long now = System.nanoTime();
        long took = STEPS.totalNanos();
        quickInARow = took < SLOW_NANOS ? quickInARow + 1 : 0;
        if (took >= SLOW_NANOS) {
            slowFrames++;
            if (screenGoneNanos != 0) {
                seenSlowFrames++;
                seenSlowNanos += took;
            }
            slowNanos += took;
            longestNanos = Math.max(longestNanos, took);
            if (slowFrames <= MOST_FRAMES_SHOWN) {
                LiteLightsClient.LOG.info("Lightwork: entering the world, frame {} took {} ms ({} ms of garbage collection in it): {}",
                    frame, TimeUnit.NANOSECONDS.toMillis(took), collectedMillis() - collectedMillis, STEPS.longest(MOST_STEPS, SHOWN_STEP_NANOS));
            }
        }
        if (screenGoneNanos == 0 && !(minecraft.gui.screen() instanceof LevelLoadingScreen)) {
            screenGoneNanos = now;
        }
        if (now - enteredNanos >= WATCHED_NANOS) {
            isWatching = false;
            LiteLightsClient.LOG.info("Lightwork: entering the world: the loading screen closed {} after the world arrived; {} of the first {} frames took over 100 ms, {} ms together, the longest {} ms; {} of them after the screen had closed, {} ms together",
                screenGoneNanos == 0 ? "not" : TimeUnit.NANOSECONDS.toMillis(screenGoneNanos - enteredNanos) + " ms", slowFrames, frame,
                TimeUnit.NANOSECONDS.toMillis(slowNanos), TimeUnit.NANOSECONDS.toMillis(longestNanos), seenSlowFrames, TimeUnit.NANOSECONDS.toMillis(seenSlowNanos));
        }
    }

    private static void enter() {
        enteredNanos = System.nanoTime();
        screenGoneNanos = 0;
        frame = 0;
        slowFrames = 0;
        slowNanos = 0;
        longestNanos = 0;
        seenSlowFrames = 0;
        seenSlowNanos = 0;
        quickInARow = 0;
    }

    /** Whether the first long frames of a world are over, as far as anyone can tell. */
    public static boolean isRunningEvenly() {
        // a level that came within this frame has not been drawn yet
        return level == Minecraft.getInstance().level && (!isWatching || quickInARow >= QUICK_FRAMES);
    }

    private static long collectedMillis() {
        return COLLECTORS.stream().mapToLong(GarbageCollectorMXBean::getCollectionTime).sum();
    }
}
