package com.thenathe.litelights.api;

import org.jspecify.annotations.Nullable;

/**
 * Names work on the graphics card that no render pass stands for, such as copies and ray tracing scenes, so that the GPU
 * breakdown (Optimizations, Profiling) can tell what it took. A render pass is named by its label and needs nothing here.
 * Render thread only. What is recorded into a command buffer of its own counts where that is handed to the encoder.
 */
public final class GpuSections {
    public interface Recorder {
        void push(String name);

        void pop();
    }

    private static @Nullable Recorder recorder;

    private GpuSections() {
    }

    /** Null while nothing is measured, and sections cost nothing then. */
    public static void recordTo(@Nullable Recorder newRecorder) {
        recorder = newRecorder;
    }

    public static void push(String name) {
        if (recorder != null) {
            recorder.push(name);
        }
    }

    public static void pop() {
        if (recorder != null) {
            recorder.pop();
        }
    }
}
