package com.thenathe.litelights.render.feature.farterrain.land;

import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import java.util.Map;
import java.util.concurrent.atomic.LongAdder;

/**
 * For QA, as {@link FrameWork} on the render thread: the processor time and the garbage of one kind of work on the
 * background threads, which say the same on a busy machine as on a quiet one. Read only once
 * {@link FrameWork#readProcessorForQa} is on.
 */
final class WorkerCost {
    private static final long[] NOT_READ = {};

    /** Loaded only for QA: Java's management classes take a while to start. */
    private static final class JavaReadings {
        private static final ThreadMXBean THREADS = (ThreadMXBean) ManagementFactory.getThreadMXBean();
    }

    private final LongAdder times = new LongAdder();
    private final LongAdder nanos = new LongAdder();
    private final LongAdder bytes = new LongAdder();

    /** When the work begins, to give to {@link #note} on the same thread. */
    static long[] begin() {
        if (!FrameWork.readProcessorForQa) {
            return NOT_READ;
        }
        return new long[] {JavaReadings.THREADS.getCurrentThreadCpuTime(), JavaReadings.THREADS.getCurrentThreadAllocatedBytes()};
    }

    /** Adds the work since {@code begun}, which made {@code count} tiles. */
    void note(long[] begun, int count) {
        if (begun == NOT_READ) {
            return;
        }
        nanos.add(JavaReadings.THREADS.getCurrentThreadCpuTime() - begun[0]);
        bytes.add(JavaReadings.THREADS.getCurrentThreadAllocatedBytes() - begun[1]);
        times.add(count);
    }

    void describe(Map<String, Object> state, String name) {
        state.put(name + "Tiles", times.sum());
        state.put(name + "ProcessorMillis", nanos.sum() / 1.0e6);
        state.put(name + "GarbageKilobytes", bytes.sum() / 1024.0);
    }
}
