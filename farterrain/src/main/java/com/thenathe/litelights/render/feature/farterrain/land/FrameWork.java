package com.thenathe.litelights.render.feature.farterrain.land;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * How long each part of far terrain's work on the render thread takes: in all, and at most in one
 * go, since the last {@link #reset}. For QA; a hitch is one long go, which a mean hides.
 *
 * <p>With {@link #readProcessorForQa} on, the thread's processor time is read as well, and goes in which Java collected
 * garbage are kept out of the longest: on a busy machine that is mostly one that waited for a processor or a collection.
 */
final class FrameWork {
    enum Part {
        CHANGES, CHUNK_COPIES, UPLOADS, ONE_UPLOAD, PAGE_OPENED, SEAM, CHOICE_START, CHOICE_TAKEN, DRAW_LISTS, MEMORY, PLAN, DRAWING, WHOLE_FRAME
    }

    /** A go over this long is counted: a noticeable part of a frame at 120 a second. */
    static final long LONG_NANOS = 2_000_000L;

    static boolean readProcessorForQa;
    /** More than are ever begun within one another. */
    private static final int MARKS = 1024;

    /** Loaded only for QA: Java's management classes take a while to start. */
    private static final class JavaReadings {
        private static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();
        private static final List<GarbageCollectorMXBean> COLLECTORS = ManagementFactory.getGarbageCollectorMXBeans();

        static long processorNanos() {
            return THREADS.getCurrentThreadCpuTime();
        }

        static long collections() {
            long count = 0;
            for (GarbageCollectorMXBean collector : COLLECTORS) {
                count += collector.getCollectionCount();
            }
            return count;
        }
    }

    private static final class Reading {
        long total;
        long worst;
        long times;
        long longOnes;
        long processorTotal;
        long processorWorst;
        long longOnProcessor;
        long worstUncollected;
    }

    private final Reading[] readings = new Reading[Part.values().length];
    /** The last goes begun, with the processor time and the collections until then. */
    private final long[] markedAt = new long[MARKS];
    private final long[] markedProcessor = new long[MARKS];
    private final long[] markedCollections = new long[MARKS];
    private int nextMark;

    FrameWork() {
        reset();
    }

    /** When a part begins, to give to {@link #note} at its end. */
    long begin() {
        long now = System.nanoTime();
        mark(now);
        return now;
    }

    /** Notes a part that began at {@code started}, and returns when it ended, for the part after it. */
    long note(Part part, long started) {
        long now = System.nanoTime();
        long took = now - started;
        Reading reading = readings[part.ordinal()];
        reading.total += took;
        reading.worst = Math.max(reading.worst, took);
        reading.times++;
        if (took > LONG_NANOS) {
            reading.longOnes++;
        }
        if (readProcessorForQa) {
            noteProcessor(reading, started, took);
            mark(now);
        }
        return now;
    }

    private void noteProcessor(Reading reading, long started, long took) {
        for (int i = 0; i < MARKS; i++) {
            if (markedAt[i] != started) {
                continue;
            }
            long processor = JavaReadings.processorNanos() - markedProcessor[i];
            reading.processorTotal += processor;
            reading.processorWorst = Math.max(reading.processorWorst, processor);
            if (processor > LONG_NANOS) {
                reading.longOnProcessor++;
            }
            if (JavaReadings.collections() == markedCollections[i]) {
                reading.worstUncollected = Math.max(reading.worstUncollected, took);
            }
            return;
        }
    }

    private void mark(long now) {
        if (readProcessorForQa) {
            markedAt[nextMark] = now;
            markedProcessor[nextMark] = JavaReadings.processorNanos();
            markedCollections[nextMark] = JavaReadings.collections();
            nextMark = (nextMark + 1) % MARKS;
        }
    }

    void reset() {
        for (int i = 0; i < readings.length; i++) {
            readings[i] = new Reading();
        }
    }

    Map<String, Object> describe() {
        Map<String, Object> parts = new LinkedHashMap<>();
        for (Part part : Part.values()) {
            Reading read = readings[part.ordinal()];
            if (read.times == 0) {
                continue;
            }
            Map<String, Object> reading = new LinkedHashMap<>();
            reading.put("totalMillis", read.total / 1.0e6);
            reading.put("worstMillis", read.worst / 1.0e6);
            reading.put("over2Millis", read.longOnes);
            reading.put("times", read.times);
            if (readProcessorForQa) {
                reading.put("worstUncollectedMillis", read.worstUncollected / 1.0e6);
                reading.put("processorMillis", read.processorTotal / 1.0e6);
                reading.put("worstProcessorMillis", read.processorWorst / 1.0e6);
                reading.put("over2MillisOnProcessor", read.longOnProcessor);
            }
            parts.put(part.name(), reading);
        }
        return parts;
    }
}
