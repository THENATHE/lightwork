package com.thenathe.lightwork.engine.profiler;

import com.thenathe.lightwork.api.DataFolder;
import com.thenathe.lightwork.engine.core.Counter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Adds up every {@link Stage} and {@link Counter} and writes them to {@code lightwork/profile-<time>.csv} in the game folder,
 * once a second, with what is on the graphics card. Time on the graphics card is not part of it, the mod has timers of its own
 * for that.
 */
public final class Profiler {
    static final String HEADER = "seconds,kind,name,count,total_ms,longest_ms,reserved_mb,used_mb";
    private static final Logger LOGGER = LoggerFactory.getLogger("Lightwork engine");
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final long INTERVAL_NANOS = 1_000_000_000L;

    private static boolean isAwake;
    /** After it couldn't write its file. Read by whoever notes things for it, on any thread. */
    private static volatile boolean hasStopped;
    private static @Nullable Path file;
    private static long startNanos;
    private static long lastWriteNanos;
    private static Map<String, Long> lastCounts = Map.of();
    private static List<String> latest = List.of();
    /** Read by the client's render thread, so there are none on a dedicated server. */
    private static volatile List<MemoryLine> memory = List.of();

    private Profiler() {
    }

    public static boolean isAwake() {
        return isAwake;
    }

    /** Whether it gave up for the rest of this game, so that nothing is worth noting for it any more. */
    public static boolean hasStopped() {
        return hasStopped;
    }

    /** From an entrypoint, and only if the profiler was on when the game started. */
    public static synchronized void wake(Path gameFolder) {
        file = DataFolder.in(gameFolder).resolve("profile-" + LocalDateTime.now().format(STAMP) + ".csv");
        startNanos = System.nanoTime();
        lastWriteNanos = startNanos;
        Counter.count(true);
        isAwake = true;
        LOGGER.info("Profiling to {}", file);
    }

    /** Called about once a frame or tick. */
    public static void tick() {
        if (isAwake) {
            tick(System.nanoTime());
        }
    }

    private static synchronized void tick(long now) {
        if (now - lastWriteNanos < INTERVAL_NANOS || file == null) {
            return;
        }
        lastWriteNanos = now;
        Map<String, Long> counts = Counter.all();
        latest = rows((now - startNanos) / 1e9, Stage.takeAll(), counts, lastCounts, memory);
        lastCounts = counts;
        try {
            if (!Files.exists(file)) {
                Files.createDirectories(file.getParent());
                Files.writeString(file, HEADER + "\n");
            }
            Files.write(file, latest, StandardOpenOption.APPEND);
        } catch (IOException problem) {
            LOGGER.error("Couldn't write {}, profiling stops", file, problem);
            isAwake = false;
            hasStopped = true;
        }
    }

    /** Counters only ever go up, so what is written is the difference to the time before. */
    static List<String> rows(double seconds, Map<String, Stage.Times> stages, Map<String, Long> counts, Map<String, Long> before,
            List<MemoryLine> memory) {
        List<String> rows = new ArrayList<>();
        stages.forEach((name, times) -> rows.add(String.format(Locale.ROOT, "%.1f,stage,%s,%d,%.3f,%.3f,,",
                seconds, name, times.count(), times.totalNanos() / 1e6, times.longestNanos() / 1e6)));
        new TreeMap<>(counts).forEach((name, count) -> rows.add(String.format(Locale.ROOT, "%.1f,counter,%s,%d,,,,",
                seconds, name, Math.max(count - before.getOrDefault(name, 0L), 0))));
        memory.forEach(line -> rows.add(line.row(seconds)));
        return rows;
    }

    public static void setMemory(List<MemoryLine> lines) {
        memory = lines;
    }

    /** What was written last, for an overlay. */
    public static synchronized List<String> latest() {
        return latest;
    }
}
