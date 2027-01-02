package com.thenathe.litelights.api;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.io.UncheckedIOException;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What the render thread did in every single frame, a developer tool: {@code -Dlitelights.debug.frameLog=<file>} writes one
 * line a frame when the game closes. Each has how long the frame took, how much of that the thread ran, waited for a
 * processor or waited for something else, and the milliseconds of every piece of work that {@link WorkNames} names, without
 * the pieces inside it. {@link #add} puts counts beside them. Averages hide what a slow frame has that others lack.
 *
 * <p>Render thread only. Without the property nothing is kept and every call returns at once.
 */
public final class FrameLog {
    private static final String FILE = System.getProperty("litelights.debug.frameLog");
    private static final boolean IS_ON = FILE != null;
    private static final int MOST_COLUMNS = 256;
    private static final int DEEPEST = 32;

    private static final Map<String, Integer> COLUMNS = new HashMap<>();
    private static final List<Row> ROWS = new ArrayList<>();
    private static final int[] OPEN = new int[DEEPEST];
    private static final long[] OPENED = new long[DEEPEST];
    private static int depth;
    private static long frames;
    private static Row current;
    private static Thread renderThread;
    private static Machine machine;

    private FrameLog() {
    }

    private static final class Row {
        long frame;
        long started;
        long wall;
        long ran;
        long queued;
        long collected;
        long allocated;
        float[] values = new float[MOST_COLUMNS];
    }

    public static boolean isOn() {
        return IS_ON;
    }

    /** First thing in every frame. */
    public static void frameStarting() {
        if (!IS_ON) {
            return;
        }
        long now = System.nanoTime();
        if (renderThread == null) {
            renderThread = Thread.currentThread();
            machine = new Machine();
            Runtime.getRuntime().addShutdownHook(new Thread(FrameLog::write, "Lightwork frame log"));
        }
        machine.read();
        if (current != null) {
            current.wall = now - current.started;
            current.ran = machine.ran - current.ran;
            current.queued = machine.queued - current.queued;
            current.collected = machine.collected - current.collected;
            current.allocated = machine.allocated - current.allocated;
            synchronized (ROWS) {
                ROWS.add(current);
            }
        }
        current = new Row();
        current.frame = ++frames;
        current.started = now;
        current.ran = machine.ran;
        current.queued = machine.queued;
        current.collected = machine.collected;
        current.allocated = machine.allocated;
    }

    /** The number of the frame that comes next, for what is only known later ({@link #addLater}). */
    public static long nextFrame() {
        return frames + 1;
    }

    public static void begin(String name) {
        if (!IS_ON || Thread.currentThread() != renderThread) {
            return;
        }
        long now = System.nanoTime();
        if (depth > 0) {
            addNanos(OPEN[depth - 1], now - OPENED[depth - 1]);
        }
        OPEN[depth] = column(name);
        OPENED[depth] = now;
        depth++;
    }

    public static void end() {
        if (!IS_ON || Thread.currentThread() != renderThread) {
            return;
        }
        long now = System.nanoTime();
        depth--;
        addNanos(OPEN[depth], now - OPENED[depth]);
        if (depth > 0) {
            OPENED[depth - 1] = now;
        }
    }

    /** Adds to a count of this frame: sections, bytes, whatever the name says. */
    public static void add(String name, double amount) {
        if (IS_ON && Thread.currentThread() == renderThread && current != null) {
            current.values[column(name)] += (float) amount;
        }
    }

    /** What the graphics card took for something, which is known some frames later. */
    public static void addLater(String name, double amount, long frame) {
        if (!IS_ON) {
            return;
        }
        synchronized (ROWS) {
            for (int i = ROWS.size() - 1; i >= 0 && i > ROWS.size() - 32; i--) {
                if (ROWS.get(i).frame == frame) {
                    ROWS.get(i).values[column(name)] += (float) amount;
                    return;
                }
            }
        }
    }

    private static void addNanos(int column, long nanos) {
        if (current != null) {
            current.values[column] += nanos / 1.0e6f;
        }
    }

    private static int column(String name) {
        Integer known = COLUMNS.get(name);
        if (known == null) {
            known = Math.min(COLUMNS.size(), MOST_COLUMNS - 1);
            COLUMNS.put(name, known);
        }
        return known;
    }

    private static void write() {
        String[] names = new String[MOST_COLUMNS];
        COLUMNS.forEach((name, column) -> names[column] = name.replace('\t', ' '));
        int columns = Math.min(COLUMNS.size(), MOST_COLUMNS);
        synchronized (ROWS) {
            try (BufferedWriter out = Files.newBufferedWriter(Path.of(FILE))) {
                out.write("# wall clock " + System.currentTimeMillis() + " ms is " + System.nanoTime() + " ns\n");
                out.write("frame\tstarted ns\twall ms\tran ms\tqueued ms\tgc ms\tallocated bytes\t"
                    + String.join("\t", Arrays.copyOf(names, columns)) + "\n");
                for (Row row : ROWS) {
                    StringBuilder line = new StringBuilder();
                    line.append(row.frame).append('\t').append(row.started).append('\t').append(row.wall / 1.0e6f).append('\t')
                        .append(row.ran / 1.0e6f).append('\t').append(row.queued / 1.0e6f).append('\t').append(row.collected)
                        .append('\t').append(row.allocated);
                    for (int column = 0; column < columns; column++) {
                        line.append('\t').append(row.values[column]);
                    }
                    out.write(line.append('\n').toString());
                }
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            }
        }
    }

    /** The thread's own clocks. Linux says how long a thread that could have run waited for a processor. */
    private static final class Machine {
        private final List<GarbageCollectorMXBean> collectors = ManagementFactory.getGarbageCollectorMXBeans();
        private final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        private final long thread = Thread.currentThread().threadId();
        private final byte[] text = new byte[128];
        private final RandomAccessFile schedule;
        long ran;
        long queued;
        long collected;
        long allocated;

        Machine() {
            RandomAccessFile file = null;
            try {
                file = new RandomAccessFile("/proc/thread-self/schedstat", "r");
            } catch (IOException notLinux) {
                // Then the two stay 0.
            }
            schedule = file;
        }

        void read() {
            collected = 0;
            for (GarbageCollectorMXBean collector : collectors) {
                collected += collector.getCollectionTime();
            }
            allocated = threads.getThreadAllocatedBytes(thread);
            if (schedule == null) {
                return;
            }
            try {
                schedule.seek(0);
                int length = schedule.read(text);
                String[] parts = new String(text, 0, Math.max(0, length), StandardCharsets.US_ASCII).trim().split(" ");
                ran = Long.parseLong(parts[0]);
                queued = Long.parseLong(parts[1]);
            } catch (IOException | RuntimeException unreadable) {
                // The last reading stands.
            }
        }
    }
}
